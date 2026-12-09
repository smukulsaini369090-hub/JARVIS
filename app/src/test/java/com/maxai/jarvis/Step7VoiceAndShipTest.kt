package com.maxai.jarvis

import android.content.Context
import android.view.WindowManager
import com.maxai.jarvis.data.repository.AccessibilityRepository
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.data.repository.SpeechRepository
import com.maxai.jarvis.data.repository.SystemRepository
import com.maxai.jarvis.overlay.ClipboardChip
import com.maxai.jarvis.overlay.EdgeGlowOverlayManager
import com.maxai.jarvis.overlay.MAX_OVERLAY_TRANSCRIPT_CHARS
import com.maxai.jarvis.overlay.MaxAiOverlayManager
import com.maxai.jarvis.overlay.MaxAiStatus
import com.maxai.jarvis.overlay.formatOverlayTranscriptPreview
import com.maxai.jarvis.overlay.shouldShowOverlayTranscript
import com.maxai.jarvis.ui.ChatEscapeAction
import com.maxai.jarvis.ui.resolveChatEscapeAction
import com.maxai.jarvis.ui.viewmodel.AssistantStage
import com.maxai.jarvis.util.AiAction
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.VoiceAssistantController
import com.maxai.jarvis.util.WakeWordManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

@OptIn(ExperimentalCoroutinesApi::class)
class Step7VoiceAndShipTest {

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
    fun `formatOverlayTranscriptPreview normalizes whitespace, guards boundaries, and preserves trailing speech`() {
        assertNull(formatOverlayTranscriptPreview(null))
        assertNull(formatOverlayTranscriptPreview(""))
        assertNull(formatOverlayTranscriptPreview("   \n\t  "))

        val short = formatOverlayTranscriptPreview("  Open   YouTube \n and  search  jazz ")
        assertEquals("Open YouTube and search jazz", short)

        val longSpeech =
            "Can you please check my calendar for tomorrow morning and remind me when the design review starts"
        val preview = formatOverlayTranscriptPreview(longSpeech, maxChars = 40)
        requireNotNull(preview)
        assertTrue(preview.startsWith("\u2026"))
        assertTrue(preview.length <= 40)
        assertTrue(preview.endsWith("starts"))
        assertFalse(preview.contains("Can you"))

        // Boundary cut where normalized.takeLast(limit - 1) begins directly with a space (spaceIdx == 0)
        val exactSpaceBoundary = "01234567890123456789 living room lights"
        val boundaryPreview = formatOverlayTranscriptPreview(exactSpaceBoundary, maxChars = 20)
        assertEquals("\u2026living room lights", boundaryPreview)

        // Small maxChars coerces safely to >= 16 instead of throwing
        val coerced = formatOverlayTranscriptPreview("turn on the bedroom ceiling fan", maxChars = 4)
        requireNotNull(coerced)
        assertTrue(coerced.startsWith("\u2026"))
        assertTrue(coerced.length <= 16)

        assertEquals(
            "Schedule meeting at nine",
            formatOverlayTranscriptPreview("Schedule meeting at nine", maxChars = MAX_OVERLAY_TRANSCRIPT_CHARS)
        )
    }

    @Test
    fun `shouldShowOverlayTranscript activates only for active listening or dictating states`() {
        val preview = "Turn on flashlight"
        assertTrue(shouldShowOverlayTranscript(MaxAiStatus.Listening(2.5f), preview))
        assertTrue(shouldShowOverlayTranscript(MaxAiStatus.Dictating(1.2f), preview))

        assertFalse(shouldShowOverlayTranscript(MaxAiStatus.Listening(2.5f), null))
        assertFalse(shouldShowOverlayTranscript(MaxAiStatus.Listening(2.5f), "   "))
        assertFalse(shouldShowOverlayTranscript(MaxAiStatus.Idle, preview))
        assertFalse(shouldShowOverlayTranscript(MaxAiStatus.Processing(0f), preview))
        assertFalse(shouldShowOverlayTranscript(MaxAiStatus.Executing("Running"), preview))
        assertFalse(shouldShowOverlayTranscript(MaxAiStatus.Error("Mic busy"), preview))
        assertFalse(shouldShowOverlayTranscript(MaxAiStatus.Proactive("Summarize", "cmd"), preview))
        assertFalse(
            shouldShowOverlayTranscript(
                MaxAiStatus.Clipboard("Copied", listOf(ClipboardChip("Search", "search"))),
                preview
            )
        )
        assertFalse(shouldShowOverlayTranscript(MaxAiStatus.ActionHub("Settings"), preview))
    }

    @Test
    fun `resolveChatEscapeAction prioritizes drawer, generation, speaking over stale listening, and all voice states`() {
        assertEquals(
            ChatEscapeAction.CLOSE_DRAWER,
            resolveChatEscapeAction(
                isModalDrawerOpen = true,
                isGenerating = true,
                isSpeaking = true,
                stage = AssistantStage.LISTENING,
                voiceStatus = MaxAiStatus.Listening(1f)
            )
        )
        assertEquals(
            ChatEscapeAction.STOP_GENERATION,
            resolveChatEscapeAction(
                isModalDrawerOpen = false,
                isGenerating = true,
                isSpeaking = true,
                stage = AssistantStage.LISTENING,
                voiceStatus = MaxAiStatus.Listening(1f)
            )
        )
        // Speaking must win over stale Listening state while async cancelListening settles
        assertEquals(
            ChatEscapeAction.STOP_SPEAKING,
            resolveChatEscapeAction(
                isModalDrawerOpen = false,
                isGenerating = false,
                isSpeaking = true,
                stage = AssistantStage.LISTENING,
                voiceStatus = MaxAiStatus.Listening(0.5f)
            )
        )
        assertEquals(
            ChatEscapeAction.STOP_VOICE,
            resolveChatEscapeAction(
                isModalDrawerOpen = false,
                isGenerating = false,
                isSpeaking = false,
                stage = AssistantStage.PROCESSING,
                voiceStatus = MaxAiStatus.Processing()
            )
        )
        assertEquals(
            ChatEscapeAction.STOP_VOICE,
            resolveChatEscapeAction(
                isModalDrawerOpen = false,
                isGenerating = false,
                isSpeaking = false,
                stage = AssistantStage.READY,
                voiceStatus = MaxAiStatus.Executing("Calling")
            )
        )
        assertEquals(
            ChatEscapeAction.NONE,
            resolveChatEscapeAction(
                isModalDrawerOpen = false,
                isGenerating = false,
                isSpeaking = false,
                stage = AssistantStage.READY,
                voiceStatus = MaxAiStatus.Idle
            )
        )
    }

    @Test
    fun `VoiceAssistantController wires partialTranscriptFlow, cleans up overlays on unregister, and stops cleanly on tap`() = runTest {
        val context = mock(Context::class.java)
        val speechRepo = mock(SpeechRepository::class.java)
        val aiRepo = mock(AiRepository::class.java)
        val systemRepo = mock(SystemRepository::class.java)
        val accessibilityRepo = mock(AccessibilityRepository::class.java)
        val prefs = mock(PreferenceManager::class.java)
        val mockService = mock(MaxAiAccessibilityService::class.java)
        val appOwnedOverlay = mock(MaxAiOverlayManager::class.java)
        val serviceOverlay = mock(MaxAiOverlayManager::class.java)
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
        `when`(mockService.overlayManager).thenReturn(serviceOverlay)

        val capturedStatusFlows = mutableListOf<StateFlow<MaxAiStatus>>()
        val capturedTranscriptFlows = mutableListOf<StateFlow<String?>>()
        var capturedWindowType = -1
        doAnswer { invocation ->
            @Suppress("UNCHECKED_CAST")
            capturedStatusFlows += invocation.getArgument<StateFlow<MaxAiStatus>>(0)
            @Suppress("UNCHECKED_CAST")
            capturedTranscriptFlows += invocation.getArgument<StateFlow<String?>>(1)
            capturedWindowType = invocation.getArgument<Int>(2)
            null
        }.`when`(serviceOverlay).show(
            org.mockito.ArgumentMatchers.any() ?: controllerPlaceholderStatusFlow(),
            org.mockito.ArgumentMatchers.any() ?: controllerPlaceholderTranscriptFlow(),
            org.mockito.ArgumentMatchers.anyInt(),
            org.mockito.ArgumentMatchers.any() ?: {},
            org.mockito.ArgumentMatchers.any() ?: {},
            org.mockito.ArgumentMatchers.any() ?: {},
            org.mockito.ArgumentMatchers.any() ?: {}
        )

        val controller = VoiceAssistantController(
            context = context,
            speechRepository = speechRepo,
            aiRepository = aiRepo,
            systemRepository = systemRepo,
            accessibilityRepository = accessibilityRepo,
            preferenceManager = prefs
        )

        try {
            // App-owned overlay must be destroyed rather than leaked when AccessibilityService attaches
            controller.setOverlaysForTest(
                overlayManager = appOwnedOverlay,
                edgeGlowOverlayManager = mockEdgeGlow,
                overlayBoundToService = false,
                edgeGlowBoundToService = true
            )
            controller.registerAccessibilityService(mockService)
            verify(appOwnedOverlay).destroy()
            assertTrue(controller.hasOverlayManagerReference())

            controller.startSession()
            runCurrent()

            assertEquals(1, capturedTranscriptFlows.size)
            assertEquals(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, capturedWindowType)
            assertEquals(controller.status, capturedStatusFlows.single())
            assertEquals(controller.partialRecognitionResult, capturedTranscriptFlows.single())

            isMicActiveFlow.value = true
            partialResultsFlow.value = "  Set alarm  \n for 6 AM "
            runCurrent()

            assertTrue(controller.status.value is MaxAiStatus.Listening)
            assertEquals("  Set alarm  \n for 6 AM ", controller.partialRecognitionResult.value)
            assertEquals(
                "Set alarm for 6 AM",
                formatOverlayTranscriptPreview(controller.partialRecognitionResult.value)
            )

            controller.handlePillTap()
            verify(speechRepo).cancelListening()
            assertEquals(MaxAiStatus.Idle, controller.status.value)

            controller.speakText("Done, sir.")
            verify(speechRepo).speak("Done, sir.")
            controller.stopSpeaking()
            verify(speechRepo).stopSpeaking()

            // Unregistering must hide service-owned overlay and clear reference to prevent Context leaks
            controller.unregisterAccessibilityService()
            verify(serviceOverlay).hide()
            verify(mockEdgeGlow).destroy()
            assertFalse(controller.hasOverlayManagerReference())
        } finally {
            controller.releaseForTest()
        }
    }

    @Test
    fun `WakeWordManager catches UnsatisfiedLinkError from JNA or Vosk without crashing`() = runTest {
        val context = mock(Context::class.java)
        var capturedError: Throwable? = null
        val manager = WakeWordManager(
            context = context,
            onDetected = {},
            onStartupError = { capturedError = it },
            ioDispatcher = testDispatcher,
            nativeRuntimeProbe = {
                throw UnsatisfiedLinkError("Can't obtain peer field ID for class com.sun.jna.Pointer")
            }
        )

        manager.start()
        testScheduler.advanceUntilIdle()

        assertTrue(capturedError is UnsatisfiedLinkError)
        manager.stop()
    }

    @Test
    fun `activateFromWakeWord works without Accessibility and cleans up transient session after timeout`() = runTest {
        val context = mock(Context::class.java)
        val speechRepo = mock(SpeechRepository::class.java)
        val aiRepo = mock(AiRepository::class.java)
        val systemRepo = mock(SystemRepository::class.java)
        val accessibilityRepo = mock(AccessibilityRepository::class.java)
        val prefs = mock(PreferenceManager::class.java)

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

        val mockOverlay = mock(MaxAiOverlayManager::class.java)
        val mockEdgeGlow = mock(EdgeGlowOverlayManager::class.java)
        val controller = VoiceAssistantController(
            context = context,
            speechRepository = speechRepo,
            aiRepository = aiRepo,
            systemRepository = systemRepo,
            accessibilityRepository = accessibilityRepo,
            preferenceManager = prefs
        )

        try {
            controller.setOverlaysForTest(mockOverlay, mockEdgeGlow, overlayBoundToService = false, edgeGlowBoundToService = false)
            assertFalse(controller.hasAttachedAccessibilityService())

            // 1. Trigger Hey Max with Accessibility OFF -> starts listening directly without LLM parseCommand
            controller.activateFromWakeWord()
            runCurrent()

            verify(speechRepo, times(1)).startListening()
            verify(aiRepo, never()).parseCommand(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString()
            )

            // 2. Repeating wake trigger while already listening does not drop active listening
            isMicActiveFlow.value = true
            runCurrent()
            controller.activateFromWakeWord()
            runCurrent()
            verify(speechRepo, times(1)).startListening()

            // 3. Single timeout retry then clean teardown back to WakeWord (calls cancelListening + hides overlay)
            isMicActiveFlow.value = false
            recognitionErrorFlow.value = android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            testScheduler.advanceTimeBy(400L)
            testScheduler.runCurrent()
            verify(speechRepo, times(2)).startListening()

            recognitionErrorFlow.value = null
            recognitionErrorFlow.value = android.speech.SpeechRecognizer.ERROR_NO_MATCH
            testScheduler.advanceTimeBy(1_000L)
            testScheduler.runCurrent()

            verify(speechRepo).cancelListening()
            verify(mockOverlay).hide()
            verify(mockEdgeGlow, org.mockito.Mockito.atLeastOnce()).hide()
            assertEquals(MaxAiStatus.Idle, controller.status.value)

            // 4. Subsequent wake trigger re-activates cleanly after transient stop
            controller.toggleFromExternalTrigger()
            runCurrent()
            verify(speechRepo, times(3)).startListening()
        } finally {
            controller.releaseForTest()
        }
    }

    @Test
    fun `transient wake session executes non-Accessibility CHAT and surfaces Accessibility recovery notice cleanly`() = runTest {
        val context = mock(Context::class.java)
        val speechRepo = mock(SpeechRepository::class.java)
        val aiRepo = mock(AiRepository::class.java)
        val systemRepo = mock(SystemRepository::class.java)
        val accessibilityRepo = mock(AccessibilityRepository::class.java)
        val prefs = mock(PreferenceManager::class.java)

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

        `when`(
            aiRepo.parseCommand(
                org.mockito.ArgumentMatchers.eq("What is Kotlin?") ?: "What is Kotlin?",
                org.mockito.ArgumentMatchers.any() ?: "",
                org.mockito.ArgumentMatchers.any() ?: ""
            )
        ).thenReturn(AiAction(type = "CHAT", response = "Kotlin is modern and safe."))

        `when`(
            aiRepo.parseCommand(
                org.mockito.ArgumentMatchers.eq("scroll down") ?: "scroll down",
                org.mockito.ArgumentMatchers.any() ?: "",
                org.mockito.ArgumentMatchers.any() ?: ""
            )
        ).thenReturn(AiAction(type = "AUTO_SCROLL", value = "start"))

        val mockOverlay = mock(MaxAiOverlayManager::class.java)
        val mockEdgeGlow = mock(EdgeGlowOverlayManager::class.java)
        val controller = VoiceAssistantController(
            context = context,
            speechRepository = speechRepo,
            aiRepository = aiRepo,
            systemRepository = systemRepo,
            accessibilityRepository = accessibilityRepo,
            preferenceManager = prefs
        )

        try {
            controller.setOverlaysForTest(mockOverlay, mockEdgeGlow, overlayBoundToService = false, edgeGlowBoundToService = false)

            // 1. Happy-path CHAT command via Hey Max without Accessibility -> speaks & releases session
            controller.activateFromWakeWord()
            runCurrent()
            recognitionResultsFlow.value = "What is Kotlin?"
            runCurrent()
            testScheduler.advanceTimeBy(400L)
            testScheduler.runCurrent()

            verify(speechRepo).speakAndWait("Kotlin is modern and safe.")
            verify(mockOverlay, times(1)).hide()
            assertEquals(MaxAiStatus.Idle, controller.status.value)

            // 2. UI-only AUTO_SCROLL command without Accessibility -> sets recovery notice, speaks guidance & releases session
            recognitionResultsFlow.value = null
            controller.activateFromWakeWord()
            runCurrent()
            recognitionResultsFlow.value = "scroll down"
            runCurrent()
            testScheduler.advanceTimeBy(400L)
            testScheduler.runCurrent()

            assertTrue(!controller.accessibilityRecoveryNotice.value.isNullOrBlank())
            verify(mockOverlay, times(2)).hide()
            assertEquals(MaxAiStatus.Idle, controller.status.value)
        } finally {
            controller.releaseForTest()
        }
    }

    private fun controllerPlaceholderStatusFlow(): StateFlow<MaxAiStatus> =
        MutableStateFlow(MaxAiStatus.Idle)

    private fun controllerPlaceholderTranscriptFlow(): StateFlow<String?> =
        MutableStateFlow(null)
}
