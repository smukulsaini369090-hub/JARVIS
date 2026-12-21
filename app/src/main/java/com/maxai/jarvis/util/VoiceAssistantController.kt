package com.maxai.jarvis.util

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import com.google.gson.JsonObject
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
    private var lastCopiedAtMs: Long = 0L
    private var clipboardDismissJob: Job? = null
    @androidx.annotation.VisibleForTesting
    internal var currentTimeMsProvider: () -> Long = System::currentTimeMillis
    private var lastMediaActionTime = 0L
    private var mediaMonitorJob: Job? = null
    private var retryListeningJob: Job? = null
    private var autoResumeJob: Job? = null
    private var activeCommandJob: Job? = null

    private var accessibilityServiceReference: com.maxai.jarvis.MaxAiAccessibilityService? = null
    private var isSessionActive = false
    private var transientTimeoutRetries = 0
    private var consecutiveSpeechErrors = 0
    private var busyRetryUsed = false
    private var cachedCanDrawOverlays: Boolean = false
    private var lastEdgeGlowSemanticClass: Class<*>? = null
    private var heartbeatJob: Job? = null

    companion object {
        private const val MEDIA_COOLDOWN_MS = 6000L // 6 seconds immunity after playing music
        private const val MAX_TRANSIENT_TIMEOUT_RETRIES = 1
        internal const val MAX_CONSECUTIVE_SPEECH_ERRORS = 5
        private const val MIC_HEARTBEAT_INTERVAL_MS = 15_000L
        internal const val CLIPBOARD_CONTEXT_TTL_MS = 120_000L
        internal const val CLIPBOARD_TEXT_PLACEHOLDER = "{{CLIPBOARD_TEXT}}"
        internal const val CMD_SUMMARIZE_CLIPBOARD = "summarize copied text"
        internal const val CMD_SAVE_MEMORY_CLIPBOARD = "save to memory: $CLIPBOARD_TEXT_PLACEHOLDER"
        internal const val CMD_TRANSLATE_CLIPBOARD = "translate copied text"
        internal const val CMD_ANALYZE_CLIPBOARD = "search for $CLIPBOARD_TEXT_PLACEHOLDER"

        private val EMAIL_STRICT_REGEX = Regex("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}")
        private val ADDRESS_KEYWORD_REGEX = Regex(
            "\\b(pincode|pin code|sector|road|street|avenue|marg|nagar)\\b",
            RegexOption.IGNORE_CASE
        )
        private val CLIPBOARD_REFERENCE_REGEX = Regex(
            "\\b(copied text|clipboard|that text|this text|paste|what i copied|copy kiya)\\b",
            RegexOption.IGNORE_CASE
        )
        private val COPIED_TEXT_TOKEN_REGEX = Regex("\\bcopied text\\b", RegexOption.IGNORE_CASE)

        internal fun shouldOfferSaveMemoryChip(text: String): Boolean {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return false
            if (trimmed.startsWith("upi://", ignoreCase = true)) return false
            return EMAIL_STRICT_REGEX.containsMatchIn(trimmed) ||
                ADDRESS_KEYWORD_REGEX.containsMatchIn(trimmed)
        }

        internal fun getFreshCopiedText(text: String?, copiedAtMs: Long, nowMs: Long): String? {
            if (text.isNullOrBlank() || copiedAtMs <= 0L) return null
            if (nowMs < copiedAtMs) return null
            if (nowMs - copiedAtMs > CLIPBOARD_CONTEXT_TTL_MS) return null
            return text
        }

        internal fun promptReferencesClipboard(prompt: String): Boolean {
            return prompt.contains(CLIPBOARD_TEXT_PLACEHOLDER) ||
                CLIPBOARD_REFERENCE_REGEX.containsMatchIn(prompt)
        }

        internal fun expandClipboardCommand(command: String, freshClipboard: String?): Pair<String, Boolean> {
            if (command.contains(CLIPBOARD_TEXT_PLACEHOLDER)) {
                return if (freshClipboard != null) {
                    command.replace(CLIPBOARD_TEXT_PLACEHOLDER, freshClipboard) to true
                } else {
                    "" to true
                }
            }
            if (COPIED_TEXT_TOKEN_REGEX.containsMatchIn(command) && freshClipboard != null) {
                return COPIED_TEXT_TOKEN_REGEX.replace(
                    command,
                    Regex.escapeReplacement(freshClipboard)
                ) to true
            }
            return command to false
        }

        internal fun buildEntityContextJson(
            accessibilityEnabled: Boolean,
            visualContext: String,
            prompt: String,
            freshClipboard: String?
        ): String {
            return JsonObject().apply {
                addProperty("accessibilityEnabled", accessibilityEnabled)
                addProperty("visualContext", visualContext)
                if (!freshClipboard.isNullOrBlank() && promptReferencesClipboard(prompt)) {
                    addProperty("clipboard", PiiMaskingEngine.sanitize(freshClipboard).take(1000))
                }
            }.toString()
        }

        internal fun mapSpeechErrorToUserMessage(error: Int): String = when (error) {
            android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                "Microphone permission needed"
            android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                "Microphone is busy — try again"
            android.speech.SpeechRecognizer.ERROR_NETWORK,
            android.speech.SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                "Connection timed out — try again or type"
            android.speech.SpeechRecognizer.ERROR_CLIENT ->
                "Voice input interrupted — tap to retry"
            android.speech.SpeechRecognizer.ERROR_SERVER ->
                "Speech service unavailable — try again or type"
            10 -> "Too many voice requests — wait a moment"
            else -> "Couldn't hear clearly — tap to retry"
        }

        private val CONVERSATIONAL_QUESTION_PREFIXES = listOf(
            "what ", "how ", "why ", "when ", "where ", "who ", "explain ",
            "write ", "create ", "draft ", "summarize ", "list ", "give ", "tell me about "
        )

        private val EXPLICIT_COMMAND_VERBS = listOf(
            "turn on ", "turn off ", "switch on ", "switch off ",
            "enable ", "disable ", "open ", "launch ", "start ",
            "set ", "check ", "toggle ", "mute ", "unmute ",
            "scroll ", "swipe ", "tap ", "click ", "go back", "go home",
            "play ", "pause ", "dial ", "call "
        )

        internal fun isExplicitDeviceCommand(rawPrompt: String): Boolean {
            val clean = rawPrompt.trim()
                .replace(Regex("^max ai\\s+", RegexOption.IGNORE_CASE), "")
                .replace(Regex("^max\\s+", RegexOption.IGNORE_CASE), "")
                .trim()
                .lowercase()
            if (clean.isEmpty() || clean.endsWith("?")) return false
            if (CONVERSATIONAL_QUESTION_PREFIXES.any { clean.startsWith(it) }) return false
            if (clean.split(Regex("\\s+")).size > 12) return false
            return EXPLICIT_COMMAND_VERBS.any { clean.startsWith(it) } ||
                clean == "back" || clean == "home"
        }
    }

    fun hasAttachedAccessibilityService(): Boolean = accessibilityServiceReference != null

    /**
     * Executes explicit offline/device commands submitted from Chat or Command Library directly
     * without failing when a cloud Gemini API key is unconfigured or burning cloud chat tokens.
     * Returns null for general conversational questions so normal streaming Q&A proceeds untouched.
     */
    suspend fun executeDirectCommandFromChat(rawCommand: String): String? {
        if (!isExplicitDeviceCommand(rawCommand)) return null
        val cleanCommand = rawCommand.trim()
            .replace(Regex("^max ai\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^max\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleanCommand.isEmpty()) return null

        val action = MessageParser.parse(cleanCommand)
            ?: MessageParser.parseSimple(context, cleanCommand)
            ?: return null
        if (action.type == "CHAT") return null

        val ruleHandled = accessibilityServiceReference?.executeRuleBasedCommand(cleanCommand) ?: false
        if (ruleHandled) {
            return "Executed **$cleanCommand**."
        }

        return when (executeActionOutcome(action)) {
            com.maxai.jarvis.MaxAiAccessibilityService.ActionExecutionOutcome.EXECUTED -> {
                "Done — **$cleanCommand**."
            }
            com.maxai.jarvis.MaxAiAccessibilityService.ActionExecutionOutcome.CANCELLED_BY_USER ->
                "Cancelled **$cleanCommand**."
            com.maxai.jarvis.MaxAiAccessibilityService.ActionExecutionOutcome.FAILED -> {
                if (isAccessibilityRequiredForVoiceAction(action) && accessibilityServiceReference == null) {
                    "Screen automation for **$cleanCommand** requires the optional Accessibility Service. Tap **Enable Accessibility** below or enable it in Readiness Checklist."
                } else {
                    "Could not execute **$cleanCommand** right now on this device."
                }
            }
        }
    }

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
                    transientTimeoutRetries = 0
                    consecutiveSpeechErrors = 0
                    busyRetryUsed = false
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
            speechRepository.recognitionError.collect { error ->
                if (error != null) {
                    val isTimeout = error == android.speech.SpeechRecognizer.ERROR_NO_MATCH ||
                        error == android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT

                    if (isTimeout) {
                        Timber.d("VoiceAssistantController: Speech Timeout/No-Match")
                        _status.value = MaxAiStatus.Idle
                    } else {
                        // Single bounded retry on ERROR_RECOGNIZER_BUSY (e.g. Vosk finishing HAL release)
                        if (error == android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY && !busyRetryUsed && isSessionActive) {
                            busyRetryUsed = true
                            retryListeningJob?.cancel()
                            retryListeningJob = serviceScope.launch {
                                delay(220.milliseconds)
                                if (isSessionActive && !speechRepository.isSpeaking.value) {
                                    startListening(force = true)
                                }
                            }
                            return@collect
                        }
                        consecutiveSpeechErrors++
                        Timber.e("VoiceAssistantController: Speech Error ($consecutiveSpeechErrors): $error")
                        val errorMessage = mapSpeechErrorToUserMessage(error)
                        _status.value = MaxAiStatus.Error(errorMessage)
                    }

                    if (error == android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        retryListeningJob?.cancel()
                        retryListeningJob = null
                        speechRepository.cancelListening()
                        return@collect
                    }

                    // --- MEDIA AWARE RETRY BLOCK ---
                    if (systemRepository.isMusicActive() || systemRepository.isMediaAppForeground()) {
                        Timber.w("VoiceAssistantController: Error during media playback. Aborting auto-retry loop.")
                        retryListeningJob?.cancel()
                        retryListeningJob = null
                        speechRepository.cancelListening()
                        _status.value = MaxAiStatus.Idle
                        return@collect
                    }

                    // --- TRANSIENT (NO-ACCESSIBILITY) AUTO-CLEANUP ---
                    // Never spin forever on an idle or error retry loop when Accessibility is OFF;
                    // allow at most 1 brief timeout retry and otherwise release mic back to WakeWordService.
                    if (startedFromInAppUi && accessibilityServiceReference == null) {
                        retryListeningJob?.cancel()
                        retryListeningJob = serviceScope.launch {
                            if (isTimeout && transientTimeoutRetries < MAX_TRANSIENT_TIMEOUT_RETRIES) {
                                transientTimeoutRetries++
                                delay(350.milliseconds)
                                if (isSessionActive && !isProcessingCommand && !speechRepository.isSpeaking.value) {
                                    startListening(force = true)
                                }
                            } else {
                                if (!isTimeout) delay(900.milliseconds)
                                if (isSessionActive && !isProcessingCommand &&
                                    _status.value !is MaxAiStatus.Listening &&
                                    _status.value !is MaxAiStatus.Dictating
                                ) {
                                    stopInAppSession()
                                }
                            }
                        }
                        return@collect
                    }

                    // Hard cap on consecutive non-timeout errors (never reset on null emissions from resetState())
                    if (!isTimeout && consecutiveSpeechErrors >= MAX_CONSECUTIVE_SPEECH_ERRORS) {
                        retryListeningJob?.cancel()
                        retryListeningJob = null
                        speechRepository.cancelListening()
                        _status.value = MaxAiStatus.Error("Listening paused after repeated errors — tap to retry")
                        serviceScope.launch {
                            delay(2500.milliseconds)
                            if (_status.value is MaxAiStatus.Error) {
                                _status.value = MaxAiStatus.Idle
                            }
                        }
                        return@collect
                    }

                    // Special handling for rate limit (Error 10) with exponential backoff + jitter
                    val baseDelay = if (error == 10) 3000L else if (isTimeout) 500L else 1000L
                    val expFactor = if (isTimeout) 1 else (1 shl (consecutiveSpeechErrors.coerceIn(1, 5) - 1))
                    val jitter = if (isTimeout) 0L else (0L..350L).random()
                    val delayTime = baseDelay * expFactor + jitter
                    retryListeningJob?.cancel()
                    retryListeningJob = serviceScope.launch {
                        delay(delayTime.milliseconds)
                        if (isSessionActive && !speechRepository.isSpeaking.value &&
                            (isTimeout || consecutiveSpeechErrors < MAX_CONSECUTIVE_SPEECH_ERRORS)
                        ) {
                            startListening()
                        }
                    }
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
                } else if (startedFromInAppUi && accessibilityServiceReference == null) {
                    if (isSessionActive && !isProcessingCommand) {
                        stopInAppSession()
                    }
                } else {
                    // Speech finished during an active Accessibility voice session -> auto-resume listening smoothly
                    autoResumeListening(delayBeforeStartMs = 500L)
                }
            }
        }
    }

    fun updateStatus(newStatus: MaxAiStatus) {
        _status.value = newStatus
    }

    fun handleClipboardChange(text: String) {
        if (!isSessionActive || text.isBlank()) return
        lastCopiedText = text
        lastCopiedAtMs = currentTimeMsProvider()
        clipboardDismissJob?.cancel()

        val chips = mutableListOf<com.maxai.jarvis.overlay.ClipboardChip>()
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }.size
        if (words > 8) {
            chips.add(com.maxai.jarvis.overlay.ClipboardChip("Summarize", CMD_SUMMARIZE_CLIPBOARD))
        }
        if (shouldOfferSaveMemoryChip(text)) {
            chips.add(com.maxai.jarvis.overlay.ClipboardChip("Save Memory", CMD_SAVE_MEMORY_CLIPBOARD))
        }
        chips.add(com.maxai.jarvis.overlay.ClipboardChip("Translate", CMD_TRANSLATE_CLIPBOARD))
        chips.add(com.maxai.jarvis.overlay.ClipboardChip("Analyze", CMD_ANALYZE_CLIPBOARD))

        // Never expose raw copied characters on the floating overlay pill (shoulder-surfing guard)
        _status.value = com.maxai.jarvis.overlay.MaxAiStatus.Clipboard("Text copied", chips)

        clipboardDismissJob = serviceScope.launch {
            delay(10.seconds)
            if (_status.value is com.maxai.jarvis.overlay.MaxAiStatus.Clipboard) {
                _status.value = com.maxai.jarvis.overlay.MaxAiStatus.Idle
                if (isSessionActive && !systemRepository.isMusicActive() && !systemRepository.isMediaAppForeground()) {
                    startListening()
                }
            }
        }
    }

    /**
     * Side-effect-free cleanup invoked by LocalDataWiper, "clear clipboard", session stop,
     * and service teardown: cancels pending dismiss timers, clears in-memory clipboard PII,
     * and dismisses any active Clipboard pill without starting TTS or voice sessions.
     */
    fun clearTransientClipboardState() {
        clipboardDismissJob?.cancel()
        clipboardDismissJob = null
        lastCopiedText = null
        lastCopiedAtMs = 0L
        if (_status.value is com.maxai.jarvis.overlay.MaxAiStatus.Clipboard) {
            _status.value = com.maxai.jarvis.overlay.MaxAiStatus.Idle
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
        heartbeatJob?.cancel()
        heartbeatJob = null
        retryListeningJob?.cancel()
        retryListeningJob = null
        autoResumeJob?.cancel()
        autoResumeJob = null
        clearTransientClipboardState()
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

    private fun ensureMicHeartbeatStarted() {
        if (heartbeatJob?.isActive == true) return
        heartbeatJob = serviceScope.launch {
            while (isSessionActive) {
                delay(MIC_HEARTBEAT_INTERVAL_MS.milliseconds)
                val st = _status.value
                val activeWork = isDictationMode || isProcessingCommand || speechRepository.isSpeaking.value ||
                    st is MaxAiStatus.Dictating || st is MaxAiStatus.Processing || st is MaxAiStatus.Executing
                if (activeWork) {
                    speechRepository.sendMicHeartbeat()
                }
            }
        }
    }

    private fun refreshOverlayPermissionCache() {
        cachedCanDrawOverlays = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
    }

    fun startSession() {
        if (isSessionActive) {
            Timber.d("VoiceAssistantController: startSession ignored - session already active.")
            return
        }
        suppressAutoResumeAfterSpeech = false
        consecutiveSpeechErrors = 0
        busyRetryUsed = false
        refreshOverlayPermissionCache()
        lastEdgeGlowSemanticClass = null
        isSessionActive = true
        ensureMediaMonitoringStarted()
        ensureMicHeartbeatStarted()
        serviceScope.launch {
            if (!isSessionActive) return@launch
            Timber.d("VoiceAssistantController: Starting Session")
            val attachedService = accessibilityServiceReference
            val canAttachOverlay = attachedService != null ||
                runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)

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
            Timber.d("VoiceAssistantController: Pill tapped while listening -> Deactivating.")
            if (startedFromInAppUi && accessibilityServiceReference == null) {
                stopInAppSession()
            } else {
                retryListeningJob?.cancel()
                autoResumeJob?.cancel()
                speechRepository.cancelListening()
                _status.value = MaxAiStatus.Idle
            }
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
    /**
     * Activates overlay/voice listening cleanly on wake-word detection ("Hey Max") or Assistant
     * trigger whether or not the optional AccessibilityService is enabled.
     * When Accessibility is OFF, enters a transient overlay/voice session that auto-releases the
     * microphone back to [com.maxai.jarvis.service.MaxWakeWordService] on completion or timeout.
     */
    fun activateFromWakeWord() {
        serviceScope.launch {
            if (!isSessionActive) {
                startedFromInAppUi = accessibilityServiceReference == null
                transientTimeoutRetries = 0
                startSession()
                return@launch
            }
            val current = _status.value
            if (current is MaxAiStatus.Listening || current is MaxAiStatus.Dictating) {
                Timber.d("VoiceAssistantController: activateFromWakeWord ignored - already listening.")
                return@launch
            }
            val wasSpeakingOrBusy = speechRepository.isSpeaking.value ||
                current is MaxAiStatus.Executing ||
                current is MaxAiStatus.Processing
            suppressAutoResumeAfterSpeech = false
            transientTimeoutRetries = 0
            retryListeningJob?.cancel()
            autoResumeJob?.cancel()
            speechRepository.stopSpeaking()
            speechRepository.cancelListening()
            interruptActiveCommand()
            if (wasSpeakingOrBusy) {
                autoResumeListening(delayBeforeStartMs = 180L)
            } else {
                startListening(force = true)
            }
        }
    }

    /**
     * Shared entry point for Quick Settings tile, Default Digital Assistant session, and
     * floating trigger clicks regardless of Accessibility connection state.
     */
    fun toggleFromExternalTrigger() {
        serviceScope.launch {
            if (hasAttachedAccessibilityService()) {
                handlePillTap()
            } else if (isSessionActive) {
                val current = _status.value
                if (current is MaxAiStatus.Listening ||
                    current is MaxAiStatus.Dictating ||
                    current is MaxAiStatus.Processing
                ) {
                    stopInAppSession()
                } else {
                    activateFromWakeWord()
                }
            } else {
                activateFromWakeWord()
            }
        }
    }

    fun toggleVoiceFromUi() {
        if (!isSessionActive) {
            startedFromInAppUi = accessibilityServiceReference == null
            transientTimeoutRetries = 0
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
        consecutiveSpeechErrors = 0
        busyRetryUsed = false
        lastEdgeGlowSemanticClass = null
        mediaMonitorJob?.cancel()
        mediaMonitorJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        retryListeningJob?.cancel()
        retryListeningJob = null
        autoResumeJob?.cancel()
        autoResumeJob = null
        clearTransientClipboardState()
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
        val statusClass = status::class.java
        if (statusClass == lastEdgeGlowSemanticClass) {
            // Skip 30 Hz binder IPC & redundant StateFlow writes on RMS-only updates.
            return
        }
        lastEdgeGlowSemanticClass = statusClass
        refreshOverlayPermissionCache()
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
            if (!cachedCanDrawOverlays) return
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
        runCatching {
            manager.show(statusFlow = status, windowType = windowType)
        }.onFailure { err ->
            Timber.w(err, "EdgeGlowOverlayManager.show failed cleanly")
        }
        val showing = manager.isShowing
        if (_isSystemEdgeGlowActive.value != showing) {
            _isSystemEdgeGlowActive.value = showing
        }
    }

    /**
     * Fades out and detaches the edge-glow overlay when status leaves active voice states.
     * Does NOT destroy the manager — it will be reused for the next session.
     */
    private fun hideEdgeGlow() {
        edgeGlowOverlayManager?.hide()
        if (_isSystemEdgeGlowActive.value) {
            _isSystemEdgeGlowActive.value = false
        }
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
            
            val freshClipboard = getFreshCopiedText(lastCopiedText, lastCopiedAtMs, currentTimeMsProvider())
            if (lastCopiedText != null && freshClipboard == null) {
                lastCopiedText = null
                lastCopiedAtMs = 0L
            }

            if (cleanCommand.contains(CLIPBOARD_TEXT_PLACEHOLDER) && freshClipboard == null) {
                Timber.d("VoiceAssistantController: Clipboard placeholder expired or cleared.")
                speechRepository.speakAndWait("Clipboard text expired or was cleared.")
                isProcessingCommand = false
                if (activeCommandJob === coroutineContext[Job]) {
                    activeCommandJob = null
                }
                return@launch
            }

            var processedCommand = accessibilityServiceReference?.preprocessSpelling(cleanCommand) ?: cleanCommand
            val (expandedCommand, _) = expandClipboardCommand(processedCommand, freshClipboard)
            processedCommand = expandedCommand
            val displayCommand = PiiMaskingEngine.sanitize(cleanCommand)

            if (processedCommand.isEmpty()) {
                isProcessingCommand = false
                startListening()
                return@launch
            }

            try {
                _status.value = MaxAiStatus.Executing("Executing $displayCommand")
                Timber.d("VoiceAssistantController: Processing Command: '$displayCommand'")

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

                val entityCtx = buildEntityContextJson(
                    accessibilityEnabled = accessibilityServiceReference != null,
                    visualContext = visualContext,
                    prompt = cleanCommand,
                    freshClipboard = freshClipboard
                )
                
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
                                accessibilityServiceReference?.handleTeachingFailure(displayCommand)
                            }
                        }
                    }
                    ConversationManager.record(cleanCommand, aiAction, context)
                } else {
                    speechRepository.speakAndWait("Sir, I didn't quite get that.")
                    accessibilityServiceReference?.handleTeachingFailure(displayCommand)
                }
            } catch (e: CancellationException) {
                Timber.d("VoiceAssistantController: Command interrupted/cancelled cleanly.")
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Error processing command in Controller")
                speechRepository.speakAndWait("Sir, I encountered an error processing that.")
                accessibilityServiceReference?.handleTeachingFailure(displayCommand)
            } finally {
                Timber.d("VoiceAssistantController: Command processing finished.")
                if (activeCommandJob === coroutineContext[Job]) {
                    isProcessingCommand = false
                    if (_status.value !is MaxAiStatus.Listening && _status.value !is MaxAiStatus.Dictating) {
                        _status.value = MaxAiStatus.Idle
                    }
                    activeCommandJob = null
                    if (startedFromInAppUi && accessibilityServiceReference == null) {
                        var waitTicks = 0
                        while (speechRepository.isSpeaking.value && waitTicks < 50) {
                            delay(200.milliseconds)
                            waitTicks++
                        }
                        delay(300.milliseconds)
                        if (isSessionActive && !isProcessingCommand &&
                            _status.value !is MaxAiStatus.Listening &&
                            _status.value !is MaxAiStatus.Dictating
                        ) {
                            stopInAppSession()
                        }
                    } else {
                        autoResumeListening(delayBeforeStartMs = 500L)
                    }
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
                "OPEN_APP" -> {
                    val targetName = action.target.orEmpty().trim()
                    val opened = launchAppWithoutAccessibility(targetName)
                    speechRepository.speakAndWait(
                        if (opened) "Opening $targetName." else "Sir, I couldn't find $targetName on this device."
                    )
                    opened
                }
                "ALARM" -> {
                    val time = action.time.orEmpty()
                    val okAlarm = TimeManager.setAlarm(context, time, action.target)
                    speechRepository.speakAndWait(
                        if (okAlarm) "Sir, I have set an alarm for $time." else "Unable to set alarm right now."
                    )
                    okAlarm
                }
                "TIMER" -> {
                    val seconds = action.value?.toIntOrNull()?.coerceAtLeast(1) ?: 60
                    val okTimer = TimeManager.setTimer(context, seconds, action.target)
                    speechRepository.speakAndWait(
                        if (okTimer) "Sir, I started a timer." else "Unable to open Clock to start a timer."
                    )
                    okTimer
                }
                "STOPWATCH" -> {
                    val okSw = TimeManager.controlStopwatch(context, action.value ?: "start")
                    speechRepository.speakAndWait(
                        if (okSw) "Opening Clock stopwatch." else "Unable to open Clock app."
                    )
                    okSw
                }
                "CALENDAR" -> {
                    val title = (action.title ?: action.target).orEmpty().trim()
                    val okCal = TimeManager.createCalendarEvent(context, title, action.time.orEmpty())
                    speechRepository.speakAndWait(
                        if (okCal) "Opening calendar." else "Unable to open calendar app."
                    )
                    okCal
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
                    val platform = (action.target ?: "YouTube").trim()
                    if (query.isNotEmpty()) {
                        val smartOk = runCatching {
                            SmartLaunchManager(context).playMedia(platform, query)
                        }.getOrDefault(false)
                        if (smartOk) {
                            true
                        } else {
                            val mediaIntent = Intent(
                                Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://www.youtube.com/results?search_query=${android.net.Uri.encode(query)}")
                            )
                            RestrictedSettingsHelper.safeStartActivity(context, mediaIntent, "YouTube")
                        }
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

    private fun launchAppWithoutAccessibility(targetName: String): Boolean {
        val intent = resolveAppLaunchIntentWithoutAccessibility(context, targetName) ?: return false
        return RestrictedSettingsHelper.safeStartActivity(
            context,
            intent,
            targetName.ifBlank { "App" }
        )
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
    "VISION",
    "SEMANTIC_CLICK",
    "NAVIGATION",
    "EXTRACT_DATA",
    "AUTO_SCROLL",
    "DICTATION",
    "NOTE",
    "TRANSLATION",
    "CALCULATION",
    "ROUTINE" -> true
    "SYSTEM_CONTROL" -> action.target !in LOCAL_SYSTEM_TARGETS
    else -> false
}

internal sealed interface DirectLaunchSpec {
    data class SystemAction(val action: String) : DirectLaunchSpec
    data class AppTarget(val knownPackage: String?, val query: String) : DirectLaunchSpec
}

internal fun resolveDirectLaunchSpec(rawTarget: String): DirectLaunchSpec? {
    val clean = rawTarget.trim()
    if (clean.isEmpty()) return null
    val lower = clean.lowercase()

    return when {
        lower.contains("accessibility") -> DirectLaunchSpec.SystemAction(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        lower == "settings" || lower == "system settings" || lower == "device settings" ->
            DirectLaunchSpec.SystemAction(Settings.ACTION_SETTINGS)
        lower == "clock" || lower == "alarms" || lower == "alarm" ->
            DirectLaunchSpec.SystemAction(android.provider.AlarmClock.ACTION_SHOW_ALARMS)
        lower == "phone" || lower == "dialer" ->
            DirectLaunchSpec.SystemAction(Intent.ACTION_DIAL)
        else -> DirectLaunchSpec.AppTarget(knownPackage = KNOWN_APP_PACKAGES[lower], query = clean)
    }
}

internal fun resolveAppLaunchIntentWithoutAccessibility(context: Context, rawTarget: String): Intent? {
    return when (val spec = resolveDirectLaunchSpec(rawTarget)) {
        null -> null
        is DirectLaunchSpec.SystemAction -> Intent(spec.action)
        is DirectLaunchSpec.AppTarget -> {
            val pm = runCatching { context.packageManager }.getOrNull() ?: return null
            if (spec.knownPackage != null) {
                pm.getLaunchIntentForPackage(spec.knownPackage)?.let { return it }
            }
            pm.getLaunchIntentForPackage(spec.query)?.let { return it }

            val lower = spec.query.lowercase()
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolvedPkg = runCatching { pm.queryIntentActivities(launcherIntent, 0) }
                .getOrDefault(emptyList())
                .firstOrNull { info ->
                    runCatching { info.loadLabel(pm).toString().lowercase().contains(lower) }.getOrDefault(false)
                }
                ?.activityInfo
                ?.packageName
            resolvedPkg?.let { pm.getLaunchIntentForPackage(it) }
        }
    }
}

private val KNOWN_APP_PACKAGES = mapOf(
    "youtube" to "com.google.android.youtube",
    "spotify" to "com.spotify.music",
    "whatsapp" to "com.whatsapp",
    "telegram" to "org.telegram.messenger",
    "instagram" to "com.instagram.android",
    "chrome" to "com.android.chrome",
    "gmail" to "com.google.android.gm",
    "maps" to "com.google.android.apps.maps",
    "google maps" to "com.google.android.apps.maps"
)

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
