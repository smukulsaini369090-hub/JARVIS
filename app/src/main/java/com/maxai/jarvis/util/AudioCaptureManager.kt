package com.maxai.jarvis.util

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber

class AudioCaptureManager(private val onAudioData: (ShortArray) -> Unit) {
    private val stateLock = Any()

    @Volatile
    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private var sessionGeneration: Long = 0L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val sampleRate = 16000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT

    @SuppressLint("MissingPermission")
    fun startCapturing() {
        synchronized(stateLock) {
            if (!scope.isActive || audioRecord != null) return

            val minBufBytes = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
            if (minBufBytes <= 0) {
                Timber.e("AudioCaptureManager: Invalid min buffer size ($minBufBytes)")
                return
            }

            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    channelConfig,
                    audioFormat,
                    minBufBytes
                )
            }.onFailure {
                Timber.e(it, "AudioCaptureManager: Failed to instantiate AudioRecord")
            }.getOrNull() ?: return

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                Timber.e("AudioCaptureManager: AudioRecord failed to initialize")
                runCatching { recorder.release() }
                return
            }

            val activeGen = ++sessionGeneration
            audioRecord = recorder
            recorder.startRecording()
            val sampleCapacity = (minBufBytes / 2).coerceAtLeast(1)
            val released = java.util.concurrent.atomic.AtomicBoolean(false)
            val job = scope.launch {
                val buffer = ShortArray(sampleCapacity)
                while (
                    isActive &&
                    audioRecord === recorder &&
                    sessionGeneration == activeGen &&
                    recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING
                ) {
                    val read = runCatching {
                        recorder.read(buffer, 0, buffer.size)
                    }.getOrElse { 0 }
                    if (read > 0) {
                        onAudioData(buffer.copyOfRange(0, read))
                    } else if (read < 0) {
                        break
                    }
                }
            }
            job.invokeOnCompletion {
                if (released.compareAndSet(false, true)) {
                    runCatching {
                        if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                            recorder.stop()
                        }
                    }
                    runCatching { recorder.release() }
                }
            }
            recordingJob = job
        }
    }

    fun stopCapturing() {
        val jobToCancel: Job?
        val recorderToStop: AudioRecord?
        synchronized(stateLock) {
            sessionGeneration++
            jobToCancel = recordingJob
            recordingJob = null
            recorderToStop = audioRecord
            audioRecord = null
        }
        jobToCancel?.cancel()
        if (recorderToStop != null) {
            runCatching { recorderToStop.stop() }
            if (jobToCancel == null) {
                runCatching { recorderToStop.release() }
            }
        }
    }

    fun release() {
        stopCapturing()
        scope.cancel()
    }
}
