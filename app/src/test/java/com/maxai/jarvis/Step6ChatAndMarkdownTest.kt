package com.maxai.jarvis

import android.content.Context
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.sqlite.db.SupportSQLiteDatabase
import com.maxai.jarvis.data.db.AppDatabase
import com.maxai.jarvis.data.db.ChatDao
import com.maxai.jarvis.data.db.ChatSessionSummary
import com.maxai.jarvis.data.model.ChatMessageEntity
import com.maxai.jarvis.data.model.ChatSessionEntity
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.data.repository.ChatStreamEvent
import com.maxai.jarvis.data.repository.SystemRepository
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.overlay.MaxAiStatus
import com.maxai.jarvis.ui.components.CalloutKind
import com.maxai.jarvis.ui.components.MarkdownBlock
import com.maxai.jarvis.ui.components.buildInlineMarkdownString
import com.maxai.jarvis.ui.components.highlightCodeSyntax
import com.maxai.jarvis.ui.components.parseStreamingMarkdown
import com.maxai.jarvis.ui.theme.DarkMaxColors
import com.maxai.jarvis.ui.viewmodel.ChatRole
import com.maxai.jarvis.ui.viewmodel.ChatViewModel
import com.maxai.jarvis.ui.viewmodel.buildFollowUpSuggestions
import com.maxai.jarvis.ui.viewmodel.deriveSessionTitle
import com.maxai.jarvis.ui.viewmodel.stripMarkdownForSpeech
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.VoiceAssistantController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class Step6ChatAndMarkdownTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun migration6To7_createsChatSessionsTableIndexAndBackfillsFromMessages() {
        assertEquals(6, AppDatabase.MIGRATION_6_7.startVersion)
        assertEquals(7, AppDatabase.MIGRATION_6_7.endVersion)

        val executedSql = mutableListOf<String>()
        val dbProxy = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executedSql.add(args[0].toString())
            }
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        AppDatabase.MIGRATION_6_7.migrate(dbProxy)

        assertTrue(
            executedSql.any {
                it.contains("CREATE TABLE IF NOT EXISTS `chat_sessions`") &&
                    it.contains("`sessionId` TEXT NOT NULL") &&
                    it.contains("`title` TEXT NOT NULL") &&
                    it.contains("`createdAt` INTEGER NOT NULL") &&
                    it.contains("`updatedAt` INTEGER NOT NULL") &&
                    it.contains("`isPinned` INTEGER NOT NULL") &&
                    it.contains("PRIMARY KEY(`sessionId`)")
            }
        )
        assertTrue(
            executedSql.any {
                it.contains("CREATE INDEX IF NOT EXISTS `index_chat_sessions_isPinned_updatedAt` ON `chat_sessions` (`isPinned`, `updatedAt`)")
            }
        )
        assertTrue(
            executedSql.any {
                it.contains("INSERT OR IGNORE INTO `chat_sessions`") &&
                    it.contains("FROM `chat_messages`")
            }
        )
    }

    @Test
    fun parseStreamingMarkdown_supportsTablesMinimalSeparatorsTaskListsCalloutsAndNestedBullets() {
        val md = """
            | Feature | Status |
            | - | :---: |
            | Tables \| Escaped | Ready |
            
            - [ ] Add integration test
            - [x] Ship Room v7
            
            > [!TIP] Pro Tip
            > Pin important sessions in the drawer.
            
            - Outer item
              - Nested item
        """.trimIndent()

        val blocks = parseStreamingMarkdown(md)
        val table = blocks.filterIsInstance<MarkdownBlock.Table>().single()
        assertEquals(listOf("Feature", "Status"), table.headers)
        assertEquals(listOf("Tables | Escaped", "Ready"), table.rows.single())

        val tasks = blocks.filterIsInstance<MarkdownBlock.TaskItem>()
        assertEquals(2, tasks.size)
        assertFalse(tasks[0].checked)
        assertEquals("Add integration test", tasks[0].text)
        assertTrue(tasks[1].checked)

        val callout = blocks.filterIsInstance<MarkdownBlock.Callout>().single()
        assertEquals(CalloutKind.TIP, callout.kind)
        assertEquals("Pro Tip", callout.title)
        assertEquals("Pin important sessions in the drawer.", callout.text)

        val bullets = blocks.filterIsInstance<MarkdownBlock.BulletItem>()
        assertEquals(0, bullets[0].indentLevel)
        assertEquals(1, bullets[1].indentLevel)
    }

    @Test
    fun inlineMarkdown_handlesNestedBoldItalicCodeEscapesUnderscoresAndParenUrls() {
        val annotated = buildInlineMarkdownString(
            text = "**bold *italic***, **Use `**kwargs`**, _hello snake_case_, foo__bar__baz, __bolded__, \\*esc\\*, [Wiki](https://en.wikipedia.org/wiki/Kotlin_(programming_language))",
            colors = DarkMaxColors
        )

        assertTrue(annotated.text.contains("bold italic"))
        assertTrue(annotated.text.contains("Use **kwargs"))
        assertTrue(annotated.text.contains("hello snake_case"))
        assertTrue(annotated.text.contains("foo__bar__baz"))
        assertTrue(annotated.text.contains("bolded"))
        assertTrue(annotated.text.contains("*esc*"))

        val links = annotated.getLinkAnnotations(0, annotated.length)
        assertEquals(1, links.size)
        assertEquals(
            "https://en.wikipedia.org/wiki/Kotlin_(programming_language)",
            (links.first().item as LinkAnnotation.Url).url
        )

        // Ensure italic applies ONLY to *italic* and _hello snake_case_ (2 italic spans)
        val italicCount = annotated.spanStyles.count { it.item.fontStyle == FontStyle.Italic }
        assertEquals(2, italicCount)
    }

    @Test
    fun highlightCodeSyntax_appliesSemanticColorsForKotlinAndCaseInsensitiveSql() {
        val ktCode = """
            // Comment line
            val count: MyClass = 42
            val name = "Jarvis"
        """.trimIndent()
        val ktHighlighted = highlightCodeSyntax(code = ktCode, language = "kotlin", colors = DarkMaxColors)
        val ktColors = ktHighlighted.spanStyles.map { it.item.color }.toSet()
        assertTrue(DarkMaxColors.codeComment in ktColors)
        assertTrue(DarkMaxColors.codeKeyword in ktColors)
        assertTrue(DarkMaxColors.codeType in ktColors)
        assertTrue(DarkMaxColors.codeNumber in ktColors)
        assertTrue(DarkMaxColors.codeString in ktColors)

        val sqlHighlighted = highlightCodeSyntax(
            code = "select title from chat_sessions where isPinned = 1",
            language = "sql",
            colors = DarkMaxColors
        )
        assertTrue(sqlHighlighted.spanStyles.any { it.item.color == DarkMaxColors.codeKeyword })
    }

    @Test
    fun chatHelpers_deriveTitleStripMarkdownAndBuildContextualFollowUps() {
        assertEquals(
            "Explain structured concurrency cleanly",
            deriveSessionTitle("  # Explain   structured concurrency cleanly  ")
        )
        assertTrue(deriveSessionTitle("a ".repeat(40)).endsWith("..."))

        val speech = stripMarkdownForSpeech("# Heading\nHere is **bold** [link](https://example.com) and ```kt\nval x=1\n```")
        assertFalse(speech.contains("#"))
        assertFalse(speech.contains("**"))
        assertFalse(speech.contains("https://"))
        assertTrue(speech.contains("Code example."))

        val codeFollowUps = buildFollowUpSuggestions("Sure:\n```kotlin\nfun main() {}\n```")
        assertTrue(codeFollowUps.contains("Explain line by line"))
        assertTrue(codeFollowUps.contains("Add unit tests"))
    }

    @Test
    fun chatViewModel_supportsSessionSwitchPinRenameSearchEditRegenerateSpeakAndCleanDelete() = runTest {
        val dao = InMemoryChatDao()
        val aiRepository = mock(AiRepository::class.java)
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

        `when`(aiRepository.streamChatFlow("First prompt", emptyList())).thenReturn(
            flow {
                emit(ChatStreamEvent.Started("gemini-2.5-flash"))
                emit(ChatStreamEvent.Completed("First answer", "gemini-2.5-flash"))
            }
        )
        `when`(aiRepository.streamChatFlow("Edited prompt", emptyList())).thenReturn(
            flow {
                emit(ChatStreamEvent.Started("gemini-2.5-flash"))
                emit(ChatStreamEvent.Completed("Edited answer", "gemini-2.5-flash"))
            }
        )
        `when`(aiRepository.streamChatFlow("Second session prompt", emptyList())).thenReturn(
            flow {
                emit(ChatStreamEvent.Started("gemini-2.5-flash"))
                emit(ChatStreamEvent.Completed("Second session reply", "gemini-2.5-flash"))
            }
        )
        `when`(aiRepository.streamChatFlow("Slow stream", emptyList())).thenReturn(
            flow {
                emit(ChatStreamEvent.Started("gemini-2.5-flash"))
                emit(ChatStreamEvent.Chunk("Zombie partial text"))
                delay(5_000L)
                emit(ChatStreamEvent.Completed("Done", "gemini-2.5-flash"))
            }
        )

        val vm = ChatViewModel(
            context = context,
            chatDao = dao,
            aiRepository = aiRepository,
            systemRepository = systemRepository,
            geminiKeyManager = keyManager,
            preferenceManager = preferenceManager,
            voiceAssistantController = voiceController
        )
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        // 1. Send initial prompt in session A & verify session record creation
        vm.sendMessage("First prompt")
        advanceUntilIdle()
        val sessionA = vm.uiState.value.sessionId
        assertEquals(2, vm.uiState.value.messages.size)
        assertEquals("First prompt", vm.uiState.value.activeSessionTitle)

        // 2. Rename & pin session A cleanly even via DB lookup
        vm.renameSession(sessionA, "Architecture Notes")
        vm.togglePinSession(sessionA)
        advanceUntilIdle()
        assertEquals("Architecture Notes", vm.uiState.value.activeSessionTitle)
        assertTrue(vm.uiState.value.sessions.first { it.sessionId == sessionA }.isPinned)

        // 3. Edit & resend user message atomically
        val userKey = vm.uiState.value.messages.first { it.role == ChatRole.USER }.stableKey
        vm.editAndResendMessage(userKey, "Edited prompt")
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.messages.size)
        assertEquals("Edited prompt", vm.uiState.value.messages[0].content)
        assertEquals("Edited answer", vm.uiState.value.messages[1].content)

        // 4. Regenerate assistant response & verify TTS speak/stop delegation
        val assistantKey = vm.uiState.value.messages[1].stableKey
        vm.regenerateMessage(assistantKey)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.messages.size)

        vm.speakMessage("**Edited answer**")
        verify(voiceController).speakText("Edited answer")
        vm.stopSpeaking()
        verify(voiceController).stopSpeaking()

        // 5. Start second session & switch/search cleanly
        vm.startNewChat()
        advanceUntilIdle()
        vm.sendMessage("Second session prompt")
        advanceUntilIdle()
        val sessionB = vm.uiState.value.sessionId
        assertTrue(sessionA != sessionB)

        vm.setSessionSearchQuery("Architecture")
        advanceUntilIdle()
        assertEquals(listOf(sessionA), vm.uiState.value.sessions.map { it.sessionId })
        vm.setSessionSearchQuery("")
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.sessions.size)

        vm.switchSession(sessionA)
        advanceUntilIdle()
        assertEquals(sessionA, vm.uiState.value.sessionId)
        assertEquals("Edited prompt", vm.uiState.value.messages[0].content)

        // 6. Start a streaming session C and delete it mid-stream: no zombie fragments remain in Room!
        vm.startNewChat()
        advanceUntilIdle()
        vm.sendMessage("Slow stream")
        runCurrent()
        val sessionC = vm.uiState.value.sessionId
        vm.deleteSession(sessionC)
        advanceUntilIdle()
        assertFalse(dao.allMessageSessionIds().contains(sessionC))
        assertEquals(sessionA, vm.uiState.value.sessionId)

        // 7. Delete single message
        val toDeleteKey = vm.uiState.value.messages.last().stableKey
        vm.deleteMessage(toDeleteKey)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.messages.size)

        collectJob.cancel()
    }

    @Test
    fun chatViewModel_coalescesRapidTokenBurstAndPreservesBufferedPartialOnStop() = runTest {
        val dao = InMemoryChatDao()
        val aiRepository = mock(AiRepository::class.java)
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

        `when`(aiRepository.streamChatFlow("Stream burst test", emptyList())).thenReturn(
            flow {
                emit(ChatStreamEvent.Started("gemini-3.5-flash-lite"))
                emit(ChatStreamEvent.Chunk("Alpha "))
                emit(ChatStreamEvent.Chunk("Beta "))
                emit(ChatStreamEvent.Chunk("Gamma"))
                delay(500)
                emit(ChatStreamEvent.Completed("Alpha Beta Gamma Tail", "gemini-3.5-flash-lite"))
            }
        )

        val vm = ChatViewModel(
            context = context,
            chatDao = dao,
            aiRepository = aiRepository,
            systemRepository = systemRepository,
            geminiKeyManager = keyManager,
            preferenceManager = preferenceManager,
            voiceAssistantController = voiceController
        )
        val collectJob = launch { vm.uiState.collect {} }

        vm.sendMessage("Stream burst test")
        runCurrent()
        // Advance past immediate 0ms + 32ms coalescing flush but before 500ms completion
        testScheduler.advanceTimeBy(40)
        runCurrent()

        val partialBeforeStop = vm.uiState.value.messages.lastOrNull { it.role == ChatRole.ASSISTANT }?.content
        assertEquals("Alpha Beta Gamma", partialBeforeStop)

        vm.stopGeneration(persistPartial = true)
        advanceUntilIdle()

        val finalized = vm.uiState.value.messages.lastOrNull { it.role == ChatRole.ASSISTANT }
        assertFalse(vm.uiState.value.isGenerating)
        assertFalse(finalized?.isStreaming == true)
        assertEquals("Alpha Beta Gamma", finalized?.content)

        collectJob.cancel()
    }

    private class InMemoryChatDao : ChatDao {
        private val items = MutableStateFlow<List<ChatMessageEntity>>(emptyList())
        private val sessions = MutableStateFlow<List<ChatSessionEntity>>(emptyList())

        fun allMessageSessionIds(): Set<String> = items.value.map { it.sessionId }.toSet()

        override fun observeMessagesForSession(sessionId: String): Flow<List<ChatMessageEntity>> {
            return items.map { list -> list.filter { it.sessionId == sessionId } }
        }

        override fun observeSessionSummaries(): Flow<List<ChatSessionSummary>> {
            return combine(sessions, items) { sessionList, msgList ->
                sessionList
                    .sortedWith(
                        compareByDescending<ChatSessionEntity> { it.isPinned }
                            .thenByDescending { it.updatedAt }
                    )
                    .map { s ->
                        val msgs = msgList.filter { it.sessionId == s.sessionId }
                        ChatSessionSummary(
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
            return combine(sessions, items) { sessionList, msgList ->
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
            return sessions.value
                .sortedWith(
                    compareByDescending<ChatSessionEntity> { it.isPinned }
                        .thenByDescending { it.updatedAt }
                )
                .firstOrNull()
                ?.sessionId
                ?: items.value.lastOrNull()?.sessionId
        }

        override suspend fun getSession(sessionId: String): ChatSessionEntity? {
            return sessions.value.firstOrNull { it.sessionId == sessionId }
        }

        override suspend fun upsertSession(session: ChatSessionEntity) {
            val mutable = sessions.value.toMutableList()
            val idx = mutable.indexOfFirst { it.sessionId == session.sessionId }
            if (idx >= 0) mutable[idx] = session else mutable.add(session)
            sessions.value = mutable
        }

        override suspend fun insertSessionIfAbsent(session: ChatSessionEntity): Long {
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
