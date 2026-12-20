package com.maxai.jarvis.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.maxai.jarvis.R
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.ServiceUtils
import com.maxai.jarvis.util.VoiceAssistantController
import com.maxai.jarvis.util.WakeWordManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * MaxWakeWordService: A persistent Foreground Service that runs the offline wake-word engine.
 * Uses Vosk for no-key, offline detection.
 */
@AndroidEntryPoint
class MaxWakeWordService : Service() {

    @Inject lateinit var preferenceManager: PreferenceManager
    @Inject lateinit var voiceAssistantController: VoiceAssistantController

    companion object {
        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        const val EXTRA_SESSION_GENERATION = "extra_session_generation"
        const val ACTION_MIC_HEARTBEAT = "com.maxai.jarvis.MIC_HEARTBEAT"
        const val ACTION_CALL_STATE_ACTIVE = "com.maxai.jarvis.CALL_STATE_ACTIVE"
        const val ACTION_CALL_STATE_IDLE = "com.maxai.jarvis.CALL_STATE_IDLE"
        private const val MIC_LEASE_HARD_CAP_MS = 90_000L
        private const val DESTROY_TEARDOWN_TIMEOUT_MS = 1_500L
        private const val CALL_MODE_RECHECK_INTERVAL_MS = 3_000L
        private const val ACTIVE_NOTIFICATION_TEXT = "Say 'Hey Max' to activate assistant"
        private const val PAUSED_CALL_NOTIFICATION_TEXT = "Paused during call"

        internal fun shouldIgnoreStaleRelease(incomingGen: Long, latestOccupiedGen: Long): Boolean {
            return incomingGen >= 0L && latestOccupiedGen >= 0L && incomingGen < latestOccupiedGen
        }

        internal fun shouldResumeFromCallMode(
            newAudioMode: Int,
            isPausedByCall: Boolean,
            isPausedByAssistant: Boolean,
            startupFailed: Boolean
        ): Boolean {
            return isPausedByCall &&
                !startupFailed &&
                !isPausedByAssistant &&
                !WakeWordManager.isCallAudioActive(newAudioMode)
        }
    }

    private var wakeWordManager: WakeWordManager? = null
    private val wakeExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "MaxWakeWord-IO").apply { isDaemon = true }
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val channelId = "wake_word_service_channel"
    private val notificationId = 1001
    @Volatile
    private var isPausedByAssistant = false
    @Volatile
    private var isPausedByCall = false
    @Volatile
    private var latestOccupiedGeneration = -1L
    private var leaseWatchdogJob: Job? = null
    private var callModeRecheckJob: Job? = null
    @Volatile
    private var startupFailed = false

    private val audioManager by lazy {
        getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    private val audioModeChangedListener: Any? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AudioManager.OnModeChangedListener { mode ->
                handleAudioModeChanged(mode)
            }
        } else {
            null
        }

    private fun handleAudioModeChanged(mode: Int) {
        if (WakeWordManager.isCallAudioActive(mode)) {
            if (!isPausedByCall) {
                Timber.d("MaxWakeWordService: Call/VoIP audio mode ($mode) active; suspending wake-word.")
                isPausedByCall = true
                updateNotificationText(PAUSED_CALL_NOTIFICATION_TEXT)
                scheduleWakeStop()
            }
            startCallModeRecheckIfNeeded()
        } else if (isPausedByCall) {
            val shouldResume = shouldResumeFromCallMode(
                newAudioMode = mode,
                isPausedByCall = isPausedByCall,
                isPausedByAssistant = isPausedByAssistant,
                startupFailed = startupFailed
            )
            isPausedByCall = false
            callModeRecheckJob?.cancel()
            callModeRecheckJob = null
            if (shouldResume) {
                Timber.d("MaxWakeWordService: Call/VoIP audio mode ended ($mode); resuming wake-word.")
                scheduleWakeStartIfAllowed()
            }
        }
    }

    /**
     * API 29-30 fallback: polls AudioManager.mode ONLY while suspended for a call/VoIP session
     * so VoIP calls without telephony EXTRA_STATE_IDLE still auto-resume wake-word cleanly.
     */
    private fun startCallModeRecheckIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return
        if (callModeRecheckJob?.isActive == true) return
        callModeRecheckJob = serviceScope.launch {
            while (isPausedByCall && !startupFailed) {
                delay(CALL_MODE_RECHECK_INTERVAL_MS)
                val mode = runCatching { audioManager?.mode ?: AudioManager.MODE_NORMAL }
                    .getOrDefault(AudioManager.MODE_NORMAL)
                if (!WakeWordManager.isCallAudioActive(mode)) {
                    handleAudioModeChanged(mode)
                    break
                }
            }
        }
    }

    private fun scheduleWakeStop() {
        runCatching { wakeExecutor.execute { runCatching { wakeWordManager?.stop() } } }
    }

    private fun scheduleWakeStartIfAllowed() {
        if (startupFailed || isPausedByAssistant) return
        if (isPausedByCall || WakeWordManager.isCallAudioActive(audioManager)) {
            isPausedByCall = true
            updateNotificationText(PAUSED_CALL_NOTIFICATION_TEXT)
            startCallModeRecheckIfNeeded()
            return
        }
        updateNotificationText(ACTIVE_NOTIFICATION_TEXT)
        runCatching { wakeExecutor.execute { runCatching { wakeWordManager?.start() } } }
    }

    private fun refreshLeaseWatchdog() {
        leaseWatchdogJob?.cancel()
        leaseWatchdogJob = serviceScope.launch {
            delay(MIC_LEASE_HARD_CAP_MS)
            if (isPausedByAssistant) {
                Timber.w("MaxWakeWordService: 90s mic lease cap reached without heartbeat; releasing Vosk.")
                isPausedByAssistant = false
                scheduleWakeStartIfAllowed()
            }
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val wakeIntent = PendingIntent.getService(this, 1, Intent(this, MaxWakeWordService::class.java).apply { action = "ACTION_WAKE_MAX" }, flags)
        val pauseIntent = PendingIntent.getService(this, 2, Intent(this, MaxWakeWordService::class.java).apply { action = "ACTION_PAUSE_MIC" }, flags)
        val stopIntent = PendingIntent.getService(this, 3, Intent(this, MaxWakeWordService::class.java).apply { action = "ACTION_STOP_SERVICE" }, flags)
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("MAX AI Active")
            .setContentText(contentText)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_media_play, "Wake Max", wakeIntent)
            .addAction(android.R.drawable.ic_media_pause, "Pause Mic", pauseIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
            .build()
    }

    private fun updateNotificationText(contentText: String) {
        runCatching {
            getSystemService(NotificationManager::class.java)
                ?.notify(notificationId, buildNotification(contentText))
        }
    }

    private val micStateReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            when (intent?.action) {
                "com.maxai.jarvis.MIC_OCCUPIED" -> {
                    val gen = intent.getLongExtra(EXTRA_SESSION_GENERATION, -1L)
                    if (gen >= 0L) latestOccupiedGeneration = maxOf(latestOccupiedGeneration, gen)
                    Timber.d("MaxWakeWordService: Mic occupied (gen=$gen). Pausing wake word detection.")
                    isPausedByAssistant = true
                    refreshLeaseWatchdog()
                    scheduleWakeStop()
                }
                ACTION_MIC_HEARTBEAT -> {
                    if (isPausedByAssistant) {
                        refreshLeaseWatchdog()
                    }
                }
                "com.maxai.jarvis.MIC_RELEASED" -> {
                    val gen = intent.getLongExtra(EXTRA_SESSION_GENERATION, -1L)
                    if (shouldIgnoreStaleRelease(gen, latestOccupiedGeneration)) {
                        Timber.d("MaxWakeWordService: Ignoring stale MIC_RELEASED (gen=$gen < $latestOccupiedGeneration).")
                        return
                    }
                    Timber.d("MaxWakeWordService: Mic released (gen=$gen). Checking resume guards.")
                    isPausedByAssistant = false
                    leaseWatchdogJob?.cancel()
                    scheduleWakeStartIfAllowed()
                }
                ACTION_CALL_STATE_ACTIVE -> {
                    Timber.d("MaxWakeWordService: Call active; suspending wake-word.")
                    isPausedByCall = true
                    updateNotificationText(PAUSED_CALL_NOTIFICATION_TEXT)
                    startCallModeRecheckIfNeeded()
                    scheduleWakeStop()
                }
                ACTION_CALL_STATE_IDLE -> {
                    Timber.d("MaxWakeWordService: Call idle; resuming wake-word if allowed.")
                    isPausedByCall = false
                    callModeRecheckJob?.cancel()
                    callModeRecheckJob = null
                    scheduleWakeStartIfAllowed()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        _isRunning.value = true
        createNotificationChannel()
        startServiceForeground()
        
        val filter = android.content.IntentFilter().apply {
            addAction("com.maxai.jarvis.MIC_OCCUPIED")
            addAction("com.maxai.jarvis.MIC_RELEASED")
            addAction(ACTION_MIC_HEARTBEAT)
            addAction(ACTION_CALL_STATE_ACTIVE)
            addAction(ACTION_CALL_STATE_IDLE)
        }
        ContextCompat.registerReceiver(
            this,
            micStateReceiver,
            filter,
            ServiceUtils.INTERNAL_COMMAND_PERMISSION,
            null,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = audioModeChangedListener as? AudioManager.OnModeChangedListener
            if (listener != null) {
                runCatching { audioManager?.addOnModeChangedListener(wakeExecutor, listener) }
            }
        }
        
        wakeWordManager = WakeWordManager(
            context = this,
            onDetected = {
                Timber.d("Wake word detected! Triggering Max AI.")
                broadcastDetection()
            },
            onStartupError = { error ->
                handleWakeWordStartupFailure(error)
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (startupFailed) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            "ACTION_STOP_SERVICE" -> {
                Timber.d("MaxWakeWordService: Stop action requested.")
                stopSelf()
                return START_NOT_STICKY
            }
            "ACTION_PAUSE_MIC" -> {
                Timber.d("MaxWakeWordService: Pause Mic requested.")
                scheduleWakeStop()
            }
            "ACTION_RESUME_MIC" -> {
                Timber.d("MaxWakeWordService: Resume Mic requested.")
                scheduleWakeStartIfAllowed()
            }
            "ACTION_WAKE_MAX" -> {
                Timber.d("MaxWakeWordService: Wake Max requested via notification.")
                broadcastDetection()
            }
            else -> {
                scheduleWakeStartIfAllowed()
            }
        }
        return START_STICKY
    }

    private fun handleWakeWordStartupFailure(error: Throwable) {
        startupFailed = true
        _isRunning.value = false
        Timber.e(error, "MaxWakeWordService: Wake-word initialization failed; disabling auto-start cleanly.")
        serviceScope.launch {
            withContext(NonCancellable) {
                runCatching { preferenceManager.setWakeWordEnabled(false) }
            }
        }
        Handler(Looper.getMainLooper()).post {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
        }
    }

    private fun startServiceForeground() {
        val notification = buildNotification(
            if (isPausedByCall) PAUSED_CALL_NOTIFICATION_TEXT else ACTIVE_NOTIFICATION_TEXT
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    startForeground(
                        notificationId,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                    )
                } else {
                    Timber.e("MaxWakeWordService: Cannot start foreground with microphone type - RECORD_AUDIO not granted")
                    startForeground(notificationId, notification)
                }
            } else {
                startForeground(notificationId, notification)
            }
        } catch (e: SecurityException) {
            Timber.e(e, "MaxWakeWordService: SecurityException while starting foreground service. Falling back to standard notification.")
            // Fallback: Try starting without the microphone type if allowed by system, 
            // but Vosk will likely fail later when opening the mic.
            try {
                startForeground(notificationId, notification)
            } catch (e2: Exception) {
                Timber.e(e2, "MaxWakeWordService: Critical failure starting foreground service.")
                stopSelf()
            }
        }
    }

    private fun broadcastDetection() {
        val intent = Intent("com.maxai.jarvis.WAKE_WORD_DETECTED").apply {
            setPackage(packageName)
        }
        sendBroadcast(intent, ServiceUtils.INTERNAL_COMMAND_PERMISSION)
        Handler(Looper.getMainLooper()).post {
            voiceAssistantController.activateFromWakeWord()
        }
    }

    private fun createNotificationChannel() {
        val serviceChannel = NotificationChannel(
            channelId,
            "MAX AI Wake Word Service",
            NotificationManager.IMPORTANCE_DEFAULT, // Increased to prevent system killing
        ).apply {
            description = "Keeps the 'Hey Max' voice detection active in the background."
            setShowBadge(false)
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(serviceChannel)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        Timber.d("MaxWakeWordService being destroyed. Cleaning up...")
        leaseWatchdogJob?.cancel()
        callModeRecheckJob?.cancel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = audioModeChangedListener as? AudioManager.OnModeChangedListener
            if (listener != null) {
                runCatching { audioManager?.removeOnModeChangedListener(listener) }
            }
        }
        runCatching { unregisterReceiver(micStateReceiver) }
        runCatching {
            val stopFuture = wakeExecutor.submit { runCatching { wakeWordManager?.stop() } }
            stopFuture.get(DESTROY_TEARDOWN_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        }
        runCatching { wakeExecutor.shutdownNow() }
        serviceScope.cancel()
        _isRunning.value = false
        super.onDestroy()
    }
}
