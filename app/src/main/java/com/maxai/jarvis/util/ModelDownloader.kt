package com.maxai.jarvis.util

import android.content.Context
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
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

object ModelDownloader {
    private const val GEMMA_URL = "https://huggingface.co/innermost47/gemma-2b-it-int4-mediapipe/resolve/main/gemma-1.1-2b-it-cpu-int4.bin"

    enum class ModelType { GEMMA }

    private val client = OkHttpClient.Builder()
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

    private var currentJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private const val NUM_CHUNKS = 16 

    fun getModelFile(context: Context, type: ModelType = ModelType.GEMMA): File {
        return when (type) {
            ModelType.GEMMA -> File(context.filesDir, "gemma_2b_instruct.bin")
        }
    }

    fun getMetaFile(context: Context, type: ModelType = ModelType.GEMMA): File {
        return when (type) {
            ModelType.GEMMA -> File(context.filesDir, "gemma_2b_instruct.meta")
        }
    }

    fun isModelDownloaded(context: Context, type: ModelType): Boolean {
        val file = getModelFile(context, type)
        val meta = getMetaFile(context, type)
        return when (type) {
            ModelType.GEMMA -> file.exists() && !meta.exists() && file.length() > 500 * 1024 * 1024
        }
    }

    fun getDownloadedModelSizeMb(context: Context, type: ModelType = ModelType.GEMMA): Long {
        val file = getModelFile(context, type)
        if (!file.exists()) return 0L
        return file.length() / (1024L * 1024L)
    }

    fun deleteDownloadedModel(context: Context, type: ModelType = ModelType.GEMMA): Boolean {
        stopDownload()
        val deletedMain = runCatching { getModelFile(context, type).takeIf { it.exists() }?.delete() ?: true }.getOrDefault(false)
        runCatching { getMetaFile(context, type).takeIf { it.exists() }?.delete() }
        _downloadProgress.value = 0f
        return deletedMain
    }

    fun startDownload(
        context: Context,
        type: ModelType = ModelType.GEMMA,
        expectedSha256: String? = null,
        onComplete: (Boolean) -> Unit
    ) {
        if (!isValidSha256Hex(expectedSha256)) {
            Timber.e("Model download blocked: valid 64-char SHA-256 checksum is required")
            onComplete(false)
            return
        }
        if (_isDownloading.value) return
        currentJob = scope.launch {
            downloadModelInternal(context, type, expectedSha256, onComplete)
        }
    }

    fun stopDownload() {
        currentJob?.cancel()
        _isDownloading.value = false
    }

    private suspend fun downloadModelInternal(
        context: Context,
        type: ModelType,
        expectedSha256: String?,
        onComplete: (Boolean) -> Unit
    ) {
        _isDownloading.value = true
        _downloadProgress.value = 0f
        val url = when (type) {
            ModelType.GEMMA -> GEMMA_URL
        }

        withContext(Dispatchers.IO) {
            try {
                var totalSize = 0L
                val headRequest = Request.Builder().url(url).head().build()
                client.newCall(headRequest).execute().use { response ->
                    if (response.isSuccessful) {
                        totalSize = response.header("Content-Length")?.toLong() ?: 0L
                    }
                }

                if (totalSize <= 0) {
                    val getRequest = Request.Builder().url(url).addHeader("Range", "bytes=0-0").build()
                    client.newCall(getRequest).execute().use { response ->
                        val contentRange = response.header("Content-Range")
                        totalSize = contentRange?.substringAfterLast("/")?.toLong() ?: 0L
                    }
                }

                if (totalSize <= 0) throw IOException("Could not determine remote model size")

                val destinationFile = getModelFile(context, type)
                val metaFile = getMetaFile(context, type)
                val chunkProgress = LongArray(NUM_CHUNKS)
                var resumedBytes = 0L
                
                if (metaFile.exists()) {
                    try {
                        val lines = metaFile.readLines()
                        if (lines.size == NUM_CHUNKS + 1 && lines[0].toLong() == totalSize) {
                            for (i in 0 until NUM_CHUNKS) {
                                chunkProgress[i] = lines[i+1].toLong()
                                resumedBytes += chunkProgress[i]
                            }
                        }
                    } catch (_: Exception) {}
                }

                if (!destinationFile.exists() || destinationFile.length() != totalSize) {
                    RandomAccessFile(destinationFile, "rw").use { raf -> raf.setLength(totalSize) }
                }

                val chunkSize = totalSize / NUM_CHUNKS
                val bytesDownloadedAccumulator = AtomicLong(resumedBytes)
                
                val jobs = (0 until NUM_CHUNKS).map { i ->
                    val start = i * chunkSize + chunkProgress[i]
                    val end = if (i == NUM_CHUNKS - 1) totalSize - 1 else (i + 1) * chunkSize - 1
                    async {
                        if (start <= end) {
                            downloadChunk(url, destinationFile, metaFile, i, start, end, totalSize, bytesDownloadedAccumulator)
                        }
                    }
                }
                jobs.awaitAll()

                if (destinationFile.length() != totalSize) {
                    throw IllegalStateException("Downloaded file size mismatch: expected $totalSize got ${destinationFile.length()}")
                }
                val digestHex = verifySha256(destinationFile, expectedSha256, metaFile)
                Timber.i("Model download finished (${destinationFile.length()} bytes, sha256=$digestHex)")

                _isDownloading.value = false
                metaFile.delete()
                withContext(Dispatchers.Main) { onComplete(true) }
            } catch (e: CancellationException) {
                _isDownloading.value = false
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Model download failed")
                _isDownloading.value = false
                withContext(Dispatchers.Main) { onComplete(false) }
            }
        }
    }

    internal fun isValidSha256Hex(raw: String?): Boolean {
        val trimmed = raw?.trim() ?: return false
        return trimmed.length == 64 && trimmed.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    }

    internal fun verifySha256(file: File, expectedSha256: String?, metaFile: File? = null): String {
        if (!isValidSha256Hex(expectedSha256)) {
            runCatching { file.delete() }
            runCatching { metaFile?.delete() }
            throw SecurityException("Model SHA-256 checksum is required for verification")
        }
        val expected = expectedSha256!!.trim()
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
            val buf = ByteArray(65536)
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
    ): Boolean = responseCode == 206 || (responseCode == 200 && requestedStart == 0L && requestedEnd == totalSize - 1)

    private suspend fun downloadChunk(url: String, file: File, metaFile: File, chunkIndex: Int, start: Long, end: Long, totalSize: Long, accumulator: AtomicLong) {
        var currentStart = start
        val request = Request.Builder().url(url).addHeader("Range", "bytes=$currentStart-$end").build()
        client.newCall(request).execute().use { response ->
            if (!isAcceptableChunkResponse(response.code, currentStart, end, totalSize)) {
                throw IllegalStateException("Unexpected HTTP status ${response.code} for range $currentStart-$end")
            }
            val body = response.body
            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(currentStart)
                val bis = body.byteStream()
                val buffer = ByteArray(65536)
                var read: Int
                val ctx = currentCoroutineContext()
                while (bis.read(buffer).also { read = it } != -1) {
                    ctx.ensureActive()
                    raf.write(buffer, 0, read)
                    currentStart += read
                    val currentTotal = accumulator.addAndGet(read.toLong())
                    _downloadProgress.value = currentTotal.toFloat() / totalSize.toFloat()
                    if (currentTotal % (10 * 1024 * 1024) < 65536) {
                        saveMeta(metaFile, totalSize, chunkIndex, currentStart - (chunkIndex * (totalSize / NUM_CHUNKS)))
                    }
                }
                saveMeta(metaFile, totalSize, chunkIndex, currentStart - (chunkIndex * (totalSize / NUM_CHUNKS)))
            }
        }
    }

    private val metaMutex = Mutex()
    private suspend fun saveMeta(metaFile: File, totalSize: Long, chunkIndex: Int, downloaded: Long) {
        metaMutex.withLock {
            val progress = LongArray(NUM_CHUNKS)
            if (metaFile.exists()) {
                val lines = metaFile.readLines()
                if (lines.size == NUM_CHUNKS + 1) {
                    for (i in 0 until NUM_CHUNKS) progress[i] = lines[i+1].toLong()
                }
            }
            progress[chunkIndex] = downloaded
            val out = StringBuilder().append(totalSize).append("\n")
            for (p in progress) out.append(p).append("\n")
            metaFile.writeText(out.toString())
        }
    }
}
