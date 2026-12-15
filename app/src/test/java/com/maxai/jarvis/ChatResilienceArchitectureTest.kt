package com.maxai.jarvis

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import com.maxai.jarvis.data.db.ChatDao
import com.maxai.jarvis.data.db.CustomActionDao
import com.maxai.jarvis.data.db.KnowledgeDao
import com.maxai.jarvis.data.db.MemoryDao
import com.maxai.jarvis.data.db.NoteDao
import com.maxai.jarvis.data.db.UserDao
import com.maxai.jarvis.data.remote.GeminiQuotaExceededException
import com.maxai.jarvis.data.remote.GeminiRestClient
import com.maxai.jarvis.data.remote.GeminiStreamEvent
import com.maxai.jarvis.data.remote.OpenAiCompatibleClient
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.data.repository.ChatStreamEvent
import com.maxai.jarvis.data.repository.LocalDataWiper
import com.maxai.jarvis.data.repository.buildConversationalPrompt
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.data.security.SessionRollingSummaryStore
import com.maxai.jarvis.util.ContextManager
import com.maxai.jarvis.util.ConversationBudgeter
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.PromptVersion
import com.maxai.jarvis.util.SystemPromptRegistry
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ChatResilienceArchitectureTest {

    @After
    fun tearDown() {
        SessionRollingSummaryStore.installTestInstance(null)
    }

    private fun freshPrefs(name: String): SharedPreferences =
        RuntimeEnvironment.getApplication().getSharedPreferences(name, Context.MODE_PRIVATE).apply {
            edit().clear().commit()
        }

    private fun jsonResponse(
        request: Request,
        code: Int,
        body: String,
        contentType: String = "application/json; charset=utf-8",
        headers: Map<String, String> = emptyMap()
    ): Response {
        val builder = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(body.toResponseBody(contentType.toMediaType()))
        headers.forEach { (k, v) -> builder.addHeader(k, v) }
        return builder.build()
    }

    @Test
    fun `ConversationBudgeter enforces 400-token memory cap, 350-token turn cap, and rolling compaction`() {
        val hugeMemory = (1..80).joinToString("\n") { "fact_$it: very long preference description number $it with details" }
        val cappedMemory = ConversationBudgeter.capMemorySummary(hugeMemory)
        assertTrue(
            "Expected capped memory <= 400 tokens, got ${ConversationBudgeter.estimateTokens(cappedMemory)}",
            ConversationBudgeter.estimateTokens(cappedMemory) <= 400
        )

        val hugeTurn = "Kotlin coroutine structured concurrency detail ".repeat(150)
        val cappedTurn = ConversationBudgeter.capTurnContent(hugeTurn)
        assertTrue(
            "Expected capped turn <= 350 tokens, got ${ConversationBudgeter.estimateTokens(cappedTurn)}",
            ConversationBudgeter.estimateTokens(cappedTurn) <= 350
        )
        assertTrue(cappedTurn.contains("[trimmed]"))

        val longHistory = (1..14).map { idx ->
            val role = if (idx % 2 == 1) "user" else "assistant"
            role to ("Turn $idx payload " + "extra explanation word ".repeat(65))
        }
        val budgeted = ConversationBudgeter.budgetConversation(allTurns = longHistory)
        assertTrue(budgeted.rollingSummary.isNotBlank())
        assertTrue(ConversationBudgeter.estimateTokens(budgeted.rollingSummary) <= ConversationBudgeter.MAX_ROLLING_SUMMARY_TOKENS)
        assertEquals(longHistory.size, budgeted.compactedTurnCount + budgeted.recentTurns.size)
        assertTrue(budgeted.compactedTurnCount >= 8)
        assertTrue(budgeted.recentTurns.size in 2..6)
        budgeted.recentTurns.forEach { (_, text) ->
            assertTrue(
                "Expected each retained turn <= 350 tokens",
                ConversationBudgeter.estimateTokens(text) <= 350
            )
        }
        assertTrue(
            budgeted.estimatedTotalHistoryTokens <= ConversationBudgeter.MAX_TOTAL_HISTORY_TOKENS
        )

        val compiledPrompt = buildConversationalPrompt(
            userMessage = "What next?",
            conversationHistory = budgeted.turnsForRepository,
            memorySummary = hugeMemory,
            isJarvisPersona = false,
            promptVersion = PromptVersion.VERSION_A_VERBOSE
        )
        assertTrue(compiledPrompt.contains("Session summary:"))
        assertTrue(ConversationBudgeter.estimateTokens(compiledPrompt) <= 3100)
    }

    @Test
    fun `MAX_TOKENS auto-continue stops at 2 continuation hops and deduplicates overlapping boundaries`() = runTest {
        val deduped = GeminiRestClient.mergeContinuationWithOverlapDedupe(
            accumulated = "Step one is initializing the database cleanly and ",
            continuation = "cleanly and step two verifies Room migration."
        )
        assertEquals("Step one is initializing the database cleanly and step two verifies Room migration.", deduped)

        val hopCalls = AtomicInteger(0)
        val client = GeminiRestClient(
            client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val callNum = hopCalls.incrementAndGet()
                val sse = when (callNum) {
                    1 -> "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Part one ends cleanly\"}]}}]}\n\n" +
                        "data: {\"candidates\":[{\"finishReason\":\"MAX_TOKENS\"}]}\n\n"
                    2 -> "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"ends cleanly Part two follows\"}]}}]}\n\n" +
                        "data: {\"candidates\":[{\"finishReason\":\"MAX_TOKENS\"}]}\n\n"
                    3 -> "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"follows Part three finishes\"}]}}]}\n\n" +
                        "data: {\"candidates\":[{\"finishReason\":\"MAX_TOKENS\"}]}\n\n"
                    else -> "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"SHOULD NOT RUN\"}]}}]}\n\n"
                }
                jsonResponse(req, 200, sse, contentType = "text/event-stream; charset=utf-8")
            }).build(),
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { 1_000L },
            retryBackoffMs = 0L,
            delayFn = {}
        )

        val events = client.streamGenerateContentResilientFlow(
            apiKeys = listOf("AIzaTestMaxTokensKey_1234567890"),
            prompt = "Write a very long answer"
        ).toList()

        // 1 initial hop + 2 MAX_TOKENS continuations = strictly 3 total requests
        assertEquals(3, hopCalls.get())
        val completed = events.filterIsInstance<GeminiStreamEvent.Completed>().single()
        assertEquals("Part one ends cleanly Part two follows Part three finishes", completed.fullText)
        assertFalse(completed.fullText.contains("SHOULD NOT RUN"))
    }

    @Test
    fun `GeminiRestClient rotates to backup key on 429 and respects Retry-After under 8s and 25s deadline`() = runTest {
        val now = AtomicLong(10_000L)
        val keyManager = GeminiKeyManager(freshPrefs("test_km_rotation"))
        val key1 = "AIzaPrimaryKey_429_1234567890"
        val key2 = "AIzaBackupKey_OK_12345678901"
        keyManager.saveApiKey(key1)
        assertTrue(keyManager.addBackupApiKey(key2))

        val seenKeys = mutableListOf<String?>()
        val client = GeminiRestClient(
            client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val usedKey = req.header("x-goog-api-key")
                seenKeys.add(usedKey)
                when (usedKey) {
                    key1 -> jsonResponse(
                        req,
                        429,
                        """{"error":{"code":429,"message":"Quota exceeded","status":"RESOURCE_EXHAUSTED"}}""",
                        headers = mapOf("Retry-After" to "30")
                    )
                    key2 -> jsonResponse(
                        req,
                        200,
                        "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Served by backup key\"}]},\"finishReason\":\"STOP\"}]}\n\ndata: [DONE]\n\n",
                        contentType = "text/event-stream; charset=utf-8"
                    )
                    else -> jsonResponse(req, 401, """{"error":{"code":401,"message":"Invalid key"}}""")
                }
            }).build(),
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { now.get() },
            retryBackoffMs = 0L,
            delayFn = {}
        )

        val events = client.streamGenerateContentResilientFlow(
            apiKeys = keyManager.getAllApiKeys(now.get()),
            prompt = "Hello",
            keyManager = keyManager
        ).toList()

        val completed = events.filterIsInstance<GeminiStreamEvent.Completed>().single()
        assertEquals("Served by backup key", completed.fullText)
        assertTrue(seenKeys.contains(key1))
        assertTrue(seenKeys.contains(key2))
        assertTrue("Primary key should enter cooldown after 429", keyManager.isKeyCoolingDown(key1, now.get()))

        // Verify Retry-After <= 8s waits inline once and recovers on single key
        val singleAttempts = AtomicInteger(0)
        val delays = mutableListOf<Long>()
        val retryClient = GeminiRestClient(
            client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val attempt = singleAttempts.incrementAndGet()
                val hasMoreAttemptsOnOtherModels = req.url.encodedPath.contains("gemini-3.5-flash-lite") && attempt <= 1
                if (attempt <= GeminiKeyManager.GEMINI_MODEL_PIPELINE.size) {
                    jsonResponse(
                        req,
                        429,
                        """{"error":{"code":429,"message":"Rate limited","status":"RESOURCE_EXHAUSTED"}}""",
                        headers = mapOf("Retry-After" to "3")
                    )
                } else {
                    jsonResponse(
                        req,
                        200,
                        "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Recovered after 3s Retry-After\"}]},\"finishReason\":\"STOP\"}]}\n\ndata: [DONE]\n\n",
                        contentType = "text/event-stream; charset=utf-8"
                    )
                }
            }).build(),
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { now.get() },
            retryBackoffMs = 0L,
            delayFn = { ms ->
                delays.add(ms)
                now.addAndGet(ms)
            }
        )

        val retryEvents = retryClient.streamGenerateContentResilientFlow(
            apiKeys = listOf("AIzaRetryUnder8sKey_1234567890"),
            prompt = "Ping"
        ).toList()
        assertEquals(listOf(3_000L), delays)
        assertEquals("Recovered after 3s Retry-After", retryEvents.filterIsInstance<GeminiStreamEvent.Completed>().single().fullText)

        // Verify 25s total deadline aborts cleanly without waiting when remaining budget is exhausted
        val deadlineClock = AtomicLong(1_000L)
        val deadlineDelays = mutableListOf<Long>()
        val deadlineClient = GeminiRestClient(
            client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                deadlineClock.addAndGet(15_000L)
                jsonResponse(
                    chain.request(),
                    429,
                    """{"error":{"code":429,"message":"Quota","status":"RESOURCE_EXHAUSTED"}}""",
                    headers = mapOf("Retry-After" to "5")
                )
            }).build(),
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { deadlineClock.get() },
            retryBackoffMs = 0L,
            delayFn = { ms -> deadlineDelays.add(ms) }
        )

        var threwQuota = false
        try {
            deadlineClient.streamGenerateContentResilientFlow(
                apiKeys = listOf("AIzaDeadlineKey_1234567890"),
                prompt = "Test deadline",
                totalDeadlineMs = 25_000L
            ).toList()
        } catch (_: GeminiQuotaExceededException) {
            threwQuota = true
        }
        assertTrue(threwQuota)
        assertTrue("Expected zero inline wait once 25s deadline approached", deadlineDelays.isEmpty())
    }

    @Test
    fun `AiRepository sanitizes PII via PiiMaskingEngine before secondary OpenAI-compatible provider fallback`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val keyManager = GeminiKeyManager(freshPrefs("test_km_fallback"))
        keyManager.saveApiKey("AIzaExhaustedKey_1234567890")
        keyManager.saveFallbackProvider(
            presetId = "groq",
            baseUrl = "https://mock.groq.local/openai/v1",
            apiKey = "gsk_test_fallback_1234567890",
            modelName = "llama-3.3-70b-versatile"
        )

        val capturedFallbackBodies = mutableListOf<String>()
        val gemini429Client = GeminiRestClient(
            client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                jsonResponse(
                    chain.request(),
                    429,
                    """{"error":{"code":429,"message":"Exhausted","status":"RESOURCE_EXHAUSTED"}}""",
                    headers = mapOf("Retry-After" to "60")
                )
            }).build(),
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { 50_000L },
            retryBackoffMs = 0L,
            delayFn = {}
        )

        val openAiClient = OpenAiCompatibleClient(
            streamClient = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val sink = Buffer()
                req.body?.writeTo(sink)
                capturedFallbackBodies.add(sink.readUtf8())
                val sse = """
                    data: {"choices":[{"delta":{"content":"Fallback response ok"}}]}

                    data: [DONE]

                """.trimIndent()
                jsonResponse(req, 200, sse, contentType = "text/event-stream; charset=utf-8")
            }).build(),
            clockMs = { 50_000L }
        )

        val knowledgeDao = mock(KnowledgeDao::class.java)
        val preferenceManager = mock(PreferenceManager::class.java)
        `when`(preferenceManager.isJarvisVoiceEnabled).thenReturn(flowOf(false))
        val contextManager = mock(ContextManager::class.java)
        val promptRegistry = SystemPromptRegistry()

        val repo = AiRepository(
            context = context,
            keyManager = keyManager,
            knowledgeDao = knowledgeDao,
            preferenceManager = preferenceManager,
            contextManager = contextManager,
            promptRegistry = promptRegistry,
            geminiClient = gemini429Client,
            openAiClient = openAiClient,
            clockMs = { 50_000L },
            testMarker = true
        )

        val events = repo.streamChatFlow(
            prompt = "Email mukul@secret.io or call 9876543210 using card 4111-2222-3333-4444",
            conversationHistory = listOf("user" to "Backup phone is 9123456789")
        ).toList()

        assertEquals(1, capturedFallbackBodies.size)
        val body = capturedFallbackBodies.single()
        assertFalse("Raw email leaked to secondary provider", body.contains("mukul@secret.io"))
        assertFalse("Raw phone leaked to secondary provider", body.contains("9876543210"))
        assertFalse("History raw phone leaked to secondary provider", body.contains("9123456789"))
        assertFalse("Raw card leaked to secondary provider", body.contains("4111-2222-3333-4444"))
        assertTrue(body.contains("[REDACTED_EMAIL]"))
        assertTrue(body.contains("[REDACTED_PHONE]"))
        assertTrue(body.contains("[REDACTED_CARD]"))

        val started = events.filterIsInstance<ChatStreamEvent.Started>().single()
        assertEquals("groq/llama-3.3-70b-versatile", started.modelName)
        val completed = events.filterIsInstance<ChatStreamEvent.Completed>().single()
        assertEquals("Fallback response ok", completed.fullText)
    }

    @Test
    fun `LocalDataWiper wipes SessionRollingSummaryStore and all backup provider keys cleanly`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val summaryStore = SessionRollingSummaryStore(freshPrefs("test_summary_wipe"))
        SessionRollingSummaryStore.installTestInstance(summaryStore)
        summaryStore.saveSummary("session-42", "- User: discussed migration", compactedTurnCount = 4)
        assertEquals("- User: discussed migration", SessionRollingSummaryStore.get(context).getSummary("session-42")?.summary)

        val prefsMock = mock(PreferenceManager::class.java)
        val km = GeminiKeyManager(freshPrefs("test_km_wipe"))
        km.saveApiKey("AIzaPrimaryWipeKey_1234567890")
        km.addBackupApiKey("AIzaBackupWipeKey_1234567890")
        km.saveFallbackProvider("groq", "https://api.groq.com/openai/v1", "gsk_wipe_1234567890", "llama-3.3-70b-versatile")
        assertTrue(km.hasValidKey())

        val wiper = LocalDataWiper(
            context = context,
            chatDao = mock(ChatDao::class.java),
            memoryDao = mock(MemoryDao::class.java),
            knowledgeDao = mock(KnowledgeDao::class.java),
            noteDao = mock(NoteDao::class.java),
            customActionDao = mock(CustomActionDao::class.java),
            userDao = mock(UserDao::class.java),
            preferenceManager = prefsMock,
            geminiKeyManager = km,
            contextManager = mock(ContextManager::class.java)
        )
        wiper.wipeAll()

        assertNull("RollingSummary must be erased on wipeAll", summaryStore.getSummary("session-42"))
        assertFalse("All primary, backup, and fallback keys must be cleared", km.hasValidKey())
        assertTrue(km.getBackupApiKeys().isEmpty())
        assertNull(km.getFallbackProviderConfig())
    }
}
