package com.maxai.jarvis

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.maxai.jarvis.data.db.ChatDao
import com.maxai.jarvis.data.db.ChatSessionSummary
import com.maxai.jarvis.data.db.CustomActionDao
import com.maxai.jarvis.data.db.UserDao
import com.maxai.jarvis.data.model.ChatMessageEntity
import com.maxai.jarvis.data.model.ChatSessionEntity
import com.maxai.jarvis.data.model.CustomAction
import com.maxai.jarvis.data.model.User
import com.maxai.jarvis.data.repository.AccessibilityRepository
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.data.repository.AuthRepository
import com.maxai.jarvis.data.repository.AuthResult
import com.maxai.jarvis.data.repository.ChatStreamEvent
import com.maxai.jarvis.data.repository.CustomActionRepository
import com.maxai.jarvis.data.repository.SpeechRepository
import com.maxai.jarvis.data.repository.SystemRepository
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.ui.ChatScreen
import com.maxai.jarvis.ui.CommandsLibraryScreen
import com.maxai.jarvis.ui.DisclosureScreen
import com.maxai.jarvis.ui.GeminiPingResult
import com.maxai.jarvis.ui.GeminiSetupScreen
import com.maxai.jarvis.ui.SignupScreen
import com.maxai.jarvis.ui.theme.MAXAITheme
import com.maxai.jarvis.ui.viewmodel.ChatViewModel
import com.maxai.jarvis.ui.viewmodel.CustomCommandsViewModel
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.VoiceAssistantController
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.ConcurrentHashMap

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w412dp-h915dp-xxhdpi")
class EndUserFlowRobolectricComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private class InMemorySharedPreferences : SharedPreferences {
        private val map = ConcurrentHashMap<String, Any>()
        override fun getAll(): MutableMap<String, *> = map.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        override fun getInt(key: String?, defValue: Int): Int = map[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = map[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = map[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = map.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private var clearRequested = false
            private val updates = ConcurrentHashMap<String, Any>()
            private val removals = mutableSetOf<String>()

            override fun putString(key: String?, value: String?) = apply {
                if (key != null) {
                    if (value == null) removals.add(key) else updates[key] = value
                }
            }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = this
            override fun putInt(key: String?, value: Int) = apply { if (key != null) updates[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) updates[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) updates[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) updates[key] = value }
            override fun remove(key: String?) = apply { if (key != null) removals.add(key) }
            override fun clear() = apply { clearRequested = true }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                if (clearRequested) map.clear()
                removals.forEach { map.remove(it) }
                map.putAll(updates)
            }
        }
    }

    private class InMemoryChatDao : ChatDao {
        private val sessions = MutableStateFlow<List<ChatSessionEntity>>(emptyList())
        private val messages = MutableStateFlow<List<ChatMessageEntity>>(emptyList())
        private var nextId = 1L

        override fun observeMessagesForSession(sessionId: String): Flow<List<ChatMessageEntity>> =
            messages.map { list -> list.filter { it.sessionId == sessionId }.sortedBy { it.timestamp } }

        override fun observeSessionSummaries(): Flow<List<ChatSessionSummary>> =
            sessions.map { sessList ->
                val allMsgs = messages.value
                sessList.map { s ->
                    val sMsgs = allMsgs.filter { it.sessionId == s.sessionId }
                    ChatSessionSummary(
                        sessionId = s.sessionId,
                        title = s.title,
                        createdAt = s.createdAt,
                        updatedAt = s.updatedAt,
                        isPinned = s.isPinned,
                        messageCount = sMsgs.size,
                        lastPreview = sMsgs.lastOrNull()?.content?.take(96)
                    )
                }
            }

        override fun observeMatchingSessionIds(query: String): Flow<List<String>> =
            sessions.map { it.map { s -> s.sessionId } }

        override suspend fun getLatestSessionId(): String? = sessions.value.firstOrNull()?.sessionId
        override suspend fun getSession(sessionId: String): ChatSessionEntity? =
            sessions.value.firstOrNull { it.sessionId == sessionId }

        override suspend fun upsertSession(session: ChatSessionEntity) {
            sessions.value = sessions.value.filterNot { it.sessionId == session.sessionId } + session
        }

        override suspend fun insertSessionIfAbsent(session: ChatSessionEntity): Long {
            if (sessions.value.any { it.sessionId == session.sessionId }) return -1L
            sessions.value = sessions.value + session
            return 1L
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
            val id = nextId++
            val saved = if (message.id == 0L) message.copy(id = id) else message
            messages.value = messages.value.filterNot { it.stableKey == saved.stableKey } + saved
            return saved.id
        }

        override suspend fun getByStableKey(stableKey: String): ChatMessageEntity? =
            messages.value.firstOrNull { it.stableKey == stableKey }

        override suspend fun deleteByStableKey(stableKey: String) {
            messages.value = messages.value.filterNot { it.stableKey == stableKey }
        }

        override suspend fun clearSession(sessionId: String) {
            messages.value = messages.value.filterNot { it.sessionId == sessionId }
        }

        override suspend fun deleteSessionRecord(sessionId: String) {
            sessions.value = sessions.value.filterNot { it.sessionId == sessionId }
        }

        override suspend fun clearAllSessions() {
            sessions.value = emptyList()
        }

        override suspend fun clearAllMessages() {
            messages.value = emptyList()
        }
    }

    @Test
    fun onboardingFlow_disclosureAndSignupValidation_reachesMainDashboard() {
        val storedUsers = ConcurrentHashMap<String, User>()
        val userDao = object : UserDao {
            override suspend fun insertUser(user: User) { storedUsers[user.email] = user }
            override suspend fun getUserByEmail(email: String): User? = storedUsers[email]
            override suspend fun deleteUser(email: String) { storedUsers.remove(email) }
            override suspend fun deleteAllUsers() { storedUsers.clear() }
        }
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferenceManager(appContext, InMemorySharedPreferences())
        val authRepo = AuthRepository(userDao, prefs)

        composeRule.setContent {
            val uiScope = rememberCoroutineScope()
            var disclosureAccepted by remember { mutableStateOf(false) }
            var loggedIn by remember { mutableStateOf(false) }
            var errorMsg by remember { mutableStateOf<String?>(null) }

            MAXAITheme {
                when {
                    !disclosureAccepted -> DisclosureScreen(
                        onAgree = { disclosureAccepted = true },
                        onExit = {}
                    )
                    !loggedIn -> SignupScreen(
                        errorMessage = errorMsg,
                        onSignupSuccess = { name, email, pass ->
                            uiScope.launch {
                                val res = authRepo.signup(name, email, pass)
                                if (res is AuthResult.Success) {
                                    loggedIn = true
                                } else if (res is AuthResult.Error) {
                                    errorMsg = res.message
                                }
                            }
                        },
                        onNavigateToLogin = {}
                    )
                    else -> Text("MAX AI Dashboard Ready")
                }
            }
        }

        composeRule.onNodeWithText("Prominent Disclosure").assertIsDisplayed()
        composeRule.onNodeWithText("Agree & Continue").performClick()

        composeRule.onNodeWithText("Create Account").assertIsDisplayed()
        composeRule.onNodeWithText("Full Name").performTextInput("Mukul EndUser")
        composeRule.onNodeWithText("Email Address").performTextInput("EndUser@Example.COM")
        composeRule.onNode(hasText("Password") and !hasText("Confirm")).performTextInput("weak")
        composeRule.onNodeWithText("Password must be at least 8 characters").assertIsDisplayed()

        composeRule.onNode(hasText("Password") and !hasText("Confirm")).performTextClearance()
        composeRule.onNode(hasText("Password") and !hasText("Confirm")).performTextInput("StrongPass123!")
        composeRule.onNodeWithText("Confirm Password").performScrollTo().performTextInput("StrongPass123!")
        composeRule.onNode(hasText("Sign Up") and hasClickAction()).performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("MAX AI Dashboard Ready").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("MAX AI Dashboard Ready").assertIsDisplayed()
        assertTrue(storedUsers.containsKey("enduser@example.com"))
    }

    @Test
    fun settingsByokFlow_entersValidatesEncryptsAndReactsImmediately() {
        val keyManager = GeminiKeyManager(InMemorySharedPreferences())

        composeRule.setContent {
            val isConfigured by keyManager.hasValidKeyFlow.collectAsStateWithLifecycle()
            MAXAITheme {
                Text(if (isConfigured) "Readiness: BYOK Configured" else "Readiness: BYOK Missing")
                GeminiSetupScreen(
                    keyManager = keyManager,
                    onBack = {},
                    verifyPipeline = { _, _ ->
                        GeminiPingResult.Verified(
                            modelName = "gemini-2.5-flash",
                            discoveredModels = listOf("gemini-2.5-flash")
                        )
                    }
                )
            }
        }

        composeRule.onNodeWithText("Readiness: BYOK Missing").assertIsDisplayed()

        composeRule.onNodeWithText("Paste Gemini API Key").performScrollTo().performTextInput("short-key")
        composeRule.onNodeWithText("Verify & Save Key").performScrollTo().performClick()
        composeRule.onNodeWithText("API key appears too short", substring = true).assertIsDisplayed()
        assertFalse(keyManager.hasValidKey())

        composeRule.onNodeWithText("Paste Gemini API Key").performTextClearance()
        composeRule.onNodeWithText("Paste Gemini API Key").performTextInput("AIzaSyEndUserValidKey9876543210ABCDE")
        composeRule.onNodeWithContentDescription("Show API key").performClick()
        composeRule.onNodeWithText("Verify & Save Key").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Connected with gemini-2.5-flash. Encrypted on-device.")
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(keyManager.hasValidKey())
        assertTrue(keyManager.hasValidKeyFlow.value)
        composeRule.onNodeWithText("Readiness: BYOK Configured").assertIsDisplayed()
        composeRule.onNodeWithText("AIzaSy••••••••BCDE", substring = true).assertIsDisplayed()

        composeRule.onNodeWithText("Remove Personal Key").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) { !keyManager.hasValidKeyFlow.value }
        composeRule.onNodeWithText("Readiness: BYOK Missing").assertIsDisplayed()
    }

    @Test
    fun commandLibraryAndChatFlow_selectsExecutesDeviceCommandAndPreservesConversationalQa() {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        val keyManager = GeminiKeyManager(InMemorySharedPreferences())
        val customActionDao = object : CustomActionDao {
            override fun getAllCustomActions(): Flow<List<CustomAction>> = flowOf(emptyList())
            override suspend fun findActionByCommand(command: String): CustomAction? = null
            override suspend fun insertCustomAction(action: CustomAction) {}
            override suspend fun deleteCustomAction(action: CustomAction) {}
            override suspend fun deleteAllCustomActions() {}
        }
        val customCommandsVm = CustomCommandsViewModel(CustomActionRepository(customActionDao))

        val speechRepo = mock(SpeechRepository::class.java)
        `when`(speechRepo.isSpeaking).thenReturn(MutableStateFlow(false))
        `when`(speechRepo.partialResults).thenReturn(MutableStateFlow(null))
        `when`(speechRepo.recognitionResults).thenReturn(MutableStateFlow(null))
        `when`(speechRepo.isMicActive).thenReturn(MutableStateFlow(false))
        `when`(speechRepo.recognitionError).thenReturn(MutableStateFlow(null))
        `when`(speechRepo.rms).thenReturn(MutableStateFlow(0f))
        val aiRepo = mock(AiRepository::class.java)
        `when`(aiRepo.streamChatFlow("Explain SQLCipher", emptyList())).thenReturn(
            flowOf(
                ChatStreamEvent.Started("mock-gemini"),
                ChatStreamEvent.Completed("SQLCipher encrypts Room pages with AES-256.", "mock-gemini")
            )
        )
        val systemRepo = mock(SystemRepository::class.java)
        `when`(systemRepo.isMusicActive()).thenReturn(false)
        `when`(systemRepo.isMediaAppForeground()).thenReturn(false)
        `when`(systemRepo.hasMicrophonePermission()).thenReturn(true)
        `when`(systemRepo.hasOverlayPermission()).thenReturn(false)
        `when`(systemRepo.isAccessibilityEnabled()).thenReturn(false)
        `when`(systemRepo.hasNotificationAccess()).thenReturn(false)
        `when`(systemRepo.isIgnoringBatteryOptimizations()).thenReturn(true)
        val a11yRepo = mock(AccessibilityRepository::class.java)
        val prefs = mock(PreferenceManager::class.java)
        `when`(prefs.isWakeWordEnabled).thenReturn(flowOf(false))
        `when`(prefs.isReadinessChecklistDismissed).thenReturn(flowOf(true))

        val controller = VoiceAssistantController(
            context = appContext,
            speechRepository = speechRepo,
            aiRepository = aiRepo,
            systemRepository = systemRepo,
            accessibilityRepository = a11yRepo,
            preferenceManager = prefs
        )
        val chatVm = ChatViewModel(
            context = appContext,
            chatDao = InMemoryChatDao(),
            aiRepository = aiRepo,
            systemRepository = systemRepo,
            geminiKeyManager = keyManager,
            preferenceManager = prefs,
            voiceAssistantController = controller
        )

        composeRule.setContent {
            var showLibrary by remember { mutableStateOf(true) }
            var selectedDraft by remember { mutableStateOf<String?>(null) }

            MAXAITheme {
                if (showLibrary) {
                    CommandsLibraryScreen(
                        onBack = { showLibrary = false },
                        onCommandSelected = { prompt ->
                            selectedDraft = prompt
                            showLibrary = false
                        },
                        onCreateCustomCommand = {},
                        viewModel = customCommandsVm
                    )
                } else {
                    ChatScreen(
                        onBack = {},
                        onOpenCommandLibrary = { showLibrary = true },
                        onOpenGeminiSetup = {},
                        initialDraft = selectedDraft,
                        onInitialDraftConsumed = { selectedDraft = null },
                        viewModel = chatVm
                    )
                }
            }
        }

        composeRule.onNodeWithText("Device Controls").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Turn on Flashlight").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Turn on Flashlight").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("chat_screen").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("Turn on Flashlight").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Send message").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Executed Turn on Flashlight", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        verify(systemRepo).toggleFlashlight(true)

        runBlocking {
            assertNull(controller.executeDirectCommandFromChat("Explain SQLCipher"))
            val scrollOutcome = controller.executeDirectCommandFromChat("Scroll down to read more")
            assertTrue(scrollOutcome?.contains("Accessibility Service") == true)
        }
        assertFalse(controller.accessibilityRecoveryNotice.value.isNullOrBlank())
    }
}
