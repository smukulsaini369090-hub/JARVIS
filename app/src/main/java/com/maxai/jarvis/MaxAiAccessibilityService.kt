package com.maxai.jarvis

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Path
import android.graphics.Rect
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.RequiresApi
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.maxai.jarvis.data.db.CustomActionDao
import com.maxai.jarvis.data.model.ActionType
import com.maxai.jarvis.data.model.CustomAction
import com.maxai.jarvis.data.model.CustomStep
import com.maxai.jarvis.data.repository.AccessibilityRepository
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.data.repository.ProductivityRepository
import com.maxai.jarvis.data.repository.SpeechRepository
import com.maxai.jarvis.data.repository.SystemRepository
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.overlay.MaxAiGridOverlayManager
import com.maxai.jarvis.overlay.MaxAiLabelOverlayManager
import com.maxai.jarvis.overlay.MaxAiOverlayManager
import com.maxai.jarvis.overlay.MaxAiStatus
import com.maxai.jarvis.overlay.TeachingOverlayManager
import com.maxai.jarvis.overlay.FloatingWidgetManager
import com.maxai.jarvis.overlay.HitlOutcome
import com.maxai.jarvis.overlay.HitlOverlayManager
import com.maxai.jarvis.util.*
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@AndroidEntryPoint
class MaxAiAccessibilityService : AccessibilityService(), LifecycleOwner {

    @Inject lateinit var accessibilityRepository: AccessibilityRepository
    @Inject lateinit var speechRepository: SpeechRepository
    @Inject lateinit var aiRepository: AiRepository
    @Inject lateinit var systemRepository: SystemRepository
    @Inject lateinit var voiceAssistantController: VoiceAssistantController
    lateinit var overlayManager: MaxAiOverlayManager
    lateinit var labelOverlayManager: MaxAiLabelOverlayManager
    lateinit var gridOverlayManager: MaxAiGridOverlayManager
    @Inject lateinit var smartLaunchManager: SmartLaunchManager
    @Inject lateinit var systemMonitor: MaxAiSystemMonitor
    @Inject lateinit var preferenceManager: PreferenceManager
    @Inject lateinit var mediaTimerManager: MediaTimerManager
    @Inject lateinit var productivityRepository: ProductivityRepository
    @Inject lateinit var customActionDao: CustomActionDao
    @Inject lateinit var keyManager: GeminiKeyManager
    @Inject lateinit var gestureExecutor: GestureExecutor
    @Inject lateinit var nodeTreeParser: NodeTreeParser
    @Inject lateinit var aiController: AIController
    @Inject lateinit var autoScrollEngine: AutoScrollEngine
    lateinit var teachingOverlayManager: TeachingOverlayManager
    @Inject lateinit var floatingWidgetManager: FloatingWidgetManager
    @Inject lateinit var hitlOverlayManager: HitlOverlayManager
    @Inject lateinit var distributionPolicy: com.maxai.jarvis.di.DistributionPolicy

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle = lifecycleRegistry
    
    private var isDictationMode = false
    
    @VisibleForTesting
    internal var pendingAction: PendingAction? = null
    private var lastRepliableApp: String? = null
    private var shouldEnableSpeaker = false
    private var lastReadNotificationIndex = -1
    
    private var clipboardListener: android.content.ClipboardManager.OnPrimaryClipChangedListener? = null

    private val sessionPayload = mutableMapOf<String, String>()

    private var isRecordingMode = false
    private var recordedSteps = mutableListOf<CustomStep>()
    private var currentTeachingCommand: String? = null
    private var lastFailedCommand: String? = null
    
    private val recordedStepCount = kotlinx.coroutines.flow.MutableStateFlow(0)

    data class PendingAction(
        val type: String,
        val data: Any,
        val useSpeaker: Boolean = false,
    )
    

    private val notificationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "com.maxai.jarvis.NEW_MESSAGE" -> {
                    val sender = com.maxai.jarvis.util.PiiMaskingEngine.sanitize(
                        intent.getStringExtra("sender")
                    ).ifBlank { "Someone" }.take(64)
                    val message = com.maxai.jarvis.util.PiiMaskingEngine.sanitize(
                        intent.getStringExtra("message")
                    ).take(300)
                    val app = intent.getStringExtra("package")
                    val isHistory = intent.getBooleanExtra("isHistory", false)
                    
                    Timber.d(
                        "NEW_MESSAGE broadcast received (app=%s, isHistory=%b, msgLen=%d)",
                        app ?: "unknown",
                        isHistory,
                        message.length
                    )
                    
                    lastRepliableApp = app
                    val speakPrefix = if (isHistory) "Last message from $sender: " else "New message from $sender: "
                    voiceAssistantController.updateStatus(MaxAiStatus.Executing("Message from $sender"))
                    speak(speakPrefix + message)
                }
                "com.maxai.jarvis.SPEAK" -> {
                    intent.getStringExtra("text")?.let { speak(it) }
                }
                "com.maxai.jarvis.TEST_OCR" -> testScreenVision()
                "com.maxai.jarvis.CLEAR_CONTENT" -> voiceAssistantController.updateStatus(MaxAiStatus.Idle)
                "com.maxai.jarvis.EXECUTE_COMMAND" -> {
                    intent.getStringExtra("command")?.let { voiceAssistantController.processCommand(it) }
                }
                "com.maxai.jarvis.WAKE_WORD_DETECTED" -> {
                    acquireCpuWakeLock()
                    // Fallback: if broadcast originated externally while controller isn't listening yet,
                    // activateFromWakeWord is idempotent and won't waste an LLM call on "max ai".
                    voiceAssistantController.activateFromWakeWord()
                }
                "com.maxai.jarvis.NEW_CALL" -> {
                    val number = com.maxai.jarvis.util.CallReceiver.sanitizeCallerNumber(
                        intent.getStringExtra("phoneNumber")
                    )
                    handleIncomingCall(number)
                }
                "com.maxai.jarvis.START_TEACHING" -> {
                    Timber.d("MaxAI: START_TEACHING broadcast received")
                    startManualTeaching()
                }
                "com.maxai.jarvis.ACTIVATE_LISTENER" -> {
                    Timber.d("MaxAI: ACTIVATE_LISTENER handled cleanly via app controller receiver")
                }
            }
        }
    }
    val status get() = voiceAssistantController.status

    private var proactiveJob: Job? = null
    private var proactiveClearJob: Job? = null
    private val shoppingApps = setOf("com.amazon.mShop.android.shopping", "com.flipkart.android")

    override fun onServiceConnected() {
        try {
            super.onServiceConnected()
            overlayManager = MaxAiOverlayManager(this, preferenceManager)
            labelOverlayManager = MaxAiLabelOverlayManager(this, preferenceManager)
            gridOverlayManager = MaxAiGridOverlayManager(this, preferenceManager)
            teachingOverlayManager = TeachingOverlayManager(this, preferenceManager)
            accessibilityRepository.registerService(this)
            gestureExecutor.attachService(this)
            hitlOverlayManager.attachService(this)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            
            // Show the background trigger bubble
            floatingWidgetManager.showWidget(this)
            
            voiceAssistantController.registerAccessibilityService(this)
            
            serviceScope.launch {
                delay(800.milliseconds)
                voiceAssistantController.startSession()
            }
            
            ConversationManager.restoreHistory(this)
            
            val filter = android.content.IntentFilter().apply {
                addAction("com.maxai.jarvis.NEW_MESSAGE")
                addAction("com.maxai.jarvis.WAKE_WORD_DETECTED")
                addAction("com.maxai.jarvis.SPEAK")
                addAction("com.maxai.jarvis.TEST_OCR")
                addAction("com.maxai.jarvis.CLEAR_CONTENT")
                addAction("com.maxai.jarvis.EXECUTE_COMMAND")
                addAction("com.maxai.jarvis.NEW_CALL")
                addAction("com.maxai.jarvis.START_TEACHING")
                addAction("com.maxai.jarvis.ACTIVATE_LISTENER")
            }
            ContextCompat.registerReceiver(
                this,
                notificationReceiver,
                filter,
                ServiceUtils.INTERNAL_COMMAND_PERMISSION,
                null,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            
            Timber.d("MaxAI: Accessibility Service connected and Receiver registered")
            
            // Clipboard Monitoring Setup (API 33+ EXTRA_IS_SENSITIVE and foreground financial apps skipped before cm.primaryClip)
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboardListener = android.content.ClipboardManager.OnPrimaryClipChangedListener {
                val clipDesc = cm.primaryClipDescription
                val isSensitiveClip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    clipDesc?.extras?.getBoolean(
                        android.content.ClipDescription.EXTRA_IS_SENSITIVE,
                        false
                    ) == true
                val foregroundPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
                if (shouldSkipClipboardRead(foregroundPkg, isSensitiveClip)) {
                    Timber.d("MaxAI: Skipping clipboard read (sensitive clip or foreground package)")
                    return@OnPrimaryClipChangedListener
                }
                val clip = cm.primaryClip
                if (clip != null && clip.itemCount > 0) {
                    val text = clip.getItemAt(0).text?.toString()
                    if (!text.isNullOrBlank()) {
                        voiceAssistantController.handleClipboardChange(text)
                    }
                }
            }
            cm.addPrimaryClipChangedListener(clipboardListener)

            voiceAssistantController.updateStatus(MaxAiStatus.Idle)
            
        } catch (e: Exception) {
            Timber.e(e, "CRITICAL ERROR during Accessibility Service initialization")
        }
    }

    private fun speak(text: String) {
        speechRepository.speak(text)
    }

    internal fun preprocessSpelling(input: String): String {
        val regex = Regex("(?i)(?<=\\b[a-z0-9])(\\s+|-)+(?=[a-z0-9]\\b)")
        return input.replace(regex, "")
    }

    fun handleDictation(text: String) {
        val lower = text.lowercase()
        if (lower.contains("stop dictation") || lower.contains("bus kaafi hai") || lower.contains("band karo")) {
            isDictationMode = false
            voiceAssistantController.updateStatus(MaxAiStatus.Idle)
            speak("Sir, dictation mode stopped.")
            voiceAssistantController.startListening()
            return
        }
        val punctuatedText = applyPunctuation(text)
        typeInFocusedField("$punctuatedText ")
        voiceAssistantController.startListening()
    }

    private fun applyPunctuation(text: String): String {
        return text
            .replace(Regex("(?i)\\bcomma\\b"), ",")
            .replace(Regex("(?i)\\bfull stop\\b"), ".")
            .replace(Regex("(?i)\\bperiod\\b"), ".")
            .replace(Regex("(?i)\\bquestion mark\\b"), "?")
            .replace(Regex("(?i)\\bnew line\\b"), "\n")
            .replace(Regex("(?i)\\bexclamation mark\\b"), "!")
            .replace(Regex("\\s+([,.?!])"), "$1")
            .replaceFirstChar { it.uppercase() }
    }

    private suspend fun waitForNode(text: String, timeoutMs: Long = 8000): AccessibilityNodeInfo? {
        val startTime = System.currentTimeMillis()
        while ((System.currentTimeMillis() - startTime) < timeoutMs) {
            val result = accessibilityRepository.useRootNode { root ->
                if (root != null) {
                    val nodes = mutableListOf<AccessibilityNodeInfo>()
                    findNodesByTextRecursive(root, text.lowercase(), nodes)
                    findNodesByContentDescriptionRecursive(root, text.lowercase(), nodes)
                    if (nodes.isNotEmpty()) return@useRootNode obtainAccessibilityNodeInfo(nodes.first())
                }
                null
            }
            result?.let { return it }
            delay(400.milliseconds)
        }
        return null
    }

    private suspend fun waitForAppReady(packageNamePart: String, timeoutMs: Long = 10000): Boolean {
        val startTime = System.currentTimeMillis()
        val target = packageNamePart.lowercase().replace(" ", "")
        while ((System.currentTimeMillis() - startTime) < timeoutMs) {
            val ready = accessibilityRepository.useRootNode { root ->
                val currentPkg = root?.packageName?.toString()?.lowercase() ?: ""
                if (currentPkg.contains(target)) {
                    val nodes = mutableListOf<AccessibilityNodeInfo>()
                    findInteractiveNodesRecursive(root, nodes)
                    if (nodes.size > 2) return@useRootNode true
                }
                false
            }
            if (ready) {
                delay(800.milliseconds)
                return true
            }
            delay(500.milliseconds)
        }
        return false
    }

    enum class ActionExecutionOutcome {
        EXECUTED,
        CANCELLED_BY_USER,
        FAILED
    }

    internal suspend fun handleAiAction(action: AiAction): Boolean {
        return executeAiAction(action) == ActionExecutionOutcome.EXECUTED
    }

    internal suspend fun executeAiAction(action: AiAction): ActionExecutionOutcome {
        val sanitizedAction = ContextLeakageSanitizer.validateAndSanitize(action)
            ?: return ActionExecutionOutcome.FAILED
        // Resolve placeholders in message or value from session payload
        val resolvedAction = resolveActionPayloads(sanitizedAction)

        if (HitlSafetyInterceptor.requiresConfirmation(resolvedAction)) {
            val actionDescription = HitlSafetyInterceptor.buildActionDescription(resolvedAction)
            speak("Please confirm: $actionDescription")
            when (hitlOverlayManager.awaitUserConfirmation(actionDescription)) {
                HitlOutcome.APPROVED -> Unit
                HitlOutcome.TIMED_OUT -> {
                    voiceAssistantController.updateStatus(MaxAiStatus.Idle)
                    speak("Confirmation timed out. Action cancelled.")
                    return ActionExecutionOutcome.CANCELLED_BY_USER
                }
                HitlOutcome.DENIED, HitlOutcome.CANCELLED, HitlOutcome.UNAVAILABLE -> {
                    voiceAssistantController.updateStatus(MaxAiStatus.Idle)
                    speak("Action cancelled.")
                    return ActionExecutionOutcome.CANCELLED_BY_USER
                }
            }
        }

        val succeeded = when (resolvedAction.type) {
            "MESSAGING" -> {
                val recipient = resolvedAction.recipient ?: ""
                val message = resolvedAction.message ?: ""
                val platform = resolvedAction.platform ?: "WhatsApp"
                voiceAssistantController.updateStatus(MaxAiStatus.Executing("Messaging $recipient..."))
                var success = false
                if (platform == "WhatsApp") {
                    if (smartLaunchManager.sendWhatsAppMessage(recipient, message)) {
                        delay(2000.milliseconds)
                        success = sendMessage()
                    } else {
                        openApp(recipient)
                        success = handleMessagingAutomation(resolvedAction)
                    }
                } else {
                    if (smartLaunchManager.processSmartCommand(platform, message)) success = true
                }
                success
            }
            "SYSTEM_CONTROL" -> {
                val target = resolvedAction.target ?: ""
                val value = resolvedAction.value ?: ""
                when (target) {
                    "flashlight" -> systemRepository.toggleFlashlight(value == "on")
                    "bluetooth" -> {
                        val enabled = value == "on"
                        systemRepository.toggleBluetooth(enabled)
                        // On API 33+, toggleBluetooth opens system Bluetooth settings directly for the user.
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            serviceScope.launch {
                                delay(1000.milliseconds)
                                if (!isBluetoothActualStateMatches(enabled)) {
                                    toggleSystemSettingViaQuickSettings("bluetooth")
                                }
                            }
                        }
                    }
                    "wifi" -> toggleSystemSettingViaQuickSettings("wifi")
                    "mobile_data" -> toggleSystemSettingViaQuickSettings("mobile data")
                    "location" -> toggleSystemSettingViaQuickSettings("location")
                    "airplane_mode" -> toggleSystemSettingViaQuickSettings("airplane mode")
                    "hotspot" -> toggleSystemSettingViaQuickSettings("hotspot")
                    "dark_mode" -> toggleSystemSettingViaQuickSettings("dark mode")
                    "auto_rotate" -> toggleSystemSettingViaQuickSettings("auto rotate")
                    "dnd" -> toggleSystemSettingViaQuickSettings("do not disturb")
                    "volume" -> systemRepository.setVolume(extractNumber(value) ?: 50)
                    "brightness" -> systemRepository.setBrightness((255 * (extractNumber(value) ?: 50)) / 100)
                    "battery" -> speak(systemRepository.getBatteryStatus())
                    "system_status" -> speak(systemRepository.getFullReport())
                    "notification" -> {
                        when (value) {
                            "read_recent" -> {
                                lastReadNotificationIndex = 0
                                readNotificationFromPanel(0)
                            }
                            "read_next" -> {
                                lastReadNotificationIndex++
                                readNotificationFromPanel(lastReadNotificationIndex)
                            }
                        }
                    }
                }
                if (target != "battery" && target != "system_status") speak("Sir, $target is now $value")
                true
            }
            "DICTATION" -> {
                isDictationMode = resolvedAction.value == "start"
                voiceAssistantController.updateStatus(if (isDictationMode) MaxAiStatus.Dictating() else MaxAiStatus.Idle)
                speak(if (isDictationMode) "Dictation mode active." else "Stopped.")
                true
            }
            "NAVIGATION" -> {
                when (resolvedAction.value) {
                    "home" -> accessibilityRepository.performGlobalAction(GLOBAL_ACTION_HOME)
                    "back" -> accessibilityRepository.performGlobalAction(GLOBAL_ACTION_BACK)
                    "recents" -> accessibilityRepository.performGlobalAction(GLOBAL_ACTION_RECENTS)
                    "notifications" -> accessibilityRepository.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
                    "swipe_up" -> performSwipe("up")
                    "swipe_down" -> performSwipe("down")
                    "swipe_left" -> performSwipe("left")
                    "swipe_right" -> performSwipe("right")
                }
                true
            }
            "AUTOMATION" -> {
                val steps = resolvedAction.steps ?: return ActionExecutionOutcome.EXECUTED
                sessionPayload.clear() // Clear context for new chain
                speak("Sir, starting your multi-step task.")
                for ((index, step) in steps.withIndex()) {
                    voiceAssistantController.updateStatus(MaxAiStatus.Executing("Step ${index + 1} of ${steps.size}"))
                    when (executeAiAction(step)) {
                        ActionExecutionOutcome.EXECUTED -> Unit
                        ActionExecutionOutcome.CANCELLED_BY_USER -> {
                            return ActionExecutionOutcome.CANCELLED_BY_USER
                        }
                        ActionExecutionOutcome.FAILED -> {
                            if (!step.continueOnError) {
                                speak("Sir, step ${index + 1} failed. Stopping.")
                                return ActionExecutionOutcome.FAILED
                            } else {
                                Timber.w("Step ${index + 1} failed, but continuing as configured.")
                            }
                        }
                    }
                    delay(800.milliseconds)
                }
                speak("Sir, all tasks completed.")
                true
            }
            "OPEN_APP" -> openApp(resolvedAction.target ?: "")
            "CALENDAR" -> {
                val title = resolvedAction.title ?: resolvedAction.target ?: "Event"
                val calIntent = Intent(Intent.ACTION_INSERT).apply {
                    data = android.provider.CalendarContract.Events.CONTENT_URI
                    putExtra(android.provider.CalendarContract.Events.TITLE, title)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val launched = runCatching { startActivity(calIntent) }.isSuccess
                if (launched) {
                    speak("Opening calendar for $title.")
                } else {
                    speak("Unable to open calendar app.")
                }
                launched
            }
            "ALARM" -> {
                val time = resolvedAction.time ?: ""
                val label = resolvedAction.target
                val ok = TimeManager.setAlarm(this, time, label)
                speak(if (ok) "Sir, I have set an alarm for $time." else "Unable to open Clock to set an alarm.")
                ok
            }
            "TIMER" -> {
                val seconds = resolvedAction.value?.toIntOrNull() ?: 60
                val label = resolvedAction.target
                val ok = TimeManager.setTimer(this, seconds, label)
                speak(if (ok) "Sir, I've started a timer for ${seconds / 60} minutes." else "Unable to open Clock to start timer.")
                ok
            }
            "STOPWATCH" -> {
                val action = resolvedAction.value ?: "start"
                val ok = TimeManager.controlStopwatch(this, action)
                speak(if (ok) "Sir, I've opened the stopwatch for you." else "Unable to open Clock app.")
                ok
            }
            "SEARCH" -> {
                val query = resolvedAction.value ?: ""
                voiceAssistantController.updateStatus(MaxAiStatus.Executing("Searching..."))
                if (!smartLaunchManager.searchInApp(resolvedAction.platform ?: "Google", query)) performGlobalSearch(query)
                else true
            }
            "CALL" -> {
                makeCall(resolvedAction.target ?: "", resolvedAction.value?.toBoolean() ?: false)
                true
            }
            "CHAT" -> {
                speak(resolvedAction.response ?: "Yes sir?")
                true
            }
            "MEDIA" -> {
                val platform = resolvedAction.target ?: "YouTube"
                val query = resolvedAction.value ?: ""
                voiceAssistantController.updateStatus(MaxAiStatus.Executing("Playing $query on $platform..."))
                
                if (smartLaunchManager.playMedia(platform, query)) {
                    if (platform.lowercase() == "youtube") {
                        serviceScope.launch {
                            delay(2500.milliseconds) // Wait for YouTube to load results
                            clickFirstYouTubeResult()
                        }
                    }
                    true
                } else false
            }
            "NOTE" -> {
                if (resolvedAction.target == "save") {
                    productivityRepository.saveNote(resolvedAction.message ?: "")
                    speak("Note saved.")
                } else speak(productivityRepository.getRecentNotesSummary())
                true
            }
            "TRANSLATION" -> {
                val targetLang = resolvedAction.target ?: "Hindi"
                val langCode = if (targetLang.lowercase() == "hindi") com.google.mlkit.nl.translate.TranslateLanguage.HINDI else com.google.mlkit.nl.translate.TranslateLanguage.ENGLISH
                val result = productivityRepository.translate(resolvedAction.message ?: "", langCode)
                speak("Sir, the translation is: $result")
                true
            }
            "CALCULATION" -> {
                speak(productivityRepository.solveMath(resolvedAction.value ?: "0"))
                true
            }
            "ROUTINE" -> {
                if (resolvedAction.target == "morning") speak("Good morning, sir. Systems are online.")
                true
            }
            "SEMANTIC_CLICK" -> {
                val target = resolvedAction.target ?: ""
                voiceAssistantController.updateStatus(MaxAiStatus.Executing("Finding $target..."))
                
                // Detection: Is this likely a video or song click?
                val isLikelyMedia = target.lowercase().let { 
                    it.contains("video") || it.contains("song") || it.contains("play") || 
                    it.length > 3 // Assume specific names like 'Jawani' might be media
                }
                
                val node = performSelfHealingLookup(targetText = target)
                if (node != null) {
                    if (isLikelyMedia && (node.packageName?.contains("youtube") == true || node.packageName?.contains("spotify") == true)) {
                        voiceAssistantController.notifyMediaStarting()
                    }
                    
                    attemptClickOnNodeOrParent(node)
                    recycleAccessibilityNodeInfo(node)
                    speak("Clicked on $target.")
                    true
                } else {
                    speak("Sir, I couldn't find $target on the screen.")
                    false
                }
            }
            "EXTRACT_DATA" -> {
                extractDataToPayload(resolvedAction)
            }
            "AUTO_SCROLL" -> {
                if (resolvedAction.value == "start") {
                    autoScrollEngine.startScrolling()
                    speak("Sir, starting auto-scroll.")
                } else {
                    autoScrollEngine.stopScrolling()
                    speak("Sir, stopped auto-scroll.")
                }
                true
            }
            else -> false
        }
        return if (succeeded) ActionExecutionOutcome.EXECUTED else ActionExecutionOutcome.FAILED
    }

    private fun resolveActionPayloads(action: AiAction): AiAction {
        var resolvedMsg = action.message
        var resolvedVal = action.value
        var resolvedTarget = action.target
        
        sessionPayload.forEach { (key, data) ->
            val placeholder = "{$key}"
            resolvedMsg = resolvedMsg?.replace(placeholder, data)
            resolvedVal = resolvedVal?.replace(placeholder, data)
            resolvedTarget = resolvedTarget?.replace(placeholder, data)
        }
        
        return action.copy(message = resolvedMsg, value = resolvedVal, target = resolvedTarget)
    }

    private suspend fun extractDataToPayload(action: AiAction): Boolean {
        val keywords = action.value?.lowercase()?.split("|") ?: emptyList()
        val key = action.payloadKey ?: "extracted_info"
        
        delay(2500.milliseconds) // Wait for content to settle
        
        var sensitivePkg: String? = null
        val foundTexts = mutableListOf<String>()
        accessibilityRepository.useAllWindowRoots { roots ->
            sensitivePkg = roots.firstOrNull { PiiMaskingEngine.isSensitivePackage(it.packageName?.toString()) }
                ?.packageName?.toString()
            if (sensitivePkg != null) return@useAllWindowRoots

            roots.forEach { root ->
                val pkg = root.packageName?.toString()
                if (pkg != null && pkg != packageName) {
                    collectTextRecursive(root, foundTexts)
                }
            }
        }
        if (sensitivePkg != null) {
            Timber.w("MaxAI: Halted payload extraction on sensitive financial app ($sensitivePkg)")
            speak(PiiMaskingEngine.FINANCIAL_HALT_SIGNAL)
            return false
        }
        
        val result = if (keywords.isEmpty()) {
            foundTexts.joinToString(". ")
        } else {
            foundTexts.filter { text ->
                keywords.any { kw -> text.lowercase().contains(kw) }
            }.joinToString(". ")
        }
        
        return if (result.isNotEmpty()) {
            sessionPayload[key] = result.take(500) 
            Timber.d("MaxAI: Scraped context for '$key' (len=${sessionPayload[key]?.length ?: 0})")
            true
        } else {
            Timber.w("MaxAI: Extraction failed for $keywords")
            false
        }
    }

    private suspend fun handleMessagingAutomation(action: AiAction): Boolean {
        delay(1000.milliseconds)
        val searchNode = waitForNode("search")
        if (searchNode != null && attemptClickOnNodeOrParent(searchNode)) {
            delay(500.milliseconds)
            val focused = accessibilityRepository.safeGetFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (focused != null) {
                val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, action.recipient) }
                accessibilityRepository.safePerformAction(focused, AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                delay(1000.milliseconds)
                return clickFirstSearchResult(action.recipient ?: "", action.message ?: "")
            }
        }
        return false
    }

    private suspend fun clickFirstSearchResult(recipient: String, message: String): Boolean {
        val targetNode = accessibilityRepository.useRootNode { root ->
            if (root == null) return@useRootNode null
            val results = mutableListOf<AccessibilityNodeInfo>()
            findNodesByTextRecursive(root, recipient, results)
            results.firstOrNull { 
                val b = Rect(); it.getBoundsInScreen(b)
                b.top > (resources.displayMetrics.heightPixels / 8) 
            }?.let { obtainAccessibilityNodeInfo(it) }
        }
        return if (targetNode != null) {
            val success = attemptClickOnNodeOrParent(targetNode)
            recycleAccessibilityNodeInfo(targetNode)
            if (success) typeAndSendMessage(message) else false
        } else false
    }

    private suspend fun typeAndSendMessage(message: String): Boolean {
        delay(1500.milliseconds)
        val focused = accessibilityRepository.safeGetFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null) {
            val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, message) }
            accessibilityRepository.safePerformAction(focused, AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            delay(500.milliseconds)
            return sendMessage()
        }
        return false
    }

    internal suspend fun executeRuleBasedCommand(command: String): Boolean {
        val lower = command.lowercase()

        // 0. Check for Custom Actions first
        if (tryExecuteCustomAction(command)) return true

        if (lower.contains("who made you") || lower.contains("developer") || lower.contains("creator") || 
            lower.contains("banaya") || lower.contains("malik")) {
            speak("I was created by Mukul Saini. He is my developer.")
            return true
        }

        if (lower.contains("youtube") || lower.contains("spotify")) {
            val platform = if (lower.contains("youtube")) "YouTube" else "Spotify"
            val query = extractTarget(command, platform)
            if (query.isNotEmpty()) {
                smartLaunchManager.playMedia(platform, query)
                return true
            }
        }
        if (lower.contains("photo") || lower.contains("selfie")) {
            performCameraAction(lower.contains("selfie"))
            return true
        }
        when {
            lower == "play" || lower == "pause" || lower == "stop" -> {
                handleMediaCommand(lower)
                return true
            }
            lower.contains("home") -> {
                accessibilityRepository.performGlobalAction(GLOBAL_ACTION_HOME)
                return true
            }
            lower.contains("back") -> {
                accessibilityRepository.performGlobalAction(GLOBAL_ACTION_BACK)
                return true
            }
            isEmergencySosTrigger(lower) -> {
                val decision = hitlOverlayManager.awaitUserConfirmation("Trigger Emergency SOS (SMS & call 112)")
                if (decision == HitlOutcome.APPROVED) {
                    val directTelephony = !::distributionPolicy.isInitialized || distributionPolicy.supportsDirectTelephony
                    SecurityManager.triggerSOS(this, directTelephony)
                } else {
                    speak("Emergency SOS cancelled.")
                }
                return true
            }
            lower.contains("clear clipboard") || lower.contains("wipe clipboard") -> {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.clearPrimaryClip()
                voiceAssistantController.clearTransientClipboardState()
                speak("Sir, clipboard has been cleared for your security.")
                return true
            }
            lower.contains("take screenshot") || lower.contains("capture screen") || lower == "snap" -> {
                accessibilityRepository.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
                return true
            }
            lower.contains("open recents") || lower == "apps" -> {
                accessibilityRepository.performGlobalAction(GLOBAL_ACTION_RECENTS)
                return true
            }
            lower.contains("read screen") || lower == "scan" -> {
                testScreenVision()
                return true
            }
            lower.contains("summarize chat") || lower.contains("chat summarize") -> {
                testScreenVision() // Basic summary using current vision logic
                return true
            }
            lower.contains("reply that i am busy") || lower.contains("reply busy") -> {
                handleDictation("I am currently busy, will get back to you shortly.")
                return true
            }
            lower.contains("battery") -> {
                speak(systemRepository.getBatteryStatus())
                return true
            }
            lower.contains("flashlight") || lower.contains("torch") -> {
                systemRepository.toggleFlashlight(!lower.contains("off"))
                return true
            }
            lower.contains("wifi") -> {
                toggleSystemSettingViaQuickSettings("wifi")
                return true
            }
            lower.contains("bluetooth") -> {
                toggleSystemSettingViaQuickSettings("bluetooth")
                return true
            }
            lower.contains("mobile data") || lower.contains("cellular") -> {
                toggleSystemSettingViaQuickSettings("mobile data")
                return true
            }
            lower.contains("location") || lower.contains("gps") -> {
                toggleSystemSettingViaQuickSettings("location")
                return true
            }
            lower.contains("airplane mode") || lower.contains("flight mode") -> {
                toggleSystemSettingViaQuickSettings("airplane mode")
                return true
            }
            lower.contains("hotspot") -> {
                toggleSystemSettingViaQuickSettings("hotspot")
                return true
            }
            lower.contains("dark mode") || lower.contains("night mode") -> {
                toggleSystemSettingViaQuickSettings("dark mode")
                return true
            }
            lower.contains("auto rotate") || lower.contains("rotation") -> {
                toggleSystemSettingViaQuickSettings("auto rotate")
                return true
            }
            lower.contains("do not disturb") || lower.contains("dnd") -> {
                toggleSystemSettingViaQuickSettings("do not disturb")
                return true
            }
            lower.contains("swipe") || lower.contains("scroll") -> {
                val direction = when {
                    lower.contains("up") || lower.contains("upar") -> "up"
                    lower.contains("down") || lower.contains("neeche") -> "down"
                    lower.contains("left") || lower.contains("bayein") -> "left"
                    lower.contains("right") || lower.contains("dayein") -> "right"
                    else -> "up"
                }
                return performSwipe(direction)
            }
            lower.contains("fill") && lower.contains("address") -> {
                performFormAutoFill("address")
                return true
            }
            lower.contains("fill") && (lower.contains("details") || lower.contains("form")) -> {
                performFormAutoFill(null)
                return true
            }
            lower.contains("save to memory") -> {
                val content = extractTarget(command, "save to memory").removePrefix(":").trim()
                val sanitized = PiiMaskingEngine.sanitize(content)
                if (sanitized.isNotBlank()) {
                    aiRepository.saveKnowledge("CLIPBOARD", sanitized)
                    speak("Sir, I have saved that to your knowledge base.")
                    return true
                }
                return false
            }
            (lower.contains("remember") || lower.contains("save")) && (lower.contains("address") || lower.contains("name") || lower.contains("email")) -> {
                val target = when {
                    lower.contains("address") -> "address"
                    lower.contains("name") -> "name"
                    lower.contains("email") -> "email"
                    else -> ""
                }
                val value = extractTarget(command, target)
                if (value.isNotEmpty()) {
                    serviceScope.launch {
                        when (target) {
                            "address" -> preferenceManager.updatePersonalDetails(address = value)
                            "name" -> preferenceManager.updatePersonalDetails(name = value)
                            "email" -> preferenceManager.updatePersonalDetails(email = value)
                        }
                        speak("Sir, I have remembered your $target as $value")
                    }
                    return true
                }
                return false
            }
            lower.contains("search") -> {
                val query = extractTarget(command, "search")
                if (query.isEmpty()) return false

                // 1. Check if we are on Home Screen
                val isHome = accessibilityRepository.useRootNode { root ->
                    val pkg = root?.packageName?.toString() ?: ""
                    pkg.contains("launcher") || pkg.contains("trebuchet") || pkg.contains("home")
                }

                if (isHome) {
                    serviceScope.launch {
                        // On most phones (Realme, OP, Samsung), Swipe DOWN opens Global Search
                        performSwipe("down") 
                        delay(1200.milliseconds)
                        
                        // Look for Search Bar
                        val searchNode = waitForNode("search") ?: 
                                         waitForNode("global") ?: 
                                         waitForNode("talaash") ?:
                                         waitForNode("find")
                        
                        if (searchNode != null) {
                            attemptClickOnNodeOrParent(searchNode)
                            delay(600.milliseconds)
                            performSearch(query)
                        } else {
                            // If swipe down didn't work, try swipe up (App Drawer)
                            performSwipe("up")
                            delay(1000.milliseconds)
                            val appDrawerSearch = waitForNode("search")
                            if (appDrawerSearch != null) {
                                attemptClickOnNodeOrParent(appDrawerSearch)
                                delay(500.milliseconds)
                                performSearch(query)
                            }
                        }
                    }
                    return true
                } else {
                    // If not on home screen, use generic search inside the current app
                    serviceScope.launch { performSearch(query) }
                    return true
                }
            }
        }
        val openKeywords = listOf("open", "kholo", "launch")
        for (kw in openKeywords) {
            if (lower.contains(kw)) {
                val app = extractTarget(command, kw)
                if (app.isNotEmpty()) return openApp(app)
            }
        }

        // Rule for Semantic Click (Fast Action)
        if (lower.contains("click on") || lower.contains("tap on") || lower.contains("dabao") || lower.contains("click karo")) {
            val target = extractTarget(command, if (lower.contains("click")) "click" else if (lower.contains("tap")) "tap" else "dabao")
            if (target.isNotEmpty()) {
                handleAiAction(AiAction(type = "SEMANTIC_CLICK", target = target))
                return true
            }
        }

        if (lower.contains("call")) {
            val contact = extractTarget(command, "call")
            if (contact.isNotEmpty()) {
                val outcome = executeAiAction(AiAction(type = "CALL", target = contact))
                return outcome != ActionExecutionOutcome.FAILED
            }
        }
        return false
    }

    private fun handleMediaCommand(command: String) {
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        val key = when {
            command.contains("play") -> KeyEvent.KEYCODE_MEDIA_PLAY
            command.contains("pause") -> KeyEvent.KEYCODE_MEDIA_PAUSE
            else -> KeyEvent.KEYCODE_MEDIA_STOP
        }
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
    }

    private suspend fun openApp(appName: String): Boolean {
        val pm = packageManager
        val intent = pm.getLaunchIntentForPackage(appName) ?: pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .find { it.loadLabel(pm).toString().lowercase().contains(appName.lowercase()) }
            ?.activityInfo?.packageName?.let { pm.getLaunchIntentForPackage(it) }

        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            waitForAppReady(intent.getPackage() ?: "")
            true
        } else false
    }

    private fun handleIncomingCall(phoneNumber: String) {
        serviceScope.launch {
            speak("Incoming call from $phoneNumber. Shall I answer?")
            pendingAction = PendingAction("CALL_CONTROL", phoneNumber)
            delay(30.seconds)
            pendingAction = null
        }
    }

    private fun makeCall(contactName: String, useSpeaker: Boolean = false) {
        shouldEnableSpeaker = useSpeaker
        val matches = ContactManager.findContactMatches(this, contactName)
        if (matches.isEmpty()) {
            speak("Contact not found.")
            return
        }
        val target = matches[0]
        val directTelephony = !::distributionPolicy.isInitialized || distributionPolicy.supportsDirectTelephony
        val hasCallPerm = androidx.core.content.ContextCompat.checkSelfPermission(
            this,
            android.Manifest.permission.CALL_PHONE
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

        if (directTelephony && hasCallPerm) {
            val callIntent = Intent(Intent.ACTION_CALL).apply {
                data = "tel:${target.number}".toUri()
            }
            if (com.maxai.jarvis.util.RestrictedSettingsHelper.safeStartActivity(this, callIntent, "Direct Call")) {
                return
            }
        }

        val dialIntent = Intent(Intent.ACTION_DIAL).apply {
            data = "tel:${target.number}".toUri()
        }
        if (com.maxai.jarvis.util.RestrictedSettingsHelper.safeStartActivity(this, dialIntent, "Phone Dialer")) {
            speak("Opening dialer for ${target.name}.")
        } else {
            speak("No phone dialer app found on this device.")
        }
    }

    private fun testScreenVision() {
        readMainContent()
    }

    private fun readMainContent() {
        Timber.d("MAX AI: Starting readMainContent (Screen Vision)")
        val text = accessibilityRepository.useRootNode { root ->
            if (root == null) {
                Timber.w("MAX AI: readMainContent: Root node is null")
                return@useRootNode "I cannot see your screen right now. Please make sure I have Accessibility permissions enabled."
            }
            val desc = VisionEngine.buildScreenDescription(
                root,
                resources.displayMetrics.widthPixels,
                resources.displayMetrics.heightPixels
            )
            Timber.d("MAX AI: VisionEngine description length: ${desc.length}")
            desc
        }
        Timber.d("MAX AI: Vision Result summary: ${text.take(100)}...")
        speak("Sir, $text")
    }

    internal fun isEmergencySosTrigger(lowerCommand: String): Boolean {
        val normalized = lowerCommand.trim().removeSuffix(".").removeSuffix("!")
        return normalized == "sos" ||
            normalized == "emergency sos" ||
            normalized == "trigger emergency sos" ||
            normalized == "activate emergency sos"
    }

    private fun collectTextRecursive(node: Any, result: MutableList<String>) {
        if (node is AccessibilityNodeInfo) {
            if (PiiMaskingEngine.isSensitivePackage(node.packageName?.toString())) return
            val safeText = PiiMaskingEngine.sanitizeNodeText(node)
            if (safeText.isNotBlank()) result.add(safeText)
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                collectTextRecursive(child, result)
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    @Suppress("DEPRECATION")
                    child.recycle()
                }
            }
        }
    }

    private fun performGlobalSearch(query: String): Boolean {
        serviceScope.launch { performSearch(query) }
        return true
    }

    private suspend fun performSearch(query: String): Boolean {
        val cleanQuery = ContextLeakageSanitizer.sanitizeQuery(query) ?: return false
        // 1. If a field is already focused, just type and enter
        val focused = accessibilityRepository.safeGetFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null && focused.className.contains("EditText")) {
            return typeIntoFieldAndSearch(focused, cleanQuery)
        }

        // 2. Look for search icon/bar to open it
        val searchKeywords = listOf("search", "find", "talaash", "dhundo", "global")
        var searchNode: AccessibilityNodeInfo? = null
        for (kw in searchKeywords) {
            searchNode = waitForNode(kw, 1000)
            if (searchNode != null) break
        }

        if (searchNode != null && attemptClickOnNodeOrParent(searchNode)) {
            delay(1000.milliseconds)
            val newFocused = accessibilityRepository.safeGetFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (newFocused != null) return typeIntoFieldAndSearch(newFocused, cleanQuery)
        }
        
        return false
    }

    private suspend fun typeIntoFieldAndSearch(node: AccessibilityNodeInfo, query: String): Boolean {
        val cleanQuery = ContextLeakageSanitizer.sanitizeQuery(query) ?: return false
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, cleanQuery) }
        if (accessibilityRepository.safePerformAction(node, AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            delay(800.milliseconds)
            
            // 1. Try IME Enter (API 30+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (accessibilityRepository.safePerformAction(node, AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) return true
            }
            
            // 2. Fallback: Look for a search/send button on screen
            return accessibilityRepository.useRootNode { root ->
                if (root == null) return@useRootNode false
                val sendKeywords = listOf("search", "find", "send", "go", "bhejo", "khojein", "enter")
                val buttons = mutableListOf<AccessibilityNodeInfo>()
                for (kw in sendKeywords) {
                    findNodesByContentDescriptionRecursive(root, kw, buttons)
                    findNodesByTextRecursive(root, kw, buttons)
                }
                
                val bestButton = buttons.firstOrNull { it.isClickable && it != node }
                if (bestButton != null) {
                    attemptClickOnNodeOrParent(bestButton)
                    return@useRootNode true
                }
                false
            }
        }
        return false
    }

    private fun typeInFocusedField(text: String) {
        val focused = accessibilityRepository.safeGetFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null) {
            val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
            accessibilityRepository.safePerformAction(focused, AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }
    }

    private fun sendMessage(): Boolean {
        if (com.maxai.jarvis.BuildConfig.DEBUG) {
            Timber.i("SANDBOX MODE: sendMessage() bypassed. In a real build, this would click the send button.")
            speak("Sir, I have simulated sending the message in sandbox mode.")
            return true
        }
        return accessibilityRepository.useRootNode { root ->
            if (root == null) return@useRootNode false
            val ids = listOf("com.whatsapp:id/send", "org.telegram.messenger:id/chat_send_button")
            for (id in ids) {
                val nodes = root.findAccessibilityNodeInfosByViewId(id)
                if (!nodes.isNullOrEmpty() && attemptClickOnNodeOrParent(nodes[0])) return@useRootNode true
            }
            false
        }
    }

    @VisibleForTesting
    internal fun extractTarget(command: String, keyword: String): String {
        val lowerCommand = command.lowercase()
        val kwIdx = lowerCommand.indexOf(keyword.lowercase())
        if (kwIdx == -1) return command.trim()

        val prefix = command.substring(0, kwIdx)
        val suffix = command.substring(kwIdx + keyword.length)

        // Comprehensive list of filler and action words
        val fillerRegex = Regex("(?i)\\b(the|a|an|me|ko|par|p|pe|se|is|to|for|my|please|example|calling|karo|kro|do|lagao|bhejo|bhej|msg|message|text|application|app|khol|kholo|chalao|chala do|khul|start|launch|open|speaker|loudspeaker|on|as)\\b")
        
        val cleanSuffix = suffix.replace(fillerRegex, " ").replace(Regex("\\s+"), " ").trim()
        val cleanPrefix = prefix.replace(fillerRegex, " ").replace(Regex("\\s+"), " ").trim()

        // Heuristic: If suffix has content, it's usually the target (e.g. "call Daddy")
        // Otherwise, look at the prefix (e.g. "Daddy ko call karo")
        return when {
            cleanSuffix.isNotEmpty() -> cleanSuffix
            cleanPrefix.isNotEmpty() -> cleanPrefix
            else -> ""
        }
    }

    private fun performCameraAction(selfie: Boolean) {
        serviceScope.launch {
            val intent = Intent(if (selfie) MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE else MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            
            // For selfie, some OEMs use extra to trigger front camera
            if (selfie) {
                intent.putExtra("android.intent.extras.CAMERA_FACING", 1)
                intent.putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                intent.putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
                intent.putExtra("com.google.assistant.extra.CAMERA_OPEN_ONLY", false)
            }
            
            startActivity(intent)
            
            // Wait for camera app to open
            delay(2000.milliseconds)
            
            // High-end automation to click shutter
            clickShutterButton()
        }
    }

    private fun clickShutterButton(): Boolean {
        return accessibilityRepository.useRootNode { root ->
            if (root == null) return@useRootNode false
            
            // Common Shutter IDs across OEMs
            val shutterIds = listOf(
                "com.android.camera:id/shutter_button",
                "com.oplus.camera:id/shutter_button",
                "com.sec.android.app.camera:id/shutter_button",
                "com.google.android.GoogleCamera:id/shutter_button",
                "com.android.camera2:id/shutter_button"
            )
            
            for (id in shutterIds) {
                val nodes = root.findAccessibilityNodeInfosByViewId(id)
                if (!nodes.isNullOrEmpty() && attemptClickOnNodeOrParent(nodes[0])) {
                    Timber.d("Shutter clicked via ID: $id")
                    return@useRootNode true
                }
            }

            // Fallback: Look for content description containing "Shutter" or "Take photo"
            val results = mutableListOf<AccessibilityNodeInfo>()
            findNodesByContentDescriptionRecursive(root, "shutter", results)
            findNodesByContentDescriptionRecursive(root, "take photo", results)
            findNodesByContentDescriptionRecursive(root, "capture", results)

            for (node in results) {
                if (attemptClickOnNodeOrParent(node)) {
                    Timber.d("Shutter clicked via description")
                    return@useRootNode true
                }
            }
            
            false
        }
    }

    private suspend fun clickFirstYouTubeResult(): Boolean {
        Timber.d("Starting clickFirstYouTubeResult automation")
        var attempts = 0
        while (attempts < 5) {
            val clicked = accessibilityRepository.useRootNode { root ->
                if (root == null) return@useRootNode false
                
                // Identify ad tags to skip them
                val adNodes = mutableListOf<AccessibilityNodeInfo>()
                findNodesByTextRecursive(root, "sponsored", adNodes)
                findNodesByTextRecursive(root, "ad", adNodes)
                val adRects = adNodes.map { val r = Rect(); it.getBoundsInScreen(r); r }

                val ids = listOf(
                    "com.google.android.youtube:id/dismissible",
                    "com.google.android.youtube:id/thumbnail",
                    "com.google.android.youtube:id/video_info_view"
                )
                
                for (id in ids) {
                    val nodes = root.findAccessibilityNodeInfosByViewId(id)
                    if (!nodes.isNullOrEmpty()) {
                        val screenHeight = resources.displayMetrics.heightPixels
                        val width = resources.displayMetrics.widthPixels
                        
                        val validVideos = nodes.map { node ->
                            val b = Rect()
                            node.getBoundsInScreen(b)
                            node to b
                        }.filter { (node, b) ->
                            // Video should be below header and not hidden
                            val isBelowHeader = b.top > (screenHeight / 8)
                            val isBigEnough = b.width() > (width / 3) && b.height() > 100
                            
                            // Check if this node overlaps with an Ad marker
                            val isAd = adRects.any { adRect -> 
                                Rect.intersects(b, adRect) || (adRect.top > b.top && adRect.bottom < b.bottom)
                            }
                            
                            isBelowHeader && isBigEnough && !isAd
                        }.sortedBy { it.second.top }

                        for ((node, b) in validVideos) {
                            if (attemptClickOnNodeOrParent(node)) {
                                Timber.d("YouTube video clicked via ID: $id")
                                return@useRootNode true
                            }
                        }
                    }
                }
                false
            }
            if (clicked) return true
            attempts++
            delay(1200.milliseconds)
        }
        speak("Sir, I found the results but couldn't play automatically. Please tap one.")
        return false
    }

    private suspend fun toggleSystemSettingViaQuickSettings(type: String) {
        speak("Sir, toggling $type for you.")
        accessibilityRepository.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
        delay(1200.milliseconds) // Slightly longer to ensure shade is fully down
        
        accessibilityRepository.useRootNode { root ->
            if (root == null) return@useRootNode
            
            val keywords = when (type.lowercase()) {
                "wifi" -> listOf("wi-fi", "internet", "wlan", "network")
                "bluetooth" -> listOf("bluetooth", "bt")
                "mobile data" -> listOf("mobile data", "cellular", "data", "internet")
                "location" -> listOf("location", "gps", "talaash", "sthan")
                "airplane mode" -> listOf("airplane", "flight", "vimaan")
                "hotspot" -> listOf("hotspot", "tethering")
                "dark mode" -> listOf("dark mode", "night mode", "theme")
                "auto rotate" -> listOf("auto-rotate", "rotate", "orientation")
                "do not disturb" -> listOf("do not disturb", "dnd", "silent")
                else -> listOf(type)
            }
            
            val targetNodes = mutableListOf<AccessibilityNodeInfo>()
            for (kw in keywords) {
                findNodesByContentDescriptionRecursive(root, kw, targetNodes)
                findNodesByTextRecursive(root, kw, targetNodes)
            }
            
            // Filter to find the most likely toggle button
            // 1. Look for nodes that are clickable
            // 2. Look for nodes that have "switch" or "button" in class name
            val toggle = targetNodes.firstOrNull { it.isClickable } 
                ?: targetNodes.mapNotNull { it.parent }.firstOrNull { it.isClickable }
            
            if (toggle != null) {
                attemptClickOnNodeOrParent(toggle)
                Timber.d("Toggled $type via Quick Settings")
            } else {
                // If not found in primary panel, try to expand if possible or swipe
                Timber.w("Could not find $type toggle in Quick Settings")
                // Future: Add swipe right logic if not found in first page
            }
        }
        
        delay(1000.milliseconds)
        accessibilityRepository.performGlobalAction(GLOBAL_ACTION_BACK) // Close Quick Settings
    }

    private fun isBluetoothActualStateMatches(expected: Boolean): Boolean {
        val bm = getSystemService(Context.BLUETOOTH_SERVICE) as android.bluetooth.BluetoothManager
        val adapter = bm.adapter
        return if (adapter != null) adapter.isEnabled == expected else true
    }

    private suspend fun readNotificationFromPanel(index: Int) {
        voiceAssistantController.updateStatus(MaxAiStatus.Executing("Reading notification..."))
        
        // 1. Open Notification Shade if not open
        accessibilityRepository.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
        delay(1500.milliseconds) // Wait for animation and rendering

        // 2. Extract notifications
        val notifications = mutableListOf<NotificationData>()
        accessibilityRepository.useRootNode { root ->
            if (root == null) return@useRootNode
            // System UI usually handles notifications
            findNotificationsRecursive(root, notifications)
        }

        if (notifications.isEmpty()) {
            speak("Sir, I don't see any notifications in the panel.")
            accessibilityRepository.performGlobalAction(GLOBAL_ACTION_BACK)
            return
        }

        if (index >= notifications.size) {
            speak("Sir, there are no more notifications.")
            lastReadNotificationIndex = notifications.size - 1
            return
        }

        val notification = notifications[index]
        val textToSpeak = buildString {
            append("Notification from ${notification.appName}. ")
            if (!notification.title.isNullOrBlank()) append("${notification.title} says: ")
            append(notification.text)
        }
        
        speak(textToSpeak)
        
        // Optional: Keep shade open for "next" or close it?
        // Let's keep it open for now so user can see what's being read.
    }

    private fun findNotificationsRecursive(node: AccessibilityNodeInfo?, results: MutableList<NotificationData>) {
        if (node == null) return
        
        // OEMs have different structures, but usually a notification has:
        // - A container with specific characteristics
        // - Text nodes for Title and Content
        
        // Simple heuristic: Look for nodes that have text and are children of a list
        // On many devices, notifications are in a RecyclerView or similar.
        // We'll look for groups of text nodes.
        
        val pkg = node.packageName?.toString() ?: ""
        // System UI or specific notification hosts
        if (pkg.contains("systemui") || pkg.contains("android.systemui") || pkg.contains("launcher")) {
            // Heuristic for notification nodes without specific IDs
            // Look for nodes that are clickable and have multiple text children
            if (node.isClickable || node.isFocusable) {
                val texts = mutableListOf<String>()
                collectAllText(node, texts)
                if (texts.size >= 2) {
                    val data = NotificationData(
                        appName = texts[0],
                        title = if (texts.size > 2) texts[1] else null,
                        text = texts.last()
                    )
                    // Ensure it's not a duplicative result and looks like a real notification
                    if (data.text.length > 2 && !results.any { it.text == data.text }) {
                        results.add(data)
                    }
                }
            }
        }

        // Alternative: Use IDs for common devices (Samsung, Pixel, etc.)
        val notificationIds = listOf(
            "com.android.systemui:id/notification_messaging_container",
            "com.android.systemui:id/status_bar_latest_event_content",
            "com.android.systemui:id/notification_main_column"
        )
        
        for (id in notificationIds) {
            val nodes = node.findAccessibilityNodeInfosByViewId(id)
            for (n in nodes) {
                val data = extractNotificationData(n)
                if (data != null && !results.any { it.text == data.text }) {
                    results.add(data)
                }
            }
        }

        // If no ID-based matches, try to find by hierarchy
        for (i in 0 until node.childCount) {
            findNotificationsRecursive(node.getChild(i), results)
        }
    }

    private fun extractNotificationData(node: AccessibilityNodeInfo): NotificationData? {
        val texts = mutableListOf<String>()
        collectAllText(node, texts)
        if (texts.isEmpty()) return null
        
        return NotificationData(
            appName = texts.getOrNull(0) ?: "Unknown App",
            title = if (texts.size > 2) texts.getOrNull(1) else null,
            text = texts.lastOrNull() ?: ""
        )
    }

    private fun collectAllText(node: AccessibilityNodeInfo?, results: MutableList<String>) {
        if (node == null) return
        if (PiiMaskingEngine.isSensitivePackage(node.packageName?.toString())) return
        val safeText = PiiMaskingEngine.sanitizeNodeText(node)
        if (safeText.isNotBlank() && safeText.length > 1) {
            results.add(safeText)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectAllText(child, results)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                child.recycle()
            }
        }
    }

    private data class NotificationData(
        val appName: String,
        val title: String?,
        val text: String
    )

    private fun extractNumber(s: String): Int? = s.filter { it.isDigit() }.toIntOrNull()

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event != null) {
            autoScrollEngine.onAccessibilityEvent(event)
        }

        if (shouldEnableSpeaker && event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) checkAndEnableSpeaker()
        
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || event?.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            handleProactiveTriggers(event)
        }

        if (isRecordingMode) {
            Timber.d("MaxAI: Recording event: ${AccessibilityEvent.eventTypeToString(event?.eventType ?: 0)} from ${event?.packageName}")
            when (event?.eventType) {
                AccessibilityEvent.TYPE_VIEW_CLICKED -> recordAction(event)
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> recordWindowStateChange(event)
                else -> {}
            }
        }
    }

    private fun handleProactiveTriggers(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        if (!shoppingApps.contains(pkg)) return

        proactiveJob?.cancel()
        proactiveJob = serviceScope.launch {
            delay(3000.milliseconds) // Wait for screen to settle
            
            val screenDescription = accessibilityRepository.useRootNode { root ->
                if (root == null) return@useRootNode null
                VisionEngine.buildScreenDescription(
                    root,
                    resources.displayMetrics.widthPixels,
                    resources.displayMetrics.heightPixels,
                    bucket = VisionEngine.ScanBucket.PROACTIVE
                )
            } ?: return@launch

            if (screenDescription.contains("Scan throttled")) return@launch

            val suggestion = aiRepository.analyzeShoppingContext(screenDescription)
            if (suggestion != null) {
                val (message, command) = suggestion
                voiceAssistantController.updateStatus(
                    MaxAiStatus.Proactive(
                        suggestion = message,
                        actionCommand = command
                    )
                )

                // Clear suggestion after 15 seconds if not acted upon
                proactiveClearJob?.cancel()
                proactiveClearJob = serviceScope.launch {
                    delay(15000.milliseconds)
                    if (voiceAssistantController.status.value is MaxAiStatus.Proactive) {
                        voiceAssistantController.updateStatus(MaxAiStatus.Idle)
                        voiceAssistantController.startListening()
                    }
                }
            }
        }
    }

    private fun recordWindowStateChange(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        // Detect if System UI Shade is opened
        if (pkg == "com.android.systemui") {
            val step = CustomStep(
                packageName = pkg,
                className = null,
                resourceId = null,
                text = null,
                contentDescription = null,
                x = 0,
                y = 0,
                actionType = "GLOBAL_ACTION_QUICK_SETTINGS"
            )
            if (recordedSteps.none { it.actionType == "GLOBAL_ACTION_QUICK_SETTINGS" }) {
                recordedSteps.add(step)
                recordedStepCount.value = recordedSteps.size
                Timber.d("MaxAI: Recorded global action: GLOBAL_ACTION_QUICK_SETTINGS")
                speak("Quick Settings detected.")
            }
        }
    }

    private fun recordAction(event: AccessibilityEvent) {
        val node = event.source
        if (node == null) {
            Timber.w("MaxAI: recordAction: event.source is null")
            return
        }
        val pkg = node.packageName?.toString()
        if (PiiMaskingEngine.isSensitivePackage(pkg)) {
            Timber.w("MaxAI: Skipping macro step capture inside sensitive financial app ($pkg)")
            speak(PiiMaskingEngine.FINANCIAL_HALT_SIGNAL)
            return
        }
        val bounds = Rect()
        node.getBoundsInScreen(bounds)

        val safeText = if (node.isPassword) null else node.text?.toString()?.let { PiiMaskingEngine.sanitize(it) }
        val safeDesc = if (node.isPassword) null else node.contentDescription?.toString()?.let { PiiMaskingEngine.sanitize(it) }

        val step = CustomStep(
            packageName = pkg,
            className = node.className?.toString(),
            resourceId = node.viewIdResourceName,
            text = safeText,
            contentDescription = safeDesc,
            x = bounds.centerX(),
            y = bounds.centerY(),
            actionType = "CLICK"
        )
        recordedSteps.add(step)
        recordedStepCount.value = recordedSteps.size
        Timber.d("MaxAI: Recorded step in $pkg (${step.actionType})")
        speak("Step captured.")
    }

    private fun startManualTeaching() {
        Timber.d("MaxAI: startManualTeaching triggered")
        teachingOverlayManager.showCommandNameInput(
            onSave = { commandName ->
                Timber.d("MaxAI: Command name entered: $commandName")
                startTeachingMode(commandName)
            },
            onCancel = { 
                Timber.d("MaxAI: Command name input cancelled")
                teachingOverlayManager.hide() 
            }
        )
        speak("Sir, please enter the name of the command you want to create for MAX AI.")
    }

    internal fun handleTeachingFailure(command: String) {
        lastFailedCommand = command
        serviceScope.launch {
            speak("Command failed. Would you like to teach MAX AI how to do this?")
            teachingOverlayManager.showFailurePrompt(
                onTeach = { startTeachingMode(command) },
                onCancel = { teachingOverlayManager.hide() }
            )
        }
    }

    private fun startTeachingMode(command: String) {
        currentTeachingCommand = command
        teachingOverlayManager.showTeachingOptions(
            onRecord = {
                isRecordingMode = true
                recordedSteps.clear()
                recordedStepCount.value = 0
                teachingOverlayManager.showRecordingBubble(recordedStepCount) { stopRecordingAndSave() }
                speak("Sir, I am recording. Please perform the actions.")
                // Minimize current app to start recording from home/apps
                performGlobalAction(GLOBAL_ACTION_HOME)
            },
            onText = {
                teachingOverlayManager.showTextInstruction(
                    onSave = { instruction ->
                        saveTextInstruction(instruction)
                    },
                    onCancel = { teachingOverlayManager.hide() }
                )
                speak("Sir, please type or tell me the steps.")
            },
            onCancel = { teachingOverlayManager.hide() }
        )
    }

    private fun saveTextInstruction(instruction: String) {
        val command = currentTeachingCommand ?: return
        teachingOverlayManager.hide()
        serviceScope.launch {
            val customAction = CustomAction(
                command = command,
                type = ActionType.TEXT_INSTRUCTION,
                instruction = instruction
            )
            customActionDao.insertCustomAction(customAction)
            speak("Sir, I have saved your instructions for $command.")
        }
    }

    private fun stopRecordingAndSave() {
        isRecordingMode = false
        teachingOverlayManager.hide()
        val command = currentTeachingCommand ?: return
        
        serviceScope.launch {
            val customAction = CustomAction(
                command = command,
                type = ActionType.RECORDED,
                steps = recordedSteps.toList()
            )
            customActionDao.insertCustomAction(customAction)
            speak("Sir, I have learned how to ${command}. I will remember this.")
        }
    }

    private suspend fun tryExecuteCustomAction(command: String): Boolean {
        // 1. Try exact match first
        var action = customActionDao.findActionByCommand("%$command%") 
        
        if (action == null) {
            // 2. Smart Toggle Matching: Extract the core target (e.g., "wifi" from "turn off wifi")
            val target = normalizeToggleCommand(command)
            if (target.isNotEmpty()) {
                Timber.d("MaxAI: Attempting smart match for target: $target")
                action = customActionDao.findActionByCommand("%$target%")
            }
        }

        if (action != null) {
            Timber.d("MaxAI: Executing custom action for: ${action.command}")
            return when (action.type) {
                ActionType.RECORDED -> {
                    // Removed pre-execution speech for faster, silent action
                    executeRecordedSteps(action.steps ?: emptyList(), action.command)
                }
                ActionType.TEXT_INSTRUCTION -> {
                    speak("Sir, you taught me to: ${action.instruction}")
                    true
                }
            }
        }
        return false
    }

    private fun normalizeToggleCommand(command: String): String {
        val lower = command.lowercase()
        // Remove common action verbs and filler words to find the "Subject"
        return lower
            .replace(Regex("(?i)\\b(turn on|turn off|enable|disable|start|stop|activate|deactivate|kholo|band karo|chalao|on|off)\\b"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private suspend fun executeRecordedSteps(steps: List<CustomStep>, originalCommand: String = ""): Boolean {
        Timber.d("MaxAI: Executing ${steps.size} recorded steps")
        
        // Ensure we are at the right starting point
        if (steps.isNotEmpty()) {
            val firstStep = steps[0]
            if (firstStep.actionType == "GLOBAL_ACTION_QUICK_SETTINGS") {
                // Starting with quick settings, good.
            } else if (firstStep.packageName?.contains("launcher") == true || firstStep.packageName?.contains("trebuchet") == true) {
                accessibilityRepository.performGlobalAction(GLOBAL_ACTION_HOME)
                delay(1000.milliseconds)
            }
        }

        for ((index, step) in steps.withIndex()) {
            Timber.d("MaxAI: Executing step ${index + 1}: ${step.actionType}")
            voiceAssistantController.updateStatus(MaxAiStatus.Executing("Step ${index + 1}/${steps.size}"))
            
            when (step.actionType) {
                "GLOBAL_ACTION_QUICK_SETTINGS" -> {
                    accessibilityRepository.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
                    // Increased delay for toggles to be fully interactive
                    delay(2500.milliseconds)
                }
                "CLICK" -> {
                    var targetNode: AccessibilityNodeInfo? = null
                    var attempts = 0
                    while (targetNode == null && attempts < 5) { 
                        targetNode = findNodeByStep(step)
                        if (targetNode == null) {
                            delay(400.milliseconds)
                            attempts++
                        }
                    }

                    // Agentic Retry: If exact lookup fails, initiate Self-Healing lookup
                    if (targetNode == null) {
                        targetNode = performSelfHealingLookup(
                            targetText = step.text,
                            resourceId = step.resourceId,
                            contentDesc = step.contentDescription
                        )
                    }

                    // For System Toggles, Coordinates are significantly more reliable
                    if (step.packageName == "com.android.systemui" || step.packageName == "com.android.settings") {
                        Timber.d("MaxAI: System component detected, using coordinate click at (${step.x}, ${step.y})")
                        clickAt(step.x, step.y)
                        if (targetNode != null) recycleAccessibilityNodeInfo(targetNode)
                    } else if (targetNode != null) {
                        Timber.d("MaxAI: Found app node (or self-healed node), clicking programmatically")
                        attemptClickOnNodeOrParent(targetNode)
                        recycleAccessibilityNodeInfo(targetNode)
                    } else if (step.x > 0 && step.y > 0) {
                        Timber.w("MaxAI: No node found after self-healing, falling back to coordinates (${step.x}, ${step.y})")
                        clickAt(step.x, step.y)
                    }
                }
            }
            delay(1200.milliseconds)
        }
        voiceAssistantController.updateStatus(MaxAiStatus.Idle)
        
        // Brief, intelligent confirmation
        val subject = normalizeToggleCommand(originalCommand).ifEmpty { "Task" }
        speak("${subject.replaceFirstChar { it.uppercase() }} done, sir.")
        return true
    }

    /**
     * Agentic Self-Healing Mechanism:
     * If an app updates or an element's resourceId/text changes, this function re-reads the active screen,
     * performs fuzzy synonym matching, inspects parent/child nodes, and optionally queries Cloud AI (Gemini)
     * to resolve the modified target element without failing or crashing.
     */
    private fun clickAt(x: Int, y: Int): Boolean = gestureExecutor.clickAt(x, y)
    private fun attemptClickOnNodeOrParent(node: AccessibilityNodeInfo?): Boolean = gestureExecutor.attemptClickOnNodeOrParent(node)
    private fun performSwipe(direction: String): Boolean = gestureExecutor.performSwipe(direction, resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)
    
    private fun findNodeByStep(step: CustomStep): AccessibilityNodeInfo? = nodeTreeParser.findNodeByStep(step, packageName)
    internal suspend fun performSelfHealingLookup(
        targetText: String? = null,
        resourceId: String? = null,
        contentDesc: String? = null
    ): AccessibilityNodeInfo? = nodeTreeParser.performSelfHealingLookup(
        targetText = targetText,
        resourceId = resourceId,
        contentDesc = contentDesc,
        servicePackageName = packageName,
        onStatusUpdate = { voiceAssistantController.updateStatus(it) }
    )
    private fun findNodesByTextRecursive(node: AccessibilityNodeInfo?, target: String, result: MutableList<AccessibilityNodeInfo>) = nodeTreeParser.findNodesByTextRecursive(node, target, result)
    private fun findNodesByContentDescriptionRecursive(node: AccessibilityNodeInfo?, target: String, result: MutableList<AccessibilityNodeInfo>) = nodeTreeParser.findNodesByContentDescriptionRecursive(node, target, result)
    private fun findInteractiveNodesRecursive(node: AccessibilityNodeInfo?, result: MutableList<AccessibilityNodeInfo>) = nodeTreeParser.findInteractiveNodesRecursive(node, result)
    private fun obtainAccessibilityNodeInfo(node: AccessibilityNodeInfo): AccessibilityNodeInfo = nodeTreeParser.obtainAccessibilityNodeInfo(node)
    private fun recycleAccessibilityNodeInfo(node: AccessibilityNodeInfo) = nodeTreeParser.recycleAccessibilityNodeInfo(node)

    private fun checkAndEnableSpeaker() {
        val ids = listOf("com.android.incallui:id/speakerButton", "com.android.incallui:id/audioButton")
        accessibilityRepository.useRootNode { root ->
            for (id in ids) {
                val nodes = root?.findAccessibilityNodeInfosByViewId(id)
                if (!nodes.isNullOrEmpty() && attemptClickOnNodeOrParent(nodes[0])) {
                    shouldEnableSpeaker = false
                    return@useRootNode
                }
            }
        }
    }

    private fun acquireCpuWakeLock() {
        val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
        if (!pm.isInteractive) {
            pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "MaxAI:WakeUp").acquire(3000L)
        }
    }

    private fun performFormAutoFill(targetType: String? = null) {
        serviceScope.launch {
            val name = preferenceManager.userName.first()
            val email = preferenceManager.userEmail.first()
            val address = preferenceManager.userAddress.first()

            if (name == null && email == null && address == null) {
                speak("Sir, you haven't saved your personal details yet. Please update them in settings.")
                return@launch
            }

            voiceAssistantController.updateStatus(MaxAiStatus.Executing("Filling form..."))
            
            var filledCount = 0
            accessibilityRepository.useRootNode { root ->
                if (root == null) return@useRootNode
                
                val inputFields = mutableListOf<AccessibilityNodeInfo>()
                findInputFieldsRecursive(root, inputFields)
                
                for (field in inputFields) {
                    val fieldInfo = identifyFieldType(field)
                    
                    val valueToFill = when {
                        (targetType == null || targetType == "name") && fieldInfo == "name" -> name
                        (targetType == null || targetType == "email") && fieldInfo == "email" -> email
                        (targetType == null || targetType == "address") && fieldInfo == "address" -> address
                        else -> null
                    }
                    
                    if (valueToFill != null) {
                        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, valueToFill) }
                        if (accessibilityRepository.safePerformAction(field, AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                            filledCount++
                        }
                    }
                }
            }
            
            if (filledCount > 0) {
                speak("Sir, I have filled $filledCount fields for you.")
            } else {
                speak("Sir, I couldn't find any matching fields on the screen.")
            }
            voiceAssistantController.updateStatus(MaxAiStatus.Idle)
        }
    }

    private fun findInputFieldsRecursive(node: AccessibilityNodeInfo?, results: MutableList<AccessibilityNodeInfo>) {
        if (node == null) return
        if (node.isEditable || node.className?.contains("EditText") == true || (node.isFocusable && node.isClickable && node.className?.contains("View") == true)) {
            results.add(obtainAccessibilityNodeInfo(node))
        }
        for (i in 0 until node.childCount) {
            findInputFieldsRecursive(node.getChild(i), results)
        }
    }

    private fun identifyFieldType(node: AccessibilityNodeInfo): String {
        val text = node.text?.toString()?.lowercase() ?: ""
        val hint = node.hintText?.toString()?.lowercase() ?: ""
        val contentDesc = node.contentDescription?.toString()?.lowercase() ?: ""
        val id = node.viewIdResourceName?.lowercase() ?: ""
        
        val allContext = "$text $hint $contentDesc $id"
        
        return when {
            allContext.contains("email") || allContext.contains("e-mail") -> "email"
            allContext.contains("address") || allContext.contains("pata") || allContext.contains("location") || 
                    allContext.contains("street") || allContext.contains("city") || allContext.contains("state") -> "address"
            allContext.contains("name") || allContext.contains("naam") || allContext.contains("first") || allContext.contains("last") -> "name"
            else -> "unknown"
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        floatingWidgetManager.reclampToBounds()
        if (::labelOverlayManager.isInitialized) {
            labelOverlayManager.clearLabels()
        }
        Timber.d("MaxAI: System Configuration changed (Theme/Orientation)")
    }

    override fun onInterrupt() {
        hitlOverlayManager.dismissPending()
        voiceAssistantController.interruptActiveCommand()
        speechRepository.stopSpeaking()
        speechRepository.cancelListening()
    }

    override fun onDestroy() {
        super.onDestroy()
        gestureExecutor.detachService()
        hitlOverlayManager.detachService(this)
        voiceAssistantController.unregisterAccessibilityService()
        if (::teachingOverlayManager.isInitialized) teachingOverlayManager.destroy()
        if (::gridOverlayManager.isInitialized) gridOverlayManager.destroy()
        if (::labelOverlayManager.isInitialized) labelOverlayManager.destroy()
        if (::overlayManager.isInitialized) overlayManager.destroy()
        floatingWidgetManager.hideWidget()
        cleanup()
    }

    private fun cleanup() {
        runCatching {
            clipboardListener?.let {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.removePrimaryClipChangedListener(it)
            }
        }
        runCatching { unregisterReceiver(notificationReceiver) }
        runCatching {
            speechRepository.stopSpeaking()
            speechRepository.cancelListening()
        }
        proactiveJob?.cancel()
        proactiveJob = null
        proactiveClearJob?.cancel()
        proactiveClearJob = null
        runCatching { serviceScope.cancel() }
    }
}

internal fun shouldSkipClipboardRead(
    foregroundPackage: String?,
    isSensitiveClipFlag: Boolean
): Boolean {
    return isSensitiveClipFlag || PiiMaskingEngine.isSensitivePackage(foregroundPackage)
}
