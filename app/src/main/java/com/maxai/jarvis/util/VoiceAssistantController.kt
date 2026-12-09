package com.maxai.jarvis.util

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import com.maxai.jarvis.data.repository.*
import com.maxai.jarvis.overlay.EdgeGlowOverlayManager
import com.maxai.jarvis.overlay.MaxAiOverlayManager
import com.maxai.jarvis.overlay.MaxAiStatus
import com.maxai.jarvis.ui.graphics.isAuraVisible
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@Singleton
class VoiceAssistantController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val speechRepository: SpeechRepository,
    private val aiRepository: AiRepository,
    private val systemRepository: SystemRepository,
    private val accessibilityRepository: AccessibilityRepository,
    private val preferenceManager: PreferenceManager
) {
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val _status = MutableStateFlow<MaxAiStatus>(MaxAiStatus.Idle)
    val status = _status.asStateFlow()

    private val _isSystemEdgeGlowActive = MutableStateFlow(false)
    val isSystemEdgeGlowActive = _isSystemEdgeGlowActive.asStateFlow()

    private val _accessibilityRecoveryNotice = MutableStateFlow<String?>(null)
    val accessibilityRecoveryNotice = _accessibilityRecoveryNotice.asStateFlow()

    fun dismissAccessibilityRecoveryNotice() {
        _accessibilityRecoveryNotice.value = null
    }

    val isSpeaking: kotlinx.coroutines.flow.StateFlow<Boolean> = speechRepository.isSpeaking
    val partialRecognitionResult: kotlinx.coroutines.flow.StateFlow<String?> = speechRepository.partialResults

    fun speakText(text: String) {
        if (text.isBlank()) return
        suppressAutoResumeAfterSpeech = true
        speechRepository.speak(text)
    }

    fun stopSpeaking() {
        autoResumeJob?.cancel()
        autoResumeJob = null
        val wasSpeaking = speechRepository.isSpeaking.value
        if (!wasSpeaking) {
            suppressAutoResumeAfterSpeech = false
        }
        speechRepository.stopSpeaking()
    }

    private var overlayManager: MaxAiOverlayManager? = null
    private var isOverlayBoundToService = false
    private var edgeGlowOverlayManager: EdgeGlowOverlayManager? = null
    private var isEdgeGlowBoundToService = false
    private var startedFromInAppUi = false
    private var isProcessingCommand = false
    private var isDictationMode = false
    @Volatile
    private var suppressAutoResumeAfterSpeech = false
    private var lastCopiedText: String? = null
    private var lastMediaActionTime = 0L
    private var mediaMonitorJob: Job? = null
    private var retryListeningJob: Job? = null
    private var autoResumeJob: Job? = null
    private var activeCommandJob: Job? = null

    companion object {
        private const val MEDIA_COOLDOWN_MS = 6000L // 6 seconds immunity after playing music
    }
    
    // Reference to the Accessibility Service if active
    private var accessibilityServiceReference: com.maxai.jarvis.MaxAiAccessibilityService? = null
    private var isSessionActive = false

    init {
        setupSpeechObservers()
    }

    private fun ensureMediaMonitoringStarted() {
        if (mediaMonitorJob?.isActive == true) return
        mediaMonitorJob = serviceScope.launch {
            while (isSessionActive) {
                // If music is actually playing, force the mic to close to prevent noise interference
                if (systemRepository.isMusicActive()) {
                    val currentStatus = _status.value
                    if (currentStatus is MaxAiStatus.Listening || currentStatus is MaxAiStatus.Processing) {
                        Timber.d("VoiceAssistantController: Music active during session. Forcing Idle.")
                        speechRepository.cancelListening()
                        _status.value = MaxAiStatus.Idle
                    }
                }
                delay(2000.milliseconds)
            }
        }
    }

    private fun setupSpeechObservers() {
        serviceScope.launch {
            speechRepository.recognitionResults.collect { result ->
                result?.let { command ->
                    if (isDictationMode) {
                        accessibilityServiceReference?.handleDictation(command)
                        startListening()
                    } else {
                        if (!isProcessingCommand) {
                            processCommand(command)
                        } else {
                            Timber.w("VoiceAssistantController: Ignored command '$command' - already processing.")
                        }
                    }
                }
            }
        }

        serviceScope.launch {
            speechRepository.isMicActive.collect { isActive ->
                if (isActive) {
                    _status.value = if (isDictationMode) MaxAiStatus.Dictating() else MaxAiStatus.Listening()
                } else {
                    val current = _status.value
                    if (current is MaxAiStatus.Listening || current is MaxAiStatus.Dictating) {
                        if (!isProcessingCommand) {
                            _status.value = MaxAiStatus.Idle
                        }
                    }
                }
            }
        }

        serviceScope.launch {
            var errorCount = 0
            speechRepository.recognitionError.collect { error ->
                if (error != null) {
                    val isTimeout = error == android.speech.SpeechRecognizer.ERROR_NO_MATCH || 
                                   error == android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    
                    if (isTimeout) {
                        Timber.d("VoiceAssistantController: Speech Timeout/No-Match")
                        _status.value = MaxAiStatus.Idle
                    } else {
                        errorCount++
                        Timber.e("VoiceAssistantController: Speech Error ($errorCount): $error")
                        
                        val errorMessage = when (error) {
                            android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permission Denied"
                            android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mic Busy"
                            android.speech.SpeechRecognizer.ERROR_NETWORK, android.speech.SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network Error"
                            android.speech.SpeechRecognizer.ERROR_CLIENT -> "Client Error"
                            android.speech.SpeechRecognizer.ERROR_SERVER -> "Server Error"
                            10 -> "Too Many Requests (Rate Limit)"
                            else -> "Speech Error ($error)"
                        }
                        _status.value = MaxAiStatus.Error(errorMessage)
                    }
                    
                    if (error == android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        retryListeningJob?.cancel()
                        retryListeningJob = null
                        return@collect
                    }

                    // --- MEDIA AWARE RETRY BLOCK ---
                    if (systemRepository.isMusicActive() || systemRepository.isMediaAppForeground()) {
                        Timber.w("VoiceAssistantController: Error during media playback. Aborting auto-retry loop.")
                        retryListeningJob?.cancel()
                        retryListeningJob = null
                        _status.value = MaxAiStatus.Idle
                        return@collect
                    }

                    // Special handling for rate limit (Error 10)
                    val baseDelay = if (error == 10) 3000L else if (isTimeout) 500L else 1000L
                    val delayTime = if (isTimeout) baseDelay else baseDelay * (1 shl (errorCount.coerceAtMost(5)))
                    retryListeningJob?.cancel()
                    retryListeningJob = serviceScope.launch {
                        delay(delayTime.milliseconds)
                        if (!isTimeout && errorCount > 10) {
                            delay(30.seconds)
                            errorCount = 0
                        }
                        if (isSessionActive && !speechRepository.isSpeaking.value) {
                            startListening()
                        }
                    }
                } else {
                    errorCount = 0
                }
            }
        }

        serviceScope.launch {
            speechRepository.rms.collect { rmsdB ->
                val currentStatus = _status.value
                if (currentStatus is MaxAiStatus.Listening) {
                    _status.value = MaxAiStatus.Listening(rms = rmsdB)
                } else if (currentStatus is MaxAiStatus.Dictating) {
                    _status.value = MaxAiStatus.Dictating(rms = rmsdB)
                }
            }
        }

        serviceScope.launch {
            // Single authoritative collector syncing peripheral edge-glow with status transitions
            _status.collect { newStatus ->
                syncEdgeGlow(newStatus)
            }
        }

        serviceScope.launch {
            speechRepository.isSpeaking.collect { isSpeaking ->
                if (isSpeaking) {
                    autoResumeJob?.cancel()
                    speechRepository.cancelListening()
                } else if (suppressAutoResumeAfterSpeech) {
                    suppressAutoResumeAfterSpeech = false
                } else {
                    // Speech finished during an active voice session -> auto-resume listening smoothly
                    autoResumeListening(delayBeforeStartMs = 500L)
                }
            }
        }
    }

    fun updateStatus(newStatus: MaxAiStatus) {
        _status.value = newStatus
    }

    fun handleClipboardChange(text: String) {
        if (!isSessionActive) return
        lastCopiedText = text
        
        serviceScope.launch {
            val chips = mutableListOf<com.maxai.jarvis.overlay.ClipboardChip>()
            
            // 1. Contextual Classification
            val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }.size
            if (words > 8) {
                chips.add(com.maxai.jarvis.overlay.ClipboardChip("Summarize", "summarize copied text"))
            }
            
            // Detection: Address/Name/Email/Key
            val lower = text.lowercase()
            if (lower.contains("@") || lower.contains("pincode") || lower.contains("sector") || lower.contains("road")) {
                chips.add(com.maxai.jarvis.overlay.ClipboardChip("Save Memory", "save to memory: $text"))
            }
            
            chips.add(com.maxai.jarvis.overlay.ClipboardChip("Translate", "translate copied text"))
            chips.add(com.maxai.jarvis.overlay.ClipboardChip("Analyze", "search for $text"))

            val snippet = if (text.length > 20) text.take(17) + "..." else text
            _status.value = com.maxai.jarvis.overlay.MaxAiStatus.Clipboard(snippet, chips)
            
            // Auto-dismiss after 10 seconds
            delay(10.seconds)
            if (_status.value is com.maxai.jarvis.overlay.MaxAiStatus.Clipboard) {
                _status.value = com.maxai.jarvis.overlay.MaxAiStatus.Idle
                if (!systemRepository.isMusicActive() && !systemRepository.isMediaAppForeground()) {
                    startListening()
                }
            }
        }
    }

    fun notifyMediaStarting() {
        Timber.d("VoiceAssistantController: Notified that media is starting. Triggering immunity.")
        lastMediaActionTime = System.currentTimeMillis()
    }

    fun registerAccessibilityService(service: com.maxai.jarvis.MaxAiAccessibilityService) {
        Timber.d("VoiceAssistantController: Accessibility Service Registered")
        this.accessibilityServiceReference = service
        val serviceOverlay = service.overlayManager
        val previousOverlay = this.overlayManager
        if (previousOverlay != null && previousOverlay !== serviceOverlay && !isOverlayBoundToService) {
            previousOverlay.destroy()
        }
        this.overlayManager = serviceOverlay
        this.isOverlayBoundToService = true
        this.startedFromInAppUi = false
        // Replace any fallback app-context manager with one bound to the live service window token.
        if (edgeGlowOverlayManager == null || !isEdgeGlowBoundToService) {
            edgeGlowOverlayManager?.destroy()
            edgeGlowOverlayManager = EdgeGlowOverlayManager(service, preferenceManager)
            isEdgeGlowBoundToService = true
        }
    }

    fun unregisterAccessibilityService() {
        Timber.d("VoiceAssistantController: Accessibility Service Unregistered")
        interruptActiveCommand()
        mediaMonitorJob?.cancel()
        mediaMonitorJob = null
        retryListeningJob?.cancel()
        retryListeningJob = null
        autoResumeJob?.cancel()
        autoResumeJob = null
        this.accessibilityServiceReference = null
        this.isSessionActive = false
        this.startedFromInAppUi = false
        speechRepository.cancelListening()
        if (isOverlayBoundToService) {
            overlayManager?.hide()
        } else {
            overlayManager?.destroy()
        }
        overlayManager = null
        isOverlayBoundToService = false
        edgeGlowOverlayManager?.destroy()
        edgeGlowOverlayManager = null
        isEdgeGlowBoundToService = false
        _isSystemEdgeGlowActive.value = false
    }

    fun interruptActiveCommand() {
        val jobToCancel = activeCommandJob
        activeCommandJob = null
        isProcessingCommand = false
        jobToCancel?.cancel()
    }

    @androidx.annotation.VisibleForTesting
    internal fun setOverlaysForTest(
        overlayManager: MaxAiOverlayManager?,
        edgeGlowOverlayManager: EdgeGlowOverlayManager?,
        overlayBoundToService: Boolean = overlayManager != null,
        edgeGlowBoundToService: Boolean = edgeGlowOverlayManager != null
    ) {
        this.overlayManager = overlayManager
        this.isOverlayBoundToService = overlayManager != null && overlayBoundToService
        this.edgeGlowOverlayManager = edgeGlowOverlayManager
        this.isEdgeGlowBoundToService = edgeGlowOverlayManager != null && edgeGlowBoundToService
    }

    @androidx.annotation.VisibleForTesting
    internal fun hasOverlayManagerReference(): Boolean = overlayManager != null

    @androidx.annotation.VisibleForTesting
    internal fun releaseForTest() {
        mediaMonitorJob?.cancel()
        mediaMonitorJob = null
        unregisterAccessibilityService()
        serviceScope.cancel()
    }

    fun startSession() {
        if (isSessionActive) {
            Timber.d("VoiceAssistantController: startSession ignored - session already active.")
            return
        }
        suppressAutoResumeAfterSpeech = false
        isSessionActive = true
        ensureMediaMonitoringStarted()
        serviceScope.launch {
            if (!isSessionActive) return@launch
            Timber.d("VoiceAssistantController: Starting Session")
            val attachedService = accessibilityServiceReference
            val canAttachOverlay = attachedService != null || Settings.canDrawOverlays(context)

            if (canAttachOverlay) {
                if (overlayManager == null && attachedService != null) {
                    overlayManager = attachedService.overlayManager
                    isOverlayBoundToService = true
                }
                if (overlayManager == null) {
                    overlayManager = MaxAiOverlayManager(context, preferenceManager)
                    isOverlayBoundToService = false
                }
                if (edgeGlowOverlayManager == null) {
                    edgeGlowOverlayManager = EdgeGlowOverlayManager(attachedService ?: context, preferenceManager)
                    isEdgeGlowBoundToService = attachedService != null
                }

                val windowType = if (attachedService != null) {
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                } else {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                }

                if (!isSessionActive) return@launch
                overlayManager?.show(
                    statusFlow = status,
                    partialTranscriptFlow = partialRecognitionResult,
                    windowType = windowType,
                    onClick = {
                        handlePillTap()
                    },
                    onLongClick = {
                        if (_status.value !is MaxAiStatus.ActionHub) {
                            val foregroundApp = accessibilityRepository.getCurrentPackageName() ?: "System"
                            val appLabel = foregroundApp.substringAfterLast(".").replaceFirstChar { it.uppercase() }
                            _status.value = MaxAiStatus.ActionHub(appLabel)
                        }
                    },
                    onProactiveAction = { command ->
                        if (command == "listen") startListening()
                        else if (command == "toggle jarvis voice") toggleJarvisVoice()
                        else processCommand(command)
                    },
                    onCloseHub = {
                        _status.value = MaxAiStatus.Idle
                    }
                )
            }

            // Sync initial edge-glow window state before starting listening
            syncEdgeGlow(_status.value)

            startListening()
        }
    }

    /**
     * Floating Pill Tap Handler:
     * - If AI is speaking or executing -> Immediately stop/mute speech, reset state, and open mic for next command.
     * - If AI is listening or dictating -> Stop listening and deactivate to Idle state (Toggle OFF).
     * - If AI is Idle or Error -> Activate listening (Toggle ON).
     */
    fun handlePillTap() {
        val currentStatus = _status.value
        val isSpeaking = speechRepository.isSpeaking.value

        if (isSpeaking || currentStatus is MaxAiStatus.Executing || currentStatus is MaxAiStatus.Processing) {
            Timber.d("VoiceAssistantController: Pill tapped during speech/execution -> Interrupting TTS & activating listening for next command.")
            suppressAutoResumeAfterSpeech = false
            retryListeningJob?.cancel()
            autoResumeJob?.cancel()
            speechRepository.stopSpeaking()
            speechRepository.cancelListening()
            interruptActiveCommand()
            autoResumeListening(delayBeforeStartMs = 150L)
        } else if (currentStatus is MaxAiStatus.Listening || currentStatus is MaxAiStatus.Dictating) {
            Timber.d("VoiceAssistantController: Pill tapped while listening -> Deactivating to Idle.")
            retryListeningJob?.cancel()
            autoResumeJob?.cancel()
            speechRepository.cancelListening()
            _status.value = MaxAiStatus.Idle
        } else {
            Timber.d("VoiceAssistantController: Pill tapped while idle -> Activating listening.")
            suppressAutoResumeAfterSpeech = false
            retryListeningJob?.cancel()
            autoResumeJob?.cancel()
            speechRepository.stopSpeaking()
            speechRepository.cancelListening()
            startListening(force = true)
        }
    }

    /**
     * Triggers voice listening cleanly from in-app Chat controls without leaving orphaned
     * system overlays behind when the user toggles listening back off.
     */
    fun toggleVoiceFromUi() {
        if (!isSessionActive) {
            startedFromInAppUi = accessibilityServiceReference == null
            startSession()
        } else {
            val current = _status.value
            if (startedFromInAppUi &&
                (current is MaxAiStatus.Listening ||
                    current is MaxAiStatus.Dictating ||
                    current is MaxAiStatus.Processing)
            ) {
                stopInAppSession()
            } else {
                handlePillTap()
            }
        }
    }

    private fun stopInAppSession() {
        isSessionActive = false
        startedFromInAppUi = false
        suppressAutoResumeAfterSpeech = false
        mediaMonitorJob?.cancel()
        mediaMonitorJob = null
        retryListeningJob?.cancel()
        retryListeningJob = null
        autoResumeJob?.cancel()
        autoResumeJob = null
        interruptActiveCommand()
        isProcessingCommand = false
        speechRepository.stopSpeaking()
        speechRepository.cancelListening()
        _status.value = MaxAiStatus.Idle
        overlayManager?.hide()
        hideEdgeGlow()
    }

    private fun toggleJarvisVoice() {
        serviceScope.launch {
            val current = preferenceManager.isJarvisVoiceEnabled.first()
            val next = !current
            preferenceManager.setJarvisVoiceEnabled(next)
            
            val statusMsg = if (next) "Jarvis voice protocol active." else "Standard voice restored."
            speechRepository.speak("Sir, $statusMsg")
            
            // Briefly show status
            _status.value = MaxAiStatus.Executing(statusMsg)
            delay(2000.milliseconds)
            _status.value = MaxAiStatus.Idle
        }
    }

    // ---------------------------------------------------------------------------
    // Edge-glow overlay helpers
    // ---------------------------------------------------------------------------

    private fun syncEdgeGlow(status: MaxAiStatus) {
        if (isAuraVisible(status)) {
            showEdgeGlow()
        } else {
            hideEdgeGlow()
        }
    }

    /**
     * Shows the edge-glow overlay window when voice is active.
     * Uses TYPE_ACCESSIBILITY_OVERLAY only when the manager is backed by a live
     * [MaxAiAccessibilityService] window token, falling back cleanly to
     * TYPE_APPLICATION_OVERLAY otherwise so [WindowManager.BadTokenException] cannot occur.
     */
    private fun showEdgeGlow() {
        val manager = edgeGlowOverlayManager ?: return
        val windowType = if (accessibilityServiceReference != null && isEdgeGlowBoundToService) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            if (!Settings.canDrawOverlays(context)) return
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
        manager.show(statusFlow = status, windowType = windowType)
        _isSystemEdgeGlowActive.value = manager.isShowing
    }

    /**
     * Fades out and detaches the edge-glow overlay when status leaves active voice states.
     * Does NOT destroy the manager — it will be reused for the next session.
     */
    private fun hideEdgeGlow() {
        edgeGlowOverlayManager?.hide()
        _isSystemEdgeGlowActive.value = false
    }

    fun autoResumeListening(delayBeforeStartMs: Long = 400L) {
        autoResumeJob?.cancel()
        autoResumeJob = serviceScope.launch {
            var attempts = 0
            while (speechRepository.isSpeaking.value && attempts < 30) {
                delay(200.milliseconds)
                attempts++
            }
            delay(delayBeforeStartMs)
            if (isSessionActive && !isProcessingCommand && !systemRepository.isMusicActive()) {
                Timber.d("VoiceAssistantController: Auto-resuming listening.")
                startListening(force = true)
            }
        }
    }

    fun startListening(force: Boolean = false) {
        if (!isSessionActive) {
            Timber.w("VoiceAssistantController: startListening ignored - Session not active.")
            return
        }
        if (speechRepository.isSpeaking.value && !force) return
        
        // --- PROACTIVE MEDIA BLOCKING ---
        if (systemRepository.isMusicActive() || systemRepository.isMediaAppForeground()) {
            val timeSinceMedia = System.currentTimeMillis() - lastMediaActionTime
            if (timeSinceMedia < MEDIA_COOLDOWN_MS) {
                Timber.d("VoiceAssistantController: Strict media block active. Blocking auto-listening loop.")
                _status.value = MaxAiStatus.Idle
                return
            }
        }

        // Don't interrupt proactive suggestions with "Starting..." state
        if (_status.value is MaxAiStatus.Proactive) return

        serviceScope.launch {
            if (!isSessionActive) return@launch
            if (!systemRepository.hasMicrophonePermission()) {
                if (!isSessionActive) return@launch
                Timber.e("VoiceAssistantController: Microphone permission missing")
                _status.value = MaxAiStatus.Error("Permission Denied")
                speechRepository.speak("Sir, I need microphone permission to hear your commands.")
                return@launch
            }
            
            if (!isSessionActive) return@launch
            // Set temporary "Starting..." state if repository isn't active yet
            if (!speechRepository.isMicActive.value) {
                _status.value = MaxAiStatus.Processing(0f)
            }
            
            speechRepository.startListening()
        }
    }

    fun processCommand(command: String) {
        if (!isSessionActive) {
            Timber.w("VoiceAssistantController: processCommand ignored - Session not active.")
            return
        }
        if (isProcessingCommand) {
            Timber.d("VoiceAssistantController: processCommand ignored - already processing a command.")
            return
        }
        isProcessingCommand = true
        suppressAutoResumeAfterSpeech = false
        activeCommandJob = serviceScope.launch {
            
            val cleanCommand = command.trim()
                .replace(Regex("^max ai\\s+", RegexOption.IGNORE_CASE), "")
                .replace(Regex("^max\\s+", RegexOption.IGNORE_CASE), "")
                .trim()
            
            var processedCommand = accessibilityServiceReference?.preprocessSpelling(cleanCommand) ?: cleanCommand
                
            // Clipboard Substitution
            if (processedCommand.lowercase().contains("copied text") && lastCopiedText != null) {
                processedCommand = processedCommand.lowercase().replace("copied text", lastCopiedText!!)
            }

            if (processedCommand.isEmpty()) {
                isProcessingCommand = false
                startListening()
                return@launch
            }

            try {
                _status.value = MaxAiStatus.Executing("Executing $processedCommand")
                Timber.d("VoiceAssistantController: Processing Command: '$processedCommand'")

                // 1. Try Rule-Based Fast Execution (Sync)
                val ruleHandled = accessibilityServiceReference?.executeRuleBasedCommand(processedCommand) ?: false
                if (ruleHandled) {
                    Timber.d("VoiceAssistantController: Command handled by rules.")
                    isProcessingCommand = false
                    autoResumeListening(delayBeforeStartMs = 600L)
                    return@launch
                }

                // 2. Complex AI Parsing (LLM)
                _status.value = MaxAiStatus.Executing("Thinking...")
                
                val history = ConversationManager.getContextSummary()
                val visualContext = if (accessibilityServiceReference != null) {
                    accessibilityRepository.useRootNode { root ->
                        VisionEngine.buildScreenDescription(
                            root,
                            context.resources.displayMetrics.widthPixels,
                            context.resources.displayMetrics.heightPixels,
                        )
                    }
                } else "Accessibility Disabled"

                val entityCtx = """{"accessibilityEnabled": ${accessibilityServiceReference != null}, "visualContext": "${visualContext.replace("\n", " ").replace("\"", "'")}", "clipboard": "${lastCopiedText?.take(1000)?.replace("\n", " ")?.replace("\"", "'")}"}"""
                
                val aiAction = aiRepository.parseCommand(cleanCommand, history, entityCtx)
                
                if (aiAction != null) {
                    Timber.d("VoiceAssistantController: Executing AI Action: ${aiAction.type}")
                    if (aiAction.type == "MEDIA") {
                        lastMediaActionTime = System.currentTimeMillis()
                    }
                    when (executeActionOutcome(aiAction)) {
                        com.maxai.jarvis.MaxAiAccessibilityService.ActionExecutionOutcome.EXECUTED -> Unit
                        com.maxai.jarvis.MaxAiAccessibilityService.ActionExecutionOutcome.CANCELLED_BY_USER -> Unit
                        com.maxai.jarvis.MaxAiAccessibilityService.ActionExecutionOutcome.FAILED -> {
                            if (aiAction.type != "CHAT") {
                                accessibilityServiceReference?.handleTeachingFailure(processedCommand)
                            }
                        }
                    }
                    ConversationManager.record(cleanCommand, aiAction, context)
                } else {
                    speechRepository.speakAndWait("Sir, I didn't quite get that.")
                    accessibilityServiceReference?.handleTeachingFailure(processedCommand)
                }
            } catch (e: CancellationException) {
                Timber.d("VoiceAssistantController: Command interrupted/cancelled cleanly.")
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Error processing command in Controller")
                speechRepository.speakAndWait("Sir, I encountered an error processing that.")
                accessibilityServiceReference?.handleTeachingFailure(processedCommand)
            } finally {
                Timber.d("VoiceAssistantController: Command processing finished.")
                if (activeCommandJob === coroutineContext[Job]) {
                    isProcessingCommand = false
                    if (_status.value !is MaxAiStatus.Listening && _status.value !is MaxAiStatus.Dictating) {
                        _status.value = MaxAiStatus.Idle
                    }
                    activeCommandJob = null
                    autoResumeListening(delayBeforeStartMs = 500L)
                }
            }
        }
    }

    private suspend fun executeActionOutcome(
        action: AiAction
    ): com.maxai.jarvis.MaxAiAccessibilityService.ActionExecutionOutcome {
        val isA11yRequired = isAccessibilityRequiredForVoiceAction(action)

        if (isA11yRequired && accessibilityServiceReference == null) {
            _accessibilityRecoveryNotice.value =
                "Hands-free screen control needs optional Accessibility enabled."
            speechRepository.speakAndWait(
                "Hands-free screen automation is off right now. Ask me directly in Chat, or enable optional Accessibility in Readiness Checklist."
            )
            return com.maxai.jarvis.MaxAiAccessibilityService.ActionExecutionOutcome.FAILED
        }

        val attachedService = accessibilityServiceReference
        return if (attachedService != null && (isA11yRequired || action.type == "SYSTEM_CONTROL")) {
            _accessibilityRecoveryNotice.value = null
            attachedService.executeAiAction(action)
        } else {
            val ok = when (action.type) {
                "SYSTEM_CONTROL" -> {
                    handleSystemControl(action)
                    true
                }
                "SEARCH" -> {
                    val query = (action.value ?: action.target).orEmpty().trim()
                    if (query.isNotEmpty()) {
                        val url = "https://www.google.com/search?q=${android.net.Uri.encode(query)}"
                        val launched = RestrictedSettingsHelper.safeStartActivity(
                            context,
                            Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)),
                            "Web Search"
                        )
                        if (!launched) {
                            speechRepository.speakAndWait("No browser found to search for $query.")
                        }
                        launched
                    } else {
                        false
                    }
                }
                "CALL" -> {
                    val targetName = action.target.orEmpty().trim()
                    val matchedNumber = resolveContactOrDialableNumber(targetName)
                    val dialUri = if (!matchedNumber.isNullOrBlank()) {
                        android.net.Uri.parse("tel:$matchedNumber")
                    } else {
                        android.net.Uri.parse("tel:")
                    }
                    val opened = RestrictedSettingsHelper.safeStartActivity(
                        context,
                        Intent(Intent.ACTION_DIAL, dialUri),
                        "Phone Dialer"
                    )
                    speechRepository.speakAndWait(
                        if (opened) {
                            if (matchedNumber != null) "Opening dialer for $targetName." else "Opening phone dialer."
                        } else {
                            "No phone dialer app found on this device."
                        }
                    )
                    opened
                }
                "MESSAGING" -> {
                    val recipient = action.recipient.orEmpty().trim()
                    val messageBody = action.message.orEmpty().trim()
                    val resolvedNumber = resolveContactOrDialableNumber(recipient)
                    val smsUri = if (!resolvedNumber.isNullOrBlank()) {
                        android.net.Uri.parse("smsto:${android.net.Uri.encode(resolvedNumber)}")
                    } else {
                        android.net.Uri.parse("smsto:")
                    }
                    val smsIntent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
                        if (messageBody.isNotEmpty()) {
                            putExtra("sms_body", messageBody)
                        }
                    }
                    val opened = RestrictedSettingsHelper.safeStartActivity(
                        context,
                        smsIntent,
                        "Messages"
                    )
                    speechRepository.speakAndWait(
                        if (opened) {
                            if (recipient.isNotEmpty()) "Opening Messages for $recipient." else "Opening Messages composer."
                        } else {
                            "No messaging app found on this device."
                        }
                    )
                    opened
                }
                "MEDIA" -> {
                    val query = (action.value ?: "").trim()
                    if (query.isNotEmpty()) {
                        val mediaIntent = Intent(
                            Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://www.youtube.com/results?search_query=${android.net.Uri.encode(query)}")
                        )
                        RestrictedSettingsHelper.safeStartActivity(context, mediaIntent, "YouTube")
                    } else {
                        false
                    }
                }
                "CHAT" -> {
                    val resp = action.response ?: "Yes, sir?"
                    _status.value = MaxAiStatus.Executing(resp)
                    speechRepository.speakAndWait(resp)
                    true
                }
                "DICTATION" -> {
                    _accessibilityRecoveryNotice.value =
                        "Dictation into other apps needs optional Accessibility enabled."
                    speechRepository.speakAndWait("Sir, dictation requires optional Accessibility permission to type into other apps.")
                    false
                }
                else -> {
                    val resp = action.response ?: "Task completed, sir."
                    _status.value = MaxAiStatus.Executing(resp)
                    speechRepository.speakAndWait(resp)
                    true
                }
            }
            if (ok) {
                com.maxai.jarvis.MaxAiAccessibilityService.ActionExecutionOutcome.EXECUTED
            } else {
                com.maxai.jarvis.MaxAiAccessibilityService.ActionExecutionOutcome.FAILED
            }
        }
    }

    private fun resolveContactOrDialableNumber(target: String): String? {
        if (target.isBlank()) return null
        val contactMatch = runCatching {
            com.maxai.jarvis.ContactManager.findContactMatches(context, target).firstOrNull()?.number
        }.getOrNull()
        return contactMatch?.takeIf { it.isNotBlank() } ?: extractDialablePhoneNumber(target)
    }

    private fun handleSystemControl(action: AiAction) {
        val target = action.target ?: ""
        val value = action.value ?: ""
        when (target) {
            "flashlight" -> systemRepository.toggleFlashlight(value == "on")
            "volume" -> {
                val percentage = value.filter { it.isDigit() }.toIntOrNull() ?: 50
                systemRepository.setVolume(percentage)
            }
            "battery" -> speechRepository.speak(systemRepository.getBatteryStatus())
        }
    }
}

private val ACCESSIBILITY_DRIVEN_MESSAGING_APPS = setOf(
    "whatsapp",
    "telegram",
    "instagram",
    "snapchat",
    "signal",
    "messenger"
)

private val LOCAL_SYSTEM_TARGETS = setOf("flashlight", "volume", "battery")

internal fun isAccessibilityRequiredForVoiceAction(action: AiAction): Boolean = when (action.type) {
    "MESSAGING" -> action.platform
        ?.trim()
        ?.lowercase()
        ?.let { it.isNotEmpty() && it in ACCESSIBILITY_DRIVEN_MESSAGING_APPS }
        ?: false
    "AUTOMATION",
    "OPEN_APP",
    "VISION",
    "CALENDAR",
    "SEMANTIC_CLICK",
    "NAVIGATION",
    "EXTRACT_DATA",
    "AUTO_SCROLL",
    "DICTATION",
    "ALARM",
    "TIMER",
    "STOPWATCH",
    "NOTE",
    "TRANSLATION",
    "CALCULATION",
    "ROUTINE" -> true
    "SYSTEM_CONTROL" -> action.target !in LOCAL_SYSTEM_TARGETS
    else -> false
}

internal fun extractDialablePhoneNumber(rawTarget: String?): String? {
    val trimmed = rawTarget?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val hasLeadingPlus = trimmed.startsWith("+")
    val digitsOnly = buildString {
        trimmed.forEachIndexed { idx, ch ->
            when {
                ch.isDigit() -> append(ch)
                ch == ' ' || ch == '-' || ch == '(' || ch == ')' -> Unit
                ch == '+' && idx == 0 -> Unit
                else -> return null
            }
        }
    }
    if (digitsOnly.length < 3) return null
    return if (hasLeadingPlus) "+$digitsOnly" else digitsOnly
}
