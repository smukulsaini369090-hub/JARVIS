package com.maxai.jarvis

import android.content.Context
import android.content.pm.PackageManager
import com.maxai.jarvis.data.db.AppDatabase
import com.maxai.jarvis.data.repository.SpeechRepository
import com.maxai.jarvis.ui.resolveChatTopBarDotColor
import com.maxai.jarvis.ui.resolveReadinessIndicatorReady
import com.maxai.jarvis.ui.theme.DarkMaxColors
import com.maxai.jarvis.ui.viewmodel.AssistantStage
import com.maxai.jarvis.ui.viewmodel.JarvisReadiness
import com.maxai.jarvis.util.SmartLaunchManager
import com.maxai.jarvis.util.VisionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.io.File

class Step11ExpansionAuditTest {

    @Test
    fun `exported Room v7 schema JSON matches AppDatabase MIGRATION_5_6 and MIGRATION_6_7 DDL`() {
        val candidates = listOf(
            File("schemas/com.maxai.jarvis.data.db.AppDatabase/7.json"),
            File("app/schemas/com.maxai.jarvis.data.db.AppDatabase/7.json")
        )
        val schemaFile = candidates.firstOrNull { it.exists() }
            ?: error("Exported Room schema 7.json not found in ${candidates.map { it.path }}")
        val schemaText = schemaFile.readText(Charsets.UTF_8)

        assertTrue(schemaText.contains("\"version\": 7"))
        assertTrue(schemaText.contains("\"tableName\": \"chat_messages\""))
        assertTrue(schemaText.contains("\"tableName\": \"chat_sessions\""))
        assertTrue(schemaText.contains("index_chat_messages_sessionId_timestamp"))
        assertTrue(schemaText.contains("index_chat_messages_stableKey"))
        assertTrue(schemaText.contains("index_chat_sessions_isPinned_updatedAt"))

        // Verify migration SQL statements create the exact columns & indices expected by v7.json
        val executed = mutableListOf<String>()
        val db = java.lang.reflect.Proxy.newProxyInstance(
            androidx.sqlite.db.SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(androidx.sqlite.db.SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executed += args[0].toString()
            }
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                else -> null
            }
        } as androidx.sqlite.db.SupportSQLiteDatabase

        AppDatabase.MIGRATION_5_6.migrate(db)
        AppDatabase.MIGRATION_6_7.migrate(db)
        val combinedDdl = executed.joinToString("\n")

        assertTrue(combinedDdl.contains("`chat_messages`"))
        assertTrue(combinedDdl.contains("`stableKey` TEXT NOT NULL"))
        assertTrue(combinedDdl.contains("`sessionId` TEXT NOT NULL"))
        assertTrue(combinedDdl.contains("`chat_sessions`"))
        assertTrue(combinedDdl.contains("`title` TEXT NOT NULL"))
        assertTrue(combinedDdl.contains("`createdAt` INTEGER NOT NULL"))
        assertTrue(combinedDdl.contains("`updatedAt` INTEGER NOT NULL"))
        assertTrue(combinedDdl.contains("`isPinned` INTEGER NOT NULL"))
        assertTrue(combinedDdl.contains("index_chat_sessions_isPinned_updatedAt"))
    }

    @Test
    fun `VisionEngine strips unlabeled chrome noise while retaining real UI controls`() {
        assertNull(VisionEngine.sanitizeScreenElementLabel(null, null, isPassword = false))
        assertNull(VisionEngine.sanitizeScreenElementLabel("   ", "unlabeled", isPassword = false))
        assertNull(VisionEngine.sanitizeScreenElementLabel("Navigation Bar", null, isPassword = false))
        assertEquals("[REDACTED_PASSWORD]", VisionEngine.sanitizeScreenElementLabel("secret", null, isPassword = true))
        assertEquals("Send message", VisionEngine.sanitizeScreenElementLabel("Send message", null, isPassword = false))

        val elements = listOf(
            VisionEngine.UIElement(
                text = null,
                contentDescription = null,
                left = 0,
                top = 0,
                right = 100,
                bottom = 100,
                isClickable = true,
                isEditable = false
            ),
            VisionEngine.UIElement(
                text = "Status bar",
                contentDescription = null,
                left = 0,
                top = 0,
                right = 1080,
                bottom = 80,
                isClickable = false,
                isEditable = false
            ),
            VisionEngine.UIElement(
                text = "Send",
                contentDescription = null,
                left = 500,
                top = 1800,
                right = 900,
                bottom = 1950,
                isClickable = true,
                isEditable = false
            ),
            // Duplicate adjacent control should deduplicate cleanly
            VisionEngine.UIElement(
                text = "Send",
                contentDescription = null,
                left = 500,
                top = 1800,
                right = 900,
                bottom = 1950,
                isClickable = true,
                isEditable = false
            )
        )

        val desc = VisionEngine.formatScreenDescriptionFromElements(
            pkgName = "com.whatsapp",
            elements = elements,
            screenWidth = 1080,
            screenHeight = 2400
        )
        assertFalse("Screen context must not pollute LLM prompt with 'unlabeled'", desc.contains("unlabeled"))
        assertFalse("System bar chrome should be pruned", desc.contains("Status bar"))
        assertTrue(desc.contains("[center button/link at the bottom]: 'Send'"))
        assertEquals(1, Regex("\\[center button/link at the bottom\\]: 'Send'").findAll(desc).count())
    }

    @Test
    fun `SmartLaunchManager builds deterministic search URIs cleanly across platforms`() {
        val context = mock(Context::class.java)
        val pm = mock(PackageManager::class.java)
        `when`(context.packageName).thenReturn("com.maxai.assistant")
        `when`(context.packageManager).thenReturn(pm)
        val manager = SmartLaunchManager(context)

        assertEquals("https://www.google.com/search?q=android%2015", manager.buildSearchIntentUri("Google", "android 15"))
        assertEquals("spotify:search:lofi%20beats", manager.buildSearchIntentUri("Spotify", "lofi beats"))
        assertEquals("vnd.youtube:results?search_query=kotlin", manager.buildSearchIntentUri("YouTube", "kotlin"))
        assertEquals("amazon://s?k=wireless%20mouse", manager.buildSearchIntentUri("Amazon", "wireless mouse"))
        assertEquals("geo:0,0?q=coffee%20near%20me", manager.buildSearchIntentUri("Maps", "coffee near me"))
        assertNull(manager.buildSearchIntentUri("UnknownPlatform", "test"))
    }

    @Test
    fun `SpeechRepository combinePartialSegments preserves leading and trailing command words`() {
        assertEquals("open spotify", SpeechRepository.combinePartialSegments("open spotify", null))
        assertEquals("open spotify and play", SpeechRepository.combinePartialSegments("open spotify", "and play"))
        assertEquals("open spotify", SpeechRepository.combinePartialSegments("open spotify", "spotify"))
        assertEquals("hey max", SpeechRepository.combinePartialSegments("  ", "hey max"))
        assertNull(SpeechRepository.combinePartialSegments("  ", ""))
    }

    @Test
    fun `ChatTopBar status dot and readiness require Gemini key and service prerequisites`() {
        val missingKey = JarvisReadiness(
            hasOverlayPermission = true,
            isAccessibilityEnabled = true,
            hasMicrophonePermission = true,
            hasGeminiKey = false
        )
        assertFalse(resolveReadinessIndicatorReady(missingKey))
        assertEquals(
            DarkMaxColors.warning,
            resolveChatTopBarDotColor(AssistantStage.READY, hasGeminiKey = false, colors = DarkMaxColors)
        )

        val fullyReady = missingKey.copy(hasGeminiKey = true)
        assertTrue(resolveReadinessIndicatorReady(fullyReady))
        assertEquals(
            DarkMaxColors.success,
            resolveChatTopBarDotColor(AssistantStage.READY, hasGeminiKey = true, colors = DarkMaxColors)
        )
    }
}
