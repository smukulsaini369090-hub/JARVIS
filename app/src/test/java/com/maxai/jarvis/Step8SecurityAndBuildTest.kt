package com.maxai.jarvis

import com.maxai.jarvis.data.db.AppDatabase
import com.maxai.jarvis.data.db.Converters
import com.maxai.jarvis.data.db.DatabaseKeyProvider
import com.maxai.jarvis.data.model.CustomStep
import com.maxai.jarvis.util.ModelDownloader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Base64

class Step8SecurityAndBuildTest {

    @Test
    fun `DatabaseKeyProvider generates distinct high-entropy keys free of SQL meta quotes`() {
        val k1 = DatabaseKeyProvider.generateRandomPassphrase()
        val k2 = DatabaseKeyProvider.generateRandomPassphrase()

        assertNotEquals(k1, k2)
        assertTrue(k1.length >= 40)
        assertFalse(k1.contains('\''))
        assertFalse(k1.contains('"'))
        assertFalse(k1.contains(';'))
        val decoded = Base64.getDecoder().decode(k1)
        assertEquals(32, decoded.size)
    }

    @Test
    fun `DatabaseKeyProvider deleteSidecarFiles cleans db and wal-shm-journal files`() {
        val tmpDir = Files.createTempDirectory("jarvis_db_sidecar").toFile()
        try {
            val baseDb = File(tmpDir, "maxai_secure_db")
            val sidecars = listOf("", "-wal", "-shm", "-journal").map { File(tmpDir, "maxai_secure_db$it") }
            sidecars.forEach { it.writeText("dummy") }
            val unrelated = File(tmpDir, "other_file.txt").apply { writeText("keep") }

            DatabaseKeyProvider.deleteSidecarFiles(baseDb)

            sidecars.forEach { assertFalse("${it.name} should be deleted", it.exists()) }
            assertTrue(unrelated.exists())
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `Converters safely handle null, blank, and populated CustomStep lists`() {
        val converters = Converters()
        assertNull(converters.fromCustomStepList(null))
        assertNull(converters.toCustomStepList(null))
        assertNull(converters.toCustomStepList("   "))

        val steps = listOf(
            CustomStep(
                packageName = "com.example",
                className = "android.widget.Button",
                resourceId = "btn_send",
                text = "Send",
                contentDescription = "Send message",
                x = 420,
                y = 880,
                actionType = "CLICK",
                typeText = null
            )
        )
        val encoded = converters.fromCustomStepList(steps)
        val decoded = converters.toCustomStepList(encoded)
        assertEquals(steps, decoded)
    }

    @Test
    fun `ModelDownloader verifies SHA-256 checksum, deletes tampered files, and enforces HTTP 206`() {
        val tmp = File.createTempFile("jarvis_sha_test", ".bin")
        val meta = File.createTempFile("jarvis_sha_test", ".meta")
        try {
            tmp.writeText("abc", Charsets.UTF_8)
            val expected = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
            assertEquals(expected, ModelDownloader.computeSha256(tmp))
            assertEquals(expected, ModelDownloader.verifySha256(tmp, expected, meta))
            assertTrue(tmp.exists())

            assertThrows(SecurityException::class.java) {
                ModelDownloader.verifySha256(tmp, "0000000000000000000000000000000000000000000000000000000000000000", meta)
            }
            assertFalse("Corrupted model must be deleted on checksum mismatch", tmp.exists())
            assertFalse("Stale meta must be deleted on checksum mismatch", meta.exists())
        } finally {
            tmp.delete()
            meta.delete()
        }

        assertTrue(ModelDownloader.isAcceptableChunkResponse(206, 100L, 200L, 1000L))
        assertFalse(ModelDownloader.isAcceptableChunkResponse(200, 100L, 200L, 1000L))
        assertTrue(ModelDownloader.isAcceptableChunkResponse(200, 0L, 999L, 1000L))
    }

    @Test
    fun `Room schema v7 JSON is exported cleanly during KSP compilation`() {
        val schemaFile = listOf(
            File("schemas/${AppDatabase::class.java.name}/7.json"),
            File("app/schemas/${AppDatabase::class.java.name}/7.json")
        ).firstOrNull { it.exists() }
        requireNotNull(schemaFile) { "Expected Room exported schema 7.json in app/schemas/" }
        val text = schemaFile.readText()
        assertTrue(text.contains("\"version\": 7"))
        assertTrue(text.contains("chat_sessions"))
        assertTrue(text.contains("chat_messages"))
    }

    @Test
    fun `proguard-rules preserves JNA Peer and ML Kit ComponentRegistrar and Manifest namespaces INTERNAL_COMMAND`() {
        val proguard = listOf(File("proguard-rules.pro"), File("app/proguard-rules.pro")).firstOrNull { it.exists() }
        requireNotNull(proguard)
        val proguardText = proguard.readText()
        assertTrue(proguardText.contains("-keep class com.sun.jna.**"))
        assertTrue(proguardText.contains("-keep class com.google.mlkit.**"))
        assertTrue(proguardText.contains("ComponentRegistrar"))

        val manifest = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        ).firstOrNull { it.exists() }
        requireNotNull(manifest)
        val manifestText = manifest.readText()
        assertTrue(manifestText.contains("\${applicationId}.permission.INTERNAL_COMMAND"))
        assertFalse(manifestText.contains("com.maxai.jarvis.permission.INTERNAL_COMMAND"))
    }
}
