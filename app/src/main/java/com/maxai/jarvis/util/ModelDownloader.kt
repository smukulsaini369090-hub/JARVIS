package com.maxai.jarvis.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.annotation.VisibleForTesting
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

sealed interface ModelDownloadState {
    data object Idle : ModelDownloadState
    data class WaitingForWifi(val modelId: String, val message: String) : ModelDownloadState
    data class Downloading(
        val modelId: String,
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : ModelDownloadState

    data class Paused(
        val modelId: String,
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : ModelDownloadState

    data class Verifying(val modelId: String) : ModelDownloadState
    data class Completed(val modelId: String) : ModelDownloadState
    data class Failed(val modelId: String, val reason: String) : ModelDownloadState
}

internal data class ResumableDownloadMeta(
    val modelId: String,
    val totalSize: Long,
    val chunkProgress: LongArray
) {
    val downloadedBytes: Long
        get() = chunkProgress.sum()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ResumableDownloadMeta) return false
        return modelId == other.modelId &&
            totalSize == other.totalSize &&
            chunkProgress.contentEquals(other.chunkProgress)
    }

    override fun hashCode(): Int {
        var result = modelId.hashCode()
        result = 31 * result + totalSize.hashCode()
        result = 31 * result + chunkProgress.contentHashCode()
        return result
    }
}

object ModelDownloader {
    enum class ModelType(val catalogId: String) {
        GEMMA(LocalModelCatalog.LEGACY_GEMMA_MODEL_ID)
    }

    private const val PREFS_LOCAL_MODEL = "maxai_local_model_prefs"
    private const val KEY_ACTIVE_MODEL_ID = "active_local_model_id"
    internal const val NUM_CHUNKS = 16
    private const val META_FLUSH_INTERVAL_BYTES = 10L * 1024L * 1024L
    private const val BUFFER_BYTES = 65_536

    private val trustedHostInterceptor = Interceptor { chain ->
        val reqUrl = chain.request().url.toString()
        if (!LocalModelCatalog.isAllowedModelUrl(reqUrl)) {
            throw SecurityException("Blocked untrusted model download URL")
        }
        chain.proceed(chain.request())
    }

    private val defaultClient = OkHttpClient.Builder()
        .addNetworkInterceptor(trustedHostInterceptor)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .dispatcher(okhttp3.Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 16
        })
        .build()

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading.asStateFlow()

    private val _downloadState = MutableStateFlow<ModelDownloadState>(ModelDownloadState.Idle)
    val downloadState: StateFlow<ModelDownloadState> = _downloadState.asStateFlow()

    private val _activeModelId = MutableStateFlow<String?>(null)
    val activeModelId: StateFlow<String?> = _activeModelId.asStateFlow()

    private val metaMutex = Mutex()
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    @Volatile
    private var currentJob: Job? = null
    @Volatile
    private var activeDownloadModelId: String? = null
    @Volatile
    private var pauseRequested = false

    fun getCatalog(): List<LocalModelEntry> = LocalModelCatalog.ENTRIES

    fun getModelEntry(modelId: String?): LocalModelEntry? = LocalModelCatalog.findById(modelId)

    fun getModelFile(context: Context, type: ModelType = ModelType.GEMMA): File {
        val entry = LocalModelCatalog.findById(type.catalogId) ?: LocalModelCatalog.defaultEntry()
        return getModelFile(context.filesDir, entry)
    }

    fun getModelFile(context: Context, entry: LocalModelEntry): File =
        getModelFile(context.filesDir, entry)

    internal fun getModelFile(baseDir: File, entry: LocalModelEntry): File =
        File(baseDir, entry.localFileName)

    fun getMetaFile(context: Context, type: ModelType = ModelType.GEMMA): File {
        val entry = LocalModelCatalog.findById(type.catalogId) ?: LocalModelCatalog.defaultEntry()
        return getMetaFile(context.filesDir, entry)
    }

    fun getMetaFile(context: Context, entry: LocalModelEntry): File =
        getMetaFile(context.filesDir, entry)

    internal fun getMetaFile(baseDir: File, entry: LocalModelEntry): File =
        File(baseDir, entry.metaFileName)

    internal fun getPartFile(baseDir: File, entry: LocalModelEntry): File =
        File(baseDir, "${entry.localFileName}.part")

    fun isModelDownloaded(context: Context, type: ModelType): Boolean {
        val entry = LocalModelCatalog.findById(type.catalogId) ?: return false
        return isModelDownloaded(context.filesDir, entry)
    }

    fun isModelDownloaded(context: Context, entry: LocalModelEntry): Boolean =
        isModelDownloaded(context.filesDir, entry)

    internal fun isModelDownloaded(baseDir: File, entry: LocalModelEntry): Boolean {
        val file = getModelFile(baseDir, entry)
        val meta = getMetaFile(baseDir, entry)
        val part = getPartFile(baseDir, entry)
        return file.exists() && !meta.exists() && !part.exists() && file.length() == entry.sizeBytes
    }

    fun getPartialDownloadBytes(context: Context, entry: LocalModelEntry): Long =
        getPartialDownloadBytes(context.filesDir, entry)

    internal fun getPartialDownloadBytes(baseDir: File, entry: LocalModelEntry): Long {
        val meta = getMetaFile(baseDir, entry)
        val part = getPartFile(baseDir, entry)
        if (!meta.exists() || !part.exists()) return 0L
        val parsed = runCatching { parseResumableMeta(meta.readText(), entry.id, entry.sizeBytes) }.getOrNull()
        return parsed?.downloadedBytes?.coerceIn(0L, entry.sizeBytes) ?: 0L
    }

    fun getDownloadedModelSizeMb(context: Context, type: ModelType = ModelType.GEMMA): Long {
        val entry = LocalModelCatalog.findById(type.catalogId) ?: return 0L
        return getDownloadedModelSizeMb(context, entry)
    }

    fun getDownloadedModelSizeMb(context: Context, entry: LocalModelEntry): Long {
        val file = getModelFile(context, entry)
        if (!file.exists()) return 0L
        return file.length() / (1024L * 1024L)
    }

    fun getActiveModelId(context: Context): String? {
        val saved = runCatching {
            context.getSharedPreferences(PREFS_LOCAL_MODEL, Context.MODE_PRIVATE)
                .getString(KEY_ACTIVE_MODEL_ID, null)
        }.getOrNull()
        _activeModelId.value = saved
        return saved
    }

    fun setActiveModelId(context: Context, modelId: String?) {
        val clean = modelId?.trim()?.takeIf { it.isNotEmpty() && LocalModelCatalog.findById(it) != null }
        runCatching {
            context.getSharedPreferences(PREFS_LOCAL_MODEL, Context.MODE_PRIVATE).edit {
                if (clean == null) remove(KEY_ACTIVE_MODEL_ID) else putString(KEY_ACTIVE_MODEL_ID, clean)
            }
        }
        _activeModelId.value = clean
        if (clean != null) {
            MessageParser.clearModelQuarantine(clean)
        }
    }

    /**
     * Resolves the active verified catalog model ready for on-device `LlmInference`,
     * honoring the user's selected model first and falling back to any other completed model.
     */
    fun resolveReadyModel(context: Context): Pair<LocalModelEntry, File>? =
        resolveReadyModel(context.filesDir, getActiveModelId(context))

    internal fun resolveReadyModel(baseDir: File, preferredModelId: String?): Pair<LocalModelEntry, File>? {
        val preferred = LocalModelCatalog.findById(preferredModelId)
        val ordered = buildList {
            if (preferred != null) add(preferred)
            addAll(LocalModelCatalog.ENTRIES)
        }.distinctBy { it.id }

        for (entry in ordered) {
            if (isModelDownloaded(baseDir, entry)) {
                return entry to getModelFile(baseDir, entry)
            }
        }
        return null
    }

    fun deleteDownloadedModel(context: Context, type: ModelType = ModelType.GEMMA): Boolean =
        deleteDownloadedModel(context, type.catalogId)

    fun deleteDownloadedModel(context: Context, modelId: String): Boolean {
        val entry = LocalModelCatalog.findById(modelId) ?: return false
        if (activeDownloadModelId == entry.id) {
            cancelDownload(context, entry.id)
        }
        val deleted = deleteModelFiles(context.filesDir, entry)
        MessageParser.clearModelQuarantine(entry.id)
        if (getActiveModelId(context) == entry.id) {
            setActiveModelId(context, null)
        }
        if (_downloadState.value is ModelDownloadState.Completed ||
            _downloadState.value is ModelDownloadState.Paused ||
            _downloadState.value is ModelDownloadState.Failed
        ) {
            _downloadState.value = ModelDownloadState.Idle
        }
        return deleted
    }

    internal fun deleteModelFiles(baseDir: File, entry: LocalModelEntry): Boolean {
        val modelFile = getModelFile(baseDir, entry)
        val partFile = getPartFile(baseDir, entry)
        val metaFile = getMetaFile(baseDir, entry)
        val deletedMain = runCatching { !modelFile.exists() || modelFile.delete() }.getOrDefault(false)
        runCatching { if (partFile.exists()) partFile.delete() }
        runCatching { if (metaFile.exists()) metaFile.delete() }
        return deletedMain
    }

    /**
     * Deletes ONLY incomplete/resumable model artifacts (`.part` files or those with a `.meta` file).
     * Safe to invoke unconditionally during `LocalDataWiper.wipeAll()`.
     */
    fun clearPartialDownloads(context: Context): Int = clearPartialDownloads(context.filesDir)

    internal fun clearPartialDownloads(baseDir: File): Int {
        var removed = 0
        for (entry in LocalModelCatalog.ENTRIES) {
            val metaFile = getMetaFile(baseDir, entry)
            val partFile = getPartFile(baseDir, entry)
            if (partFile.exists() && runCatching { partFile.delete() }.getOrDefault(false)) removed++
            if (metaFile.exists()) {
                val modelFile = getModelFile(baseDir, entry)
                if (runCatching { metaFile.delete() }.getOrDefault(false)) removed++
                if (modelFile.exists() && runCatching { modelFile.delete() }.getOrDefault(false)) removed++
            }
        }
        val currentState = _downloadState.value
        if (currentState is ModelDownloadState.Paused || currentState is ModelDownloadState.WaitingForWifi) {
            _downloadState.value = ModelDownloadState.Idle
            _downloadProgress.value = 0f
        }
        return removed
    }

    /**
     * Deletes ALL catalog models, partial `.part`/`.meta` artifacts, and active model preference.
     */
    fun deleteAllModels(context: Context): Int {
        stopDownload()
        val removed = deleteAllModelFiles(context.filesDir)
        setActiveModelId(context, null)
        _downloadProgress.value = 0f
        _downloadState.value = ModelDownloadState.Idle
        return removed
    }

    internal fun deleteAllModelFiles(baseDir: File): Int {
        var removed = 0
        for (entry in LocalModelCatalog.ENTRIES) {
            val modelFile = getModelFile(baseDir, entry)
            val partFile = getPartFile(baseDir, entry)
            val metaFile = getMetaFile(baseDir, entry)
            if (modelFile.exists() && runCatching { modelFile.delete() }.getOrDefault(false)) removed++
            if (partFile.exists() && runCatching { partFile.delete() }.getOrDefault(false)) removed++
            if (metaFile.exists() && runCatching { metaFile.delete() }.getOrDefault(false)) removed++
        }
        return removed
    }

    fun isUnmeteredOrWifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    fun startDownload(
        context: Context,
        type: ModelType = ModelType.GEMMA,
        expectedSha256: String? = null,
        wifiOnly: Boolean = true,
        onComplete: (Boolean) -> Unit
    ) {
        val entry = LocalModelCatalog.findById(type.catalogId) ?: LocalModelCatalog.defaultEntry()
        startDownload(
            context = context,
            entry = entry,
            overrideSha256 = expectedSha256,
            wifiOnly = wifiOnly,
            onProgress = null,
            onComplete = onComplete
        )
    }

    fun startDownload(
        context: Context,
        entry: LocalModelEntry,
        overrideSha256: String? = null,
        wifiOnly: Boolean = true,
        onProgress: ((Float, Long, Long) -> Unit)? = null,
        onComplete: (Boolean) -> Unit
    ) {
        val validationErrors = LocalModelCatalog.validateEntry(entry)
        if (validationErrors.isNotEmpty()) {
            val reason = "Model catalog validation failed: ${validationErrors.first()}"
            Timber.e(reason)
            _downloadState.value = ModelDownloadState.Failed(entry.id, reason)
            onComplete(false)
            return
        }

        val effectiveSha = resolveVerifiedExpectedSha(entry, overrideSha256)
        if (effectiveSha == null) {
            val reason = "Model checksum mismatch or invalid SHA-256 override."
            Timber.e(reason)
            _downloadState.value = ModelDownloadState.Failed(entry.id, reason)
            onComplete(false)
            return
        }

        if (wifiOnly && !isUnmeteredOrWifiConnected(context)) {
            val msg = "Waiting for Wi-Fi. Connect to Wi-Fi or turn off Wi-Fi Only to download."
            _downloadState.value = ModelDownloadState.WaitingForWifi(entry.id, msg)
            onComplete(false)
            return
        }

        if (_isDownloading.value) {
            if (activeDownloadModelId == entry.id) return
            onComplete(false)
            return
        }

        pauseRequested = false
        activeDownloadModelId = entry.id
        currentJob = scope.launch {
            val success = downloadModelInternal(
                baseDir = context.filesDir,
                entry = entry,
                expectedSha256 = effectiveSha,
                httpClient = defaultClient,
                onProgress = onProgress
            )
            if (success && getActiveModelId(context) == null) {
                setActiveModelId(context, entry.id)
            }
            activeDownloadModelId = null
            onComplete(success)
        }
    }

    fun pauseDownload() {
        val modelId = activeDownloadModelId ?: return
        pauseRequested = true
        val progress = _downloadProgress.value
        val currentState = _downloadState.value
        val downloaded = (currentState as? ModelDownloadState.Downloading)?.downloadedBytes ?: 0L
        val total = (currentState as? ModelDownloadState.Downloading)?.totalBytes ?: 0L
        currentJob?.cancel()
        _isDownloading.value = false
        _downloadState.value = ModelDownloadState.Paused(
            modelId = modelId,
            progress = progress,
            downloadedBytes = downloaded,
            totalBytes = total
        )
    }

    fun stopDownload() {
        pauseDownload()
    }

    fun cancelDownload(context: Context, modelId: String? = null) {
        val targetId = modelId ?: activeDownloadModelId
        pauseRequested = false
        currentJob?.cancel()
        currentJob = null
        activeDownloadModelId = null
        _isDownloading.value = false
        _downloadProgress.value = 0f
        if (targetId != null) {
            LocalModelCatalog.findById(targetId)?.let { entry ->
                deleteModelFiles(context.filesDir, entry)
            }
        }
        _downloadState.value = ModelDownloadState.Idle
    }

    internal fun resolveVerifiedExpectedSha(entry: LocalModelEntry, overrideSha256: String?): String? {
        if (!LocalModelCatalog.isValidSha256Hex(entry.sha256)) return null
        if (overrideSha256.isNullOrBlank()) return entry.sha256.trim().lowercase()
        val trimmedOverride = overrideSha256.trim().lowercase()
        if (!LocalModelCatalog.isValidSha256Hex(trimmedOverride)) return null
        return if (trimmedOverride == entry.sha256.trim().lowercase()) trimmedOverride else null
    }

    internal suspend fun downloadModelInternal(
        baseDir: File,
        entry: LocalModelEntry,
        expectedSha256: String,
        httpClient: OkHttpClient,
        onProgress: ((Float, Long, Long) -> Unit)? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (!LocalModelCatalog.isAllowedModelUrl(entry.downloadUrl)) {
            _isDownloading.value = false
            _downloadState.value = ModelDownloadState.Failed(entry.id, "Blocked untrusted model URL.")
            return@withContext false
        }

        _isDownloading.value = true
        val destinationFile = getModelFile(baseDir, entry)
        val partFile = getPartFile(baseDir, entry)
        val metaFile = getMetaFile(baseDir, entry)
        var resumedBytes = 0L
        var totalSize = entry.sizeBytes

        try {
            val remoteSize = resolveRemoteSize(httpClient, entry.downloadUrl)
            if (remoteSize <= 0L) {
                throw IOException("Could not determine remote model size")
            }
            if (remoteSize != entry.sizeBytes) {
                deleteModelFiles(baseDir, entry)
                throw SecurityException(
                    "Remote model size mismatch for ${entry.id}: expected ${entry.sizeBytes}, got $remoteSize"
                )
            }
            totalSize = remoteSize

            val existingMeta = if (metaFile.exists()) {
                runCatching { parseResumableMeta(metaFile.readText(), entry.id, totalSize) }.getOrNull()
            } else {
                null
            }
            val chunkProgress = if (existingMeta != null && partFile.exists() && partFile.length() == totalSize) {
                resumedBytes = existingMeta.downloadedBytes
                existingMeta.chunkProgress.copyOf()
            } else {
                val initialMeta = serializeResumableMeta(
                    ResumableDownloadMeta(modelId = entry.id, totalSize = totalSize, chunkProgress = LongArray(NUM_CHUNKS))
                )
                metaFile.writeText(initialMeta)
                if (!partFile.exists() || partFile.length() != totalSize) {
                    RandomAccessFile(partFile, "rw").use { raf -> raf.setLength(totalSize) }
                }
                LongArray(NUM_CHUNKS)
            }

            val initialProgress = (resumedBytes.toFloat() / totalSize.toFloat()).coerceIn(0f, 1f)
            _downloadProgress.value = initialProgress
            _downloadState.value = ModelDownloadState.Downloading(
                modelId = entry.id,
                progress = initialProgress,
                downloadedBytes = resumedBytes,
                totalBytes = totalSize
            )

            val chunkSize = totalSize / NUM_CHUNKS
            val bytesAccumulator = AtomicLong(resumedBytes)
            val jobs = (0 until NUM_CHUNKS).map { i ->
                val chunkBase = i * chunkSize
                val chunkEnd = if (i == NUM_CHUNKS - 1) totalSize - 1L else (i + 1) * chunkSize - 1L
                val start = chunkBase + chunkProgress[i]
                async {
                    if (start <= chunkEnd) {
                        downloadChunk(
                            httpClient = httpClient,
                            url = entry.downloadUrl,
                            modelId = entry.id,
                            file = partFile,
                            metaFile = metaFile,
                            chunkIndex = i,
                            chunkBase = chunkBase,
                            start = start,
                            end = chunkEnd,
                            totalSize = totalSize,
                            accumulator = bytesAccumulator,
                            onProgress = onProgress
                        )
                    }
                }
            }
            jobs.awaitAll()

            if (partFile.length() != totalSize) {
                throw IllegalStateException("Downloaded file size mismatch: expected $totalSize got ${partFile.length()}")
            }

            _downloadState.value = ModelDownloadState.Verifying(entry.id)
            val digestHex = verifySha256(partFile, expectedSha256, metaFile)
            if (destinationFile.exists()) {
                runCatching { destinationFile.delete() }
            }
            if (!partFile.renameTo(destinationFile)) {
                runCatching { partFile.copyTo(destinationFile, overwrite = true) }
                runCatching { partFile.delete() }
            }
            if (!destinationFile.exists() || destinationFile.length() != totalSize) {
                runCatching { destinationFile.delete() }
                runCatching { metaFile.delete() }
                throw IOException("Failed to finalize verified model file ${entry.id}")
            }
            Timber.i("Model download verified (${entry.id}, ${destinationFile.length()} bytes, sha256=${digestHex.take(12)}...)")

            runCatching { metaFile.delete() }
            _downloadProgress.value = 1f
            _isDownloading.value = false
            MessageParser.clearModelQuarantine(entry.id)
            _downloadState.value = ModelDownloadState.Completed(entry.id)
            true
        } catch (e: CancellationException) {
            _isDownloading.value = false
            if (pauseRequested) {
                val saved = getPartialDownloadBytes(baseDir, entry)
                val pct = if (totalSize > 0L) (saved.toFloat() / totalSize.toFloat()).coerceIn(0f, 1f) else 0f
                _downloadProgress.value = pct
                _downloadState.value = ModelDownloadState.Paused(entry.id, pct, saved, totalSize)
            } else {
                _downloadState.value = ModelDownloadState.Idle
            }
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Model download failed for ${entry.id}")
            _isDownloading.value = false
            _downloadState.value = ModelDownloadState.Failed(
                modelId = entry.id,
                reason = e.message?.takeIf { it.isNotBlank() } ?: "Download failed."
            )
            false
        }
    }

    private fun resolveRemoteSize(httpClient: OkHttpClient, url: String): Long {
        var totalSize = 0L
        val headRequest = Request.Builder().url(url).head().build()
        httpClient.newCall(headRequest).execute().use { response ->
            if (!hasOnlyTrustedModelHops(response)) {
                throw SecurityException("Blocked untrusted redirect during model HEAD check")
            }
            if (response.isSuccessful) {
                totalSize = response.header("Content-Length")?.toLongOrNull() ?: 0L
            }
        }
        if (totalSize > 0L) return totalSize

        val rangeRequest = Request.Builder().url(url).addHeader("Range", "bytes=0-0").build()
        httpClient.newCall(rangeRequest).execute().use { response ->
            if (!hasOnlyTrustedModelHops(response)) {
                throw SecurityException("Blocked untrusted redirect during model range probe")
            }
            val contentRange = response.header("Content-Range")
            totalSize = contentRange?.substringAfterLast("/")?.toLongOrNull() ?: 0L
        }
        return totalSize
    }

    internal fun hasOnlyTrustedModelHops(response: Response): Boolean {
        var current: Response? = response
        while (current != null) {
            if (!LocalModelCatalog.isAllowedModelUrl(current.request.url.toString())) {
                return false
            }
            current = current.priorResponse
        }
        return true
    }

    internal fun isValidSha256Hex(raw: String?): Boolean = LocalModelCatalog.isValidSha256Hex(raw)

    internal fun verifySha256(file: File, expectedSha256: String?, metaFile: File? = null): String {
        val expected = expectedSha256?.trim().orEmpty()
        if (!isValidSha256Hex(expected)) {
            runCatching { file.delete() }
            runCatching { metaFile?.delete() }
            throw SecurityException("Model SHA-256 checksum is required for verification")
        }
        val actual = computeSha256(file)
        if (!actual.equals(expected, ignoreCase = true)) {
            runCatching { file.delete() }
            runCatching { metaFile?.delete() }
            throw SecurityException("Model SHA-256 checksum mismatch: expected $expected, got $actual")
        }
        return actual
    }

    internal fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(BUFFER_BYTES)
            var read: Int
            while (input.read(buf).also { read = it } != -1) {
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    internal fun isAcceptableChunkResponse(
        responseCode: Int,
        requestedStart: Long,
        requestedEnd: Long,
        totalSize: Long
    ): Boolean = responseCode == 206 || (responseCode == 200 && requestedStart == 0L && requestedEnd == totalSize - 1L)

    internal fun serializeResumableMeta(meta: ResumableDownloadMeta): String {
        return buildString {
            append(meta.modelId).append('\n')
            append(meta.totalSize).append('\n')
            for (p in meta.chunkProgress) append(p).append('\n')
        }
    }

    internal fun parseResumableMeta(
        rawText: String,
        expectedModelId: String,
        expectedTotalSize: Long
    ): ResumableDownloadMeta? {
        val lines = rawText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.size != NUM_CHUNKS + 2) return null
        val modelId = lines[0]
        if (modelId != expectedModelId) return null
        val totalSize = lines[1].toLongOrNull() ?: return null
        if (totalSize != expectedTotalSize || totalSize <= 0L) return null

        val chunkSize = totalSize / NUM_CHUNKS
        val progress = LongArray(NUM_CHUNKS)
        for (i in 0 until NUM_CHUNKS) {
            val value = lines[i + 2].toLongOrNull() ?: return null
            val maxChunkLen = if (i == NUM_CHUNKS - 1) totalSize - (i * chunkSize) else chunkSize
            if (value < 0L || value > maxChunkLen) return null
            progress[i] = value
        }
        return ResumableDownloadMeta(modelId = modelId, totalSize = totalSize, chunkProgress = progress)
    }

    private suspend fun downloadChunk(
        httpClient: OkHttpClient,
        url: String,
        modelId: String,
        file: File,
        metaFile: File,
        chunkIndex: Int,
        chunkBase: Long,
        start: Long,
        end: Long,
        totalSize: Long,
        accumulator: AtomicLong,
        onProgress: ((Float, Long, Long) -> Unit)?
    ) {
        var currentStart = start
        val request = Request.Builder().url(url).addHeader("Range", "bytes=$currentStart-$end").build()
        httpClient.newCall(request).execute().use { response ->
            if (!hasOnlyTrustedModelHops(response)) {
                throw SecurityException("Blocked untrusted redirect during chunk download")
            }
            if (!isAcceptableChunkResponse(response.code, currentStart, end, totalSize)) {
                throw IllegalStateException("Unexpected HTTP status ${response.code} for range $currentStart-$end")
            }
            val body = response.body
            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(currentStart)
                val bis = body.byteStream()
                val buffer = ByteArray(BUFFER_BYTES)
                var read: Int
                val ctx = currentCoroutineContext()
                var bytesSinceFlush = 0L
                while (bis.read(buffer).also { read = it } != -1) {
                    ctx.ensureActive()
                    raf.write(buffer, 0, read)
                    currentStart += read
                    bytesSinceFlush += read
                    val currentTotal = accumulator.addAndGet(read.toLong())
                    val pct = (currentTotal.toFloat() / totalSize.toFloat()).coerceIn(0f, 1f)
                    _downloadProgress.value = pct
                    _downloadState.value = ModelDownloadState.Downloading(
                        modelId = modelId,
                        progress = pct,
                        downloadedBytes = currentTotal,
                        totalBytes = totalSize
                    )
                    onProgress?.invoke(pct, currentTotal, totalSize)
                    if (bytesSinceFlush >= META_FLUSH_INTERVAL_BYTES) {
                        bytesSinceFlush = 0L
                        saveMeta(metaFile, modelId, totalSize, chunkIndex, currentStart - chunkBase)
                    }
                }
                saveMeta(metaFile, modelId, totalSize, chunkIndex, currentStart - chunkBase)
            }
        }
    }

    private suspend fun saveMeta(
        metaFile: File,
        modelId: String,
        totalSize: Long,
        chunkIndex: Int,
        downloaded: Long
    ) {
        metaMutex.withLock {
            val current = if (metaFile.exists()) {
                runCatching { parseResumableMeta(metaFile.readText(), modelId, totalSize) }.getOrNull()
            } else {
                null
            }
            val progress = current?.chunkProgress?.copyOf() ?: LongArray(NUM_CHUNKS)
            progress[chunkIndex] = downloaded.coerceAtLeast(0L)
            val serialized = serializeResumableMeta(
                ResumableDownloadMeta(modelId = modelId, totalSize = totalSize, chunkProgress = progress)
            )
            metaFile.writeText(serialized)
        }
    }

    @VisibleForTesting
    internal fun resetStateForTest() {
        pauseRequested = false
        activeDownloadModelId = null
        currentJob?.cancel()
        currentJob = null
        _isDownloading.value = false
        _downloadProgress.value = 0f
        _downloadState.value = ModelDownloadState.Idle
        _activeModelId.value = null
    }
}
