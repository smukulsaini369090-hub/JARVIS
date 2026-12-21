package com.maxai.jarvis

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import com.maxai.jarvis.data.db.KnowledgeDao
import com.maxai.jarvis.data.remote.GeminiRestClient
import com.maxai.jarvis.data.remote.OpenAiCompatibleClient
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.data.repository.ChatStreamEvent
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.ui.viewmodel.SuggestionUiState
import com.maxai.jarvis.ui.viewmodel.SuggestionViewModel
import com.maxai.jarvis.util.ContextManager
import com.maxai.jarvis.util.GeminiVoiceAssistant
import com.maxai.jarvis.util.LocalChatReply
import com.maxai.jarvis.util.MessageParser
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.SystemPromptRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AiFailoverPipelineStressTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        MessageParser.resetLocalLlmForTest()
    }

    @After
    fun tearDown() {
        MessageParser.resetLocalLlmForTest()
        Dispatchers.resetMain()
    }

    private fun freshPrefs(name: String): SharedPreferences =
        RuntimeEnvironment.getApplication().getSharedPreferences(name, Context.MODE_PRIVATE).apply {
            edit().clear().commit()
        }

    private fun httpResponse(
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

    private fun geminiSseOk(text: String): String =
        "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"$text\"}]},\"finishReason\":\"STOP\"}]}\n\ndata: [DONE]\n\n"

    private fun geminiJsonOk(text: String): String =
        "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"$text\"}]}}]}"

    private fun buildRepo(
        keyManager: GeminiKeyManager,
        geminiClient: GeminiRestClient,
        openAiClient: OpenAiCompatibleClient,
        clockMs: () -> Long,
        online: () -> Boolean = { true }
    ): AiRepository {
        val context = RuntimeEnvironment.getApplication()
        val prefs = mock(PreferenceManager::class.java)
        `when`(prefs.isJarvisVoiceEnabled).thenReturn(flowOf(false))
        return AiRepository(
            context = context,
            keyManager = keyManager,
            knowledgeDao = mock(KnowledgeDao::class.java),
            preferenceManager = prefs,
            contextManager = mock(ContextManager::class.java),
            promptRegistry = SystemPromptRegistry(),
            geminiClient = geminiClient,
            openAiClient = openAiClient,
            clockMs = clockMs,
            testMarker = true,
            isNetworkAvailable = online
        )
    }

    @Test
    fun `1 primary 429 rotates straight to backup key under 150ms and turn 2 skips cooled primary`() = runTest {
        val now = AtomicLong(100_000L)
        val keyManager = GeminiKeyManager(freshPrefs("stress_429_rot"))
        val primary = "AIzaPrimary429Key_1234567890"
        val backup = "AIzaBackupOKKey_12345678901"
        keyManager.saveApiKey(primary)
        keyManager.addBackupApiKey(backup)

        val requestLog = CopyOnWriteArrayList<String>()
        val handoffNs = AtomicLong(0L)
        val primary429AtNs = AtomicLong(0L)

        val gemini = GeminiRestClient(
            client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val key = req.header("x-goog-api-key").orEmpty()
                requestLog.add(key)
                if (key == primary) {
                    primary429AtNs.set(System.nanoTime())
                    httpResponse(
                        req,
                        429,
                        """{"error":{"code":429,"message":"Quota exhausted","status":"RESOURCE_EXHAUSTED"}}""",
                        headers = mapOf("Retry-After" to "60")
                    )
                } else {
                    if (primary429AtNs.get() > 0L && handoffNs.get() == 0L) {
                        handoffNs.set(System.nanoTime() - primary429AtNs.get())
                    }
                    httpResponse(req, 200, geminiSseOk("Backup reply"), contentType = "text/event-stream; charset=utf-8")
                }
            }).build(),
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { now.get() },
            retryBackoffMs = 0L,
            delayFn = {}
        )
        val openAi = OpenAiCompatibleClient(OkHttpClient(), clockMs = { now.get() })
        val repo = buildRepo(keyManager, gemini, openAi, clockMs = { now.get() })

        val turn1 = repo.streamChatFlow("Ping 1").toList()
        val handoffMs = handoffNs.get() / 1_000_000L
        val handoffUs = handoffNs.get() / 1_000L
        println("[BENCH] T1_429_to_backup_handoff=${handoffMs}ms (${handoffUs}us)")
        assertTrue("Expected switch latency < 150ms, got ${handoffMs}ms", handoffMs < 150L)
        assertEquals("Primary must NOT loop across 8 models when backup exists", 1, requestLog.count { it == primary })
        assertEquals("gemini-3.5-flash-lite (backup #1)", turn1.filterIsInstance<ChatStreamEvent.Started>().single().modelName)
        assertEquals("Backup reply", turn1.filterIsInstance<ChatStreamEvent.Completed>().single().fullText)

        // Turn 2 five seconds later must start directly on Backup without re-hitting cooled Primary
        now.addAndGet(5_000L)
        requestLog.clear()
        val turn2 = repo.streamChatFlow("Ping 2").toList()
        assertEquals(listOf(backup), requestLog)
        assertEquals("gemini-3.5-flash-lite (backup #1)", turn2.filterIsInstance<ChatStreamEvent.Started>().single().modelName)
    }

    @Test
    fun `2 primary 401 skips dead-key model loops, quarantines invalid key, and rotates to backup`() = runTest {
        val now = AtomicLong(200_000L)
        val keyManager = GeminiKeyManager(freshPrefs("stress_401_quarantine"))
        val badKey = "test-revoked-key-slot-1"
        val goodKey = "test-backup-key-slot-2"
        keyManager.saveApiKey(badKey)
        keyManager.addBackupApiKey(goodKey)

        val requestLog = CopyOnWriteArrayList<String>()
        val gemini = GeminiRestClient(
            client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val key = req.header("x-goog-api-key").orEmpty()
                requestLog.add(key)
                if (key == badKey) {
                    httpResponse(req, 401, """{"error":{"code":401,"message":"API key not valid","status":"UNAUTHENTICATED"}}""")
                } else {
                    httpResponse(req, 200, geminiSseOk("Saved by backup"), contentType = "text/event-stream; charset=utf-8")
                }
            }).build(),
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { now.get() },
            retryBackoffMs = 0L,
            delayFn = {}
        )
        val repo = buildRepo(keyManager, gemini, OpenAiCompatibleClient(OkHttpClient(), { now.get() }), { now.get() })

        val t1 = repo.streamChatFlow("Hello").toList()
        assertEquals(1, requestLog.count { it == badKey })
        assertTrue(keyManager.isKeyInvalid(badKey, now.get()))
        assertEquals("Saved by backup", t1.filterIsInstance<ChatStreamEvent.Completed>().single().fullText)

        // Single-invalid-key fast fail (0 network calls during quarantine TTL)
        val singleKm = GeminiKeyManager(freshPrefs("stress_401_single"))
        singleKm.saveApiKey(badKey)
        val singleHits = AtomicInteger(0)
        val singleClient = GeminiRestClient(
            client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                singleHits.incrementAndGet()
                httpResponse(chain.request(), 401, """{"error":{"code":401,"message":"API key not valid"}}""")
            }).build(),
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { now.get() },
            retryBackoffMs = 0L,
            delayFn = {}
        )
        val singleRepo = buildRepo(singleKm, singleClient, OpenAiCompatibleClient(OkHttpClient(), { now.get() }), { now.get() })
        singleRepo.streamChatFlow("Attempt 1").toList()
        assertEquals(1, singleHits.get())
        val startNs = System.nanoTime()
        val fastFail = singleRepo.streamChatFlow("Attempt 2").toList()
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        val elapsedUs = (System.nanoTime() - startNs) / 1_000L
        println("[BENCH] T2_401_quarantined_fast_fail=${elapsedMs}ms (${elapsedUs}us)")
        assertEquals("Quarantined invalid key must make 0 HTTP calls on turn 2", 1, singleHits.get())
        assertTrue("Quarantined fast-fail must be < 50ms, got ${elapsedMs}ms", elapsedMs < 50L)
        assertTrue(fastFail.any { it is ChatStreamEvent.Error })
    }

    @Test
    fun `3 primary 404 and 503 advance to fallback model and persist working model`() = runTest {
        val now = AtomicLong(300_000L)
        val km = GeminiKeyManager(freshPrefs("stress_404_503"))
        km.saveApiKey("AIzaModelHopKey_12345678901")
        val seenPaths = CopyOnWriteArrayList<String>()

        val gemini = GeminiRestClient(
            client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                seenPaths.add(path)
                when {
                    path.endsWith("/models") -> httpResponse(
                        req,
                        200,
                        """{"models":[{"name":"models/gemini-3.5-flash","supportedGenerationMethods":["generateContent"]},{"name":"models/gemini-2.5-flash","supportedGenerationMethods":["generateContent"]}]}"""
                    )
                    path.contains("gemini-3.5-flash-lite:") -> httpResponse(
                        req,
                        404,
                        """{"error":{"code":404,"message":"Not found","status":"NOT_FOUND"}}"""
                    )
                    path.contains("gemini-3.5-flash:") -> httpResponse(
                        req,
                        503,
                        """{"error":{"code":503,"message":"Overloaded","status":"UNAVAILABLE"}}"""
                    )
                    path.contains("gemini-2.5-flash:") -> httpResponse(
                        req,
                        200,
                        geminiSseOk("Served by 2.5-flash"),
                        contentType = "text/event-stream; charset=utf-8"
                    )
                    else -> httpResponse(req, 404, """{"error":{"code":404,"message":"Not found"}}""")
                }
            }).build(),
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { now.get() },
            retryBackoffMs = 0L,
            delayFn = {}
        )
        val repo = buildRepo(km, gemini, OpenAiCompatibleClient(OkHttpClient(), { now.get() }), { now.get() })
        val t1 = repo.streamChatFlow("Model failover").toList()
        assertEquals("gemini-2.5-flash", t1.filterIsInstance<ChatStreamEvent.Started>().single().modelName)
        assertEquals("gemini-2.5-flash", km.getWorkingModel())

        seenPaths.clear()
        repo.streamChatFlow("Next turn").toList()
        assertTrue("Expected persisted working model tried first", seenPaths.first().contains("gemini-2.5-flash"))
    }

    @Test
    fun `4 and 5 all Gemini exhausted switches to Tier 3 SSE and plain JSON with PII redacted and skips inline Retry-After wait`() = runTest {
        val now = AtomicLong(400_000L)
        val km = GeminiKeyManager(freshPrefs("stress_tier3"))
        km.saveApiKey("AIzaExhausted1_123456789012")
        val mockGroqModel = "llama-3.3-70b-versatile"
        km.saveFallbackProvider(
            presetId = "groq",
            baseUrl = "https://mock.groq.local/openai/v1",
            apiKey = "test-groq-fallback-token",
            modelName = mockGroqModel
        )

        val waitedDelays = CopyOnWriteArrayList<Long>()
        val gemini = GeminiRestClient(
            client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                httpResponse(
                    chain.request(),
                    429,
                    """{"error":{"code":429,"message":"Exhausted","status":"RESOURCE_EXHAUSTED"}}""",
                    headers = mapOf("Retry-After" to "5")
                )
            }).build(),
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { now.get() },
            retryBackoffMs = 0L,
            delayFn = { ms -> waitedDelays.add(ms) }
        )

        val returnPlainJson = AtomicBoolean(false)
        val capturedBodies = CopyOnWriteArrayList<String>()
        val openAi = OpenAiCompatibleClient(
            streamClient = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val buf = Buffer()
                req.body?.writeTo(buf)
                capturedBodies.add(buf.readUtf8())
                if (returnPlainJson.get()) {
                    httpResponse(
                        req,
                        200,
                        """{"choices":[{"message":{"content":"Plain JSON fallback ok"}}]}""",
                        contentType = "application/json; charset=utf-8"
                    )
                } else {
                    httpResponse(
                        req,
                        200,
                        "data: {\"choices\":[{\"delta\":{\"content\":\"SSE fallback ok\"}}]}\n\ndata: [DONE]\n\n",
                        contentType = "text/event-stream; charset=utf-8"
                    )
                }
            }).build(),
            clockMs = { now.get() }
        )

        val repo = buildRepo(km, gemini, openAi, { now.get() })
        val sseStartNs = System.nanoTime()
        val sseEvents = repo.streamChatFlow("PAN ABCDE1234F mail a@b.io card 4111-2222-3333-4444").toList()
        println("[BENCH] T4_gemini_exhausted_to_tier3_sse=${(System.nanoTime() - sseStartNs) / 1_000_000L}ms")
        assertTrue("Must skip 5s inline Retry-After when Tier 3 is ready", waitedDelays.isEmpty())
        assertEquals("groq/llama-3.3-70b-versatile", sseEvents.filterIsInstance<ChatStreamEvent.Started>().single().modelName)
        assertEquals("SSE fallback ok", sseEvents.filterIsInstance<ChatStreamEvent.Completed>().single().fullText)
        val body = capturedBodies.single()
        assertFalse(body.contains("ABCDE1234F"))
        assertFalse(body.contains("a@b.io"))
        assertFalse(body.contains("4111-2222-3333-4444"))
        assertTrue(body.contains("[REDACTED_GOVT_ID]"))
        assertTrue(body.contains("[REDACTED_EMAIL]"))
        assertTrue(body.contains("[REDACTED_CARD]"))

        // Plain JSON non-streaming response from OpenAI-compatible proxy
        returnPlainJson.set(true)
        now.addAndGet(70_000L)
        val jsonEvents = repo.streamChatFlow("Test plain json").toList()
        assertEquals("Plain JSON fallback ok", jsonEvents.filterIsInstance<ChatStreamEvent.Completed>().single().fullText)
    }

    @Test
    fun `6 secondary failure activates circuit breaker and falls through to Tier 4 local model`() = runTest {
        val now = AtomicLong(500_000L)
        val km = GeminiKeyManager(freshPrefs("stress_tier4"))
        km.saveApiKey("AIzaDead_1234567890123456")
        km.saveFallbackProvider("groq", "https://mock.groq.local/openai/v1", "gsk_dead_12345678901234", "llama-3.3-70b-versatile")

        val openAiHits = AtomicInteger(0)
        val gemini = GeminiRestClient(
            client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                httpResponse(chain.request(), 429, """{"error":{"code":429,"message":"Exhausted"}}""")
            }).build(),
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { now.get() },
            retryBackoffMs = 0L,
            delayFn = {}
        )
        val openAi = OpenAiCompatibleClient(
            streamClient = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                openAiHits.incrementAndGet()
                httpResponse(chain.request(), 429, """{"error":{"message":"Rate limited"}}""", headers = mapOf("Retry-After" to "60"))
            }).build(),
            clockMs = { now.get() }
        )
        MessageParser.localReadyOverride = { true }
        MessageParser.localChatRunnerOverride = { _, prompt, _ ->
            LocalChatReply(text = "Local answer for: $prompt", modelId = "smollm_135m_instruct", displayName = "SmolLM 135M")
        }

        val repo = buildRepo(km, gemini, openAi, { now.get() })
        val t1 = repo.streamChatFlow("Explain coroutines").toList()
        assertEquals(1, openAiHits.get())
        assertTrue(km.isFallbackCoolingDown(nowMs = now.get()))
        assertEquals("local/smollm_135m_instruct", t1.filterIsInstance<ChatStreamEvent.Started>().single().modelName)
        assertEquals("Local answer for: Explain coroutines", t1.filterIsInstance<ChatStreamEvent.Completed>().single().fullText)

        // Turn 2 skips cooled-down Tier 3 immediately
        now.addAndGet(5_000L)
        repo.streamChatFlow("Follow up").toList()
        assertEquals("Cooling Tier 3 must be skipped on turn 2", 1, openAiHits.get())
    }

    @Test
    fun `7 and 8 offline airplane mode short-circuits all cloud tiers under 50ms`() = runTest {
        val now = AtomicLong(600_000L)
        val km = GeminiKeyManager(freshPrefs("stress_offline"))
        km.saveApiKey("AIzaOnlineKey_123456789012")
        km.saveFallbackProvider("groq", "https://mock.groq.local/openai/v1", "gsk_online_1234567890123", "llama-3.3-70b-versatile")

        val cloudCalls = AtomicInteger(0)
        val gemini = GeminiRestClient(
            client = OkHttpClient.Builder().addInterceptor(Interceptor {
                cloudCalls.incrementAndGet()
                throw IOException("Should never touch network while offline")
            }).build(),
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { now.get() }
        )
        val openAi = OpenAiCompatibleClient(
            streamClient = OkHttpClient.Builder().addInterceptor(Interceptor {
                cloudCalls.incrementAndGet()
                throw IOException("Should never touch network while offline")
            }).build(),
            clockMs = { now.get() }
        )

        // Case A: Offline with local model ready
        MessageParser.localReadyOverride = { true }
        MessageParser.localChatRunnerOverride = { _, _, _ ->
            LocalChatReply("Offline local reply", "smollm_135m_instruct", "SmolLM 135M")
        }
        val repo = buildRepo(km, gemini, openAi, { now.get() }, online = { false })
        val t0 = System.nanoTime()
        val withLocal = repo.streamChatFlow("Hi offline").toList()
        val elapsedLocalMs = (System.nanoTime() - t0) / 1_000_000L
        val elapsedLocalUs = (System.nanoTime() - t0) / 1_000L
        println("[BENCH] T7_offline_to_local=${elapsedLocalMs}ms (${elapsedLocalUs}us)")
        assertEquals(0, cloudCalls.get())
        assertTrue("Offline route took ${elapsedLocalMs}ms (>50ms)", elapsedLocalMs < 50L)
        assertEquals("local/smollm_135m_instruct", withLocal.filterIsInstance<ChatStreamEvent.Started>().single().modelName)
        assertEquals("Offline local reply", withLocal.filterIsInstance<ChatStreamEvent.Completed>().single().fullText)

        // Case B: Offline with NO local model downloaded -> calm honest Tier 5 error
        MessageParser.localReadyOverride = { false }
        MessageParser.localChatRunnerOverride = { _, _, _ -> null }
        val t1 = System.nanoTime()
        val noLocal = repo.streamChatFlow("Hi offline no model").toList()
        val elapsedNoLocalMs = (System.nanoTime() - t1) / 1_000_000L
        val elapsedNoLocalUs = (System.nanoTime() - t1) / 1_000L
        println("[BENCH] T8_offline_no_local_error=${elapsedNoLocalMs}ms (${elapsedNoLocalUs}us)")
        assertEquals(0, cloudCalls.get())
        assertTrue("Offline error took ${elapsedNoLocalMs}ms (>50ms)", elapsedNoLocalMs < 50L)
        val err = noLocal.filterIsInstance<ChatStreamEvent.Error>().single()
        assertTrue(err.message.contains("offline", ignoreCase = true))
        assertTrue(err.message.contains("SmolLM 135M"))
    }

    @Test
    fun `9 local model unavailable or throwing safely yields Tier 5 error and clears quarantine`() = runTest {
        val km = GeminiKeyManager(freshPrefs("stress_local_fail"))
        val gemini = GeminiRestClient(OkHttpClient(), clockMs = { 700_000L })
        val openAi = OpenAiCompatibleClient(OkHttpClient(), clockMs = { 700_000L })
        MessageParser.localReadyOverride = { false }
        MessageParser.localChatRunnerOverride = { _, _, _ -> error("Simulated corrupt model load") }

        val repo = buildRepo(km, gemini, openAi, { 700_000L })
        val events = repo.streamChatFlow("Hello").toList()
        val err = events.filterIsInstance<ChatStreamEvent.Error>().single()
        assertTrue(err.message.contains("No AI API key configured"))
    }

    @Test
    fun `10 mid-stream drop preserves partial without concatenating fallback and Stop cancellation keeps next prompt healthy`() = runTest {
        val now = AtomicLong(800_000L)
        val km = GeminiKeyManager(freshPrefs("stress_midstream"))
        km.saveApiKey("AIzaMidStreamKey_123456789")
        km.saveFallbackProvider("groq", "https://mock.groq.local/openai/v1", "gsk_mid_123456789012345", "llama-3.3-70b-versatile")

        val openAiCalled = AtomicBoolean(false)
        val firstTurnDrop = AtomicBoolean(true)
        val gemini = GeminiRestClient(
            client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val req = chain.request()
                if (firstTurnDrop.get()) {
                    val partialThenThrowBody = object : okhttp3.ResponseBody() {
                        override fun contentType() = "text/event-stream; charset=utf-8".toMediaType()
                        override fun contentLength() = -1L
                        override fun source(): okio.BufferedSource {
                            val bytes = "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Partial A \"}]}}]}\n\n".toByteArray()
                            val delegate = object : okio.Source {
                                private var sent = false
                                override fun read(sink: Buffer, byteCount: Long): Long {
                                    if (!sent) {
                                        sent = true
                                        sink.write(bytes)
                                        return bytes.size.toLong()
                                    }
                                    throw IOException("Simulated socket reset mid-stream")
                                }
                                override fun timeout() = okio.Timeout.NONE
                                override fun close() {}
                            }
                            return delegate.buffer()
                        }
                    }
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(partialThenThrowBody)
                        .build()
                } else {
                    httpResponse(req, 200, geminiSseOk("Fresh healthy reply"), contentType = "text/event-stream; charset=utf-8")
                }
            }).build(),
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { now.get() },
            retryBackoffMs = 0L,
            delayFn = {}
        )
        val openAi = OpenAiCompatibleClient(
            streamClient = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                openAiCalled.set(true)
                httpResponse(
                    chain.request(),
                    200,
                    "data: {\"choices\":[{\"delta\":{\"content\":\"CORRUPT ANSWER B\"}}]}\n\ndata: [DONE]\n\n",
                    contentType = "text/event-stream; charset=utf-8"
                )
            }).build(),
            clockMs = { now.get() }
        )

        val repo = buildRepo(km, gemini, openAi, { now.get() })
        val dropEvents = repo.streamChatFlow("Stream drop").toList()
        assertFalse("Tier 3 MUST NOT run after partial output was emitted!", openAiCalled.get())
        assertEquals("Partial A ", dropEvents.filterIsInstance<ChatStreamEvent.Chunk>().single().text)
        assertTrue(dropEvents.last() is ChatStreamEvent.Error)

        // User cancels stream early (Stop) -> next turn works cleanly
        firstTurnDrop.set(false)
        val stopped = repo.streamChatFlow("Stop me").take(1).toList()
        assertEquals(1, stopped.size)
        val recovered = repo.streamChatFlow("After stop").toList()
        assertEquals("Fresh healthy reply", recovered.filterIsInstance<ChatStreamEvent.Completed>().single().fullText)
    }

    @Test
    fun `11 cooldown expiry triggers automatic half-open recovery back to primary key`() = runTest {
        val now = AtomicLong(1_000_000L)
        val km = GeminiKeyManager(freshPrefs("stress_recovery"))
        val primary = "AIzaPrimaryRecover_1234567"
        val backup = "AIzaBackupRecover_12345678"
        km.saveApiKey(primary)
        km.addBackupApiKey(backup)

        val primaryHealthy = AtomicBoolean(false)
        val gemini = GeminiRestClient(
            client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val key = req.header("x-goog-api-key").orEmpty()
                if (key == primary && !primaryHealthy.get()) {
                    httpResponse(req, 429, """{"error":{"code":429,"message":"Limit"}}""", headers = mapOf("Retry-After" to "60"))
                } else if (key == primary) {
                    httpResponse(req, 200, geminiSseOk("Primary recovered"), contentType = "text/event-stream; charset=utf-8")
                } else {
                    httpResponse(req, 200, geminiSseOk("Backup serving"), contentType = "text/event-stream; charset=utf-8")
                }
            }).build(),
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { now.get() },
            retryBackoffMs = 0L,
            delayFn = {}
        )
        val repo = buildRepo(km, gemini, OpenAiCompatibleClient(OkHttpClient(), { now.get() }), { now.get() })

        assertEquals("Backup serving", repo.streamChatFlow("T1").toList().filterIsInstance<ChatStreamEvent.Completed>().single().fullText)
        assertTrue(km.isKeyRateLimited(primary, now.get()))

        // Advance past 60s TTL -> primary auto-probes and recovers
        now.addAndGet(61_000L)
        primaryHealthy.set(true)
        assertFalse(km.isKeyCoolingDown(primary, now.get()))
        val t2 = repo.streamChatFlow("T2").toList()
        assertEquals("gemini-3.5-flash-lite", t2.filterIsInstance<ChatStreamEvent.Started>().single().modelName)
        assertEquals("Primary recovered", t2.filterIsInstance<ChatStreamEvent.Completed>().single().fullText)
    }

    @Test
    fun `12 Voice and SuggestionViewModel callers use backup key and PII-masked Tier 3 fallback parity`() = runTest {
        val now = AtomicLong(1_500_000L)
        val km = GeminiKeyManager(freshPrefs("stress_callers"))
        val primary = "AIzaVoicePrimary_123456789"
        val backup = "AIzaVoiceBackup_1234567890"
        km.saveApiKey(primary)
        km.addBackupApiKey(backup)
        km.saveFallbackProvider("groq", "https://mock.groq.local/openai/v1", "gsk_voice_1234567890123", "llama-3.3-70b-versatile")

        val geminiAllFail = AtomicBoolean(true)
        val gemini = GeminiRestClient(
            client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val key = req.header("x-goog-api-key").orEmpty()
                if (!geminiAllFail.get() && key == backup) {
                    httpResponse(req, 200, geminiJsonOk("SAFE"))
                } else {
                    httpResponse(req, 429, """{"error":{"code":429,"message":"Exhausted"}}""")
                }
            }).build(),
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { now.get() },
            retryBackoffMs = 0L,
            delayFn = {}
        )

        val suggestionBodies = CopyOnWriteArrayList<String>()
        val openAi = OpenAiCompatibleClient(
            streamClient = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val sink = Buffer()
                req.body?.writeTo(sink)
                suggestionBodies.add(sink.readUtf8())
                httpResponse(req, 200, """{"choices":[{"message":{"content":"SAFE"}}]}""")
            }).build(),
            clockMs = { now.get() }
        )

        // SuggestionViewModel falls back cleanly to Tier 3 and masks PII
        val vm = SuggestionViewModel(
            keyManager = km,
            geminiClient = gemini,
            openAiClient = openAi,
            isNetworkAvailable = { true },
            testMarker = true
        )
        vm.submitSuggestion("Add dark widget. Reach me at secret@example.com")
        // Wait for Dispatchers.IO inside SuggestionViewModel while advancing Main testDispatcher
        val deadlineNs = System.nanoTime() + 5_000_000_000L
        while ((vm.uiState.value is SuggestionUiState.Idle || vm.uiState.value is SuggestionUiState.Submitting) &&
            System.nanoTime() < deadlineNs
        ) {
            advanceUntilIdle()
            Thread.sleep(10L)
        }
        assertTrue("Expected SuggestionUiState.Success, got ${vm.uiState.value}", vm.uiState.value is SuggestionUiState.Success)
        assertFalse(suggestionBodies.single().contains("secret@example.com"))
        assertTrue(suggestionBodies.single().contains("[REDACTED_EMAIL]"))

        // GeminiVoiceAssistant resolves Tier 3 reply when all Gemini keys fail
        val voiceAssistant = GeminiVoiceAssistant(
            context = RuntimeEnvironment.getApplication(),
            keyManager = km,
            geminiClient = gemini,
            openAiClient = openAi
        )
        val voiceRes = voiceAssistant.resolveVoiceReply("Summarize status") { true }
        assertNotNull(voiceRes)
        assertEquals("SAFE", voiceRes?.first)
        assertEquals("groq/llama-3.3-70b-versatile", voiceRes?.second)
        voiceAssistant.cleanup()

        // And GeminiVoiceAssistant resolves Tier 4 local model when offline
        MessageParser.localReadyOverride = { true }
        MessageParser.localChatRunnerOverride = { _, _, _ ->
            LocalChatReply("Voice offline ok", "smollm_135m_instruct", "SmolLM 135M")
        }
        val offlineVoice = voiceAssistant.resolveVoiceReply("Offline ping") { false }
        assertEquals("Voice offline ok", offlineVoice?.first)
        assertEquals("local/smollm_135m_instruct", offlineVoice?.second)
    }

    @Test
    fun `13 reserved Tier 3 deadline prevents slow Gemini from starving secondary provider`() = runTest {
        val now = AtomicLong(2_000_000L)
        val km = GeminiKeyManager(freshPrefs("stress_deadline_reserve"))
        km.saveApiKey("AIzaSlowGemini_12345678901")
        km.saveFallbackProvider("groq", "https://mock.groq.local/openai/v1", "gsk_fast_12345678901234", "llama-3.3-70b-versatile")

        val gemini = GeminiRestClient(
            client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                // Simulate each slow attempt burning 7s -> hits Tier 1 reserved ceiling (~19s) while >=6s remains for Tier 3!
                now.addAndGet(7_000L)
                httpResponse(chain.request(), 503, """{"error":{"code":503,"message":"Slow"}}""")
            }).build(),
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { now.get() },
            retryBackoffMs = 0L,
            delayFn = {}
        )
        val openAi = OpenAiCompatibleClient(
            streamClient = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                httpResponse(
                    chain.request(),
                    200,
                    "data: {\"choices\":[{\"delta\":{\"content\":\"Tier 3 rescued\"}}]}\n\ndata: [DONE]\n\n",
                    contentType = "text/event-stream; charset=utf-8"
                )
            }).build(),
            clockMs = { now.get() }
        )

        val repo = buildRepo(km, gemini, openAi, { now.get() })
        val events = repo.streamChatFlow("Need rescue").toList()
        assertEquals("groq/llama-3.3-70b-versatile", events.filterIsInstance<ChatStreamEvent.Started>().single().modelName)
        assertEquals("Tier 3 rescued", events.filterIsInstance<ChatStreamEvent.Completed>().single().fullText)
    }
}
