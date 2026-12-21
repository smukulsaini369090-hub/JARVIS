package com.maxai.jarvis.data.remote

import android.content.Context
import com.maxai.jarvis.data.db.ChatDao
import com.maxai.jarvis.data.db.CustomActionDao
import com.maxai.jarvis.data.db.KnowledgeDao
import com.maxai.jarvis.data.db.MemoryDao
import com.maxai.jarvis.data.db.NoteDao
import com.maxai.jarvis.data.db.UserDao
import com.maxai.jarvis.data.repository.LocalDataWiper
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.util.ContextManager
import com.maxai.jarvis.util.PreferenceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

class AppUpdateRepositoryTest {

    private fun jsonResponse(request: Request, code: Int, json: String, headers: Map<String, String> = emptyMap()): Response {
        val builder = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 304) "Not Modified" else "OK")
            .body(json.toResponseBody("application/json; charset=utf-8".toMediaType()))
        for ((k, v) in headers) builder.addHeader(k, v)
        return builder.build()
    }

    private fun bytesResponse(request: Request, bytes: ByteArray): Response {
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(bytes.toResponseBody("application/vnd.android.package-archive".toMediaType()))
            .build()
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun nonNullAnyString(): String {
        org.mockito.Mockito.anyString()
        return ""
    }

    private fun sampleReleaseJson(
        tag: String = "v1.0.1",
        debugDigest: String = "sha256:" + "a".repeat(64),
        releaseDigest: String = "sha256:" + "b".repeat(64)
    ): String = """
        {
          "tag_name": "$tag",
          "name": "MAX AI / JARVIS $tag",
          "draft": false,
          "prerelease": false,
          "published_at": "2026-12-06T18:00:00Z",
          "html_url": "https://github.com/smukulsaini369090-hub/JARVIS/releases/tag/$tag",
          "body": "### What's Fixed\n- Direct REST Gemini self-healing\n- Auto-update popup added",
          "assets": [
            {
              "name": "JARVIS-$tag-debug.apk",
              "size": 1024,
              "state": "uploaded",
              "digest": "$debugDigest",
              "browser_download_url": "https://github.com/smukulsaini369090-hub/JARVIS/releases/download/$tag/JARVIS-$tag-debug.apk"
            },
            {
              "name": "JARVIS-$tag-release.apk",
              "size": 512,
              "state": "uploaded",
              "digest": "$releaseDigest",
              "browser_download_url": "https://github.com/smukulsaini369090-hub/JARVIS/releases/download/$tag/JARVIS-$tag-release.apk"
            }
          ]
        }
    """.trimIndent()

    @Test
    fun `compareVersions handles SemVer prefixes, minor bumps, and prereleases accurately`() {
        assertEquals(0, AppUpdateRepository.compareVersions("v1.0.0", "1.0"))
        assertTrue(AppUpdateRepository.compareVersions("v1.0.1", "1.0") > 0)
        assertTrue(AppUpdateRepository.compareVersions("v1.10.0", "1.2.0") > 0)
        assertTrue(AppUpdateRepository.compareVersions("v2.0.0-beta.1", "2.0.0") < 0)
        assertTrue(AppUpdateRepository.compareVersions("v2.0.0", "2.0.0-rc.1") > 0)
    }

    @Test
    fun `parseReleaseJson picks matching variant asset and enforces trusted GitHub HTTPS URLs`() {
        val releaseFlavor = AppUpdateRepository.parseReleaseJson(sampleReleaseJson(), isDebugBuild = false)
        assertNotNull(releaseFlavor)
        assertEquals("JARVIS-v1.0.1-release.apk", releaseFlavor!!.apkAssetName)
        assertEquals("b".repeat(64), releaseFlavor.expectedSha256)

        val debugFlavor = AppUpdateRepository.parseReleaseJson(sampleReleaseJson(), isDebugBuild = true)
        assertNotNull(debugFlavor)
        assertEquals("JARVIS-v1.0.1-debug.apk", debugFlavor!!.apkAssetName)

        assertTrue(AppUpdateRepository.isTrustedGitHubUrl("https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.0.1/app.apk"))
        assertTrue(AppUpdateRepository.isTrustedGitHubUrl("https://objects.githubusercontent.com/github-production-release-asset/123"))
        assertFalse(AppUpdateRepository.isTrustedGitHubUrl("http://github.com/insecure.apk"))
        assertFalse(AppUpdateRepository.isTrustedGitHubUrl("https://evil.example.com/fake.apk"))

        val draftJson = sampleReleaseJson().replace("\"draft\": false", "\"draft\": true")
        assertNull(AppUpdateRepository.parseReleaseJson(draftJson, isDebugBuild = false))
    }

    @Test
    fun `checkForUpdates uses ETag 304 cache and respects skipVersion only for auto checks`() = runTest {
        val tempDir = Files.createTempDirectory("jarvis-update-check").toFile()
        try {
            val context = mock(Context::class.java)
            `when`(context.cacheDir).thenReturn(tempDir)
            `when`(context.packageName).thenReturn("com.maxai.assistant")

            val prefs = mock(PreferenceManager::class.java)
            val skippedFlow = MutableStateFlow<String?>(null)
            var storedEtag: String? = null
            var storedJson: String? = null

            `when`(prefs.skippedUpdateTag).thenReturn(skippedFlow)
            `when`(prefs.getLastReleaseEtag()).thenAnswer { storedEtag }
            `when`(prefs.getCachedReleaseJson()).thenAnswer { storedJson }
            org.mockito.Mockito.doAnswer { inv ->
                storedEtag = inv.getArgument(0)
                storedJson = inv.getArgument(1)
                Unit
            }.`when`(prefs).saveReleaseCache(org.mockito.Mockito.any(), nonNullAnyString())

            var requestCount = 0
            val okHttp = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val req = chain.request()
                requestCount++
                if (req.header("If-None-Match") == "\"etag-101\"") {
                    jsonResponse(req, 304, "")
                } else {
                    jsonResponse(req, 200, sampleReleaseJson(tag = "v1.0.1"), mapOf("ETag" to "\"etag-101\""))
                }
            }).build()

            val repo = AppUpdateRepository(
                context = context,
                preferenceManager = prefs,
                client = okHttp,
                latestReleaseApiUrl = "https://api.github.com/repos/smukulsaini369090-hub/JARVIS/releases/latest",
                installedVersionName = "1.0",
                isDebugBuild = false
            )

            // First check receives 200 and Available
            val first = repo.checkForUpdates(forceManual = false)
            assertTrue(first is UpdateCheckResult.Available)
            assertEquals("v1.0.1", (first as UpdateCheckResult.Available).release.tagName)
            assertEquals("\"etag-101\"", storedEtag)

            // Second check sends If-None-Match -> 304 -> still resolves from cached JSON cleanly
            val second = repo.checkForUpdates(forceManual = false)
            assertTrue(second is UpdateCheckResult.Available)

            // Skip v1.0.1 -> auto-check returns Skipped, manual check still surfaces Available
            skippedFlow.value = "v1.0.1"
            val autoAfterSkip = repo.checkForUpdates(forceManual = false)
            assertTrue(autoAfterSkip is UpdateCheckResult.Skipped)
            val manualAfterSkip = repo.checkForUpdates(forceManual = true)
            assertTrue(manualAfterSkip is UpdateCheckResult.Available)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `downloadUpdate verifies SHA-256 and deletes tampered packages`() = runTest {
        val tempDir = Files.createTempDirectory("jarvis-update-dl").toFile()
        try {
            val context = mock(Context::class.java)
            `when`(context.cacheDir).thenReturn(tempDir)
            `when`(context.packageName).thenReturn("com.maxai.assistant")
            val prefs = mock(PreferenceManager::class.java)

            val apkBytes = "FAKE_APK_PAYLOAD_BINARY_BYTES".encodeToByteArray()
            val validHash = sha256Hex(apkBytes)

            val okHttp = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                bytesResponse(chain.request(), apkBytes)
            }).build()

            val repo = AppUpdateRepository(
                context = context,
                preferenceManager = prefs,
                client = okHttp,
                installedVersionName = "1.0",
                isDebugBuild = false
            )

            val validRelease = AppUpdateRepository.parseReleaseJson(
                sampleReleaseJson(tag = "v1.0.2", releaseDigest = "sha256:$validHash"),
                isDebugBuild = false
            )!!

            val readyState = repo.downloadUpdate(validRelease)
            assertTrue(readyState is ApkDownloadState.ReadyToInstall)
            val savedFile = (readyState as ApkDownloadState.ReadyToInstall).apkFile
            assertTrue(savedFile.exists())
            assertEquals(apkBytes.size.toLong(), savedFile.length())

            // Clean before tamper test
            savedFile.delete()

            val tamperedRelease = validRelease.copy(expectedSha256 = "f".repeat(64))
            val errorState = repo.downloadUpdate(tamperedRelease)
            assertTrue(errorState is ApkDownloadState.Error)
            assertFalse(File(File(tempDir, "updates"), validRelease.apkAssetName).exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `parseReleaseJson selects lightest compatible ABI split and prevents cross-ABI mismatch`() {
        val multiAbiJson = """
            {
              "tag_name": "v1.0.2",
              "name": "MAX AI / JARVIS v1.0.2",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/smukulsaini369090-hub/JARVIS/releases/tag/v1.0.2",
              "body": "- Split APKs & Moshi cleanup",
              "assets": [
                {
                  "name": "JARVIS-v1.0.2-armeabi-v7a-release.apk",
                  "size": 135000000,
                  "state": "uploaded",
                  "browser_download_url": "https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.0.2/JARVIS-v1.0.2-armeabi-v7a-release.apk"
                },
                {
                  "name": "JARVIS-v1.0.2-arm64-v8a-release.apk",
                  "size": 165000000,
                  "state": "uploaded",
                  "browser_download_url": "https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.0.2/JARVIS-v1.0.2-arm64-v8a-release.apk"
                },
                {
                  "name": "JARVIS-v1.0.2-arm64-v8a-debug.apk",
                  "size": 200000000,
                  "state": "uploaded",
                  "browser_download_url": "https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.0.2/JARVIS-v1.0.2-arm64-v8a-debug.apk"
                }
              ]
            }
        """.trimIndent()

        val arm64Rel = AppUpdateRepository.parseReleaseJson(multiAbiJson, isDebugBuild = false, supportedAbis = listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals("JARVIS-v1.0.2-arm64-v8a-release.apk", arm64Rel?.apkAssetName)

        val arm32Rel = AppUpdateRepository.parseReleaseJson(multiAbiJson, isDebugBuild = false, supportedAbis = listOf("armeabi-v7a"))
        assertEquals("JARVIS-v1.0.2-armeabi-v7a-release.apk", arm32Rel?.apkAssetName)

        val arm64Dbg = AppUpdateRepository.parseReleaseJson(multiAbiJson, isDebugBuild = true, supportedAbis = listOf("arm64-v8a"))
        assertEquals("JARVIS-v1.0.2-arm64-v8a-debug.apk", arm64Dbg?.apkAssetName)

        val x86Mismatch = AppUpdateRepository.parseReleaseJson(multiAbiJson, isDebugBuild = false, supportedAbis = listOf("x86_64"))
        assertNull("Incompatible ARM-only release must not be offered to pure x86_64 device", x86Mismatch)

        val universalFallback = AppUpdateRepository.parseReleaseJson(sampleReleaseJson("v1.0.1"), isDebugBuild = false, supportedAbis = listOf("x86_64"))
        assertEquals("JARVIS-v1.0.1-release.apk", universalFallback?.apkAssetName)
    }

    @Test
    fun `resolveApkInstallCompatibility detects signature, package, downgrade, and valid matches`() {
        val certA = setOf("a".repeat(64))
        val certB = setOf("b".repeat(64))

        assertEquals(
            ApkInstallCompatibility.Compatible,
            AppUpdateRepository.resolveApkInstallCompatibility(
                installedPackageName = "com.maxai.assistant",
                installedVersionCode = 10002L,
                installedCertSha256s = certA,
                archivePackageName = "com.maxai.assistant",
                archiveVersionCode = 10003L,
                archiveCertSha256s = certA
            )
        )

        assertEquals(
            ApkInstallCompatibility.SignatureMismatch,
            AppUpdateRepository.resolveApkInstallCompatibility(
                installedPackageName = "com.maxai.assistant",
                installedVersionCode = 10002L,
                installedCertSha256s = certA,
                archivePackageName = "com.maxai.assistant",
                archiveVersionCode = 10003L,
                archiveCertSha256s = certB
            )
        )

        assertEquals(
            ApkInstallCompatibility.PackageMismatch("com.maxai.assistant.debug", "com.maxai.assistant"),
            AppUpdateRepository.resolveApkInstallCompatibility(
                installedPackageName = "com.maxai.assistant.debug",
                installedVersionCode = 10002L,
                installedCertSha256s = certA,
                archivePackageName = "com.maxai.assistant",
                archiveVersionCode = 10003L,
                archiveCertSha256s = certA
            )
        )

        assertEquals(
            ApkInstallCompatibility.VersionDowngrade(10004L, 10003L),
            AppUpdateRepository.resolveApkInstallCompatibility(
                installedPackageName = "com.maxai.assistant",
                installedVersionCode = 10004L,
                installedCertSha256s = certA,
                archivePackageName = "com.maxai.assistant",
                archiveVersionCode = 10003L,
                archiveCertSha256s = certA
            )
        )

        assertEquals(
            ApkInstallCompatibility.CorruptArchive,
            AppUpdateRepository.resolveApkInstallCompatibility(
                installedPackageName = "com.maxai.assistant",
                installedVersionCode = 10002L,
                installedCertSha256s = certA,
                archivePackageName = null,
                archiveVersionCode = 0L,
                archiveCertSha256s = emptySet()
            )
        )

        // Empty archive signer digest must fail closed when installed certificate is known
        assertEquals(
            ApkInstallCompatibility.SignatureMismatch,
            AppUpdateRepository.resolveApkInstallCompatibility(
                installedPackageName = "com.maxai.assistant",
                installedVersionCode = 10002L,
                installedCertSha256s = certA,
                archivePackageName = "com.maxai.assistant",
                archiveVersionCode = 10003L,
                archiveCertSha256s = emptySet()
            )
        )

        // Key-rotation / multi-signer overlap should resolve as Compatible when at least one signer matches
        assertEquals(
            ApkInstallCompatibility.Compatible,
            AppUpdateRepository.resolveApkInstallCompatibility(
                installedPackageName = "com.maxai.assistant",
                installedVersionCode = 10002L,
                installedCertSha256s = setOf("a".repeat(64), "c".repeat(64)),
                archivePackageName = "com.maxai.assistant",
                archiveVersionCode = 10003L,
                archiveCertSha256s = setOf("c".repeat(64), "b".repeat(64))
            )
        )
    }

    @Test
    fun `skipVersion persists clearSkippedVersion resets and LocalDataWiper clears updates cache`() = runTest {
        val tempDir = Files.createTempDirectory("jarvis-update-wipe").toFile()
        try {
            val updatesDir = File(tempDir, "updates").apply { mkdirs() }
            val cachedApk = File(updatesDir, "JARVIS-v1.0.3-arm64-v8a-release.apk").apply { writeText("apk") }
            val stalePart = File(updatesDir, "JARVIS-v1.0.3-arm64-v8a-release.apk.part").apply { writeText("part") }

            val context = mock(Context::class.java)
            `when`(context.cacheDir).thenReturn(tempDir)
            `when`(context.packageName).thenReturn("com.maxai.assistant")

            val prefs = mock(PreferenceManager::class.java)
            var persistedSkip: String? = null
            val skippedFlow = MutableStateFlow<String?>(null)
            `when`(prefs.skippedUpdateTag).thenReturn(skippedFlow)
            org.mockito.Mockito.doAnswer { inv ->
                persistedSkip = inv.getArgument(0)
                skippedFlow.value = persistedSkip
                Unit
            }.`when`(prefs).setSkippedUpdateTag(org.mockito.Mockito.any())

            val okHttp = OkHttpClient.Builder().build()
            val repo = AppUpdateRepository(
                context = context,
                preferenceManager = prefs,
                client = okHttp,
                installedVersionName = "1.0.2"
            )

            repo.skipVersion("v1.0.3")
            assertEquals("v1.0.3", persistedSkip)

            repo.clearSkippedVersion()
            assertNull(persistedSkip)

            val wiper = LocalDataWiper(
                context = context,
                chatDao = mock(ChatDao::class.java),
                memoryDao = mock(MemoryDao::class.java),
                knowledgeDao = mock(KnowledgeDao::class.java),
                noteDao = mock(NoteDao::class.java),
                customActionDao = mock(CustomActionDao::class.java),
                userDao = mock(UserDao::class.java),
                preferenceManager = prefs,
                geminiKeyManager = mock(GeminiKeyManager::class.java),
                contextManager = mock(ContextManager::class.java)
            )
            wiper.wipeAll()

            assertFalse(cachedApk.exists())
            assertFalse(stalePart.exists())
            assertFalse(updatesDir.exists())
            org.mockito.Mockito.verify(prefs).clearAllData()
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `OTA guards suppress local dev key auto-nag, block incompatible auto-launch, and prune stale cache when up to date`() = runTest {
        val permanent = setOf(AppUpdateRepository.PERMANENT_RELEASE_CERT_SHA256)
        val localDev = setOf("161e26586a29ad54559cd4489dbaf30acbfb98a0c943322538cfd1d7178b1e3b")

        assertTrue(
            AppUpdateRepository.shouldSuppressAutoUpdateForLocalDevKey(
                isDebugBuild = true,
                forceManual = false,
                installedCertSha256s = localDev
            )
        )
        assertFalse(
            AppUpdateRepository.shouldSuppressAutoUpdateForLocalDevKey(
                isDebugBuild = true,
                forceManual = true,
                installedCertSha256s = localDev
            )
        )
        assertFalse(
            AppUpdateRepository.shouldSuppressAutoUpdateForLocalDevKey(
                isDebugBuild = true,
                forceManual = false,
                installedCertSha256s = permanent
            )
        )
        assertFalse(
            AppUpdateRepository.shouldSuppressAutoUpdateForLocalDevKey(
                isDebugBuild = false,
                forceManual = false,
                installedCertSha256s = localDev
            )
        )
        assertFalse(
            AppUpdateRepository.shouldSuppressAutoUpdateForLocalDevKey(
                isDebugBuild = true,
                forceManual = false,
                installedCertSha256s = emptySet()
            )
        )

        assertTrue(AppUpdateRepository.shouldAutoLaunchInstaller(ApkInstallCompatibility.Compatible))
        assertFalse(AppUpdateRepository.shouldAutoLaunchInstaller(ApkInstallCompatibility.SignatureMismatch))
        assertFalse(
            AppUpdateRepository.shouldAutoLaunchInstaller(
                ApkInstallCompatibility.PackageMismatch("com.maxai.assistant.debug", "com.maxai.assistant")
            )
        )
        assertFalse(
            AppUpdateRepository.shouldAutoLaunchInstaller(
                ApkInstallCompatibility.VersionDowngrade(10100L, 10008L)
            )
        )
        assertFalse(AppUpdateRepository.shouldAutoLaunchInstaller(ApkInstallCompatibility.CorruptArchive))

        val tempDir = Files.createTempDirectory("jarvis-ota-prune").toFile()
        try {
            val updatesDir = File(tempDir, "updates").apply { mkdirs() }
            val staleApk = File(updatesDir, "JARVIS-v1.0.8-arm64-v8a-debug.apk").apply { writeText("old-apk") }
            val stalePart = File(updatesDir, "JARVIS-v1.0.8-arm64-v8a-debug.apk.part").apply { writeText("old-part") }
            val context = mock(Context::class.java)
            `when`(context.cacheDir).thenReturn(tempDir)
            `when`(context.packageName).thenReturn("com.maxai.assistant.debug")
            val prefs = mock(PreferenceManager::class.java)
            `when`(prefs.skippedUpdateTag).thenReturn(MutableStateFlow(null))
            `when`(prefs.getLastReleaseEtag()).thenReturn(null)
            `when`(prefs.getCachedReleaseJson()).thenReturn(null)
            val okHttp = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                jsonResponse(chain.request(), 200, sampleReleaseJson(tag = "v1.0.8"))
            }).build()
            val repo = AppUpdateRepository(
                context = context,
                preferenceManager = prefs,
                client = okHttp,
                installedVersionName = "1.1.0",
                isDebugBuild = true
            )
            val res = repo.checkForUpdates(forceManual = false)
            assertTrue(res is UpdateCheckResult.UpToDate)
            assertFalse(staleApk.exists())
            assertFalse(stalePart.exists())

            val launchRes = repo.launchApkInstallerAsync(File(tempDir, "missing.apk"))
            assertTrue(launchRes is com.maxai.jarvis.data.remote.InstallLaunchResult.Failed)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
