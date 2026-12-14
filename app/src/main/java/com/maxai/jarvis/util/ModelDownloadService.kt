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

class ModelDownloadService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val channelId = "model_download_channel"
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val channel = NotificationChannel(
            channelId,
            "Model Download Service",
            NotificationManager.IMPORTANCE_LOW
        )
        notificationManager.createNotificationChannel(channel)

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("MAX AI Assistant")
            .setContentText("Downloading local AI model...")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .build()

        startForeground(
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )

        val expectedSha256 = intent?.getStringExtra(EXTRA_EXPECTED_SHA256)
        ModelDownloader.startDownload(this, expectedSha256 = expectedSha256) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
        }

        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Timber.w("ModelDownloadService dataSync timeout reached; stopping cleanly")
        ModelDownloader.stopDownload()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        ModelDownloader.stopDownload()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 1002
        const val EXTRA_EXPECTED_SHA256 = "expected_sha256"
    }
}
