package com.maxai.jarvis.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import timber.log.Timber
import java.util.concurrent.atomic.AtomicLong

class ModelDownloadService : Service() {

    private var notificationManager: NotificationManager? = null
    private val lastNotifyMs = AtomicLong(0L)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        val modelId = intent?.getStringExtra(EXTRA_MODEL_ID)

        when (action) {
            ACTION_PAUSE -> {
                ModelDownloader.pauseDownload()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
                return START_NOT_STICKY
            }
            ACTION_CANCEL -> {
                ModelDownloader.cancelDownload(this, modelId)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
                return START_NOT_STICKY
            }
        }

        val entry = LocalModelCatalog.findById(modelId) ?: LocalModelCatalog.defaultEntry()
        val allowMetered = intent?.getBooleanExtra(EXTRA_ALLOW_METERED, false) ?: false
        val expectedSha256 = intent?.getStringExtra(EXTRA_EXPECTED_SHA256)

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager = nm
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Model Download Service",
                NotificationManager.IMPORTANCE_LOW
            )
        )

        startForeground(
            NOTIFICATION_ID,
            buildNotification(entry.displayName, progressPercent = 0, indeterminate = true),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )

        ModelDownloader.startDownload(
            context = this,
            entry = entry,
            overrideSha256 = expectedSha256,
            wifiOnly = !allowMetered,
            onProgress = { progress, _, _ ->
                val now = System.currentTimeMillis()
                val prev = lastNotifyMs.get()
                if (now - prev >= PROGRESS_NOTIFY_INTERVAL_MS && lastNotifyMs.compareAndSet(prev, now)) {
                    val pct = (progress * 100f).toInt().coerceIn(0, 100)
                    notificationManager?.notify(
                        NOTIFICATION_ID,
                        buildNotification(entry.displayName, progressPercent = pct, indeterminate = false)
                    )
                }
            }
        ) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
        }

        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Timber.w("ModelDownloadService dataSync timeout reached; pausing cleanly for resume")
        ModelDownloader.pauseDownload()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        if (ModelDownloader.isDownloading.value) {
            ModelDownloader.pauseDownload()
        }
        super.onDestroy()
    }

    private fun buildNotification(modelName: String, progressPercent: Int, indeterminate: Boolean): Notification {
        val statusText = if (indeterminate) {
            "Preparing $modelName..."
        } else {
            "Downloading $modelName ($progressPercent%)"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("MAX AI Assistant")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setProgress(100, progressPercent, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "model_download_channel"
        private const val NOTIFICATION_ID = 1002
        private const val PROGRESS_NOTIFY_INTERVAL_MS = 500L

        const val ACTION_START = "com.maxai.jarvis.action.MODEL_DOWNLOAD_START"
        const val ACTION_PAUSE = "com.maxai.jarvis.action.MODEL_DOWNLOAD_PAUSE"
        const val ACTION_CANCEL = "com.maxai.jarvis.action.MODEL_DOWNLOAD_CANCEL"
        const val EXTRA_MODEL_ID = "model_id"
        const val EXTRA_ALLOW_METERED = "allow_metered"
        const val EXTRA_EXPECTED_SHA256 = "expected_sha256"

        fun start(context: Context, modelId: String, allowMetered: Boolean) {
            val intent = Intent(context, ModelDownloadService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODEL_ID, modelId)
                putExtra(EXTRA_ALLOW_METERED, allowMetered)
            }
            context.startForegroundService(intent)
        }

        fun pause(context: Context, modelId: String) {
            val intent = Intent(context, ModelDownloadService::class.java).apply {
                action = ACTION_PAUSE
                putExtra(EXTRA_MODEL_ID, modelId)
            }
            context.startService(intent)
        }

        fun cancel(context: Context, modelId: String) {
            val intent = Intent(context, ModelDownloadService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_MODEL_ID, modelId)
            }
            context.startService(intent)
        }
    }
}
