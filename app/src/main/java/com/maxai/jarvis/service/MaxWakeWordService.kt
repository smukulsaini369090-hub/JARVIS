package com.maxai.jarvis.service

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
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
    }

    private var wakeWordManager: WakeWordManager? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val channelId = "wake_word_service_channel"
    private val notificationId = 1001
    private var isPausedByAssistant = false
    @Volatile
    private var startupFailed = false

    private val micStateReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            when (intent?.action) {
                "com.maxai.jarvis.MIC_OCCUPIED" -> {
                    Timber.d("MaxWakeWordService: Mic occupied by assistant. Pausing wake word detection.")
                    isPausedByAssistant = true
                    wakeWordManager?.stop()
                }
                "com.maxai.jarvis.MIC_RELEASED" -> {
                    Timber.d("MaxWakeWordService: Mic released. Resuming wake word detection.")
                    isPausedByAssistant = false
                    wakeWordManager?.start()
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
        }
        ContextCompat.registerReceiver(
            this,
            micStateReceiver,
            filter,
            ServiceUtils.INTERNAL_COMMAND_PERMISSION,
            null,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        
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
                wakeWordManager?.stop()
            }
            "ACTION_RESUME_MIC" -> {
                Timber.d("MaxWakeWordService: Resume Mic requested.")
                wakeWordManager?.start()
            }
            "ACTION_WAKE_MAX" -> {
                Timber.d("MaxWakeWordService: Wake Max requested via notification.")
                broadcastDetection()
            }
            else -> {
                wakeWordManager?.start()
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
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        val wakeIntent = PendingIntent.getService(this, 1, Intent(this, MaxWakeWordService::class.java).apply { action = "ACTION_WAKE_MAX" }, flags)
        val pauseIntent = PendingIntent.getService(this, 2, Intent(this, MaxWakeWordService::class.java).apply { action = "ACTION_PAUSE_MIC" }, flags)
        val stopIntent = PendingIntent.getService(this, 3, Intent(this, MaxWakeWordService::class.java).apply { action = "ACTION_STOP_SERVICE" }, flags)

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("MAX AI Active")
            .setContentText("Say 'Hey Max' to activate assistant")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_media_play, "Wake Max", wakeIntent)
            .addAction(android.R.drawable.ic_media_pause, "Pause Mic", pauseIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
            .build()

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
        _isRunning.value = false
        runCatching { unregisterReceiver(micStateReceiver) }
        wakeWordManager?.stop()
        serviceScope.cancel()
        super.onDestroy()
    }
}
