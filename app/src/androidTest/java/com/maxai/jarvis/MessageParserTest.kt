package com.maxai.jarvis

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.maxai.jarvis.util.MessageParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class MessageParserTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
    }

    @Test
    fun testSimpleMessagingParsing() = runBlocking {
        // WhatsApp Mummy ko msg karo ki main thoda late ho jayunga
        val command = "WhatsApp Mummy ko msg karo ki main thoda late ho jayunga"
        val action = MessageParser.parseSimple(context, command)
        
        assertNotNull(action)
        assertEquals("MESSAGING", action?.type)
        assertEquals("Mummy", action?.recipient)
        assertEquals("WhatsApp", action?.platform)
        assertEquals("main thoda late ho jayunga", action?.message)
    }

    @Test
    fun testHinglishMessagingParsing() = runBlocking {
        val command = "Mukul ko WhatsApp pe bolo hello kaise ho"
        val action = MessageParser.parse(command)
        
        assertNotNull(action)
        assertEquals("MESSAGING", action?.type)
        assertEquals("Mukul", action?.recipient)
        assertEquals("WhatsApp", action?.platform)
        assertEquals("hello kaise ho", action?.message)
    }

    @Test
    fun testSystemControlParsing() = runBlocking {
        val flashlightOn = MessageParser.parseSimple(context, "turn on flashlight")
        assertEquals("SYSTEM_CONTROL", flashlightOn?.type)
        assertEquals("flashlight", flashlightOn?.target)
        assertEquals("on", flashlightOn?.value)

        val flashlightOff = MessageParser.parseSimple(context, "torch band karo")
        assertEquals("SYSTEM_CONTROL", flashlightOff?.type)
        assertEquals("flashlight", flashlightOff?.target)
        assertEquals("off", flashlightOff?.value)

        val battery = MessageParser.parseSimple(context, "check battery")
        assertEquals("SYSTEM_CONTROL", battery?.type)
        assertEquals("battery", battery?.target)
    }

    @Test
    fun testNavigationParsing() = runBlocking {
        val home = MessageParser.parseSimple(context, "go home")
        assertEquals("home", home?.value)

        val back = MessageParser.parseSimple(context, "pichhe jao")
        assertEquals("back", back?.value)
    }

    @Test
    fun testMediaParsing() = runBlocking {
        val youtube = MessageParser.parse("YouTube pe Arijit Singh ke gaane chalao")
        assertEquals("MEDIA", youtube?.type)
        assertEquals("YouTube", youtube?.target)
        assertEquals("arijit singh ke gaane", youtube?.value)

        val spotify = MessageParser.parse("Spotify par play soft music")
        assertEquals("MEDIA", spotify?.type)
        assertEquals("Spotify", spotify?.target)
        assertEquals("soft music", spotify?.value)
    }

    @Test
    fun testDictationParsing() = runBlocking {
        val start = MessageParser.parseSimple(context, "start dictation")
        assertEquals("DICTATION", start?.type)
        assertEquals("start", start?.value)

        val stop = MessageParser.parseSimple(context, "type karna band karo")
        assertEquals("DICTATION", stop?.type)
        assertEquals("stop", stop?.value)
    }

    @Test
    fun testEnhancedMultiStepParsing() = runBlocking {
        val command = "Open YouTube and search for funny videos"
        val action = MessageParser.parseEnhanced(context, command)
        
        assertNotNull(action)
        assertEquals("AUTOMATION", action?.type)
        assertEquals(2, action?.steps?.size)
    }

    @Test
    fun testTimeExtraction() = runBlocking {
        val alarm = MessageParser.parseSimple(context, "set alarm for 7:30 am")
        assertEquals("ALARM", alarm?.type)
        assertEquals("07:30", alarm?.time)

        val alarmPm = MessageParser.parseSimple(context, "set alarm for 8 pm")
        assertEquals("ALARM", alarmPm?.type)
        assertEquals("20:00", alarmPm?.time)
    }
}
