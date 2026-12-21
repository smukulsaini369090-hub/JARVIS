package com.maxai.jarvis.data.remote

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.VisibleForTesting
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.maxai.jarvis.BuildConfig
import com.maxai.jarvis.util.PreferenceManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class AppReleaseInfo(
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkAssetName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val expectedSha256: String?,
    val sha256SumsUrl: String? = null
)

sealed interface UpdateCheckResult {
    data class Available(val release: AppReleaseInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Skipped(val release: AppReleaseInfo) : UpdateCheckResult
    data class Failed(val message: String) : UpdateCheckResult
}

sealed interface ApkInstallCompatibility {
    data object Compatible : ApkInstallCompatibility
    data object SignatureMismatch : ApkInstallCompatibility
    data class PackageMismatch(val installedPackage: String, val archivePackage: String) : ApkInstallCompatibility
    data class VersionDowngrade(val installedVersionCode: Long, val archiveVersionCode: Long) : ApkInstallCompatibility
    data object CorruptArchive : ApkInstallCompatibility
}

sealed interface ApkDownloadState {
    data object Idle : ApkDownloadState
    data class Downloading(
        val bytesRead: Long,
        val totalBytes: Long,
        val progress: Float
    ) : ApkDownloadState
    data class Verifying(val apkFile: File) : ApkDownloadState
    data class ReadyToInstall(
        val apkFile: File,
        val tagName: String,
        val compatibility: ApkInstallCompatibility = ApkInstallCompatibility.Compatible
    ) : ApkDownloadState
    data class Error(val message: String) : ApkDownloadState
}

sealed interface InstallLaunchResult {
    data object Launched : InstallLaunchResult
    data class NeedsUnknownSourcesPermission(val settingsIntent: Intent) : InstallLaunchResult
    data class Failed(val message: String) : InstallLaunchResult
}

/**
 * Institutional-grade GitHub Releases auto-updater:
 * - Conditional ETag (`If-None-Match`) polling against GitHub `/releases/latest` (zero quota on 304)
 * - SemVer normalization (`v1.0.0` == `1.0`) preventing false loops
 * - Variant-aware asset matching (`debug` vs `release` APK) + strict HTTPS domain allowlist
 * - Streaming download directly to `cacheDir/updates` with live progress & SHA-256 verification
 * - FileProvider + `REQUEST_INSTALL_PACKAGES` native installer launch
 */
@Singleton
class AppUpdateRepository private constructor(
    private val context: Context,
    private val preferenceManager: PreferenceManager,
    private val httpClient: OkHttpClient,
    private val downloadClient: OkHttpClient,
    private val latestReleaseApiUrl: String,
    private val installedVersionName: String,
    private val isDebugBuild: Boolean,
    private val supportedAbis: List<String>
) {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        preferenceManager: PreferenceManager
    ) : this(
        context = context,
        preferenceManager = preferenceManager,
        httpClient = defaultClient(readTimeoutSec = 15L),
        downloadClient = defaultClient(readTimeoutSec = 60L),
        latestReleaseApiUrl = DEFAULT_LATEST_RELEASE_URL,
        installedVersionName = BuildConfig.VERSION_NAME,
        isDebugBuild = BuildConfig.DEBUG,
        supportedAbis = runCatching { Build.SUPPORTED_ABIS?.toList().orEmpty() }.getOrDefault(emptyList())
    )

    @VisibleForTesting
    internal constructor(
        context: Context,
        preferenceManager: PreferenceManager,
        client: OkHttpClient,
        latestReleaseApiUrl: String = DEFAULT_LATEST_RELEASE_URL,
        installedVersionName: String = "1.0",
        isDebugBuild: Boolean = false,
        supportedAbis: List<String> = emptyList()
    ) : this(
        context = context,
        preferenceManager = preferenceManager,
        httpClient = client,
        downloadClient = client,
        latestReleaseApiUrl = latestReleaseApiUrl,
        installedVersionName = installedVersionName,
        isDebugBuild = isDebugBuild,
        supportedAbis = supportedAbis
    )

    private val _downloadState = MutableStateFlow<ApkDownloadState>(ApkDownloadState.Idle)
    val downloadState: StateFlow<ApkDownloadState> = _downloadState.asStateFlow()

    @Volatile
    private var activeCall: Call? = null
    @Volatile
    private var activeJob: Job? = null

    suspend fun checkForUpdates(forceManual: Boolean = false): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val cachedEtag = preferenceManager.getLastReleaseEtag()
            val payload = fetchLatestReleaseJson(cachedEtag)
                ?: return@withContext UpdateCheckResult.Failed("No release metadata available.")

            var release = parseReleaseJson(payload, isDebugBuild, supportedAbis)
                ?: return@withContext UpdateCheckResult.UpToDate(installedVersionName)

            val sumsUrl = release.sha256SumsUrl
            if (!isValidSha256Hex(release.expectedSha256) && !sumsUrl.isNullOrBlank()) {
                val resolvedSha = runCatching {
                    fetchSha256FromSums(sumsUrl, release.apkAssetName)
                }.getOrNull()
                if (isValidSha256Hex(resolvedSha)) {
                    release = release.copy(expectedSha256 = resolvedSha)
                }
            }

            if (compareVersions(release.tagName, installedVersionName) <= 0) {
                clearUpdateCache()
                return@withContext UpdateCheckResult.UpToDate(installedVersionName)
            }

            if (isDebugBuild && !forceManual) {
                val installedSigners = runCatching {
                    val pm = context.packageManager ?: return@runCatching emptySet()
                    readInstalledSignerDigests(pm, context.packageName)
                }.getOrDefault(emptySet())
                if (shouldSuppressAutoUpdateForLocalDevKey(isDebugBuild, forceManual, installedSigners)) {
                    Timber.d("Suppressing auto-update prompt on locally signed debug build.")
                    clearUpdateCache()
                    return@withContext UpdateCheckResult.UpToDate(installedVersionName)
                }
            }

            if (!forceManual) {
                val skippedTag = runCatching { preferenceManager.skippedUpdateTag.first() }.getOrNull()
                if (!skippedTag.isNullOrBlank() && skippedTag.equals(release.tagName, ignoreCase = true)) {
                    return@withContext UpdateCheckResult.Skipped(release)
                }
            }

            UpdateCheckResult.Available(release)
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            Timber.w("Update check skipped/failed: ${e.message}")
            UpdateCheckResult.Failed(e.message ?: "Unable to check for updates right now.")
        }
    }

    suspend fun skipVersion(tagName: String) {
        runCatching { preferenceManager.setSkippedUpdateTag(tagName) }
    }

    suspend fun clearSkippedVersion() {
        runCatching { preferenceManager.setSkippedUpdateTag(null) }
    }

    suspend fun downloadUpdate(release: AppReleaseInfo): ApkDownloadState = withContext(Dispatchers.IO) {
        if (!isTrustedGitHubUrl(release.apkDownloadUrl)) {
            val err = ApkDownloadState.Error("Untrusted download URL blocked for security.")
            _downloadState.value = err
            return@withContext err
        }

        val expectedSha256 = release.expectedSha256?.trim()
        activeJob = currentCoroutineContext()[Job]
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        pruneOldDownloads(updatesDir)

        val safeName = release.apkAssetName.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
        val targetFile = File(updatesDir, safeName)
        val tempFile = File(updatesDir, "$safeName.part")

        if (!isValidSha256Hex(expectedSha256)) {
            targetFile.delete()
            tempFile.delete()
            val err = ApkDownloadState.Error(
                "Security checksum unavailable for ${release.apkAssetName}. Direct download blocked."
            )
            _downloadState.value = err
            return@withContext err
        }

        if (targetFile.exists()) {
            val existingHash = runCatching { computeFileSha256(targetFile) }.getOrNull()
            if (existingHash.equals(expectedSha256, ignoreCase = true)) {
                val compat = inspectApkInstallCompatibility(targetFile)
                val ready = ApkDownloadState.ReadyToInstall(targetFile, release.tagName, compat)
                _downloadState.value = ready
                return@withContext ready
            }
        }

        _downloadState.value = ApkDownloadState.Downloading(0L, release.apkSizeBytes, 0f)
        tempFile.delete()

        try {
            val request = Request.Builder()
                .url(release.apkDownloadUrl)
                .header("Accept", "application/octet-stream")
                .get()
                .build()

            executeWithTrustedRedirects(downloadClient, request).use { response ->
                if (!hasOnlyTrustedGitHubHops(response)) {
                    throw IOException("Blocked redirect to untrusted download host")
                }
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code} downloading update")
                }
                val body = response.body
                val total = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastProgressEmitMs = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastProgressEmitMs >= 120L || (total > 0 && downloaded >= total)) {
                                lastProgressEmitMs = now
                                val progress = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                                _downloadState.value = ApkDownloadState.Downloading(downloaded, total, progress)
                            }
                        }
                        output.flush()
                    }
                }

                _downloadState.value = ApkDownloadState.Verifying(tempFile)
                val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
                    tempFile.delete()
                    val err = ApkDownloadState.Error("Security checksum verification failed. Please retry download.")
                    _downloadState.value = err
                    return@withContext err
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            val compat = inspectApkInstallCompatibility(targetFile)
            if (compat is ApkInstallCompatibility.CorruptArchive) {
                targetFile.delete()
                val err = ApkDownloadState.Error("Downloaded APK archive is invalid or incomplete. Please retry.")
                _downloadState.value = err
                return@withContext err
            }
            val ready = ApkDownloadState.ReadyToInstall(targetFile, release.tagName, compat)
            _downloadState.value = ready
            ready
        } catch (c: CancellationException) {
            tempFile.delete()
            _downloadState.value = ApkDownloadState.Idle
            throw c
        } catch (e: Exception) {
            tempFile.delete()
            Timber.w(e, "APK update download failed")
            val err = ApkDownloadState.Error("Download failed (${e.message ?: "network error"}). Retry or open in browser.")
            _downloadState.value = err
            err
        } finally {
            activeCall = null
            activeJob = null
        }
    }

    fun cancelDownload() {
        activeCall?.cancel()
        activeJob?.cancel()
        activeCall = null
        activeJob = null
        _downloadState.value = ApkDownloadState.Idle
    }

    fun resetDownloadState() {
        if (_downloadState.value !is ApkDownloadState.Downloading &&
            _downloadState.value !is ApkDownloadState.Verifying
        ) {
            _downloadState.value = ApkDownloadState.Idle
        }
    }

    fun inspectApkInstallCompatibility(apkFile: File): ApkInstallCompatibility {
        if (!apkFile.exists() || apkFile.length() == 0L) return ApkInstallCompatibility.CorruptArchive
        val pm = runCatching { context.packageManager }.getOrNull() ?: return ApkInstallCompatibility.Compatible
        val archiveInfo = readPackageArchiveInfo(pm, apkFile) ?: return ApkInstallCompatibility.CorruptArchive
        val installedInfo = readInstalledPackageInfo(pm, context.packageName)

        val installedVersionCode = installedInfo?.let { PackageInfoCompat.getLongVersionCode(it) } ?: 0L
        val installedSigners = readInstalledSignerDigests(pm, context.packageName)
        val archiveVersionCode = PackageInfoCompat.getLongVersionCode(archiveInfo)
        val archiveSigners = extractArchiveSignerDigests(archiveInfo)

        return resolveApkInstallCompatibility(
            installedPackageName = context.packageName,
            installedVersionCode = installedVersionCode,
            installedCertSha256s = installedSigners,
            archivePackageName = archiveInfo.packageName,
            archiveVersionCode = archiveVersionCode,
            archiveCertSha256s = archiveSigners
        )
    }

    suspend fun exportApkToUri(apkFile: File, destinationUri: Uri): Boolean = withContext(Dispatchers.IO) {
        if (!apkFile.exists() || apkFile.length() == 0L) return@withContext false
        runCatching {
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                apkFile.inputStream().use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
                out.flush()
            } ?: return@withContext false
            true
        }.onFailure { e ->
            Timber.e(e, "Failed exporting update APK to user storage")
        }.getOrDefault(false)
    }

    fun createAppInfoIntent(): Intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    suspend fun launchApkInstallerAsync(apkFile: File): InstallLaunchResult {
        val prepared = withContext(Dispatchers.IO) {
            prepareInstallLaunch(apkFile)
        }
        return when (prepared) {
            is PreparedInstallLaunch.Ready -> withContext(Dispatchers.Main.immediate) {
                startPreparedInstaller(prepared.installIntent)
            }
            is PreparedInstallLaunch.Immediate -> prepared.result
        }
    }

    fun launchApkInstaller(apkFile: File): InstallLaunchResult {
        return when (val prepared = prepareInstallLaunch(apkFile)) {
            is PreparedInstallLaunch.Ready -> startPreparedInstaller(prepared.installIntent)
            is PreparedInstallLaunch.Immediate -> prepared.result
        }
    }

    private sealed interface PreparedInstallLaunch {
        data class Ready(val installIntent: Intent) : PreparedInstallLaunch
        data class Immediate(val result: InstallLaunchResult) : PreparedInstallLaunch
    }

    private fun prepareInstallLaunch(apkFile: File): PreparedInstallLaunch {
        if (!apkFile.exists() || apkFile.length() == 0L) {
            return PreparedInstallLaunch.Immediate(
                InstallLaunchResult.Failed("Downloaded installer file is missing.")
            )
        }
        when (val compat = inspectApkInstallCompatibility(apkFile)) {
            ApkInstallCompatibility.CorruptArchive -> {
                return PreparedInstallLaunch.Immediate(
                    InstallLaunchResult.Failed("Downloaded APK is corrupted. Please download again.")
                )
            }
            is ApkInstallCompatibility.PackageMismatch -> {
                return PreparedInstallLaunch.Immediate(
                    InstallLaunchResult.Failed(
                        "Package ID mismatch (${compat.archivePackage} vs ${compat.installedPackage}). Save the APK, uninstall this build, and install manually."
                    )
                )
            }
            is ApkInstallCompatibility.VersionDowngrade -> {
                return PreparedInstallLaunch.Immediate(
                    InstallLaunchResult.Failed(
                        "Your installed build (${compat.installedVersionCode}) is already newer than or equal to ${compat.archiveVersionCode}."
                    )
                )
            }
            ApkInstallCompatibility.SignatureMismatch -> {
                return PreparedInstallLaunch.Immediate(
                    InstallLaunchResult.Failed(
                        "Signing certificate mismatch with installed build. Direct install is blocked; save APK and uninstall manually only if switching build keys."
                    )
                )
            }
            ApkInstallCompatibility.Compatible -> Unit
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return PreparedInstallLaunch.Immediate(
                InstallLaunchResult.NeedsUnknownSourcesPermission(permIntent)
            )
        }
        return try {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, APK_MIME_TYPE)
                clipData = ClipData.newRawUri("MAX AI Update", contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            PreparedInstallLaunch.Ready(installIntent)
        } catch (e: Exception) {
            Timber.e(e, "Failed to prepare system package installer intent")
            PreparedInstallLaunch.Immediate(
                InstallLaunchResult.Failed("Could not open Android installer: ${e.message}")
            )
        }
    }

    private fun startPreparedInstaller(installIntent: Intent): InstallLaunchResult {
        return try {
            context.startActivity(installIntent)
            InstallLaunchResult.Launched
        } catch (e: Exception) {
            Timber.e(e, "Failed to launch system package installer")
            InstallLaunchResult.Failed("Could not open Android installer: ${e.message}")
        }
    }

    fun canInstallPackages(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()
    }

    private suspend fun fetchSha256FromSums(sumsUrl: String, assetName: String): String? {
        if (!isTrustedGitHubUrl(sumsUrl)) return null
        val request = Request.Builder()
            .url(sumsUrl)
            .header("Accept", "text/plain")
            .get()
            .build()
        return executeWithTrustedRedirects(httpClient, request).use { response ->
            if (!hasOnlyTrustedGitHubHops(response) || !response.isSuccessful) {
                return@use null
            }
            parseSha256Sums(response.body.string(), assetName)
        }
    }

    private suspend fun executeWithTrustedRedirects(
        client: OkHttpClient,
        initialRequest: Request,
        maxHops: Int = MAX_REDIRECT_HOPS
    ): Response {
        var currentUrl = initialRequest.url
        if (!isTrustedGitHubUrl(currentUrl.toString())) {
            throw IOException("Blocked untrusted download host: ${currentUrl.host}")
        }
        var currentRequest = initialRequest
        repeat(maxHops + 1) { hop ->
            val call = client.newCall(currentRequest)
            activeCall = call
            val response = call.awaitResponse()
            val code = response.code
            val isRedirect = code == 301 || code == 302 || code == 303 || code == 307 || code == 308
            if (!isRedirect) {
                return response
            }
            val location = response.header("Location")?.trim()
            response.close()
            if (location.isNullOrEmpty() || hop >= maxHops) {
                throw IOException("Invalid or excessive redirect chain while downloading update")
            }
            val nextUrl = currentUrl.resolve(location)
                ?: throw IOException("Malformed redirect URL while downloading update")
            if (!isTrustedGitHubUrl(nextUrl.toString())) {
                throw IOException("Blocked redirect to untrusted host: ${nextUrl.host}")
            }
            currentUrl = nextUrl
            currentRequest = initialRequest.newBuilder().url(nextUrl).build()
        }
        throw IOException("Exceeded maximum redirect hops ($maxHops)")
    }

    private suspend fun fetchLatestReleaseJson(cachedEtag: String?): String? {
        val builder = Request.Builder()
            .url(latestReleaseApiUrl)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .get()
        if (!cachedEtag.isNullOrBlank()) {
            builder.header("If-None-Match", cachedEtag)
        }

        httpClient.newCall(builder.build()).awaitResponse().use { response ->
            if (response.code == 304) {
                val cached = preferenceManager.getCachedReleaseJson()
                if (!cached.isNullOrBlank()) return cached
                return fetchLatestReleaseJson(null)
            }
            if (!response.isSuccessful) {
                throw IOException("GitHub API returned HTTP ${response.code}")
            }
            val raw = response.body.string()
            val newEtag = response.header("ETag")
            if (raw.isNotBlank()) {
                preferenceManager.saveReleaseCache(newEtag, raw)
            }
            return raw
        }
    }

    internal fun clearUpdateCache() {
        runCatching {
            val dir = File(context.cacheDir, "updates")
            if (dir.exists()) {
                dir.listFiles()?.forEach { file ->
                    if (file.name.endsWith(".part") || file.name.endsWith(".apk")) {
                        file.delete()
                    }
                }
            }
        }
    }

    private fun pruneOldDownloads(dir: File) {
        dir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".part") || file.name.endsWith(".apk")) {
                val ageMs = System.currentTimeMillis() - file.lastModified()
                if (file.name.endsWith(".part") || ageMs > 48L * 60L * 60L * 1000L) {
                    file.delete()
                }
            }
        }
    }

    companion object {
        const val REPO_RELEASES_WEB_URL = "https://github.com/smukulsaini369090-hub/JARVIS/releases/latest"
        internal const val PERMANENT_RELEASE_CERT_SHA256 =
            "65bd8241aaadea94aba32179e4d89892788ee5e3d0f794ea15e499b5686b983d"
        private const val DEFAULT_LATEST_RELEASE_URL =
            "https://api.github.com/repos/smukulsaini369090-hub/JARVIS/releases/latest"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val MAX_REDIRECT_HOPS = 5

        internal fun shouldAutoLaunchInstaller(compatibility: ApkInstallCompatibility): Boolean {
            return compatibility == ApkInstallCompatibility.Compatible
        }

        internal fun shouldSuppressAutoUpdateForLocalDevKey(
            isDebugBuild: Boolean,
            forceManual: Boolean,
            installedCertSha256s: Set<String>
        ): Boolean {
            if (!isDebugBuild || forceManual || installedCertSha256s.isEmpty()) return false
            return installedCertSha256s.none { it.equals(PERMANENT_RELEASE_CERT_SHA256, ignoreCase = true) }
        }

        private fun defaultClient(readTimeoutSec: Long): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(true)
                .build()
        }

        private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { cancel() }
            enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) cont.resume(response) else response.close()
                }
            })
        }

        internal fun isValidSha256Hex(raw: String?): Boolean {
            val trimmed = raw?.trim() ?: return false
            return trimmed.length == 64 && trimmed.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        }

        internal fun hasOnlyTrustedGitHubHops(response: Response): Boolean {
            var current: Response? = response
            while (current != null) {
                if (!isTrustedGitHubUrl(current.request.url.toString())) {
                    return false
                }
                current = current.priorResponse
            }
            return true
        }

        internal fun parseSha256Sums(rawSumsText: String, assetName: String): String? {
            if (rawSumsText.isBlank() || assetName.isBlank()) return null
            val targetName = assetName.substringAfterLast('/')
            for (line in rawSumsText.lineSequence()) {
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
                val parts = trimmed.split(Regex("\\s+"), limit = 2)
                if (parts.size < 2) continue
                val hash = parts[0].removePrefix("sha256:").trim()
                val fileToken = parts[1].trim().removePrefix("*").substringAfterLast('/')
                if (fileToken.equals(targetName, ignoreCase = true) && isValidSha256Hex(hash)) {
                    return hash.lowercase(Locale.US)
                }
            }
            return null
        }

        internal fun parseReleaseJson(
            rawJson: String,
            isDebugBuild: Boolean,
            supportedAbis: List<String> = emptyList()
        ): AppReleaseInfo? {
            val root = runCatching {
                JsonParser.parseString(rawJson).takeIf { it.isJsonObject }?.asJsonObject
            }.getOrNull() ?: return null

            if (root.optBoolean("draft") || root.optBoolean("prerelease")) return null

            val tagName = root.optString("tag_name")?.trim().orEmpty()
            if (tagName.isEmpty()) return null

            val title = root.optString("name")?.takeIf { it.isNotBlank() } ?: "MAX AI / JARVIS $tagName"
            val body = root.optString("body")?.trim().orEmpty()
            val publishedAt = root.optString("published_at").orEmpty()
            val htmlUrl = root.optString("html_url")?.takeIf { isTrustedGitHubUrl(it) }
                ?: REPO_RELEASES_WEB_URL

            val assetsArr = root.get("assets")?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
            val apkAssets = mutableListOf<JsonObject>()
            var sha256SumsUrl: String? = null
            for (el in assetsArr) {
                val obj = el.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val name = obj.optString("name").orEmpty()
                val state = obj.optString("state").orEmpty()
                if (name.equals("SHA256SUMS.txt", ignoreCase = true) &&
                    (state.isEmpty() || state.equals("uploaded", ignoreCase = true))
                ) {
                    val candidateUrl = obj.optString("browser_download_url").orEmpty()
                    if (isTrustedGitHubUrl(candidateUrl)) {
                        sha256SumsUrl = candidateUrl
                    }
                } else if (name.endsWith(".apk", ignoreCase = true) &&
                    (state.isEmpty() || state.equals("uploaded", ignoreCase = true))
                ) {
                    apkAssets.add(obj)
                }
            }
            if (apkAssets.isEmpty()) return null

            val chosen = selectBestApkAsset(apkAssets, isDebugBuild, supportedAbis) ?: return null
            val assetName = chosen.optString("name").orEmpty()
            val downloadUrl = chosen.optString("browser_download_url").orEmpty()
            if (!isTrustedGitHubUrl(downloadUrl)) return null

            val sizeBytes = chosen.optLong("size") ?: 0L
            val rawDigest = chosen.optString("digest").orEmpty()
            val expectedSha256 = rawDigest.removePrefix("sha256:").trim()
                .takeIf(::isValidSha256Hex)

            return AppReleaseInfo(
                tagName = tagName,
                title = title,
                releaseNotes = body.ifBlank { "Includes latest stability, performance, and AI engine improvements." },
                publishedAt = publishedAt,
                htmlUrl = htmlUrl,
                apkAssetName = assetName,
                apkDownloadUrl = downloadUrl,
                apkSizeBytes = sizeBytes,
                expectedSha256 = expectedSha256,
                sha256SumsUrl = sha256SumsUrl
            )
        }

        private val KNOWN_ABI_TAGS = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

        internal fun selectBestApkAsset(
            assets: List<JsonObject>,
            isDebugBuild: Boolean,
            supportedAbis: List<String> = emptyList()
        ): JsonObject? {
            val variantCandidates = if (isDebugBuild) {
                assets.filter { it.optString("name")?.contains("debug", ignoreCase = true) == true }
                    .ifEmpty { assets }
            } else {
                assets.filter {
                    val name = it.optString("name").orEmpty()
                    name.contains("release", ignoreCase = true) || !name.contains("debug", ignoreCase = true)
                }.ifEmpty { assets }
            }

            // Prefer exact matching ABI split from highest-priority device ABI first (e.g. arm64-v8a ~159 MB)
            for (abi in supportedAbis) {
                val matched = variantCandidates.firstOrNull {
                    it.optString("name")?.contains(abi, ignoreCase = true) == true
                }
                if (matched != null) return matched
            }

            // Fallback to generic/universal asset with no conflicting ABI marker
            val universal = variantCandidates.firstOrNull { asset ->
                val name = asset.optString("name")?.lowercase(Locale.US).orEmpty()
                KNOWN_ABI_TAGS.none { abiTag -> name.contains(abiTag) }
            }
            if (universal != null) return universal

            // If running on JVM tests / unknown ABI list, prefer arm64-v8a before other splits
            if (supportedAbis.isEmpty()) {
                return variantCandidates.firstOrNull {
                    it.optString("name")?.contains("arm64-v8a", ignoreCase = true) == true
                } ?: variantCandidates.firstOrNull()
            }
            return null
        }

        /**
         * Compares two SemVer-like strings (`v1.0.1` vs `1.0`).
         * Returns > 0 when [remote] is newer than [installed], 0 if equal, < 0 if older.
         */
        internal fun compareVersions(remote: String, installed: String): Int {
            val r = parseVersionParts(remote)
            val i = parseVersionParts(installed)
            val maxLen = maxOf(r.numbers.size, i.numbers.size)
            for (idx in 0 until maxLen) {
                val rv = r.numbers.getOrElse(idx) { 0 }
                val iv = i.numbers.getOrElse(idx) { 0 }
                if (rv != iv) return rv.compareTo(iv)
            }
            return r.stabilityRank.compareTo(i.stabilityRank)
        }

        private data class ParsedVersion(val numbers: List<Int>, val stabilityRank: Int)

        private fun parseVersionParts(raw: String): ParsedVersion {
            val clean = raw.trim().removePrefix("v").removePrefix("V")
            val coreAndPre = clean.split("-", limit = 2)
            val numbers = coreAndPre[0]
                .split(".")
                .map { segment -> segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
            val pre = coreAndPre.getOrNull(1)?.lowercase(Locale.US).orEmpty()
            val stabilityRank = when {
                pre.isEmpty() -> 3
                pre.startsWith("rc") -> 2
                pre.startsWith("beta") -> 1
                else -> 0
            }
            return ParsedVersion(numbers, stabilityRank)
        }

        internal fun isTrustedGitHubUrl(url: String): Boolean {
            val parsed = url.trim().toHttpUrlOrNull() ?: return false
            if (!parsed.isHttps) return false
            val host = parsed.host.lowercase(Locale.US)
            return host == "github.com" ||
                host.endsWith(".github.com") ||
                host == "githubusercontent.com" ||
                host.endsWith(".githubusercontent.com")
        }

        internal fun formatBytesMb(bytes: Long): String {
            if (bytes <= 0L) return "Unknown size"
            val mib = bytes.toDouble() / (1024.0 * 1024.0)
            return String.format(Locale.US, "%.1f MB", mib)
        }

        internal fun resolveApkInstallCompatibility(
            installedPackageName: String,
            installedVersionCode: Long,
            installedCertSha256s: Set<String>,
            archivePackageName: String?,
            archiveVersionCode: Long,
            archiveCertSha256s: Set<String>
        ): ApkInstallCompatibility {
            if (archivePackageName.isNullOrBlank()) {
                return ApkInstallCompatibility.CorruptArchive
            }
            if (archivePackageName != installedPackageName) {
                return ApkInstallCompatibility.PackageMismatch(
                    installedPackage = installedPackageName,
                    archivePackage = archivePackageName
                )
            }
            if (installedVersionCode > 0L && archiveVersionCode > 0L && archiveVersionCode < installedVersionCode) {
                return ApkInstallCompatibility.VersionDowngrade(
                    installedVersionCode = installedVersionCode,
                    archiveVersionCode = archiveVersionCode
                )
            }
            if (installedCertSha256s.isNotEmpty() &&
                (archiveCertSha256s.isEmpty() || installedCertSha256s.intersect(archiveCertSha256s).isEmpty())
            ) {
                return ApkInstallCompatibility.SignatureMismatch
            }
            return ApkInstallCompatibility.Compatible
        }

        private fun readPackageArchiveInfo(pm: PackageManager, apkFile: File): PackageInfo? {
            val primary = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(
                        apkFile.absolutePath,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
                }
            }.getOrNull()
            if (primary != null && extractArchiveSignerDigests(primary).isNotEmpty()) {
                return primary
            }
            @Suppress("DEPRECATION")
            val legacy = runCatching {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
            }.getOrNull()
            return legacy ?: primary
        }

        private fun readInstalledPackageInfo(pm: PackageManager, packageName: String): PackageInfo? {
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(
                        packageName,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                }
            }.getOrNull()
        }

        private fun readInstalledSignerDigests(pm: PackageManager, packageName: String): Set<String> {
            return runCatching {
                PackageInfoCompat.getSignatures(pm, packageName)
                    .map(::sha256SignatureHex)
                    .toSet()
            }.getOrDefault(emptySet())
        }

        private fun extractArchiveSignerDigests(archiveInfo: PackageInfo): Set<String> {
            val signingInfo = archiveInfo.signingInfo
            val signers: Array<out Signature>? = signingInfo?.apkContentsSigners
                ?: signingInfo?.signingCertificateHistory
                ?: @Suppress("DEPRECATION") archiveInfo.signatures
            if (signers.isNullOrEmpty()) return emptySet()
            return signers.map(::sha256SignatureHex).toSet()
        }

        private fun sha256SignatureHex(sig: Signature): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
            return digest.joinToString("") { "%02x".format(it) }
        }

        private fun computeFileSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    digest.update(buf, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        private fun JsonObject.optString(key: String): String? {
            val el: JsonElement = get(key) ?: return null
            return if (el.isJsonPrimitive) el.asString else null
        }

        private fun JsonObject.optLong(key: String): Long? {
            val el: JsonElement = get(key) ?: return null
            return if (el.isJsonPrimitive) runCatching { el.asLong }.getOrNull() else null
        }

        private fun JsonObject.optBoolean(key: String): Boolean {
            val el: JsonElement = get(key) ?: return false
            return if (el.isJsonPrimitive) runCatching { el.asBoolean }.getOrDefault(false) else false
        }
    }
}
