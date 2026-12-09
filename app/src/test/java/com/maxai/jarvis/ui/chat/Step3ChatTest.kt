package com.maxai.jarvis.ui.chat

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import com.maxai.jarvis.data.db.AppDatabase
import com.maxai.jarvis.data.db.ChatDao
import com.maxai.jarvis.data.db.KnowledgeDao
import com.maxai.jarvis.data.model.ChatMessageEntity
import com.maxai.jarvis.data.remote.GeminiQuotaExceededException
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.data.repository.ChatStreamEvent
import com.maxai.jarvis.data.repository.SystemRepository
import com.maxai.jarvis.data.repository.buildConversationalPrompt
import com.maxai.jarvis.data.repository.mapStreamFailureToMessage
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.overlay.MaxAiStatus
import com.maxai.jarvis.service.MaxWakeWordService
import com.maxai.jarvis.ui.components.MarkdownBlock
import com.maxai.jarvis.ui.components.buildInlineMarkdownString
import com.maxai.jarvis.ui.components.parseStreamingMarkdown
import com.maxai.jarvis.ui.theme.DarkMaxColors
import com.maxai.jarvis.ui.viewmodel.AssistantStage
import com.maxai.jarvis.ui.viewmodel.ChatMessageItem
import com.maxai.jarvis.ui.viewmodel.ChatRole
import com.maxai.jarvis.ui.viewmodel.ChatViewModel
import com.maxai.jarvis.ui.viewmodel.findRetryPrompt
import com.maxai.jarvis.ui.viewmodel.mergeChatMessages
import com.maxai.jarvis.ui.viewmodel.resolveAssistantStage
import com.maxai.jarvis.ui.viewmodel.resolveRetryPlan
import com.maxai.jarvis.util.ContextManager
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.SystemPromptRegistry
import com.maxai.jarvis.util.VoiceAssistantController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.io.IOException
import java.lang.reflect.Proxy

/**
 * Step 3 unit tests verifying:
 * 1. Non-destructive Room Migration(5, 6) DDL (all 8 columns + both indices)
 * 2. Streaming-tolerant Markdown parser and inline formatter (including `***bold italic***`)
 * 3. Stable-key message merge and ViewModel streaming/stop/retry/error/new-chat behavior
 * 4. AiRepository `streamChatFlow()` offline/empty/error behavior & prompt construction
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Step3ChatTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // -----------------------------------------------------------------------
    // 1. Non-destructive Migration(5, 6)
    // -----------------------------------------------------------------------

    @Test
    fun `MIGRATION_5_6 upgrades v5 to v6 creating exact chat_messages schema and indices non-destructively`() {
        val statements = mutableListOf<String>()
        val db = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty() && args[0] is String) {
                statements.add(args[0] as String)
            }
            null
        } as SupportSQLiteDatabase

        assertEquals(5, AppDatabase.MIGRATION_5_6.startVersion)
        assertEquals(6, AppDatabase.MIGRATION_5_6.endVersion)

        AppDatabase.MIGRATION_5_6.migrate(db)

        val createTable = statements.firstOrNull { it.contains("CREATE TABLE IF NOT EXISTS `chat_messages`") }
        assertNotNull(createTable)
        val ddl = createTable!!
        listOf(
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL",
            "`stableKey` TEXT NOT NULL",
            "`sessionId` TEXT NOT NULL",
            "`role` TEXT NOT NULL",
            "`content` TEXT NOT NULL",
            "`timestamp` INTEGER NOT NULL",
            "`modelUsed` TEXT",
            "`isError` INTEGER NOT NULL"
        ).forEach { expectedCol ->
            assertTrue("Missing column DDL: $expectedCol", ddl.contains(expectedCol))
        }
        assertTrue(statements.any { it.contains("CREATE INDEX IF NOT EXISTS `index_chat_messages_sessionId_timestamp` ON `chat_messages` (`sessionId`, `timestamp`)") })
        assertTrue(statements.any { it.contains("CREATE UNIQUE INDEX IF NOT EXISTS `index_chat_messages_stableKey` ON `chat_messages` (`stableKey`)") })
        assertFalse(statements.any { it.contains("DROP TABLE", ignoreCase = true) })
    }

    // -----------------------------------------------------------------------
    // 2. Streaming-tolerant Markdown parser & inline spans
    // -----------------------------------------------------------------------

    @Test
    fun `parseStreamingMarkdown renders unclosed trailing code fence cleanly during streaming`() {
        val partial = """
            Here is a Kotlin snippet:

            ```kotlin
            fun greet() {
                println("hello")
        """.trimIndent()

        val blocks = parseStreamingMarkdown(partial)
        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.Paragraph)
        val code = blocks[1] as MarkdownBlock.CodeBlock
        assertEquals("kotlin", code.language)
        assertFalse(code.isClosed)
        assertTrue(code.code.contains("fun greet()"))
        assertTrue(code.code.contains("    println(\"hello\")"))
    }

    @Test
    fun `parseStreamingMarkdown closes fenced block and supports nested backticks inside longer fence`() {
        val md = """
            # Title

            ````markdown
            ```kotlin
            val x = 1
            ```
            ````

            - Bullet one
            > Quoted text
            ---
            After divider
        """.trimIndent()

        val blocks = parseStreamingMarkdown(md)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals(1, (blocks[0] as MarkdownBlock.Heading).level)

        val code = blocks[1] as MarkdownBlock.CodeBlock
        assertEquals("markdown", code.language)
        assertTrue(code.isClosed)
        assertTrue(code.code.contains("```kotlin"))

        assertTrue(blocks[2] is MarkdownBlock.BulletItem)
        assertTrue(blocks[3] is MarkdownBlock.BlockQuote)
        assertTrue(blocks[4] is MarkdownBlock.Divider)
        assertTrue(blocks[5] is MarkdownBlock.Paragraph)
    }

    @Test
    fun `buildInlineMarkdownString handles bold-italic, inline code, and unfinished streaming delimiters`() {
        val annotated = buildInlineMarkdownString(
            "Hello ***both***, **world**, `code`, plus **unfinished",
            DarkMaxColors
        )
        assertEquals("Hello both, world, code, plus **unfinished", annotated.text)
    }

    // -----------------------------------------------------------------------
    // 3. Pure ChatViewModel merge / retry / stage / prompt helpers
    // -----------------------------------------------------------------------

    @Test
    fun `mergeChatMessages preserves identical stableKey from streaming to persisted without duplicates`() {
        val userKey = "u-1"
        val assistantKey = "a-1"
        val userEntity = ChatMessageEntity(
            id = 10L,
            stableKey = userKey,
            sessionId = "s-1",
            role = "user",
            content = "Explain Flow",
            timestamp = 100L
        )
        val assistantStreaming = ChatMessageItem(
            stableKey = assistantKey,
            role = ChatRole.ASSISTANT,
            content = "Partial token...",
            timestamp = 101L,
            modelUsed = "gemini-3.5-flash-lite",
            isStreaming = true
        )

        val duringStream = mergeChatMessages(
            persisted = listOf(userEntity),
            pending = mapOf(assistantKey to assistantStreaming)
        )
        assertEquals(listOf(userKey, assistantKey), duringStream.map { it.stableKey })
        assertTrue(duringStream[1].isStreaming)

        val assistantPersisted = ChatMessageEntity(
            id = 11L,
            stableKey = assistantKey,
            sessionId = "s-1",
            role = "assistant",
            content = "Partial token... Complete.",
            timestamp = 101L,
            modelUsed = "gemini-3.5-flash-lite"
        )
        val overlapStep = mergeChatMessages(
            persisted = listOf(userEntity, assistantPersisted),
            pending = mapOf(assistantKey to assistantStreaming.copy(content = "Partial token... Complete.", isStreaming = false))
        )
        assertEquals(2, overlapStep.size)
        assertEquals(listOf(userKey, assistantKey), overlapStep.map { it.stableKey })

        val afterEviction = mergeChatMessages(
            persisted = listOf(userEntity, assistantPersisted),
            pending = emptyMap()
        )
        assertEquals(2, afterEviction.size)
        assertEquals(listOf(userKey, assistantKey), afterEviction.map { it.stableKey })
        assertFalse(afterEviction[1].isStreaming)
        assertEquals("Partial token... Complete.", afterEviction[1].content)
    }

    @Test
    fun `resolveRetryPlan strips broken mid-stream partial output and error without duplicating history`() {
        val msgs = listOf(
            ChatMessageItem("u1", ChatRole.USER, "First prompt", 1L),
            ChatMessageItem("a1", ChatRole.ASSISTANT, "First answer", 2L),
            ChatMessageItem("u2", ChatRole.USER, "Second prompt", 3L),
            ChatMessageItem("a2-partial", ChatRole.ASSISTANT, "Half stream", 4L),
            ChatMessageItem("e2", ChatRole.ERROR, "Response interrupted", 5L, isError = true)
        )
        assertEquals("Second prompt", findRetryPrompt(msgs, "e2"))
        val plan = resolveRetryPlan(msgs, "e2")!!
        assertEquals("Second prompt", plan.prompt)
        assertEquals(listOf("USER" to "First prompt", "ASSISTANT" to "First answer"), plan.historyBeforePrompt)
        assertEquals(listOf("a2-partial", "e2"), plan.keysToRemove)
        assertEquals(4L, plan.anchorTimestamp)
        assertNull(findRetryPrompt(msgs, "missing"))
        assertNull(findRetryPrompt(msgs, "u1"))
    }

    @Test
    fun `resolveAssistantStage maps generating and voice status accurately`() {
        assertEquals(AssistantStage.STREAMING, resolveAssistantStage(true, MaxAiStatus.Idle))
        assertEquals(AssistantStage.STREAMING, resolveAssistantStage(true, MaxAiStatus.Listening()))
        assertEquals(AssistantStage.LISTENING, resolveAssistantStage(false, MaxAiStatus.Listening()))
        assertEquals(AssistantStage.LISTENING, resolveAssistantStage(false, MaxAiStatus.Dictating()))
        assertEquals(AssistantStage.PROCESSING, resolveAssistantStage(false, MaxAiStatus.Processing()))
        assertEquals(AssistantStage.PROCESSING, resolveAssistantStage(false, MaxAiStatus.Executing("Working")))
        assertEquals(AssistantStage.ERROR, resolveAssistantStage(false, MaxAiStatus.Error("Err")))
        assertEquals(AssistantStage.READY, resolveAssistantStage(false, MaxAiStatus.Idle))
    }

    @Test
    fun `buildConversationalPrompt limits history to last 8 turns and switches persona cleanly`() {
        val history = (1..12).map { idx ->
            (if (idx % 2 == 1) "user" else "assistant") to "Turn $idx"
        }
        val jarvisPrompt = buildConversationalPrompt("Current question", history, "city: Bengaluru", isJarvisPersona = true)
        assertTrue(jarvisPrompt.contains("JARVIS"))
        assertTrue(jarvisPrompt.contains("city: Bengaluru"))
        assertFalse(jarvisPrompt.contains("Turn 4"))
        assertTrue(jarvisPrompt.contains("Turn 5"))
        assertTrue(jarvisPrompt.contains("Current question"))
    }

    // -----------------------------------------------------------------------
    // 4. AiRepository streamChatFlow offline & error mapping tests
    // -----------------------------------------------------------------------

    @Test
    fun `AiRepository streamChatFlow handles blank prompt and missing key gracefully`() = runTest {
        val context = mock(Context::class.java)
        val keyManager = mock(GeminiKeyManager::class.java)
        val knowledgeDao = mock(KnowledgeDao::class.java)
        val preferenceManager = mock(PreferenceManager::class.java)
        val contextManager = mock(ContextManager::class.java)
        val promptRegistry = mock(SystemPromptRegistry::class.java)
        `when`(keyManager.getApiKey()).thenReturn(null)

        val repo = AiRepository(context, keyManager, knowledgeDao, preferenceManager, contextManager, promptRegistry)

        val blankEvents = repo.streamChatFlow("   ").toList()
        assertEquals(1, blankEvents.size)
        assertTrue(blankEvents[0] is ChatStreamEvent.Error)
        assertFalse((blankEvents[0] as ChatStreamEvent.Error).recoverable)

        val offlineEvents = repo.streamChatFlow("Explain SQLCipher").toList()
        assertEquals(1, offlineEvents.size)
        assertTrue(offlineEvents[0] is ChatStreamEvent.Error)
        assertTrue((offlineEvents[0] as ChatStreamEvent.Error).message.contains("Cloud Key setup"))
    }

    @Test
    fun `mapStreamFailureToMessage maps transport and quota errors without leaking raw exceptions`() {
        assertTrue(mapStreamFailureToMessage(IOException("ECONNREFUSED 10.0.0.1")).contains("Network connection unavailable"))
        assertTrue(mapStreamFailureToMessage(GeminiQuotaExceededException("429 quota details")).contains("quota limits"))
        assertFalse(mapStreamFailureToMessage(IOException("internal-socket-path")).contains("internal-socket-path"))
    }

    // -----------------------------------------------------------------------
    // 5. ChatViewModel streaming, stopGeneration, error & retry flows
    // -----------------------------------------------------------------------

    private fun createViewModelHarness(
        fakeDao: FakeChatDao,
        aiRepository: AiRepository
    ): ChatViewModel {
        val context = mock(Context::class.java)
        val systemRepository = mock(SystemRepository::class.java)
        val keyManager = mock(GeminiKeyManager::class.java)
        val preferenceManager = mock(PreferenceManager::class.java)
        val voiceController = mock(VoiceAssistantController::class.java)

        `when`(voiceController.status).thenReturn(MutableStateFlow<MaxAiStatus>(MaxAiStatus.Idle))
        `when`(voiceController.isSystemEdgeGlowActive).thenReturn(MutableStateFlow(false))
        `when`(voiceController.isSpeaking).thenReturn(MutableStateFlow(false))
        `when`(voiceController.partialRecognitionResult).thenReturn(MutableStateFlow(null))
        `when`(preferenceManager.isWakeWordEnabled).thenReturn(flowOf(false))
        `when`(keyManager.hasValidKey()).thenReturn(true)

        return ChatViewModel(
            context = context,
            chatDao = fakeDao,
            aiRepository = aiRepository,
            systemRepository = systemRepository,
            geminiKeyManager = keyManager,
            preferenceManager = preferenceManager,
            voiceAssistantController = voiceController
        )
    }

    @Test
    fun `ChatViewModel preserves stableKey through streaming completion and supports New Chat`() = runTest {
        val fakeDao = FakeChatDao()
        val aiRepository = mock(AiRepository::class.java)
        `when`(aiRepository.streamChatFlow("Hello Kotlin", emptyList())).thenReturn(
            flow {
                emit(ChatStreamEvent.Started("gemini-3.5-flash-lite"))
                emit(ChatStreamEvent.Chunk("Hello "))
                emit(ChatStreamEvent.Chunk("World"))
                emit(ChatStreamEvent.Completed("Hello World", "gemini-3.5-flash-lite"))
            }
        )

        val vm = createViewModelHarness(fakeDao, aiRepository)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val initialSession = vm.uiState.value.sessionId
        vm.sendMessage("Hello Kotlin")
        advanceUntilIdle()

        val finalMessages = vm.uiState.value.messages
        assertEquals(2, finalMessages.size)
        assertEquals(ChatRole.USER, finalMessages[0].role)
        assertEquals("Hello Kotlin", finalMessages[0].content)
        assertEquals(ChatRole.ASSISTANT, finalMessages[1].role)
        assertEquals("Hello World", finalMessages[1].content)
        assertFalse(finalMessages[1].isStreaming)
        assertEquals(2, fakeDao.snapshot().size)
        assertEquals(finalMessages[1].stableKey, fakeDao.snapshot()[1].stableKey)

        vm.startNewChat()
        advanceUntilIdle()
        assertNotEquals(initialSession, vm.uiState.value.sessionId)
        assertTrue(vm.uiState.value.messages.isEmpty())
        collectJob.cancel()
    }

    @Test
    fun `ChatViewModel stopGeneration preserves partial response cleanly`() = runTest {
        val fakeDao = FakeChatDao()
        val aiRepository = mock(AiRepository::class.java)
        `when`(aiRepository.streamChatFlow("Stream long", emptyList())).thenReturn(
            flow {
                emit(ChatStreamEvent.Started("gemini-3.5-flash-lite"))
                emit(ChatStreamEvent.Chunk("First part "))
                delay(5_000)
                emit(ChatStreamEvent.Chunk("Never reached"))
                emit(ChatStreamEvent.Completed("First part Never reached", "gemini-3.5-flash-lite"))
            }
        )

        val vm = createViewModelHarness(fakeDao, aiRepository)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.sendMessage("Stream long")
        runCurrent()
        advanceTimeBy(100)
        runCurrent()

        assertTrue(vm.uiState.value.isGenerating)
        vm.stopGeneration()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isGenerating)
        val messages = vm.uiState.value.messages
        assertEquals(2, messages.size)
        assertEquals("First part ", messages[1].content)
        assertFalse(messages[1].isStreaming)
        assertEquals(2, fakeDao.snapshot().size)
        collectJob.cancel()
    }

    @Test
    fun `ChatViewModel persists partial plus error and retryMessage replaces them cleanly`() = runTest {
        val fakeDao = FakeChatDao()
        val aiRepository = mock(AiRepository::class.java)
        `when`(aiRepository.streamChatFlow("Retry me", emptyList())).thenReturn(
            flow {
                emit(ChatStreamEvent.Started("gemini-3.5-flash-lite"))
                emit(ChatStreamEvent.Chunk("Partial"))
                emit(ChatStreamEvent.Error("Response interrupted while streaming.", recoverable = true))
            },
            flow {
                emit(ChatStreamEvent.Started("gemini-3.5-flash-lite"))
                emit(ChatStreamEvent.Chunk("Full recovered reply"))
                emit(ChatStreamEvent.Completed("Full recovered reply", "gemini-3.5-flash-lite"))
            }
        )

        val vm = createViewModelHarness(fakeDao, aiRepository)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.sendMessage("Retry me")
        advanceUntilIdle()

        val errored = vm.uiState.value.messages
        assertEquals(3, errored.size)
        assertEquals(ChatRole.USER, errored[0].role)
        assertEquals(ChatRole.ASSISTANT, errored[1].role)
        assertEquals("Partial", errored[1].content)
        assertEquals(ChatRole.ERROR, errored[2].role)

        vm.retryMessage(errored[2].stableKey)
        advanceUntilIdle()

        val recovered = vm.uiState.value.messages
        assertEquals(2, recovered.size)
        assertEquals(ChatRole.USER, recovered[0].role)
        assertEquals(ChatRole.ASSISTANT, recovered[1].role)
        assertEquals("Full recovered reply", recovered[1].content)
        assertFalse(recovered[1].isError)
        collectJob.cancel()
    }

    @Test
    fun `ChatViewModel toggleWakeWordService stop clears running state immediately while stop is in flight`() = runTest {
        val fakeDao = FakeChatDao()
        val aiRepository = mock(AiRepository::class.java)
        val context = mock(Context::class.java)
        val activityManager = mock(ActivityManager::class.java)
        val serviceComponent = mock(ComponentName::class.java)
        val runningInfo = ActivityManager.RunningServiceInfo().apply {
            service = serviceComponent
        }
        val systemRepository = mock(SystemRepository::class.java)
        val keyManager = mock(GeminiKeyManager::class.java)
        val preferenceManager = mock(PreferenceManager::class.java)
        val voiceController = mock(VoiceAssistantController::class.java)

        `when`(serviceComponent.className).thenReturn(MaxWakeWordService::class.java.name)
        @Suppress("DEPRECATION")
        `when`(activityManager.getRunningServices(Int.MAX_VALUE)).thenReturn(listOf(runningInfo))
        `when`(context.getSystemService(Context.ACTIVITY_SERVICE)).thenReturn(activityManager)
        val wakeEnabledFlow = MutableStateFlow(true)
        `when`(voiceController.status).thenReturn(MutableStateFlow<MaxAiStatus>(MaxAiStatus.Idle))
        `when`(voiceController.isSystemEdgeGlowActive).thenReturn(MutableStateFlow(false))
        `when`(voiceController.isSpeaking).thenReturn(MutableStateFlow(false))
        `when`(voiceController.partialRecognitionResult).thenReturn(MutableStateFlow(null))
        `when`(preferenceManager.isWakeWordEnabled).thenReturn(wakeEnabledFlow)
        doAnswer {
            wakeEnabledFlow.value = false
            Unit
        }.`when`(preferenceManager).setWakeWordEnabled(false)
        `when`(keyManager.hasValidKey()).thenReturn(true)

        val vm = ChatViewModel(
            context = context,
            chatDao = fakeDao,
            aiRepository = aiRepository,
            systemRepository = systemRepository,
            geminiKeyManager = keyManager,
            preferenceManager = preferenceManager,
            voiceAssistantController = voiceController
        )
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertTrue(vm.uiState.value.readiness.isWakeWordRunning)

        vm.toggleWakeWordService()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.readiness.isWakeWordRunning)
        assertFalse(vm.uiState.value.readiness.isWakeWordEnabled)
        collectJob.cancel()
    }

    @Test
    fun `ChatViewModel retry of older turn keeps mid-stream error anchored before newer turns`() = runTest {
        val fakeDao = FakeChatDao()
        val sessionId = "session-anchored-retry"
        fakeDao.upsertMessage(
            ChatMessageEntity(
                stableKey = "u1",
                sessionId = sessionId,
                role = "user",
                content = "Older prompt",
                timestamp = 1_000L
            )
        )
        fakeDao.upsertMessage(
            ChatMessageEntity(
                stableKey = "e1",
                sessionId = sessionId,
                role = "error",
                content = "Initial failure",
                timestamp = 1_001L,
                isError = true
            )
        )
        fakeDao.upsertMessage(
            ChatMessageEntity(
                stableKey = "u2",
                sessionId = sessionId,
                role = "user",
                content = "Newer question",
                timestamp = 5_000L
            )
        )
        fakeDao.upsertMessage(
            ChatMessageEntity(
                stableKey = "a2",
                sessionId = sessionId,
                role = "assistant",
                content = "Newer reply",
                timestamp = 5_005L
            )
        )

        val aiRepository = mock(AiRepository::class.java)
        `when`(aiRepository.streamChatFlow("Older prompt", emptyList())).thenReturn(
            flow {
                emit(ChatStreamEvent.Started("gemini-3.5-flash-lite"))
                emit(ChatStreamEvent.Chunk("Retried partial"))
                emit(ChatStreamEvent.Error("Second interruption", recoverable = true))
            }
        )

        val vm = createViewModelHarness(fakeDao, aiRepository)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.retryMessage("e1")
        advanceUntilIdle()

        val msgs = vm.uiState.value.messages
        assertEquals(5, msgs.size)
        assertEquals(listOf("u1"), listOf(msgs[0].stableKey))
        assertEquals(ChatRole.ASSISTANT, msgs[1].role)
        assertEquals("Retried partial", msgs[1].content)
        assertEquals(ChatRole.ERROR, msgs[2].role)
        assertEquals("Second interruption", msgs[2].content)
        assertEquals("u2", msgs[3].stableKey)
        assertEquals("a2", msgs[4].stableKey)
        collectJob.cancel()
    }

    @Test
    fun `ChatViewModel persistInterruptedStreamOnClear saves recoverable error when interrupted before first token`() = runTest {
        val fakeDao = FakeChatDao()
        val aiRepository = mock(AiRepository::class.java)
        `when`(aiRepository.streamChatFlow("Interrupted early", emptyList())).thenReturn(
            flow {
                emit(ChatStreamEvent.Started("gemini-3.5-flash-lite"))
                delay(10_000)
                emit(ChatStreamEvent.Completed("Late reply", "gemini-3.5-flash-lite"))
            }
        )

        val vm = createViewModelHarness(fakeDao, aiRepository)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.sendMessage("Interrupted early")
        runCurrent()

        vm.persistInterruptedStreamOnClear(this)
        advanceUntilIdle()

        val saved = fakeDao.snapshot()
        assertEquals(2, saved.size)
        assertEquals("user", saved[0].role)
        assertEquals("error", saved[1].role)
        assertTrue(saved[1].isError)
        assertTrue(saved[1].content.contains("Retry"))
        collectJob.cancel()
    }

    private class FakeChatDao : ChatDao {
        private val items = MutableStateFlow<List<ChatMessageEntity>>(emptyList())
        private val sessions = MutableStateFlow<List<com.maxai.jarvis.data.model.ChatSessionEntity>>(emptyList())

        fun snapshot(): List<ChatMessageEntity> = items.value

        override fun observeMessagesForSession(sessionId: String): Flow<List<ChatMessageEntity>> {
            return items.map { list -> list.filter { it.sessionId == sessionId } }
        }

        override fun observeSessionSummaries(): Flow<List<com.maxai.jarvis.data.db.ChatSessionSummary>> {
            return kotlinx.coroutines.flow.combine(sessions, items) { sessionList, msgList ->
                sessionList
                    .sortedWith(
                        compareByDescending<com.maxai.jarvis.data.model.ChatSessionEntity> { it.isPinned }
                            .thenByDescending { it.updatedAt }
                    )
                    .map { s ->
                        val msgs = msgList.filter { it.sessionId == s.sessionId }
                        com.maxai.jarvis.data.db.ChatSessionSummary(
                            sessionId = s.sessionId,
                            title = s.title,
                            createdAt = s.createdAt,
                            updatedAt = s.updatedAt,
                            isPinned = s.isPinned,
                            messageCount = msgs.size,
                            lastPreview = msgs.maxByOrNull { it.timestamp }?.content?.take(96)
                        )
                    }
            }
        }

        override fun observeMatchingSessionIds(query: String): Flow<List<String>> {
            return kotlinx.coroutines.flow.combine(sessions, items) { sessionList, msgList ->
                val q = query.trim().lowercase()
                if (q.isEmpty()) {
                    sessionList.map { it.sessionId }
                } else {
                    sessionList.filter { s ->
                        s.title.lowercase().contains(q) ||
                            msgList.any { m -> m.sessionId == s.sessionId && m.content.lowercase().contains(q) }
                    }.map { it.sessionId }
                }
            }
        }

        override suspend fun getLatestSessionId(): String? {
            val fromSession = sessions.value
                .sortedWith(
                    compareByDescending<com.maxai.jarvis.data.model.ChatSessionEntity> { it.isPinned }
                        .thenByDescending { it.updatedAt }
                )
                .firstOrNull()
                ?.sessionId
            return fromSession ?: items.value.lastOrNull()?.sessionId
        }

        override suspend fun getSession(sessionId: String): com.maxai.jarvis.data.model.ChatSessionEntity? {
            return sessions.value.firstOrNull { it.sessionId == sessionId }
        }

        override suspend fun upsertSession(session: com.maxai.jarvis.data.model.ChatSessionEntity) {
            val mutable = sessions.value.toMutableList()
            val idx = mutable.indexOfFirst { it.sessionId == session.sessionId }
            if (idx >= 0) mutable[idx] = session else mutable.add(session)
            sessions.value = mutable
        }

        override suspend fun insertSessionIfAbsent(session: com.maxai.jarvis.data.model.ChatSessionEntity): Long {
            val exists = sessions.value.any { it.sessionId == session.sessionId }
            return if (exists) {
                -1L
            } else {
                sessions.value = sessions.value + session
                1L
            }
        }

        override suspend fun renameSession(sessionId: String, title: String, updatedAt: Long) {
            sessions.value = sessions.value.map {
                if (it.sessionId == sessionId) it.copy(title = title, updatedAt = updatedAt) else it
            }
        }

        override suspend fun touchSession(sessionId: String, updatedAt: Long) {
            sessions.value = sessions.value.map {
                if (it.sessionId == sessionId) it.copy(updatedAt = updatedAt) else it
            }
        }

        override suspend fun setSessionPinned(sessionId: String, isPinned: Boolean) {
            sessions.value = sessions.value.map {
                if (it.sessionId == sessionId) it.copy(isPinned = isPinned) else it
            }
        }

        override suspend fun upsertMessage(message: ChatMessageEntity): Long {
            val mutable = items.value.toMutableList()
            val idx = mutable.indexOfFirst { it.stableKey == message.stableKey }
            if (idx >= 0) {
                mutable[idx] = message
            } else {
                mutable.add(message.copy(id = (mutable.size + 1).toLong()))
            }
            items.value = mutable
            return 1L
        }

        override suspend fun getByStableKey(stableKey: String): ChatMessageEntity? {
            return items.value.firstOrNull { it.stableKey == stableKey }
        }

        override suspend fun deleteByStableKey(stableKey: String) {
            items.value = items.value.filterNot { it.stableKey == stableKey }
        }

        override suspend fun clearSession(sessionId: String) {
            items.value = items.value.filterNot { it.sessionId == sessionId }
        }

        override suspend fun deleteSessionRecord(sessionId: String) {
            sessions.value = sessions.value.filterNot { it.sessionId == sessionId }
        }

        override suspend fun clearAllSessions() {
            sessions.value = emptyList()
        }

        override suspend fun clearAllMessages() {
            items.value = emptyList()
        }
    }
}
