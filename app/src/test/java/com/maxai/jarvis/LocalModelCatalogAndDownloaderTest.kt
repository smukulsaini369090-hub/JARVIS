package com.maxai.jarvis

import android.app.Application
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
import com.maxai.jarvis.util.LocalModelCatalog
import com.maxai.jarvis.util.LocalModelEntry
import com.maxai.jarvis.util.ModelDownloadState
import com.maxai.jarvis.util.ModelDownloader
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.ResumableDownloadMeta
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LocalModelCatalogAndDownloaderTest {

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun makeTestEntry(payload: ByteArray, id: String = "test_compact_model"): LocalModelEntry =
        LocalModelEntry(
            id = id,
            displayName = "Test Compact Model",
            localFileName = "$id.task",
            sizeBytes = payload.size.toLong(),
            minRamMb = 512,
            minAvailableRamMb = 400,
            downloadUrl = "https://huggingface.co/litert-community/test/resolve/main/$id.task",
            sha256 = sha256Hex(payload),
            license = "Apache-2.0",
            notes = "Test entry"
        )

    private fun buildRangeMockClient(
        payload: ByteArray,
        overrideTotalSize: Long = payload.size.toLong(),
        recordedRanges: MutableList<String>? = null
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(Interceptor { chain ->
            val req = chain.request()
            if (req.method == "HEAD") {
                return@Interceptor Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Length", overrideTotalSize.toString())
                    .header("Accept-Ranges", "bytes")
                    .body(ByteArray(0).toResponseBody("application/octet-stream".toMediaType()))
                    .build()
            }
            val rangeHeader = req.header("Range").orEmpty()
            recordedRanges?.add(rangeHeader)
            val match = Regex("bytes=(\\d+)-(\\d+)").find(rangeHeader)
            if (match == null) {
                return@Interceptor Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(payload.toResponseBody("application/octet-stream".toMediaType()))
                    .build()
            }
            val start = match.groupValues[1].toInt()
            val end = match.groupValues[2].toInt().coerceAtMost(payload.lastIndex)
            val slice = payload.copyOfRange(start, end + 1)
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(206)
                .message("Partial Content")
                .header("Content-Range", "bytes $start-$end/${payload.size}")
                .body(slice.toResponseBody("application/octet-stream".toMediaType()))
                .build()
        })
        .build()

    @After
    fun tearDown() {
        ModelDownloader.resetStateForTest()
    }

    @Test
    fun `catalog entries pass validation with unique ids, filenames, licenses, and 64-hex SHA-256`() {
        val entries = LocalModelCatalog.ENTRIES
        assertTrue("Catalog must contain at least 3 verified entries", entries.size >= 3)
        assertEquals(entries.size, entries.map { it.id }.distinct().size)
        assertEquals(entries.size, entries.map { it.localFileName }.distinct().size)

        for (entry in entries) {
            val errors = LocalModelCatalog.validateEntry(entry)
            assertTrue("Validation failed for ${entry.id}: $errors", errors.isEmpty())
            assertTrue(LocalModelCatalog.isAllowedModelUrl(entry.downloadUrl))
            assertTrue(LocalModelCatalog.isValidSha256Hex(entry.sha256))
            assertTrue(entry.sizeBytes > 0L)
        }

        // Tampered entries must fail validation
        val badEntry = entries.first().copy(
            localFileName = "../evil.bin",
            downloadUrl = "http://huggingface.co/model.bin",
            sha256 = "not-a-digest",
            minAvailableRamMb = 128,
            license = ""
        )
        assertTrue(LocalModelCatalog.validateEntry(badEntry).size >= 4)
    }

    @Test
    fun `strict HTTPS allowlist and redirect hop check block untrusted hosts, HTTP, userinfo, and traversal`() {
        // Allowed official HF origins & CDN redirects
        assertTrue(LocalModelCatalog.isAllowedModelUrl("https://huggingface.co/org/repo/resolve/main/model.task"))
        assertTrue(LocalModelCatalog.isAllowedModelUrl("https://us.aws.cdn.hf.co/xet-bridge-us/abc/def"))
        assertTrue(LocalModelCatalog.isAllowedModelUrl("https://cdn-lfs.huggingface.co/repos/model.bin"))

        // Rejected vectors
        assertFalse(LocalModelCatalog.isAllowedModelUrl("http://huggingface.co/org/repo/model.bin"))
        assertFalse(LocalModelCatalog.isAllowedModelUrl("https://huggingface.co.evil.com/model.bin"))
        assertFalse(LocalModelCatalog.isAllowedModelUrl("https://evil.example.com/huggingface.co/model.bin"))
        assertFalse(LocalModelCatalog.isAllowedModelUrl("https://user:pass@huggingface.co/model.bin"))
        assertFalse(LocalModelCatalog.isAllowedModelUrl("https://huggingface.co:8443/model.bin"))
        assertFalse(LocalModelCatalog.isAllowedModelUrl("https://huggingface.co/org/../etc/passwd"))
        assertFalse(LocalModelCatalog.isAllowedModelUrl("file:///data/local/tmp/model.bin"))

        val hfReq = Request.Builder().url("https://huggingface.co/org/repo/resolve/main/m.bin").build()
        val hfRedirect = Response.Builder().request(hfReq).protocol(Protocol.HTTP_1_1).code(302).message("Found").build()
        val cdnReq = Request.Builder().url("https://us.aws.cdn.hf.co/xet/m.bin").build()
        val trustedFinal = Response.Builder().request(cdnReq).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .priorResponse(hfRedirect)
            .body(ByteArray(0).toResponseBody("application/octet-stream".toMediaType()))
            .build()
        assertTrue(ModelDownloader.hasOnlyTrustedModelHops(trustedFinal))

        val evilReq = Request.Builder().url("https://evil.example.com/m.bin").build()
        val untrustedFinal = Response.Builder().request(evilReq).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .priorResponse(hfRedirect)
            .body(ByteArray(0).toResponseBody("application/octet-stream".toMediaType()))
            .build()
        assertFalse(ModelDownloader.hasOnlyTrustedModelHops(untrustedFinal))
    }

    @Test
    fun `device eligibility enforces Android 11+, total RAM recommendation, and 400 MB free RAM`() {
        val smol = LocalModelCatalog.findById(LocalModelCatalog.DEFAULT_MODEL_ID)!!
        val gemma = LocalModelCatalog.findById(LocalModelCatalog.LEGACY_GEMMA_MODEL_ID)!!

        assertFalse(LocalModelCatalog.isDeviceEligible(sdkInt = 29, totalRamMb = 8192, availableRamMb = 2048, entry = smol))
        assertFalse(LocalModelCatalog.isDeviceEligible(sdkInt = 34, totalRamMb = 8192, availableRamMb = 350, entry = smol))
        assertTrue(LocalModelCatalog.isDeviceEligible(sdkInt = 34, totalRamMb = 2048, availableRamMb = 450, entry = smol))
        assertFalse(LocalModelCatalog.isDeviceEligible(sdkInt = 34, totalRamMb = 2048, availableRamMb = 900, entry = gemma))
        assertTrue(LocalModelCatalog.isDeviceEligible(sdkInt = 34, totalRamMb = 6144, availableRamMb = 1200, entry = gemma))
    }

    @Test
    fun `SHA-256 mismatch and size mismatch fail closed and delete model and meta files`() = runTest {
        val tempDir = Files.createTempDirectory("model_dl_mismatch").toFile()
        try {
            val payload = ByteArray(1024) { (it % 127).toByte() }
            val entry = makeTestEntry(payload)

            // Reject mismatched override digest before touching network
            assertNull(ModelDownloader.resolveVerifiedExpectedSha(entry, "a".repeat(64)))
            assertEquals(entry.sha256, ModelDownloader.resolveVerifiedExpectedSha(entry, null))

            // Wrong SHA-256 after full download must delete model + .meta and emit Failed
            val ok = ModelDownloader.downloadModelInternal(
                baseDir = tempDir,
                entry = entry,
                expectedSha256 = "f".repeat(64),
                httpClient = buildRangeMockClient(payload)
            )
            assertFalse(ok)
            assertTrue(ModelDownloader.downloadState.value is ModelDownloadState.Failed)
            assertFalse(ModelDownloader.getModelFile(tempDir, entry).exists())
            assertFalse(ModelDownloader.getMetaFile(tempDir, entry).exists())

            // Remote Content-Length mismatch must fail closed and delete artifacts
            val sizeBad = ModelDownloader.downloadModelInternal(
                baseDir = tempDir,
                entry = entry,
                expectedSha256 = entry.sha256,
                httpClient = buildRangeMockClient(payload, overrideTotalSize = payload.size.toLong() + 99L)
            )
            assertFalse(sizeBad)
            assertFalse(ModelDownloader.getModelFile(tempDir, entry).exists())
            assertFalse(ModelDownloader.getMetaFile(tempDir, entry).exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `resumable meta round-trips, rejects corruption, and resumes download from saved chunk offsets`() = runTest {
        val tempDir = Files.createTempDirectory("model_dl_resume").toFile()
        try {
            val payload = ByteArray(1600) { (it * 7 % 251).toByte() } // Exact 100 bytes per chunk across 16 chunks
            val entry = makeTestEntry(payload, id = "resume_test_model")

            val progress = LongArray(ModelDownloader.NUM_CHUNKS)
            progress[0] = 100L // Chunk 0 already completed
            progress[1] = 40L  // Chunk 1 partially completed (resume from byte 140)
            val meta = ResumableDownloadMeta(entry.id, entry.sizeBytes, progress)
            val raw = ModelDownloader.serializeResumableMeta(meta)

            val parsed = ModelDownloader.parseResumableMeta(raw, entry.id, entry.sizeBytes)
            assertNotNull(parsed)
            assertEquals(140L, parsed?.downloadedBytes)

            // Reject corrupt / wrong id / negative / overflow meta
            assertNull(ModelDownloader.parseResumableMeta(raw, "other_model", entry.sizeBytes))
            assertNull(ModelDownloader.parseResumableMeta(raw, entry.id, entry.sizeBytes + 1L))
            val negativeProgress = progress.copyOf().apply { this[2] = -5L }
            assertNull(
                ModelDownloader.parseResumableMeta(
                    ModelDownloader.serializeResumableMeta(ResumableDownloadMeta(entry.id, entry.sizeBytes, negativeProgress)),
                    entry.id,
                    entry.sizeBytes
                )
            )
            val overflowProgress = progress.copyOf().apply { this[2] = 101L }
            assertNull(
                ModelDownloader.parseResumableMeta(
                    ModelDownloader.serializeResumableMeta(ResumableDownloadMeta(entry.id, entry.sizeBytes, overflowProgress)),
                    entry.id,
                    entry.sizeBytes
                )
            )

            // Seed pre-existing partial bytes inside .part for chunk 0 & first 40 bytes of chunk 1
            val modelFile = ModelDownloader.getModelFile(tempDir, entry)
            val partFile = ModelDownloader.getPartFile(tempDir, entry)
            val metaFile = ModelDownloader.getMetaFile(tempDir, entry)
            val seeded = ByteArray(payload.size)
            System.arraycopy(payload, 0, seeded, 0, 140)
            partFile.writeBytes(seeded)
            metaFile.writeText(raw)
            assertEquals(140L, ModelDownloader.getPartialDownloadBytes(tempDir, entry))
            assertFalse("Incomplete .part download must never appear ready", ModelDownloader.isModelDownloaded(tempDir, entry))

            val seenRanges = CopyOnWriteArrayList<String>()
            val ok = ModelDownloader.downloadModelInternal(
                baseDir = tempDir,
                entry = entry,
                expectedSha256 = entry.sha256,
                httpClient = buildRangeMockClient(payload, recordedRanges = seenRanges)
            )
            assertTrue("Expected resumed download to succeed", ok)
            assertTrue(ModelDownloader.downloadState.value is ModelDownloadState.Completed)
            assertFalse("Completed download must remove .meta", metaFile.exists())
            assertFalse("Completed download must remove .part after atomic rename", partFile.exists())
            assertTrue(ModelDownloader.isModelDownloaded(tempDir, entry))
            assertEquals(entry.sha256, ModelDownloader.computeSha256(modelFile))
            // Chunk 0 (0-99) must NOT be re-requested; chunk 1 must resume at byte 140
            assertFalse("Chunk 0 should have been skipped on resume", seenRanges.any { it.startsWith("bytes=0-") })
            assertTrue("Chunk 1 should resume at bytes=140-199", seenRanges.contains("bytes=140-199"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `crash recovery treats full-size part file as NOT downloaded until SHA-256 verified and renamed`() = runTest {
        val tempDir = Files.createTempDirectory("model_dl_crash_recovery").toFile()
        try {
            val payload = ByteArray(1024) { (it % 89).toByte() }
            val entry = makeTestEntry(payload, id = "crash_recovery_model")
            val partFile = ModelDownloader.getPartFile(tempDir, entry)
            val modelFile = ModelDownloader.getModelFile(tempDir, entry)

            // Simulate process crash right after pre-allocation before .meta delete or rename
            partFile.writeBytes(ByteArray(payload.size))
            assertFalse(
                "Zero-filled .part matching exact size must never be reported downloaded",
                ModelDownloader.isModelDownloaded(tempDir, entry)
            )
            assertFalse(modelFile.exists())

            // Simulate stale full-size modelFile coexisting with leftover .part artifact
            modelFile.writeBytes(payload)
            assertFalse(
                "Leftover .part must keep isModelDownloaded false until finalized",
                ModelDownloader.isModelDownloaded(tempDir, entry)
            )

            // Verify clearPartialDownloads removes real catalog .part artifacts while preserving verified model files
            val catalogEntry = LocalModelCatalog.findById(LocalModelCatalog.DEFAULT_MODEL_ID)!!
            val catalogPart = ModelDownloader.getPartFile(tempDir, catalogEntry).apply { writeBytes(ByteArray(32)) }
            val catalogModel = ModelDownloader.getModelFile(tempDir, catalogEntry).apply { writeBytes(ByteArray(64)) }
            assertFalse(ModelDownloader.isModelDownloaded(tempDir, catalogEntry))
            ModelDownloader.clearPartialDownloads(tempDir)
            assertFalse(catalogPart.exists())
            assertTrue(catalogModel.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `LocalDataWiper cleans partial meta always and deletes full models when requested`() = runTest {
        val baseApp = RuntimeEnvironment.getApplication()
        val filesDir = Files.createTempDirectory("wiper_models_files").toFile()
        val cacheDir = Files.createTempDirectory("wiper_models_cache").toFile()
        try {
            val mockCtx = mock(Context::class.java)
            `when`(mockCtx.applicationContext).thenReturn(baseApp)
            `when`(mockCtx.filesDir).thenReturn(filesDir)
            `when`(mockCtx.cacheDir).thenReturn(cacheDir)
            `when`(mockCtx.getSharedPreferences(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyInt()))
                .thenAnswer { inv -> baseApp.getSharedPreferences(inv.getArgument(0), inv.getArgument(1)) }

            val smol = LocalModelCatalog.findById(LocalModelCatalog.DEFAULT_MODEL_ID)!!
            val qwen = LocalModelCatalog.findById("qwen_2_5_1_5b_instruct")!!

            val completedSmol = File(filesDir, smol.localFileName).apply { writeBytes(ByteArray(64)) }
            val partialQwen = File(filesDir, qwen.localFileName).apply { writeBytes(ByteArray(32)) }
            val partialQwenMeta = File(filesDir, qwen.metaFileName).apply { writeText("partial-meta") }

            val wiper = LocalDataWiper(
                context = mockCtx,
                chatDao = mock(ChatDao::class.java),
                memoryDao = mock(MemoryDao::class.java),
                knowledgeDao = mock(KnowledgeDao::class.java),
                noteDao = mock(NoteDao::class.java),
                customActionDao = mock(CustomActionDao::class.java),
                userDao = mock(UserDao::class.java),
                preferenceManager = mock(PreferenceManager::class.java),
                geminiKeyManager = mock(GeminiKeyManager::class.java),
                contextManager = mock(ContextManager::class.java)
            )

            // Default wipeAll() MUST clean partial .meta + partial model while keeping completed model
            wiper.wipeAll()
            assertFalse("Partial .meta must be removed on wipeAll", partialQwenMeta.exists())
            assertFalse("Partial incomplete model must be removed on wipeAll", partialQwen.exists())
            assertTrue("Completed model remains unless includeDownloadedModels=true", completedSmol.exists())

            // Full wipeAll(includeDownloadedModels = true) removes completed models too
            wiper.wipeAll(includeDownloadedModels = true)
            assertFalse("Completed model must be removed when includeDownloadedModels=true", completedSmol.exists())
        } finally {
            filesDir.deleteRecursively()
            cacheDir.deleteRecursively()
        }
    }
}
