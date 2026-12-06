package com.maxai.jarvis.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.SpeechService
import org.vosk.android.StorageService
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * WakeWordManager: An offline, no-key wake-word detection system using Vosk SDK.
 */
class WakeWordManager(
    private val context: Context,
    private val onDetected: () -> Unit
) : org.vosk.android.RecognitionListener {

    private val voskLock = Any()
    private var speechService: SpeechService? = null
    private var recognizer: Recognizer? = null
    private var model: Model? = null
    private val isRunning = AtomicBoolean(false)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null

    private var lastTriggerTime = 0L

    companion object {
        private const val TRIGGER_COOLDOWN_MS = 2000L
    }

    private var unpackInFlight = false

    fun start() {
        synchronized(voskLock) {
            if (isRunning.get()) return
            isRunning.set(true)
            if (this.model != null) {
                startRecognitionLocked()
                return
            }
            if (unpackInFlight) return
            unpackInFlight = true
        }

        StorageService.unpack(
            context,
            "vosk-model-small-en-in",
            "model",
            { unpackedModel: Model ->
                synchronized(voskLock) {
                    unpackInFlight = false
                    if (!isRunning.get()) {
                        runCatching { unpackedModel.close() }
                        return@unpack
                    }
                    val previousModel = this.model
                    if (previousModel != null && previousModel !== unpackedModel) {
                        runCatching { previousModel.close() }
                    }
                    this.model = unpackedModel
                    startRecognitionLocked()
                }
            },
            { exception: IOException ->
                synchronized(voskLock) {
                    unpackInFlight = false
                    Timber.e(exception, "Failed to unpack Vosk model")
                    isRunning.set(false)
                }
            }
        )
    }

    private fun startRecognitionLocked() {
        val activeModel = this.model ?: return
        stopRecognitionLocked()
        try {
            val nextRecognizer = Recognizer(
                activeModel,
                16000.0f,
                "[\"hey max\", \"hey marks\", \"hey macs\", \"[unk]\"]"
            )
            val nextService = SpeechService(nextRecognizer, 16000.0f)
            recognizer = nextRecognizer
            speechService = nextService
            nextService.startListening(this)
            Timber.i("WakeWordManager: Vosk recognition engine started with tuned grammar.")
        } catch (e: Exception) {
            Timber.e(e, "WakeWordManager: Error starting Vosk recognition")
            stopRecognitionLocked()
            isRunning.set(false)
        }
    }

    private fun stopRecognitionLocked() {
        runCatching { speechService?.stop() }
        runCatching { speechService?.shutdown() }
        speechService = null
        runCatching { recognizer?.close() }
        recognizer = null
    }

    override fun onResult(hypothesis: String?) {
        Timber.d("WakeWordManager: Result: $hypothesis")
        if (hypothesis?.contains("hey max") == true) {
            handleDetection()
        }
    }

    override fun onPartialResult(hypothesis: String?) {
        if (hypothesis?.contains("hey max") == true) {
            Timber.i("WakeWordManager: Partial detection of 'Hey Max'.")
            handleDetection()
        }
    }

    private fun handleDetection() {
        val focusRequestToAcquire = synchronized(voskLock) {
            if (!isRunning.get()) return
            val currentTime = System.currentTimeMillis()
            if (currentTime - lastTriggerTime < TRIGGER_COOLDOWN_MS) {
                Timber.v("WakeWordManager: Detection ignored due to cooldown.")
                return
            }

            lastTriggerTime = currentTime
            Timber.i("WakeWordManager: Triggering Max AI.")
            val nextFocus = prepareAudioFocusRequestLocked()
            startRecognitionLocked()
            nextFocus
        }
        audioManager.requestAudioFocus(focusRequestToAcquire)
        onDetected()
    }

    override fun onFinalResult(hypothesis: String?) {
        onResult(hypothesis)
    }

    override fun onError(exception: Exception?) {
        Timber.e(exception, "Vosk Recognition Error")
    }

    override fun onTimeout() {
        Timber.w("Vosk Recognition Timeout")
    }

    private fun prepareAudioFocusRequestLocked(): AudioFocusRequest {
        audioFocusRequest?.let { prev ->
            runCatching { audioManager.abandonAudioFocusRequest(prev) }
        }
        val playbackAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(playbackAttributes)
            .setAcceptsDelayedFocusGain(true)
            .setOnAudioFocusChangeListener { }
            .build()
        audioFocusRequest = focusReq
        return focusReq
    }

    fun stop() {
        isRunning.set(false)
        synchronized(voskLock) {
            stopRecognitionLocked()
            runCatching { model?.close() }
            model = null
            audioFocusRequest?.let { req ->
                runCatching { audioManager.abandonAudioFocusRequest(req) }
            }
            audioFocusRequest = null
        }
    }
}
