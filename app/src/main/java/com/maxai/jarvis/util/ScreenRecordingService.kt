package com.maxai.jarvis.util

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScreenRecordingService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var outputVideoUri: Uri? = null
    private var isRecording = false
    private var isFinishing = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
            stopRecording()
            return START_NOT_STICKY
        }
        if (isRecording || isFinishing) {
            Timber.w("ScreenRecordingService: Recording already active; ignoring duplicate start")
            return START_NOT_STICKY
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val data = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_DATA, Intent::class.java) }

        if (isValidProjectionStart(resultCode, data != null) && data != null) {
            val includeMic = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            startForegroundServiceWithNotification(includeMic)

            val mpManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjection = mpManager.getMediaProjection(resultCode, data)

            mediaProjection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopRecording()
                }
            }, null)

            if (setupMediaRecorder(includeMic)) {
                startRecording()
            } else {
                releaseAllResources(markFailed = true)
                stopSelf()
            }
        } else {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startForegroundServiceWithNotification(includeMic: Boolean) {
        val channelId = "screen_recording_channel"
        val notificationManager = getSystemService(NotificationManager::class.java)

        notificationManager.createNotificationChannel(
            NotificationChannel(channelId, "Screen Recording", NotificationManager.IMPORTANCE_LOW)
        )

        val stopIntent = Intent(this, ScreenRecordingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Screen Recording")
            .setContentText("MAX AI is recording your screen")
            .setSmallIcon(android.R.drawable.presence_video_online)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPendingIntent)
            .setOngoing(true)
            .build()

        val fgsType = if (includeMic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        }
        startForeground(NOTIFICATION_ID, notification, fgsType)
    }

    private fun setupMediaRecorder(includeMic: Boolean): Boolean {
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mediaRecorder = recorder

        val metrics = resources.displayMetrics
        val width = (metrics.widthPixels.coerceAtLeast(360)) and 1.inv()
        val height = (metrics.heightPixels.coerceAtLeast(360)) and 1.inv()

        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "MAXAI_REC_$timeStamp.mp4"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/MaxAI_Recordings")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }

        val uri = runCatching {
            contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull() ?: return false
        outputVideoUri = uri
        val pfd = runCatching { contentResolver.openFileDescriptor(uri, "rw") }.getOrNull() ?: return false
        outputPfd = pfd

        return try {
            recorder.apply {
                if (includeMic) {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                }
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                if (includeMic) {
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                }
                setVideoSize(width, height)
                setVideoFrameRate(30)
                setVideoEncodingBitRate(5 * 1024 * 1024)
                setOutputFile(pfd.fileDescriptor)
                prepare()
            }
            true
        } catch (e: Exception) {
            Timber.e(e, "MediaRecorder setup failed")
            false
        }
    }

    private fun startRecording() {
        val metrics = resources.displayMetrics
        val width = (metrics.widthPixels.coerceAtLeast(360)) and 1.inv()
        val height = (metrics.heightPixels.coerceAtLeast(360)) and 1.inv()
        val density = metrics.densityDpi

        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "ScreenRecording",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            mediaRecorder?.surface,
            null,
            null
        )

        try {
            mediaRecorder?.start()
            isRecording = true
            Timber.d("Recording started")
        } catch (e: Exception) {
            Timber.e(e, "Start failed")
            releaseAllResources(markFailed = true)
            stopSelf()
        }
    }

    private fun stopRecording() {
        if (isFinishing) return
        isFinishing = true
        try {
            if (isRecording) {
                runCatching { mediaRecorder?.stop() }
                    .onFailure { Timber.w(it, "MediaRecorder stop error") }
            }
        } finally {
            val recorded = isRecording
            releaseAllResources(markFailed = !recorded)
            stopSelf()
            if (recorded) {
                val intent = Intent("com.maxai.jarvis.RECORDING_STOPPED").apply {
                    setPackage(packageName)
                }
                sendBroadcast(intent, ServiceUtils.INTERNAL_COMMAND_PERMISSION)
            }
        }
    }

    private fun releaseAllResources(markFailed: Boolean) {
        isRecording = false
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        runCatching { outputPfd?.close() }
        outputPfd = null

        val uri = outputVideoUri
        outputVideoUri = null
        if (uri != null) {
            if (markFailed) {
                runCatching { contentResolver.delete(uri, null, null) }
            } else {
                val update = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                runCatching { contentResolver.update(uri, update, null, null) }
            }
        }
    }

    override fun onDestroy() {
        if (!isFinishing) {
            stopRecording()
        } else {
            releaseAllResources(markFailed = false)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "data"
        const val ACTION_STOP = "com.maxai.jarvis.STOP_RECORDING"
        private const val NOTIFICATION_ID = 1003

        internal fun isValidProjectionStart(resultCode: Int, hasData: Boolean): Boolean =
            resultCode == Activity.RESULT_OK && hasData
    }
}
