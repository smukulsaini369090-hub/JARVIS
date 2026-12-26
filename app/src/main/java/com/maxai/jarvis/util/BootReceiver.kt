package com.maxai.jarvis.util

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.maxai.jarvis.MainActivity
import com.maxai.jarvis.service.MaxWakeWordService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject lateinit var preferenceManager: PreferenceManager

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != "android.intent.action.QUICKBOOT_POWERON") {
            return
        }

        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val isEnabled = withTimeoutOrNull(8_000L) {
                    runCatching { preferenceManager.isWakeWordEnabled.first() }.getOrDefault(false)
                } ?: false
                if (!isEnabled) return@launch

                val hasMicPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED

                if (!hasMicPermission) {
                    Timber.w("BootReceiver: Skipping wake-word start because RECORD_AUDIO is not granted")
                    return@launch
                }

                // Android 15 (API 35+) restricts starting microphone FGS directly from BOOT_COMPLETED.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    postResumeNotification(context)
                    return@launch
                }

                val serviceIntent = Intent(context, MaxWakeWordService::class.java)
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        startWakeServiceApi31(context, serviceIntent)
                    } else {
                        context.startForegroundService(serviceIntent)
                    }
                } catch (e: SecurityException) {
                    Timber.w(e, "BootReceiver: OS denied FGS permission on boot; posting notification")
                    postResumeNotification(context)
                } catch (e: Exception) {
                    Timber.e(e, "BootReceiver: Failed to start MaxWakeWordService on boot")
                }
            } finally {
                scope.cancel()
                pendingResult.finish()
            }
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.S)
    private fun startWakeServiceApi31(context: Context, serviceIntent: Intent) {
        try {
            context.startForegroundService(serviceIntent)
        } catch (e: ForegroundServiceStartNotAllowedException) {
            Timber.w(e, "BootReceiver: Foreground service start deferred by OS; posting notification")
            postResumeNotification(context)
        } catch (e: SecurityException) {
            Timber.w(e, "BootReceiver: Microphone FGS denied from boot on API 34+; posting notification")
            postResumeNotification(context)
        }
    }

    private fun postResumeNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channelId = "boot_resume_channel"
        val channel = NotificationChannel(
            channelId,
            "Assistant Ready",
            NotificationManager.IMPORTANCE_LOW
        )
        nm.createNotificationChannel(channel)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            2001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("MAX AI Assistant")
            .setContentText("Tap to resume hands-free voice detection")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(2001, notification) }
    }
}
