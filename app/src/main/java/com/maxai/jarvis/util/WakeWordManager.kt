package com.maxai.jarvis.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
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
class WakeWordManager @JvmOverloads constructor(
    private val context: Context,
    private val onDetected: () -> Unit,
    private val onStartupError: ((Throwable) -> Unit)? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nativeRuntimeProbe: () -> Unit = {
        Class.forName("org.vosk.LibVosk", true, WakeWordManager::class.java.classLoader)
    },
    private val modelUnpacker: (
        Context,
        (Model) -> Unit,
        (IOException) -> Unit
    ) -> Unit = { ctx, onReady, onError ->
        StorageService.unpack(ctx, "vosk-model-small-en-in", "model", onReady, onError)
    }
) : org.vosk.android.RecognitionListener {

    private val voskLock = Any()
    private var managerScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private var startupJob: Job? = null
    private var speechService: SpeechService? = null
    private var recognizer: Recognizer? = null
    private var model: Model? = null
    private val isRunning = AtomicBoolean(false)
    private val audioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    private var audioFocusRequest: AudioFocusRequest? = null

    private var lastTriggerTime = 0L

    companion object {
        private const val TRIGGER_COOLDOWN_MS = 2000L

        internal fun isCallAudioActive(audioMode: Int): Boolean {
            return audioMode == AudioManager.MODE_IN_CALL ||
                audioMode == AudioManager.MODE_IN_COMMUNICATION ||
                audioMode == AudioManager.MODE_RINGTONE
        }

        fun isCallAudioActive(audioManager: AudioManager?): Boolean {
            val mode = runCatching { audioManager?.mode ?: AudioManager.MODE_NORMAL }
                .getOrDefault(AudioManager.MODE_NORMAL)
            return isCallAudioActive(mode)
        }
    }

    private var unpackInFlight = false

    fun start() {
        val shouldStart = synchronized(voskLock) {
            if (isRunning.get()) return
            isRunning.set(true)
            if (this.model != null) {
                startRecognitionLocked()
                return
            }
            if (unpackInFlight) return
            unpackInFlight = true
            true
        }
        if (!shouldStart) return

        startupJob?.cancel()
        startupJob = managerScope.launch {
            try {
                // Verify JNI / JNA initialization inside a catchable block before StorageService
                // spawns its internal executor (where LinkageError would crash the process).
                nativeRuntimeProbe()
            } catch (e: VirtualMachineError) {
                throw e
            } catch (t: Throwable) {
                failStartup(t, "WakeWordManager: Native runtime verification failed")
                return@launch
            }

            if (!isRunning.get()) {
                synchronized(voskLock) { unpackInFlight = false }
                return@launch
            }

            try {
                modelUnpacker(
                    context,
                    { unpackedModel: Model ->
                        synchronized(voskLock) {
                            unpackInFlight = false
                            if (!isRunning.get()) {
                                runCatching { unpackedModel.close() }
                                return@modelUnpacker
                            }
                            val previousModel = this@WakeWordManager.model
                            if (previousModel != null && previousModel !== unpackedModel) {
                                runCatching { previousModel.close() }
                            }
                            this@WakeWordManager.model = unpackedModel
                            startRecognitionLocked()
                        }
                    },
                    { exception: IOException ->
                        failStartup(exception, "Failed to unpack Vosk model")
                    }
                )
            } catch (e: VirtualMachineError) {
                throw e
            } catch (t: Throwable) {
                failStartup(t, "WakeWordManager: Failed to launch model unpacker")
            }
        }
    }

    private fun failStartup(error: Throwable, logMessage: String) {
        synchronized(voskLock) {
            unpackInFlight = false
            stopRecognitionLocked()
            isRunning.set(false)
        }
        Timber.e(error, logMessage)
        onStartupError?.invoke(error)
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
        } catch (e: VirtualMachineError) {
            throw e
        } catch (t: Throwable) {
            Timber.e(t, "WakeWordManager: Error starting Vosk recognition")
            stopRecognitionLocked()
            isRunning.set(false)
            onStartupError?.invoke(t)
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
        if (isCallAudioActive(audioManager)) {
            Timber.d("WakeWordManager: Skipping wake-word trigger during active call/VoIP audio mode.")
            return
        }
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
        startupJob?.cancel()
        startupJob = null
        synchronized(voskLock) {
            unpackInFlight = false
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
