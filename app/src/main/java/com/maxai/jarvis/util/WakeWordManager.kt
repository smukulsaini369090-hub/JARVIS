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
 * Replaces the need for Porcupine/PocketSphinx with a stable, open-source alternative.
 */
class WakeWordManager(
    private val context: Context,
    private val onDetected: () -> Unit
) : org.vosk.android.RecognitionListener {

    private var speechService: SpeechService? = null
    private var model: Model? = null
    private val isRunning = AtomicBoolean(false)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    
    private val mediaPackages = setOf("com.google.android.youtube", "com.spotify.music")
    
    private var lastTriggerTime = 0L

    companion object {
        private const val TRIGGER_COOLDOWN_MS = 2000L // 2 seconds between wake word detections
    }

    /**
     * Initializes the Vosk model and starts the speech service.
     * Note: This requires a model to be present in assets or internal storage.
     */
    fun start() {
        if (isRunning.getAndSet(true)) return

        StorageService.unpack(context, "vosk-model-small-en-in", "model",
            { model: Model ->
                this.model = model
                startRecognition()
            },
            { exception: IOException ->
                Timber.e(exception, "Failed to unpack Vosk model")
                isRunning.set(false)
            }
        )
    }

    private fun startRecognition() {
        val model = this.model ?: return
        try {
            // Tuning: "Hey Max" is primary, [unk] for everything else.
            // Using a slightly more permissive grammar for better detection
            val recognizer = Recognizer(model, 16000.0f, "[\"hey max\", \"hey marks\", \"hey macs\", \"[unk]\"]")
            speechService = SpeechService(recognizer, 16000.0f)
            speechService?.startListening(this)
            Timber.i("WakeWordManager: Vosk recognition engine started with tuned grammar.")
        } catch (e: Exception) {
            Timber.e(e, "WakeWordManager: Error starting Vosk recognition")
            isRunning.set(false)
        }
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
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastTriggerTime < TRIGGER_COOLDOWN_MS) {
            Timber.v("WakeWordManager: Detection ignored due to cooldown.")
            return
        }
        
        lastTriggerTime = currentTime
        Timber.i("WakeWordManager: Triggering Max AI.")
        requestAudioFocusAndNotify()
        
        // Reset recognition to clear the buffer
        speechService?.stop()
        startRecognition()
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

    private fun requestAudioFocusAndNotify() {
        val playbackAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(playbackAttributes)
            .setAcceptsDelayedFocusGain(true)
            .setOnAudioFocusChangeListener { }
            .build()

        audioManager.requestAudioFocus(audioFocusRequest!!)
        onDetected()
    }

    fun stop() {
        isRunning.set(false)
        speechService?.stop()
        speechService?.shutdown()
        speechService = null
        
        audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
    }
}
