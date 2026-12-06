package com.maxai.jarvis

import android.content.Context
import com.maxai.jarvis.data.remote.AppUpdateRepository
import com.maxai.jarvis.data.remote.ApkDownloadState
import com.maxai.jarvis.data.remote.UpdateCheckResult
import com.maxai.jarvis.data.repository.LocalDataWiper
import com.maxai.jarvis.data.repository.SystemRepository
import com.maxai.jarvis.data.repository.buildConversationalPrompt
import com.maxai.jarvis.overlay.MaxAiStatus
import com.maxai.jarvis.ui.validateGeminiApiKeyInput
import com.maxai.jarvis.ui.viewmodel.SettingsUpdateState
import com.maxai.jarvis.ui.viewmodel.SettingsViewModel
import com.maxai.jarvis.ui.viewmodel.normalizeVoiceStatusForUiState
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.PromptVersion
import com.maxai.jarvis.util.SystemPromptRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.timeout
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

@OptIn(ExperimentalCoroutinesApi::class)
class Step10UiAndEvalTest {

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
    fun `SystemPromptRegistry restores and persists A B prompt strategy across restarts`() = runTest {
        val storedVersion = MutableStateFlow(PromptVersion.VERSION_B_CONCISE.name)
        val prefs = mock(PreferenceManager::class.java)
        `when`(prefs.promptVersion).thenReturn(storedVersion)

        val registry = SystemPromptRegistry(prefs)
        val deadline = System.currentTimeMillis() + 1500L
        while (registry.activeVersion.value != PromptVersion.VERSION_B_CONCISE &&
            System.currentTimeMillis() < deadline
        ) {
            Thread.sleep(15)
        }
        assertEquals(PromptVersion.VERSION_B_CONCISE, registry.activeVersion.value)

        registry.setVersion(PromptVersion.VERSION_A_VERBOSE)
        assertEquals(PromptVersion.VERSION_A_VERBOSE, registry.activeVersion.value)
        verify(prefs, timeout(1500)).setPromptVersion(PromptVersion.VERSION_A_VERBOSE.name)
    }

    @Test
    fun `buildConversationalPrompt switches concisely for Token Optimized variant`() {
        val history = (1..8).map { idx ->
            (if (idx % 2 == 1) "user" else "assistant") to "Turn message #$idx"
        }
        val verbose = buildConversationalPrompt(
            userMessage = "Summarize my schedule",
            conversationHistory = history,
            memorySummary = "Prefers morning deep work.",
            isJarvisPersona = true,
            promptVersion = PromptVersion.VERSION_A_VERBOSE
        )
        val concise = buildConversationalPrompt(
            userMessage = "Summarize my schedule",
            conversationHistory = history,
            memorySummary = "Prefers morning deep work.",
            isJarvisPersona = true,
            promptVersion = PromptVersion.VERSION_B_CONCISE
        )

        assertTrue(concise.length < verbose.length)
        assertTrue(verbose.contains("Turn message #1"))
        assertTrue(!concise.contains("Turn message #1"))
        assertTrue(concise.contains("Turn message #8"))
    }

    @Test
    fun `normalizeVoiceStatusForUiState suppresses 30Hz RMS churn without hiding semantic transitions`() {
        val lowRms = normalizeVoiceStatusForUiState(MaxAiStatus.Listening(rms = 0.12f))
        val highRms = normalizeVoiceStatusForUiState(MaxAiStatus.Listening(rms = 0.91f))
        assertEquals(lowRms, highRms)

        val dLow = normalizeVoiceStatusForUiState(MaxAiStatus.Dictating(rms = 0.1f))
        val dHigh = normalizeVoiceStatusForUiState(MaxAiStatus.Dictating(rms = 0.8f))
        assertEquals(dLow, dHigh)

        assertNotEquals(lowRms, dLow)
        assertNotEquals(lowRms, normalizeVoiceStatusForUiState(MaxAiStatus.Processing(0.4f)))
        assertEquals(MaxAiStatus.Idle, normalizeVoiceStatusForUiState(MaxAiStatus.Idle))
    }

    @Test
    fun `SettingsViewModel toggleWakeWord requests microphone permission instead of enabling silently`() = runTest {
        val context = mock(Context::class.java)
        val systemRepo = mock(SystemRepository::class.java)
        val prefs = mock(PreferenceManager::class.java)
        val wiper = mock(LocalDataWiper::class.java)

        `when`(systemRepo.isAccessibilityEnabled()).thenReturn(true)
        `when`(systemRepo.hasNotificationAccess()).thenReturn(false)
        `when`(systemRepo.hasMicrophonePermission()).thenReturn(false)
        `when`(systemRepo.hasOverlayPermission()).thenReturn(true)
        `when`(systemRepo.hasWriteSettingsPermission()).thenReturn(false)
        `when`(systemRepo.isIgnoringBatteryOptimizations()).thenReturn(true)
        `when`(prefs.isWakeWordEnabled).thenReturn(flowOf(false))
        `when`(prefs.isDynamicColorEnabled).thenReturn(flowOf(false))
        `when`(prefs.themeMode).thenReturn(flowOf("SYSTEM"))

        val vm = SettingsViewModel(context, systemRepo, prefs, wiper)
        advanceUntilIdle()

        var missingMicCalled = false
        vm.toggleWakeWord(onMissingMicPermission = { missingMicCalled = true })
        advanceUntilIdle()

        assertTrue(missingMicCalled)
        verify(prefs, never()).setWakeWordEnabled(true)
    }

    @Test
    fun `SettingsViewModel wipeAllLocalMemory cancels updates and resets updateState to Idle`() = runTest {
        val context = mock(Context::class.java)
        val systemRepo = mock(SystemRepository::class.java)
        val prefs = mock(PreferenceManager::class.java)
        val wiper = mock(LocalDataWiper::class.java)
        val updateRepo = mock(AppUpdateRepository::class.java)

        `when`(systemRepo.isAccessibilityEnabled()).thenReturn(true)
        `when`(systemRepo.hasNotificationAccess()).thenReturn(false)
        `when`(systemRepo.hasMicrophonePermission()).thenReturn(true)
        `when`(systemRepo.hasOverlayPermission()).thenReturn(true)
        `when`(systemRepo.hasWriteSettingsPermission()).thenReturn(false)
        `when`(systemRepo.isIgnoringBatteryOptimizations()).thenReturn(true)
        `when`(prefs.isWakeWordEnabled).thenReturn(flowOf(false))
        `when`(prefs.isDynamicColorEnabled).thenReturn(flowOf(false))
        `when`(prefs.themeMode).thenReturn(flowOf("SYSTEM"))
        `when`(updateRepo.checkForUpdates(forceManual = true)).thenReturn(UpdateCheckResult.UpToDate("1.0.3"))

        val vm = SettingsViewModel(context, systemRepo, prefs, wiper, updateRepo)
        advanceUntilIdle()

        vm.checkForUpdatesManually()
        advanceUntilIdle()
        assertEquals(SettingsUpdateState.UpToDate("1.0.3"), vm.updateState.value)

        var completed = false
        vm.wipeAllLocalMemory { completed = true }
        advanceUntilIdle()

        assertTrue(completed)
        assertEquals(SettingsUpdateState.Idle, vm.updateState.value)
        verify(updateRepo).cancelDownload()
        verify(updateRepo).resetDownloadState()
        verify(wiper).wipeAll()
    }

    @Test
    fun `validateGeminiApiKeyInput enforces format and rejects whitespace or short strings`() {
        assertNotNull(validateGeminiApiKeyInput(""))
        assertNotNull(validateGeminiApiKeyInput("short_key"))
        assertNotNull(validateGeminiApiKeyInput("test-key-with spaces-1234567"))
        assertNull(validateGeminiApiKeyInput("test-valid-format-token-1234567890"))
    }
}
