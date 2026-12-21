package com.maxai.jarvis

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import android.os.Build
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import com.google.gson.JsonParser
import com.maxai.jarvis.data.db.DatabaseKeyProvider
import com.maxai.jarvis.data.repository.AccessibilityRepository
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.data.repository.SpeechRepository
import com.maxai.jarvis.data.repository.SystemRepository
import com.maxai.jarvis.di.StorageResetNoticeStore
import com.maxai.jarvis.di.createResilientEncryptedPrefs
import com.maxai.jarvis.di.isPermanentKeystoreInvalidation
import com.maxai.jarvis.overlay.MaxAiStatus
import com.maxai.jarvis.service.MaxWakeWordService
import com.maxai.jarvis.util.CallReceiver
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.VoiceAssistantController
import com.maxai.jarvis.util.WakeWordManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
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
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import javax.crypto.AEADBadTagException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Horizon1HardeningRegressionTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // --- D4: Storage Durability ---

    @Test
    fun `isPermanentKeystoreInvalidation matches permanent crypto errors only`() {
        assertTrue(isPermanentKeystoreInvalidation(KeyPermanentlyInvalidatedException("gone")))
        assertTrue(isPermanentKeystoreInvalidation(AEADBadTagException("bad tag")))
        assertTrue(
            isPermanentKeystoreInvalidation(
                GeneralSecurityException("decryption failed", AEADBadTagException("tag"))
            )
        )
        assertTrue(isPermanentKeystoreInvalidation(InvalidKeyException("Key permanently invalidated")))

        assertFalse(isPermanentKeystoreInvalidation(IOException("No space left on device")))
        assertFalse(isPermanentKeystoreInvalidation(GeneralSecurityException("Keystore temporarily busy")))
        assertFalse(isPermanentKeystoreInvalidation(InvalidKeyException("Algorithm unavailable")))

        // Deep chain beyond depth 8 stops cleanly
        var deep: Throwable = AEADBadTagException("deep")
        repeat(10) { deep = RuntimeException("wrap_$it", deep) }
        assertFalse(isPermanentKeystoreInvalidation(deep))

        // Cycle guard terminates cleanly
        val a = RuntimeException("a")
        val b = RuntimeException("b", a)
        a.initCause(b)
        assertFalse(isPermanentKeystoreInvalidation(a))
    }

    @Test
    fun `createResilientEncryptedPrefs preserves data on transient errors and resets only on permanent invalidation`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        StorageResetNoticeStore.clear(context)

        var deleted = false
        var corruptedCalled = false
        var transientCaught = false
        try {
            createResilientEncryptedPrefs(
                context = context,
                prefsName = "test_transient_sec",
                onCorrupted = { corruptedCalled = true },
                prefsFactory = { throw GeneralSecurityException("Keystore temporarily unavailable") },
                deletePrefs = { deleted = true; true }
            )
        } catch (_: GeneralSecurityException) {
            transientCaught = true
        }
        assertTrue(transientCaught)
        assertFalse(deleted)
        assertFalse(corruptedCalled)
        assertNull(StorageResetNoticeStore.readNotice(context))

        val events = mutableListOf<String>()
        val fakePrefs = mock(SharedPreferences::class.java)
        var attempts = 0
        val rebuilt = createResilientEncryptedPrefs(
            context = context,
            prefsName = "test_invalidated",
            onCorrupted = { events.add("onCorrupted") },
            prefsFactory = {
                attempts++
                if (attempts == 1) {
                    throw GeneralSecurityException("decryption failed", AEADBadTagException("bad tag"))
                }
                events.add("rebuilt")
                fakePrefs
            },
            deletePrefs = {
                events.add("deleted")
                true
            },
            onResetCompleted = {
                events.add("notice")
                StorageResetNoticeStore.recordReset(context, it)
            }
        )
        assertEquals(fakePrefs, rebuilt)
        assertEquals(listOf("deleted", "onCorrupted", "rebuilt", "notice"), events)
        assertNotNull(StorageResetNoticeStore.readNotice(context))

        StorageResetNoticeStore.clear(context)
        assertNull(StorageResetNoticeStore.readNotice(context))
    }

    @Test
    fun `DatabaseKeyProvider classifyRekeyFailure preserves DB on transient or unknown errors`() {
        assertEquals(
            DatabaseKeyProvider.RekeyFailureKind.TRANSIENT,
            DatabaseKeyProvider.classifyRekeyFailure(IOException("ENOSPC"))
        )
        assertEquals(
            DatabaseKeyProvider.RekeyFailureKind.TRANSIENT,
            DatabaseKeyProvider.classifyRekeyFailure(RuntimeException("database is locked"))
        )
        assertEquals(
            DatabaseKeyProvider.RekeyFailureKind.TRANSIENT,
            DatabaseKeyProvider.classifyRekeyFailure(IllegalStateException("unexpected oem hiccup"))
        )
        assertEquals(
            DatabaseKeyProvider.RekeyFailureKind.PERMANENT_UNREADABLE,
            DatabaseKeyProvider.classifyRekeyFailure(RuntimeException("file is not a database"))
        )
        assertEquals(
            DatabaseKeyProvider.RekeyFailureKind.PERMANENT_UNREADABLE,
            DatabaseKeyProvider.classifyRekeyFailure(AEADBadTagException("hmac"))
        )
    }

    // --- D2: Clipboard Privacy, UPI Safety & Gson entityCtx ---

    @Test
    fun `clipboard foreground sensitive gate blocks banking apps even without API 33 flag`() {
        assertTrue(shouldSkipClipboardRead("com.phonepe.app", isSensitiveClipFlag = false))
        assertTrue(shouldSkipClipboardRead("com.google.android.apps.nbu.paisa.user", isSensitiveClipFlag = false))
        assertTrue(shouldSkipClipboardRead("com.mybank.app", isSensitiveClipFlag = false))
        assertTrue(shouldSkipClipboardRead("com.example.notes", isSensitiveClipFlag = true))
        assertFalse(shouldSkipClipboardRead("com.example.notes", isSensitiveClipFlag = false))
    }

    @Test
    fun `shouldOfferSaveMemoryChip drops bare UPI handles while keeping real emails and addresses`() {
        assertFalse(VoiceAssistantController.shouldOfferSaveMemoryChip("mukul@okhdfcbank"))
        assertFalse(VoiceAssistantController.shouldOfferSaveMemoryChip("9876543210@ybl"))
        assertFalse(VoiceAssistantController.shouldOfferSaveMemoryChip("upi://pay?pa=user@okaxis&pn=Shop"))
        assertFalse(VoiceAssistantController.shouldOfferSaveMemoryChip("plain short note"))
        assertTrue(VoiceAssistantController.shouldOfferSaveMemoryChip("alice.dev@example.com"))
        assertTrue(VoiceAssistantController.shouldOfferSaveMemoryChip("Sector 15, Noida"))
    }

    @Test
    fun `clipboard TTL, placeholder expansion, and Gson entityCtx handle special chars safely`() {
        val t0 = 10_000L
        assertEquals("SecretNote", VoiceAssistantController.getFreshCopiedText("SecretNote", t0, t0 + 120_000L))
        assertNull(VoiceAssistantController.getFreshCopiedText("SecretNote", t0, t0 + 120_001L))
        assertNull(VoiceAssistantController.getFreshCopiedText("SecretNote", t0, t0 - 1L))

        val (expandedDollar, usedDollar) = VoiceAssistantController.expandClipboardCommand(
            "Save To Memory: ${VoiceAssistantController.CLIPBOARD_TEXT_PLACEHOLDER}",
            "Price is \$50\\USD"
        )
        assertTrue(usedDollar)
        assertEquals("Save To Memory: Price is \$50\\USD", expandedDollar)

        val (expiredRes, expiredFlag) = VoiceAssistantController.expandClipboardCommand(
            VoiceAssistantController.CMD_ANALYZE_CLIPBOARD,
            freshClipboard = null
        )
        assertTrue(expiredFlag)
        assertEquals("", expiredRes)

        val noRefJson = VoiceAssistantController.buildEntityContextJson(
            accessibilityEnabled = true,
            visualContext = "Line1\nLine2\t\"quoted\"\\path\u0007",
            prompt = "open spotify",
            freshClipboard = "Sensitive clipboard 4111222233334444"
        )
        val noRefObj = JsonParser.parseString(noRefJson).asJsonObject
        assertTrue(noRefObj.get("accessibilityEnabled").asBoolean)
        assertFalse(noRefObj.has("clipboard"))

        val refJson = VoiceAssistantController.buildEntityContextJson(
            accessibilityEnabled = false,
            visualContext = "Accessibility Disabled",
            prompt = "summarize copied text",
            freshClipboard = "Call 9876543210\\back\r\n\"quote\""
        )
        val refObj = JsonParser.parseString(refJson).asJsonObject
        assertTrue(refObj.has("clipboard"))
        assertFalse(refObj.get("clipboard").asString.contains("9876543210"))
    }

    @Test
    fun `handleClipboardChange emits symbolic chip placeholders and clearTransientClipboardState cancels dismiss job`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val speechRepo = mock(SpeechRepository::class.java)
        val aiRepo = mock(AiRepository::class.java)
        val systemRepo = mock(SystemRepository::class.java)
        val accessibilityRepo = mock(AccessibilityRepository::class.java)
        val prefs = mock(PreferenceManager::class.java)

        `when`(speechRepo.recognitionResults).thenReturn(MutableStateFlow(null))
        `when`(speechRepo.partialResults).thenReturn(MutableStateFlow(null))
        `when`(speechRepo.isMicActive).thenReturn(MutableStateFlow(false))
        `when`(speechRepo.recognitionError).thenReturn(MutableStateFlow(null))
        `when`(speechRepo.rms).thenReturn(MutableStateFlow(0f))
        `when`(speechRepo.isSpeaking).thenReturn(MutableStateFlow(false))
        `when`(systemRepo.isMusicActive()).thenReturn(false)
        `when`(systemRepo.isMediaAppForeground()).thenReturn(false)
        `when`(systemRepo.hasMicrophonePermission()).thenReturn(true)

        val controller = VoiceAssistantController(
            context = context,
            speechRepository = speechRepo,
            aiRepository = aiRepo,
            systemRepository = systemRepo,
            accessibilityRepository = accessibilityRepo,
            preferenceManager = prefs
        )
        try {
            controller.currentTimeMsProvider = { 5_000L }
            controller.startSession()
            // Flush nested startSession() -> startListening() and initial isSpeaking=false auto-resume.
            testScheduler.advanceTimeBy(600L)
            testScheduler.runCurrent()
            org.mockito.Mockito.clearInvocations(speechRepo)

            val sensitiveEmail = "private.person@example.com"
            controller.handleClipboardChange(sensitiveEmail)
            val status = controller.status.value as MaxAiStatus.Clipboard
            assertEquals("Text copied", status.snippet)
            assertTrue(status.actions.none { it.command.contains(sensitiveEmail) })
            assertTrue(status.actions.any { it.command == VoiceAssistantController.CMD_SAVE_MEMORY_CLIPBOARD })

            controller.clearTransientClipboardState()
            assertEquals(MaxAiStatus.Idle, controller.status.value)
            testScheduler.advanceTimeBy(11_000L)
            testScheduler.runCurrent()
            assertEquals(MaxAiStatus.Idle, controller.status.value)
            org.mockito.Mockito.verify(speechRepo, org.mockito.Mockito.never()).startListening()
        } finally {
            controller.releaseForTest()
            testScheduler.runCurrent()
        }
    }

    // --- D1: WakeWord Safety & Truthful Notification ---

    @Test
    fun `WakeWordManager parses strict JSON exact hey max and drops dead aliases`() {
        assertFalse(WakeWordManager.VOSK_GRAMMAR.contains("hey marks"))
        assertFalse(WakeWordManager.VOSK_GRAMMAR.contains("hey macs"))
        assertTrue(WakeWordManager.isWakeWordHypothesis("""{"text": "  Hey   Max "}""", isPartial = false))
        assertTrue(WakeWordManager.isWakeWordHypothesis("""{"partial": "hey max"}""", isPartial = true))
        assertFalse(WakeWordManager.isWakeWordHypothesis("hey max", isPartial = false))
        assertFalse(WakeWordManager.isWakeWordHypothesis("""{"text": "hey marks"}""", isPartial = false))
        assertFalse(WakeWordManager.isWakeWordHypothesis("""{"text": "hey macs"}""", isPartial = false))
        assertFalse(WakeWordManager.isWakeWordHypothesis("""{"text": "hey maxwell"}""", isPartial = false))
        assertFalse(WakeWordManager.isWakeWordHypothesis("""{"partial": "not hey max"}""", isPartial = true))
        assertFalse(WakeWordManager.isWakeWordHypothesis("""{"partial": "hey max"}""", isPartial = false))
        assertFalse(WakeWordManager.isWakeWordHypothesis("{bad json", isPartial = false))

        assertTrue(WakeWordManager.isAudioFocusAcquired(AudioManager.AUDIOFOCUS_REQUEST_GRANTED))
        assertTrue(WakeWordManager.isAudioFocusAcquired(AudioManager.AUDIOFOCUS_REQUEST_DELAYED))
        assertFalse(WakeWordManager.isAudioFocusAcquired(AudioManager.AUDIOFOCUS_REQUEST_FAILED))
    }

    @Test
    fun `MaxWakeWordService gates user pause, recovery timer, notification truth, and failure notice ID`() {
        assertNotEquals(
            MaxWakeWordService.FOREGROUND_NOTIFICATION_ID,
            MaxWakeWordService.FAILURE_NOTIFICATION_ID
        )
        assertFalse(
            MaxWakeWordService.shouldResumeFromCallMode(
                newAudioMode = AudioManager.MODE_NORMAL,
                isPausedByCall = true,
                isPausedByAssistant = false,
                startupFailed = false,
                isPausedByUser = true
            )
        )
        assertTrue(
            MaxWakeWordService.shouldAutoRecoverFromMissingMicOccupied(
                isPausedByAssistant = false,
                isPausedByCall = false,
                isPausedByUser = false,
                startupFailed = false
            )
        )
        assertFalse(
            MaxWakeWordService.shouldAutoRecoverFromMissingMicOccupied(
                isPausedByAssistant = false,
                isPausedByCall = false,
                isPausedByUser = true,
                startupFailed = false
            )
        )

        val (activeText, activeResume) = MaxWakeWordService.resolveNotificationState(
            isPausedByCall = false,
            isPausedByUser = false
        )
        assertEquals(MaxWakeWordService.ACTIVE_NOTIFICATION_TEXT, activeText)
        assertFalse(activeResume)

        val (userText, userResume) = MaxWakeWordService.resolveNotificationState(
            isPausedByCall = false,
            isPausedByUser = true
        )
        assertEquals(MaxWakeWordService.PAUSED_USER_NOTIFICATION_TEXT, userText)
        assertTrue(userResume)

        val (callText, callResume) = MaxWakeWordService.resolveNotificationState(
            isPausedByCall = true,
            isPausedByUser = false
        )
        assertEquals(MaxWakeWordService.PAUSED_CALL_NOTIFICATION_TEXT, callText)
        assertFalse(callResume)

        assertTrue(MaxWakeWordService.canPostFailureNotification(Build.VERSION_CODES.S, hasPostNotificationsPermission = false))
        assertFalse(MaxWakeWordService.canPostFailureNotification(Build.VERSION_CODES.TIRAMISU, hasPostNotificationsPermission = false))
        assertTrue(MaxWakeWordService.canPostFailureNotification(Build.VERSION_CODES.TIRAMISU, hasPostNotificationsPermission = true))
    }

    // --- D3: CallReceiver Spoof Guard ---

    @Test
    fun `CallReceiver verifies READ_PHONE_STATE and live callState for both active and idle wake-word actions`() {
        assertNull(
            CallReceiver.resolveVerifiedWakeWordCallAction(
                action = TelephonyManager.ACTION_PHONE_STATE_CHANGED,
                extraState = TelephonyManager.EXTRA_STATE_OFFHOOK,
                hasReadPhoneState = false,
                systemCallState = null
            )
        )
        assertNull(
            CallReceiver.resolveVerifiedWakeWordCallAction(
                action = TelephonyManager.ACTION_PHONE_STATE_CHANGED,
                extraState = TelephonyManager.EXTRA_STATE_OFFHOOK,
                hasReadPhoneState = true,
                systemCallState = TelephonyManager.CALL_STATE_IDLE
            )
        )
        assertNull(
            CallReceiver.resolveVerifiedWakeWordCallAction(
                action = TelephonyManager.ACTION_PHONE_STATE_CHANGED,
                extraState = TelephonyManager.EXTRA_STATE_IDLE,
                hasReadPhoneState = true,
                systemCallState = TelephonyManager.CALL_STATE_OFFHOOK
            )
        )
        assertEquals(
            MaxWakeWordService.ACTION_CALL_STATE_ACTIVE,
            CallReceiver.resolveVerifiedWakeWordCallAction(
                action = TelephonyManager.ACTION_PHONE_STATE_CHANGED,
                extraState = TelephonyManager.EXTRA_STATE_OFFHOOK,
                hasReadPhoneState = true,
                systemCallState = TelephonyManager.CALL_STATE_OFFHOOK
            )
        )
        assertEquals(
            MaxWakeWordService.ACTION_CALL_STATE_ACTIVE,
            CallReceiver.resolveVerifiedWakeWordCallAction(
                action = TelephonyManager.ACTION_PHONE_STATE_CHANGED,
                extraState = TelephonyManager.EXTRA_STATE_RINGING,
                hasReadPhoneState = true,
                systemCallState = TelephonyManager.CALL_STATE_RINGING
            )
        )
        assertEquals(
            MaxWakeWordService.ACTION_CALL_STATE_IDLE,
            CallReceiver.resolveVerifiedWakeWordCallAction(
                action = TelephonyManager.ACTION_PHONE_STATE_CHANGED,
                extraState = TelephonyManager.EXTRA_STATE_IDLE,
                hasReadPhoneState = true,
                systemCallState = TelephonyManager.CALL_STATE_IDLE
            )
        )
    }

    @Test
    fun `resolveModelDownloadStatusMessage reports Waiting for Wi-Fi on metered block`() {
        assertEquals(
            "Waiting for Wi-Fi — connect to Wi-Fi or turn off Wi-Fi Only",
            com.maxai.jarvis.ui.components.resolveModelDownloadStatusMessage(
                displayName = "SmolLM 135M Instruct (Compact)",
                isResuming = false,
                waitingForWifi = true
            )
        )
        assertEquals(
            "Waiting for Wi-Fi — connect to Wi-Fi or turn off Wi-Fi Only",
            com.maxai.jarvis.ui.components.resolveModelDownloadStatusMessage(
                displayName = "SmolLM 135M Instruct (Compact)",
                isResuming = true,
                waitingForWifi = true
            )
        )
        assertEquals(
            "Starting SmolLM 135M Instruct (Compact)",
            com.maxai.jarvis.ui.components.resolveModelDownloadStatusMessage(
                displayName = "SmolLM 135M Instruct (Compact)",
                isResuming = false,
                waitingForWifi = false
            )
        )
        assertEquals(
            "Resuming SmolLM 135M Instruct (Compact)",
            com.maxai.jarvis.ui.components.resolveModelDownloadStatusMessage(
                displayName = "SmolLM 135M Instruct (Compact)",
                isResuming = true,
                waitingForWifi = false
            )
        )
    }
}
