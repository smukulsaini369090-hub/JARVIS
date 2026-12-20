package com.maxai.jarvis

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maxai.jarvis.util.MessageParser
import com.maxai.jarvis.util.PiiMaskingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Deterministic golden evaluation corpus covering English, Hindi (Devanagari), and Hinglish
 * commands, negative non-triggers, catalog parity, and banking-halt boundaries.
 * Runs purely in `app/src/test/` with zero release APK bloat.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class IntentAccuracyGoldenTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val fakeRelationResolver: (Context, String) -> String = { _, name ->
        when (name.lowercase()) {
            "mom" -> "Mother"
            "dad" -> "Father"
            else -> name
        }
    }

    @Test
    fun `catalog English WhatsApp message utterance parses cleanly`() {
        val action = MessageParser.parse(
            "Send a WhatsApp message to Rahul saying I'll be there in 10 minutes"
        )
        assertNotNull(action)
        assertEquals("MESSAGING", action?.type)
        assertEquals("WhatsApp", action?.platform)
        assertEquals("Rahul", action?.recipient)
        assertEquals("i'll be there in 10 minutes", action?.message)
    }

    @Test
    fun `multi-platform Hinglish and English messaging golden cases`() {
        val cases = listOf(
            Triple("WhatsApp Rahul ko hello bolo", "WhatsApp", "Rahul"),
            Triple("Telegram Aman ko hi bhejo", "Telegram", "Aman"),
            Triple("Send a Telegram message to Priya saying reached safely", "Telegram", "Priya"),
            Triple("Send message to Neha on WhatsApp saying call me later", "WhatsApp", "Neha"),
            Triple("Instagram Rohit ko nice photo likho", "Instagram", "Rohit"),
            Triple("Snapchat Kabir ko good night bhejo", "Snapchat", "Kabir"),
            Triple("please send a whatsapp msg to Vikram that meeting moved", "WhatsApp", "Vikram"),
            Triple("send a whatsapp text to Ananya: on my way", "WhatsApp", "Ananya")
        )
        for ((utterance, expectedPlatform, expectedRecipient) in cases) {
            val action = MessageParser.parse(utterance)
            assertNotNull("Failed to parse: $utterance", action)
            assertEquals("MESSAGING", action?.type)
            assertEquals(expectedPlatform, action?.platform)
            assertEquals(expectedRecipient, action?.recipient)
        }
    }

    @Test
    fun `relation resolver seam works in parseSimple without Android KeyStore`() {
        val action = MessageParser.parseSimple(
            context = context,
            command = "mom ko hello bolo",
            relationResolver = fakeRelationResolver
        )
        assertNotNull(action)
        assertEquals("MESSAGING", action?.type)
        assertEquals("Mother", action?.recipient)
    }

    @Test
    fun `media golden cases work and numeric 45 no longer misfires Spotify`() {
        val spotify = MessageParser.parse("Play Arijit Singh songs on Spotify")
        assertEquals("MEDIA", spotify?.type)
        assertEquals("Spotify", spotify?.target)

        val youtube = MessageParser.parse("YouTube pe AI podcasts chalao")
        assertEquals("MEDIA", youtube?.type)
        assertEquals("YouTube", youtube?.target)

        // Regression guard for MessageParser.kt:780 false-positive bug
        assertNull(MessageParser.parse("45 minutes timer"))
        assertNull(MessageParser.parse("45 percent battery left"))
        assertNull(MessageParser.parse("Call room 45 now"))
        assertNull(MessageParser.parse("Open WhatsApp and play music")) // conjunction guard
    }

    @Test
    fun `english and hinglish system, navigation, calc, and scroll golden cases`() {
        val checks = listOf(
            "Turn on Flashlight" to ("SYSTEM_CONTROL" to "flashlight"),
            "flashlight band karo" to ("SYSTEM_CONTROL" to "flashlight"),
            "torch on" to ("SYSTEM_CONTROL" to "flashlight"),
            "Check current battery level" to ("SYSTEM_CONTROL" to "battery"),
            "Open Wi-Fi settings" to ("SYSTEM_CONTROL" to "wifi"),
            "wifi band karo" to ("SYSTEM_CONTROL" to "wifi"),
            "Enable bluetooth" to ("SYSTEM_CONTROL" to "bluetooth"),
            "Enable Do Not Disturb mode" to ("SYSTEM_CONTROL" to "dnd"),
            "airplane mode on" to ("SYSTEM_CONTROL" to "airplane_mode"),
            "hotspot off" to ("SYSTEM_CONTROL" to "hotspot"),
            "dark mode on" to ("SYSTEM_CONTROL" to "dark_mode"),
            "auto rotate off" to ("SYSTEM_CONTROL" to "auto_rotate"),
            "location on" to ("SYSTEM_CONTROL" to "location"),
            "Open Spotify" to ("OPEN_APP" to "spotify"),
            "YouTube kholo" to ("OPEN_APP" to "youtube"),
            "search weather Delhi" to ("SEARCH" to null),
            "go home" to ("NAVIGATION" to null),
            "ghar jao" to ("NAVIGATION" to null),
            "go back" to ("NAVIGATION" to null),
            "pichhe jao" to ("NAVIGATION" to null),
            "Scroll down to read more" to ("AUTO_SCROLL" to null),
            "scroll band karo" to ("AUTO_SCROLL" to null),
            "reels chalao" to ("AUTO_SCROLL" to null),
            "set alarm for 7:30 am" to ("ALARM" to null),
            "set timer for 5 minutes" to ("TIMER" to null),
            "start stopwatch" to ("STOPWATCH" to null),
            "stop stopwatch" to ("STOPWATCH" to null),
            "calculate 25 times 4" to ("CALCULATION" to null),
            "15 plus 30" to ("CALCULATION" to null),
            "20 percent of 500" to ("CALCULATION" to null),
            "translate hello in hindi" to ("TRANSLATION" to "Hindi"),
            "take a note buy milk" to ("NOTE" to "save"),
            "read my notes" to ("NOTE" to "read"),
            "good morning" to ("ROUTINE" to "morning"),
            "take me to airport" to ("SEARCH" to null),
            "tap on send button" to ("SEMANTIC_CLICK" to "send"),
            "start dictation" to ("DICTATION" to null),
            "stop dictation" to ("DICTATION" to null)
        )
        for ((utterance, expected) in checks) {
            val res = MessageParser.parseSimple(context, utterance, fakeRelationResolver)
            assertNotNull("Expected action for: $utterance", res)
            assertEquals("Wrong type for: $utterance", expected.first, res?.type)
            if (expected.second != null) {
                assertEquals("Wrong target for: $utterance", expected.second, res?.target)
            }
        }
    }

    @Test
    fun `top Devanagari Hindi commands normalize cleanly without external libraries`() {
        val cases = listOf(
            "टॉर्च चालू करो" to ("SYSTEM_CONTROL" to "flashlight" to "on"),
            "फ्लैशलाइट बंद करो" to ("SYSTEM_CONTROL" to "flashlight" to "off"),
            "वाई-फाई चालू करो" to ("SYSTEM_CONTROL" to "wifi" to "on"),
            "वाईफाई बंद करो" to ("SYSTEM_CONTROL" to "wifi" to "off"),
            "ब्लूटूथ चालू करो" to ("SYSTEM_CONTROL" to "bluetooth" to "on"),
            "बैटरी बताओ" to ("SYSTEM_CONTROL" to "battery" to null),
            "होम जाओ" to ("NAVIGATION" to null to "home"),
            "वापस जाओ" to ("NAVIGATION" to null to "back"),
            "नीचे स्क्रॉल करो" to ("AUTO_SCROLL" to null to "start"),
            "स्क्रॉल रुको" to ("AUTO_SCROLL" to null to "stop")
        )
        for ((utterance, expected) in cases) {
            val res = MessageParser.parseSimple(context, utterance, fakeRelationResolver)
            assertNotNull("Devanagari command failed: $utterance", res)
            assertEquals(expected.first.first, res?.type)
            if (expected.first.second != null) {
                assertEquals(expected.first.second, res?.target)
            }
            if (expected.second != null) {
                assertEquals(expected.second, res?.value)
            }
        }
    }

    @Test
    fun `word-boundary guards prevent false triggers on everyday sentences`() {
        val negatives = listOf(
            "I sometimes read books",
            "That background music sounds calm",
            "The playback finished cleanly",
            "Check my homepage design",
            "There is a surplus of apples",
            "Explain quantum mechanics simply",
            "Tell me a short bedtime story",
            "What is the capital of India",
            "How do I cook paneer",
            "Summarize this article for me"
        )
        for (utterance in negatives) {
            assertNull(
                "Unexpected offline command match for: $utterance",
                MessageParser.parseSimple(context, utterance, fakeRelationResolver)
            )
            assertNull(
                "Unexpected parse match for: $utterance",
                MessageParser.parse(utterance)
            )
        }
    }

    @Test
    fun `financial halt signal stays calm and free of internal prefixes`() {
        assertFalse(PiiMaskingEngine.FINANCIAL_HALT_SIGNAL.contains("MAX_AI_SECURE_HALT"))
        assertTrue(PiiMaskingEngine.FINANCIAL_HALT_SIGNAL.contains("privacy", ignoreCase = true))
    }
}
