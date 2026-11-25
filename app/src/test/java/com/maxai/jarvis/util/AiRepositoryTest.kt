package com.maxai.jarvis.util

import android.content.Context
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.util.AiAction
import com.maxai.jarvis.util.MessageParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations

class AiRepositoryTest {

    @Mock
    private lateinit var mockContext: Context

    @Mock
    private lateinit var mockKeyManager: com.maxai.jarvis.data.security.GeminiKeyManager

    @Mock
    private lateinit var mockKnowledgeDao: com.maxai.jarvis.data.db.KnowledgeDao

    @Mock
    private lateinit var mockPreferenceManager: PreferenceManager

    @Mock
    private lateinit var mockContextManager: ContextManager

    @Mock
    private lateinit var mockPromptRegistry: SystemPromptRegistry

    private lateinit var aiRepository: AiRepository

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        aiRepository = AiRepository(mockContext, mockKeyManager, mockKnowledgeDao, mockPreferenceManager, mockContextManager, mockPromptRegistry)
    }

    @Test
    fun `test simple command parsing through repository`() = runBlocking {
        // This relies on the internal rule-based parser of MessageParser
        val result = MessageParser.parse("whatsapp mummy ko message bhejo hello")
        assertNotNull(result)
        assertEquals("MESSAGING", result?.type)
        assertEquals("Mummy", result?.recipient)
        assertEquals("hello", result?.message)
    }

    @Test
    fun `test system control parsing`() = runBlocking {
        // We use parseSimple logic directly or via parseAsync
        // For testing rule-based logic without LLM
        val result = MessageParser.parseSimple(mockContext, "torch chala do")
        assertNotNull(result)
        assertEquals("SYSTEM_CONTROL", result?.type)
        assertEquals("flashlight", result?.target)
        assertEquals("on", result?.value)
    }
}
