package com.maxai.jarvis.util

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import timber.log.Timber
import java.io.File

class VoiceRecorder(private val context: Context) {
    private val lock = Any()
    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var disposed = false

    fun resetActiveState() {
        synchronized(lock) {
            disposed = false
        }
    }

    fun startRecording(): File? {
        stopRecordingInternal(markDisposed = false)
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(reportsDir, "report_voice_note.m4a")
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        return try {
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(file.absolutePath)
                prepare()
                synchronized(lock) {
                    if (disposed) {
                        runCatching { release() }
                        return null
                    }
                    start()
                    mediaRecorder = this
                    outputFile = file
                }
            }
            Timber.d("Recording started")
            file
        } catch (e: Exception) {
            Timber.e(e, "Failed to start voice recording")
            runCatching { recorder.release() }
            synchronized(lock) {
                mediaRecorder = null
                outputFile = null
            }
            null
        }
    }

    fun stopRecording() {
        stopRecordingInternal(markDisposed = false)
    }

    fun dispose() {
        stopRecordingInternal(markDisposed = true)
    }

    private fun stopRecordingInternal(markDisposed: Boolean) {
        val current = synchronized(lock) {
            if (markDisposed) {
                disposed = true
            }
            val active = mediaRecorder
            mediaRecorder = null
            active
        } ?: return

        try {
            current.stop()
        } catch (e: Exception) {
            Timber.e(e, "stop() failed")
        } finally {
            runCatching { current.release() }
        }
    }
}
