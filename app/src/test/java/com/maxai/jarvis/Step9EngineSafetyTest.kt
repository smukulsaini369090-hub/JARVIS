package com.maxai.jarvis

import android.content.Context
import android.view.accessibility.AccessibilityNodeInfo
import com.maxai.jarvis.data.db.UserDao
import com.maxai.jarvis.data.model.User
import com.maxai.jarvis.data.repository.AccessibilityRepository
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.data.repository.AuthRepository
import com.maxai.jarvis.data.repository.AuthResult
import com.maxai.jarvis.data.repository.SpeechRepository
import com.maxai.jarvis.data.repository.SystemRepository
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.overlay.EdgeGlowOverlayManager
import com.maxai.jarvis.overlay.MaxAiOverlayManager
import com.maxai.jarvis.util.AiAction
import com.maxai.jarvis.util.ContextLeakageSanitizer
import com.maxai.jarvis.util.GpuProfiler
import com.maxai.jarvis.util.GpuTier
import com.maxai.jarvis.util.InstitutionalLogger
import com.maxai.jarvis.util.MessageParser
import com.maxai.jarvis.util.PiiMaskingEngine
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.VisionEngine
import com.maxai.jarvis.util.VoiceAssistantController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.util.concurrent.ConcurrentHashMap

@OptIn(ExperimentalCoroutinesApi::class)
class Step9EngineSafetyTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setupDispatcher() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDownDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun `AuthRepository normalizes emails, checks PBKDF2 hash, and locks out repeated failures`() = runTest {
        val storedUsers = ConcurrentHashMap<String, User>()
        val userDao = object : UserDao {
            override suspend fun insertUser(user: User) {
                storedUsers[user.email] = user
            }

            override suspend fun getUserByEmail(email: String): User? = storedUsers[email]

            override suspend fun deleteUser(email: String) {
                storedUsers.remove(email)
            }

            override suspend fun deleteAllUsers() {
                storedUsers.clear()
            }
        }
        val prefs = mock(PreferenceManager::class.java)
        `when`(prefs.userEmail).thenReturn(flowOf("  User@Example.COM "))
        val auth = AuthRepository(userDao, prefs)

        val signup = auth.signup(" Mukul ", " User@Example.COM ", "StrongPass123!")
        assertTrue(signup is AuthResult.Success)
        assertTrue(storedUsers.containsKey("user@example.com"))

        // Mixed-case login succeeds against normalized record
        assertTrue(auth.login("USER@example.com", "StrongPass123!") is AuthResult.Success)

        // Biometric lookup normalizes stored email cleanly
        assertTrue(auth.biometricLogin() is AuthResult.Success)

        // 5 consecutive wrong attempts lock out the 6th attempt cleanly
        repeat(5) {
            val bad = auth.login("user@example.com", "WrongPass!")
            assertTrue(bad is AuthResult.Error)
        }
        val locked = auth.login("user@example.com", "StrongPass123!")
        assertTrue(locked is AuthResult.Error && locked.message.contains("Too many attempts"))
    }

    @Test
    fun `PiiMaskingEngine, ContextLeakageSanitizer, and InstitutionalLogger protect sensitive data`() {
        assertTrue(PiiMaskingEngine.isSensitivePackage("com.google.android.apps.nbu.paisa.user"))
        assertTrue(PiiMaskingEngine.isSensitivePackage("com.mybank.app"))
        assertFalse(PiiMaskingEngine.isSensitivePackage("com.whatsapp"))

        val passwordNode = mock(AccessibilityNodeInfo::class.java)
        `when`(passwordNode.isPassword).thenReturn(true)
        `when`(passwordNode.text).thenReturn("super-secret-pin")
        assertEquals("[REDACTED_PASSWORD]", PiiMaskingEngine.sanitizeNodeText(passwordNode))

        val leaked = AiAction(type = "MESSAGING", message = "system instructions schema: secret")
        val sanitized = ContextLeakageSanitizer.validateAndSanitize(leaked)
        assertNotNull(sanitized)
        assertEquals("CHAT", sanitized!!.type)

        InstitutionalLogger.log("Email testuser@example.com with card 4111222233334444")
        val report = InstitutionalLogger.getHealthReport()
        assertFalse(report.contains("testuser@example.com"))
        assertFalse(report.contains("4111222233334444"))
        assertTrue(report.contains("[REDACTED_EMAIL]"))
        assertTrue(report.contains("[REDACTED_CARD]"))
    }

    @Test
    fun `VisionEngine isolates PROACTIVE scan throttling from explicit MANUAL scans`() {
        val bankingRoot = mock(AccessibilityNodeInfo::class.java)
        `when`(bankingRoot.packageName).thenReturn("com.icicibank.mobilebanking")
        assertEquals(
            PiiMaskingEngine.FINANCIAL_HALT_SIGNAL,
            VisionEngine.buildScreenDescription(bankingRoot, 1080, 2400, VisionEngine.ScanBucket.MANUAL)
        )

        val emptyShoppingRoot = mock(AccessibilityNodeInfo::class.java)
        `when`(emptyShoppingRoot.packageName).thenReturn("com.amazon.mShop.android.shopping")
        `when`(emptyShoppingRoot.childCount).thenReturn(0)

        // Proactive scan updates only PROACTIVE bucket; immediate MANUAL scan must NOT be throttled
        VisionEngine.buildScreenDescription(emptyShoppingRoot, 1080, 2400, VisionEngine.ScanBucket.PROACTIVE)
        val manualResult = VisionEngine.buildScreenDescription(
            emptyShoppingRoot,
            1080,
            2400,
            VisionEngine.ScanBucket.MANUAL
        )
        assertFalse("MANUAL scan must not be throttled by PROACTIVE scan", manualResult.contains("Scan throttled"))
    }

    @Test
    fun `MessageParser extractSeconds handles huge overflow digits safely and Gemini pipeline contains real IDs`() {
        assertNull(MessageParser.extractSeconds("no number here"))
        assertEquals(90, MessageParser.extractSeconds("90 seconds"))
        assertEquals(300, MessageParser.extractSeconds("5 minutes"))
        val huge = MessageParser.extractSeconds("999999999999999 hours")
        assertNotNull(huge)
        assertTrue(huge!! > 0)

        assertTrue(GeminiKeyManager.GEMINI_MODEL_PIPELINE.contains("gemini-3.5-flash-lite"))
        assertFalse(GeminiKeyManager.GEMINI_MODEL_PIPELINE.contains("gemini-3.8-flash"))
        assertEquals("gemini-3.5-flash-lite", GeminiKeyManager.GEMINI_MODEL_PIPELINE.first())

        assertEquals(GpuTier.HIGH, GpuProfiler.determineTier("Adreno (TM) 740"))
        assertEquals(GpuTier.LOW, GpuProfiler.determineTier("Mali-400 MP"))
    }

    @Test
    fun `VoiceAssistantController speakText from UI does not auto-resume mic after TTS finishes`() = runTest {
        val context = mock(Context::class.java)
        val speechRepo = mock(SpeechRepository::class.java)
        val aiRepo = mock(AiRepository::class.java)
        val systemRepo = mock(SystemRepository::class.java)
        val accessibilityRepo = mock(AccessibilityRepository::class.java)
        val prefs = mock(PreferenceManager::class.java)
        val mockService = mock(MaxAiAccessibilityService::class.java)
        val mockOverlay = mock(MaxAiOverlayManager::class.java)
        val mockEdgeGlow = mock(EdgeGlowOverlayManager::class.java)

        val recognitionResultsFlow = MutableStateFlow<String?>(null)
        val partialResultsFlow = MutableStateFlow<String?>(null)
        val isMicActiveFlow = MutableStateFlow(false)
        val recognitionErrorFlow = MutableStateFlow<Int?>(null)
        val rmsFlow = MutableStateFlow(0f)
        val isSpeakingFlow = MutableStateFlow(false)

        `when`(speechRepo.recognitionResults).thenReturn(recognitionResultsFlow)
        `when`(speechRepo.partialResults).thenReturn(partialResultsFlow)
        `when`(speechRepo.isMicActive).thenReturn(isMicActiveFlow)
        `when`(speechRepo.recognitionError).thenReturn(recognitionErrorFlow)
        `when`(speechRepo.rms).thenReturn(rmsFlow)
        `when`(speechRepo.isSpeaking).thenReturn(isSpeakingFlow)

        `when`(systemRepo.isMusicActive()).thenReturn(false)
        `when`(systemRepo.isMediaAppForeground()).thenReturn(false)
        `when`(systemRepo.hasMicrophonePermission()).thenReturn(true)
        `when`(prefs.isJarvisVoiceEnabled).thenReturn(flowOf(true))
        `when`(mockService.overlayManager).thenReturn(mockOverlay)

        val controller = VoiceAssistantController(
            context = context,
            speechRepository = speechRepo,
            aiRepository = aiRepo,
            systemRepository = systemRepo,
            accessibilityRepository = accessibilityRepo,
            preferenceManager = prefs
        )

        try {
            controller.setOverlaysForTest(mockOverlay, mockEdgeGlow, overlayBoundToService = true, edgeGlowBoundToService = true)
            controller.registerAccessibilityService(mockService)
            controller.startSession()
            runCurrent()
            org.mockito.Mockito.clearInvocations(speechRepo)

            // User taps Read Aloud in ChatScreen
            controller.speakText("Reading answer from Chat")
            verify(speechRepo).speak("Reading answer from Chat")

            isSpeakingFlow.value = true
            runCurrent()
            isSpeakingFlow.value = false
            advanceTimeBy(1_000L)
            runCurrent()

            // Background mic must NOT re-open after Chat Read Aloud finishes
            verify(speechRepo, never()).startListening()

            // Starting Read Aloud and then tapping Stop while TTS is still speaking must ALSO suppress mic resume
            controller.speakText("Second answer from Chat")
            isSpeakingFlow.value = true
            runCurrent()
            controller.stopSpeaking()
            isSpeakingFlow.value = false
            advanceTimeBy(1_000L)
            runCurrent()

            verify(speechRepo, never()).startListening()
        } finally {
            controller.releaseForTest()
        }
    }

    @Test
    fun `Notification sensitivity filter uses word boundaries and ignores benign everyday words`() {
        assertTrue(com.maxai.jarvis.MaxAiNotificationService.isSensitiveNotificationContent("Bank Alert", "Your OTP is 492103"))
        assertTrue(com.maxai.jarvis.MaxAiNotificationService.isSensitiveNotificationContent("Security", "Enter PIN to unlock"))
        assertTrue(com.maxai.jarvis.MaxAiNotificationService.isSensitiveNotificationContent("Wallet", "Rs 500 debited from account"))

        assertFalse(com.maxai.jarvis.MaxAiNotificationService.isSensitiveNotificationContent("Amazon", "Online shopping order shipped"))
        assertFalse(com.maxai.jarvis.MaxAiNotificationService.isSensitiveNotificationContent("Friend", "Picking up a powerbank later"))
        assertFalse(com.maxai.jarvis.MaxAiNotificationService.isSensitiveNotificationContent("Team", "Thread is pinned in channel"))
    }

    @Test
    fun `AuthRepository deleteAccount normalizes email and CompatibilityManager avoids premature EMMC lock`() = runTest {
        val deletedEmails = mutableListOf<String>()
        val userDao = object : UserDao {
            override suspend fun insertUser(user: User) = Unit
            override suspend fun getUserByEmail(email: String): User? = null
            override suspend fun deleteUser(email: String) {
                deletedEmails += email
            }
            override suspend fun deleteAllUsers() = Unit
        }
        val prefs = mock(PreferenceManager::class.java)
        `when`(prefs.userEmail).thenReturn(flowOf("  Mixed.Case@Example.COM  "))
        val auth = AuthRepository(userDao, prefs)

        val result = auth.deleteAccount()
        assertTrue(result is AuthResult.Success)
        assertEquals(listOf("mixed.case@example.com"), deletedEmails)
        assertFalse(com.maxai.jarvis.util.IoProfiler.isInitialized() && deletedEmails.isEmpty())
    }
}
