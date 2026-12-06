package com.maxai.jarvis

import com.maxai.jarvis.util.AiAction
import com.maxai.jarvis.util.ContextLeakageSanitizer
import com.maxai.jarvis.util.MessageParser
import org.junit.Assert
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.Mockito.*

class CommandParsingTest {

    @Test
    fun testExtractTargetInAccessibilityService() {
        val service = mock(MaxAiAccessibilityService::class.java)
        `when`(service.extractTarget(anyString(), anyString())).thenCallRealMethod()
        
        // English patterns
        assertEquals("Daddy", service.extractTarget("call Daddy", "call"))
        assertEquals("Daddy", service.extractTarget("please call Daddy", "call"))
        assertEquals("Daddy", service.extractTarget("example call Daddy", "call"))
        assertEquals("Daddy", service.extractTarget("calling Daddy", "calling"))
        
        // Hindi/Hinglish patterns
        assertEquals("Daddy", service.extractTarget("Daddy ko call karo", "ko call"))
        assertEquals("Daddy", service.extractTarget("Daddy ko phone lagao", "phone lagao"))
        assertEquals("WhatsApp", service.extractTarget("open WhatsApp example", "open"))
        assertEquals("WhatsApp", service.extractTarget("WhatsApp kholo", "kholo"))
        
        // Speaker patterns
        assertEquals("Mummy", service.extractTarget("call Mummy on speaker", "call"))
        assertEquals("Daddy", service.extractTarget("Daddy ko speaker pe phone lagao", "phone lagao"))
    }

    @Test
    fun testMessageParserFillerRemoval() {
        val intent = MessageParser.parse("daddy ko whatsapp message bhejo example kaise ho")
        assertEquals("Daddy", intent?.recipient)
        assertEquals("kaise ho", intent?.message)
        
        val intent2 = MessageParser.parse("whatsapp p daddy ko msg karo ki main aa raha hu")
        assertEquals("Daddy", intent2?.recipient)
        assertEquals("main aa raha hu", intent2?.message)
    }

    @Test
    fun testMultiStepAutomationParsing() {
        // Complex Hinglish
        val command = "Mummy ko message bhej do ki main thoda late ho jayunga aur papa ko bhi call kar lo phir flashlight on karo"
        val lower = command.lowercase()
        val conjunctions = listOf("aur", "and", "phir", "then", "also")
        val regex = Regex("\\s+(${conjunctions.joinToString("|")})\\s+")
        val parts = lower.split(regex).filter { it.isNotBlank() }
        
        assertEquals(3, parts.size)
        assert(parts[0].contains("mummy"))
        assert(parts[1].contains("papa"))
        assert(parts[2].contains("flashlight"))
    }

    @Test
    fun testContextLeakageSanitizerBlocksLeaks() {
        val leakedQuery = "long_term_user_memory: none short term conversation_history: none active_screen_context: package: system ui summary: {\"accessibility enabled\": true}"
        
        // Ensure sanitizeQuery rejects the leaked context prompt
        val sanitized = ContextLeakageSanitizer.sanitizeQuery(leakedQuery)
        Assert.assertNull(sanitized)

        // Ensure validateAndSanitize turns leaked action into safe CHAT
        val leakedAction = AiAction(type = "SEARCH", platform = "YouTube", value = leakedQuery)
        val resultAction = ContextLeakageSanitizer.validateAndSanitize(leakedAction)
        
        assertEquals("CHAT", resultAction?.type)
    }

    @Test
    fun testContextLeakageSanitizerSalvagesValidCommand() {
        val mixedQuery = "LONG_TERM_USER_MEMORY: none USER_COMMAND: \"Play amit saini rohtakiya song on youtube\""
        val salvaged = ContextLeakageSanitizer.sanitizeQuery(mixedQuery)
        
        assertEquals("Play amit saini rohtakiya song on youtube", salvaged)
    }

    @Test
    fun testContextLeakageSanitizerPreservesCleanQuery() {
        val cleanQuery = "amit saini rohtakiya song"
        val result = ContextLeakageSanitizer.sanitizeQuery(cleanQuery)
        
        assertEquals("amit saini rohtakiya song", result)
    }

    @Test
    fun testAiActionZeroReflectionGsonPreservesDefaultsAndNestedSteps() {
        val raw = """
            {
              "type": "AUTOMATION",
              "steps": [
                {"type": "OPEN_APP", "target": "WhatsApp"},
                {"type": "MESSAGING", "recipient": "Mummy", "platform": "WhatsApp", "message": "Reached safely", "continueOnError": false}
              ]
            }
        """.trimIndent()
        val parsed = MessageParser.parseAiActionJson(raw)
        Assert.assertNotNull(parsed)
        assertEquals("AUTOMATION", parsed?.type)
        Assert.assertTrue(parsed?.continueOnError == true)
        assertEquals(2, parsed?.steps?.size)
        assertEquals(false, parsed?.steps?.get(1)?.continueOnError)

        val encoded = MessageParser.aiActionToJsonObject(parsed!!).toString()
        val reparsed = MessageParser.parseAiActionJson(encoded)
        assertEquals(parsed, reparsed)
    }
}
