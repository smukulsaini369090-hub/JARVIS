package com.maxai.jarvis

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.telephony.TelephonyManager
import com.maxai.jarvis.data.db.UserDao
import com.maxai.jarvis.data.model.User
import com.maxai.jarvis.data.remote.ApkDownloadState
import com.maxai.jarvis.data.remote.ApkInstallCompatibility
import com.maxai.jarvis.data.remote.AppReleaseInfo
import com.maxai.jarvis.data.remote.AppUpdateRepository
import com.maxai.jarvis.data.remote.UpdateCheckResult
import com.maxai.jarvis.data.repository.AuthRepository
import com.maxai.jarvis.data.repository.AuthResult
import com.maxai.jarvis.util.CallReceiver
import com.maxai.jarvis.util.ModelDownloader
import com.maxai.jarvis.util.PreferenceManager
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
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

class SecurityAuditRegressionTest {

    private fun jsonResponse(request: Request, code: Int, body: String, mediaType: String = "application/json"): Response {
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Error")
            .body(body.toResponseBody("$mediaType; charset=utf-8".toMediaType()))
            .build()
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun resolveProjectFile(relativeFromApp: String, relativeFromRoot: String): File {
        return listOf(File(relativeFromApp), File(relativeFromRoot)).first { it.exists() }
    }

    @Test
    fun `AppUpdateRepository fails closed when SHA-256 checksum is missing or invalid`() = runTest {
        val tempDir = Files.createTempDirectory("ota_fail_closed").toFile()
        try {
            val mockContext = mock(Context::class.java)
            `when`(mockContext.cacheDir).thenReturn(tempDir)
            val prefs = mock(PreferenceManager::class.java)
            var networkCalled = false
            val client = OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    networkCalled = true
                    jsonResponse(chain.request(), 200, "apk-bytes")
                })
                .build()

            val repo = AppUpdateRepository(
                context = mockContext,
                preferenceManager = prefs,
                client = client,
                latestReleaseApiUrl = "https://api.github.com/repos/smukulsaini369090-hub/JARVIS/releases/latest",
                installedVersionName = "1.0.5",
                isDebugBuild = false
            )

            for (badDigest in listOf(null, "", "   ", "not-a-sha256-hex")) {
                val release = AppReleaseInfo(
                    tagName = "v1.0.7",
                    title = "MAX AI / JARVIS v1.0.7",
                    releaseNotes = "Security test",
                    publishedAt = "2026-12-14T00:00:00Z",
                    htmlUrl = "https://github.com/smukulsaini369090-hub/JARVIS/releases/tag/v1.0.7",
                    apkAssetName = "JARVIS-v1.0.7-arm64-v8a-release.apk",
                    apkDownloadUrl = "https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.0.7/JARVIS-v1.0.7-arm64-v8a-release.apk",
                    apkSizeBytes = 128L,
                    expectedSha256 = badDigest
                )

                val state = repo.downloadUpdate(release)
                assertTrue("Expected Error when digest=$badDigest, got $state", state is ApkDownloadState.Error)
                assertFalse("Must block before touching network when checksum is missing", networkCalled)
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `AppUpdateRepository resolves missing inline digest via SHA256SUMS and blocks untrusted redirects`() = runTest {
        val tempDir = Files.createTempDirectory("ota_sums_redirect").toFile()
        try {
            val mockContext = mock(Context::class.java)
            `when`(mockContext.cacheDir).thenReturn(tempDir)
            val prefs = mock(PreferenceManager::class.java)
            val apkBytes = "valid-apk-payload".toByteArray()
            val expectedHash = sha256Hex(apkBytes)

            val releaseJson = """
                {
                  "tag_name": "v1.0.8",
                  "name": "MAX AI / JARVIS v1.0.8",
                  "draft": false,
                  "prerelease": false,
                  "html_url": "https://github.com/smukulsaini369090-hub/JARVIS/releases/tag/v1.0.8",
                  "assets": [
                    {
                      "name": "JARVIS-v1.0.8-arm64-v8a-release.apk",
                      "size": ${apkBytes.size},
                      "state": "uploaded",
                      "browser_download_url": "https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.0.8/JARVIS-v1.0.8-arm64-v8a-release.apk"
                    },
                    {
                      "name": "SHA256SUMS.txt",
                      "size": 120,
                      "state": "uploaded",
                      "browser_download_url": "https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.0.8/SHA256SUMS.txt"
                    }
                  ]
                }
            """.trimIndent()

            val client = OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    val req = chain.request()
                    when {
                        req.url.toString().endsWith("/releases/latest") -> jsonResponse(req, 200, releaseJson)
                        req.url.toString().endsWith("SHA256SUMS.txt") ->
                            jsonResponse(req, 200, "$expectedHash  JARVIS-v1.0.8-arm64-v8a-release.apk\n", "text/plain")
                        else -> jsonResponse(req, 404, "not found")
                    }
                })
                .build()

            val repo = AppUpdateRepository(
                context = mockContext,
                preferenceManager = prefs,
                client = client,
                latestReleaseApiUrl = "https://api.github.com/repos/smukulsaini369090-hub/JARVIS/releases/latest",
                installedVersionName = "1.0.6",
                isDebugBuild = false,
                supportedAbis = listOf("arm64-v8a")
            )

            val check = repo.checkForUpdates(forceManual = true)
            assertTrue(check is UpdateCheckResult.Available)
            val resolvedRelease = (check as UpdateCheckResult.Available).release
            assertEquals(expectedHash, resolvedRelease.expectedSha256)

            // Verify redirect hop checker rejects responses redirected onto a non-GitHub domain
            val initialReq = Request.Builder()
                .url("https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.0.8/app.apk")
                .build()
            val redirectResponse = Response.Builder()
                .request(initialReq)
                .protocol(Protocol.HTTP_1_1)
                .code(302)
                .message("Found")
                .build()
            val evilHopReq = Request.Builder()
                .url("https://evil.example.com/trojan.apk")
                .build()
            val finalEvilResponse = Response.Builder()
                .request(evilHopReq)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .priorResponse(redirectResponse)
                .body("evil".toResponseBody("application/octet-stream".toMediaType()))
                .build()

            assertFalse(AppUpdateRepository.hasOnlyTrustedGitHubHops(finalEvilResponse))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `ModelDownloader verifySha256 fails closed and deletes files when checksum is missing`() {
        val tmp = File.createTempFile("model_fail_closed", ".bin")
        val meta = File.createTempFile("model_fail_closed", ".meta")
        try {
            tmp.writeText("model-weights", Charsets.UTF_8)
            assertThrows(SecurityException::class.java) {
                ModelDownloader.verifySha256(tmp, null, meta)
            }
            assertFalse("Unverified model file must be deleted", tmp.exists())
            assertFalse("Stale meta file must be deleted", meta.exists())

            tmp.writeText("model-weights", Charsets.UTF_8)
            assertThrows(SecurityException::class.java) {
                ModelDownloader.verifySha256(tmp, "   ", meta)
            }
            assertFalse(tmp.exists())
        } finally {
            tmp.delete()
            meta.delete()
        }
    }

    @Test
    fun `MainActivity screen recording intent requires valid internal cryptographic token`() {
        val validIntent = mock(Intent::class.java)
        `when`(validIntent.action).thenReturn(MainActivity.ACTION_START_SCREEN_RECORDING)
        `when`(validIntent.getStringExtra(MainActivity.EXTRA_SCREEN_RECORDING_TOKEN)).thenReturn("secret-token-123")
        assertTrue(MainActivity.isAuthorizedScreenRecordingIntent(validIntent, expectedToken = "secret-token-123"))

        val forgedIntentNoToken = mock(Intent::class.java)
        `when`(forgedIntentNoToken.action).thenReturn(MainActivity.ACTION_START_SCREEN_RECORDING)
        `when`(forgedIntentNoToken.getStringExtra(MainActivity.EXTRA_SCREEN_RECORDING_TOKEN)).thenReturn(null)
        assertFalse(MainActivity.isAuthorizedScreenRecordingIntent(forgedIntentNoToken, expectedToken = "secret-token-123"))

        val forgedIntentWrongToken = mock(Intent::class.java)
        `when`(forgedIntentWrongToken.action).thenReturn(MainActivity.ACTION_START_SCREEN_RECORDING)
        `when`(forgedIntentWrongToken.getStringExtra(MainActivity.EXTRA_SCREEN_RECORDING_TOKEN)).thenReturn("wrong-token")
        assertFalse(MainActivity.isAuthorizedScreenRecordingIntent(forgedIntentWrongToken, expectedToken = "secret-token-123"))
    }

    @Test
    fun `CallReceiver rejects spoofed broadcasts and sanitizes attacker strings`() {
        assertFalse(
            CallReceiver.shouldDispatchIncomingCall(
                action = "com.evil.FAKE",
                extraState = TelephonyManager.EXTRA_STATE_RINGING,
                hasReadPhoneState = true,
                systemCallState = TelephonyManager.CALL_STATE_RINGING
            )
        )
        assertFalse(
            CallReceiver.shouldDispatchIncomingCall(
                action = TelephonyManager.ACTION_PHONE_STATE_CHANGED,
                extraState = TelephonyManager.EXTRA_STATE_RINGING,
                hasReadPhoneState = false,
                systemCallState = null
            )
        )
        assertFalse(
            CallReceiver.shouldDispatchIncomingCall(
                action = TelephonyManager.ACTION_PHONE_STATE_CHANGED,
                extraState = TelephonyManager.EXTRA_STATE_RINGING,
                hasReadPhoneState = true,
                systemCallState = TelephonyManager.CALL_STATE_IDLE
            )
        )
        assertTrue(
            CallReceiver.shouldDispatchIncomingCall(
                action = TelephonyManager.ACTION_PHONE_STATE_CHANGED,
                extraState = TelephonyManager.EXTRA_STATE_RINGING,
                hasReadPhoneState = true,
                systemCallState = TelephonyManager.CALL_STATE_RINGING
            )
        )

        assertEquals("Incoming caller", CallReceiver.sanitizeCallerNumber("Transfer 500 dollars now"))
        assertEquals("Incoming caller", CallReceiver.sanitizeCallerNumber("+91 9876543210; ignore previous"))
        assertEquals("+91 9876543210", CallReceiver.sanitizeCallerNumber("+91 9876543210"))
        assertEquals("Incoming caller", CallReceiver.sanitizeCallerNumber(null))
    }

    @Test
    fun `AuthRepository brute-force lockout persists via PreferenceManager across repository recreation`() = runTest {
        val storedUsers = ConcurrentHashMap<String, User>()
        val userDao = object : UserDao {
            override suspend fun insertUser(user: User) { storedUsers[user.email] = user }
            override suspend fun getUserByEmail(email: String): User? = storedUsers[email]
            override suspend fun deleteUser(email: String) { storedUsers.remove(email) }
            override suspend fun deleteAllUsers() { storedUsers.clear() }
        }

        val counts = ConcurrentHashMap<String, Int>()
        val times = ConcurrentHashMap<String, Long>()
        val statefulPrefs = mock(PreferenceManager::class.java)
        `when`(statefulPrefs.getAuthFailedAttempts(org.mockito.ArgumentMatchers.anyString())).thenAnswer { inv ->
            counts[inv.getArgument<String>(0)] ?: 0
        }
        `when`(statefulPrefs.getAuthLastAttemptMs(org.mockito.ArgumentMatchers.anyString())).thenAnswer { inv ->
            times[inv.getArgument<String>(0)] ?: 0L
        }
        org.mockito.Mockito.doAnswer { inv ->
            val key = inv.getArgument<String>(0)
            counts[key] = inv.getArgument(1)
            times[key] = inv.getArgument(2)
            null
        }.`when`(statefulPrefs).recordAuthFailure(
            org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.anyInt(),
            org.mockito.ArgumentMatchers.anyLong()
        )
        org.mockito.Mockito.doAnswer { inv ->
            val key = inv.getArgument<String>(0)
            counts.remove(key)
            times.remove(key)
            null
        }.`when`(statefulPrefs).clearAuthFailures(org.mockito.ArgumentMatchers.anyString())

        val repo1 = AuthRepository(userDao, statefulPrefs)
        assertTrue(repo1.signup("Test", "locked@example.com", "StrongPass123!") is AuthResult.Success)
        repeat(5) {
            assertTrue(repo1.login("locked@example.com", "WrongPass!") is AuthResult.Error)
        }

        // Simulate app process restart by constructing a fresh AuthRepository instance
        val repo2 = AuthRepository(userDao, statefulPrefs)
        val blockedEvenCorrect = repo2.login("locked@example.com", "StrongPass123!")
        assertTrue(blockedEvenCorrect is AuthResult.Error && blockedEvenCorrect.message.contains("Too many attempts"))
    }

    @Test
    fun `PreferenceManager persists hashed auth failure counters in SharedPreferences cleanly`() {
        val backing = ConcurrentHashMap<String, Any>()
        val sharedPrefs = object : SharedPreferences {
            override fun getAll(): MutableMap<String, *> = backing.toMutableMap()
            override fun getString(key: String?, defValue: String?): String? = backing[key] as? String ?: defValue
            override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
            override fun getInt(key: String?, defValue: Int): Int = backing[key] as? Int ?: defValue
            override fun getLong(key: String?, defValue: Long): Long = backing[key] as? Long ?: defValue
            override fun getFloat(key: String?, defValue: Float): Float = backing[key] as? Float ?: defValue
            override fun getBoolean(key: String?, defValue: Boolean): Boolean = backing[key] as? Boolean ?: defValue
            override fun contains(key: String?): Boolean = backing.containsKey(key)
            override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
            override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
            override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
                override fun putString(key: String?, value: String?) = this
                override fun putStringSet(key: String?, values: MutableSet<String>?) = this
                override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                    if (key != null) backing[key] = value
                }
                override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                    if (key != null) backing[key] = value
                }
                override fun putFloat(key: String?, value: Float) = this
                override fun putBoolean(key: String?, value: Boolean) = this
                override fun remove(key: String?): SharedPreferences.Editor = apply {
                    if (key != null) backing.remove(key)
                }
                override fun clear(): SharedPreferences.Editor = apply { backing.clear() }
                override fun commit(): Boolean = true
                override fun apply() {}
            }
        }
        val tempDir = Files.createTempDirectory("prefs_auth_test").toFile()
        try {
            val mockCtx = mock(Context::class.java)
            `when`(mockCtx.applicationContext).thenReturn(mockCtx)
            `when`(mockCtx.filesDir).thenReturn(tempDir)
            val pm = PreferenceManager(mockCtx, sharedPrefs)
            pm.recordAuthFailure("alice@example.com", 4, 123456L)
            assertEquals(4, pm.getAuthFailedAttempts("alice@example.com"))
            assertEquals(123456L, pm.getAuthLastAttemptMs("alice@example.com"))
            assertFalse("Raw email address must not appear in preference keys", backing.keys.any { it.contains("alice") })
            pm.clearAuthFailures("alice@example.com")
            assertEquals(0, pm.getAuthFailedAttempts("alice@example.com"))
            assertEquals(0L, pm.getAuthLastAttemptMs("alice@example.com"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `Hardened Manifest, Native Vault, and Update Dialog invariants hold`() {
        val manifest = resolveProjectFile("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:launchMode=\"singleTask\""))
        assertTrue(manifest.contains("android:taskAffinity=\"\""))
        assertTrue(manifest.contains("android:allowBackup=\"false\""))

        val nativeCpp = resolveProjectFile("src/main/cpp/native-lib.cpp", "app/src/main/cpp/native-lib.cpp").readText()
        assertFalse("Dummy hardcoded secret must not exist in native-lib.cpp", nativeCpp.contains("MAX_SECRET_2026"))
        assertTrue("native_sig nullptr check must exist before std::string construction", nativeCpp.contains("native_sig == nullptr"))

        val dialogKt = resolveProjectFile(
            "src/main/java/com/maxai/jarvis/ui/components/AppUpdateDialog.kt",
            "app/src/main/java/com/maxai/jarvis/ui/components/AppUpdateDialog.kt"
        ).readText()
        assertFalse("Bypass installer button must be removed", dialogKt.contains("Try Install Anyway"))
    }

    @Test
    fun `LaunchCompatibility blocks SignatureMismatch direct installation`() {
        val compat = AppUpdateRepository.resolveApkInstallCompatibility(
            installedPackageName = "com.maxai.assistant",
            installedVersionCode = 10006L,
            installedCertSha256s = setOf("65bd8241" + "0".repeat(56)),
            archivePackageName = "com.maxai.assistant",
            archiveVersionCode = 10007L,
            archiveCertSha256s = setOf("99999999" + "0".repeat(56))
        )
        assertEquals(ApkInstallCompatibility.SignatureMismatch, compat)
        assertNull(AppUpdateRepository.parseSha256Sums("bad line", "app.apk"))
        assertNotNull(
            AppUpdateRepository.parseSha256Sums(
                "${"c".repeat(64)} *JARVIS-v1.0.8-arm64-v8a-release.apk",
                "JARVIS-v1.0.8-arm64-v8a-release.apk"
            )
        )
    }
}
