package com.maxai.jarvis.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.SpeechService
import org.vosk.android.StorageService
import timber.log.Timber
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * WakeWordManager: An offline, no-key wake-word detection system using Vosk SDK.
 */
class WakeWordManager @JvmOverloads constructor(
    private val context: Context,
    private val onDetected: () -> Unit,
    private val onStartupError: ((Throwable) -> Unit)? = null,
    private val onStarted: (() -> Unit)? = null,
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
    private val resourceCloseLock = Any()
    private val managerScope = CoroutineScope(SupervisorJob() + ioDispatcher)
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
        internal const val WAKE_PHRASE = "hey max"
        internal const val VOSK_GRAMMAR = "[\"hey max\", \"[unk]\"]"
        private val WHITESPACE_REGEX = Regex("\\s+")

        internal fun isWakeWordHypothesis(hypothesis: String?, isPartial: Boolean): Boolean {
            if (hypothesis.isNullOrBlank()) return false
            return runCatching {
                val obj = JsonParser.parseString(hypothesis).asJsonObject
                val field = if (isPartial) "partial" else "text"
                val raw = obj.get(field)?.takeIf { it.isJsonPrimitive }?.asString ?: return@runCatching false
                val normalized = raw.trim().lowercase(Locale.ROOT).replace(WHITESPACE_REGEX, " ")
                normalized == WAKE_PHRASE
            }.getOrDefault(false)
        }

        internal fun isAudioFocusAcquired(result: Int): Boolean {
            return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED ||
                result == AudioManager.AUDIOFOCUS_REQUEST_DELAYED
        }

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

    private data class RecognitionResources(
        val service: SpeechService?,
        val recognizer: Recognizer?
    )

    private var unpackInFlight = false

    fun start() {
        val shouldUnpack = synchronized(voskLock) {
            if (isRunning.get()) return
            isRunning.set(true)
            if (this.model != null) {
                false
            } else {
                if (unpackInFlight) return
                unpackInFlight = true
                true
            }
        }
        if (!shouldUnpack) {
            startRecognitionSafely()
            return
        }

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
                        var previousModel: Model? = null
                        var shouldCloseNew = false
                        synchronized(voskLock) {
                            unpackInFlight = false
                            if (!isRunning.get()) {
                                shouldCloseNew = true
                            } else {
                                if (this@WakeWordManager.model !== unpackedModel) {
                                    previousModel = this@WakeWordManager.model
                                }
                                this@WakeWordManager.model = unpackedModel
                            }
                        }
                        if (shouldCloseNew) {
                            runCatching { unpackedModel.close() }
                            return@modelUnpacker
                        }
                        previousModel?.let { prev -> runCatching { prev.close() } }
                        startRecognitionSafely()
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
        val detached = synchronized(voskLock) {
            unpackInFlight = false
            isRunning.set(false)
            detachRecognitionLocked()
        }
        closeRecognitionResources(detached)
        Timber.e(error, logMessage)
        onStartupError?.invoke(error)
    }

    private fun startRecognitionSafely() {
        val previous = synchronized(voskLock) {
            if (!isRunning.get() || this.model == null) return
            detachRecognitionLocked()
        }
        closeRecognitionResources(previous)

        val activeModel = synchronized(voskLock) {
            if (!isRunning.get()) return
            this.model ?: return
        }

        var startupError: Throwable? = null
        var started = false
        try {
            val nextRecognizer = Recognizer(activeModel, 16000.0f, VOSK_GRAMMAR)
            val nextService = SpeechService(nextRecognizer, 16000.0f)
            var stale = false
            synchronized(voskLock) {
                if (!isRunning.get()) {
                    stale = true
                } else {
                    recognizer = nextRecognizer
                    speechService = nextService
                }
            }
            if (stale) {
                closeRecognitionResources(RecognitionResources(nextService, nextRecognizer))
                return
            }
            nextService.startListening(this)
            started = true
            Timber.i("WakeWordManager: Vosk recognition engine started with strict grammar.")
        } catch (e: VirtualMachineError) {
            throw e
        } catch (t: Throwable) {
            Timber.e(t, "WakeWordManager: Error starting Vosk recognition")
            val detached = synchronized(voskLock) {
                isRunning.set(false)
                detachRecognitionLocked()
            }
            closeRecognitionResources(detached)
            startupError = t
        }
        if (started) {
            onStarted?.invoke()
        } else if (startupError != null) {
            onStartupError?.invoke(startupError)
        }
    }

    private fun detachRecognitionLocked(): RecognitionResources {
        val res = RecognitionResources(speechService, recognizer)
        speechService = null
        recognizer = null
        return res
    }

    private fun closeRecognitionResources(resources: RecognitionResources) {
        if (resources.service == null && resources.recognizer == null) return
        synchronized(resourceCloseLock) {
            runCatching { resources.service?.stop() }
            runCatching { resources.service?.shutdown() }
            runCatching { resources.recognizer?.close() }
        }
    }

    override fun onResult(hypothesis: String?) {
        Timber.d("WakeWordManager: Result received")
        if (isWakeWordHypothesis(hypothesis, isPartial = false)) {
            handleDetection()
        }
    }

    override fun onPartialResult(hypothesis: String?) {
        if (isWakeWordHypothesis(hypothesis, isPartial = true)) {
            Timber.i("WakeWordManager: Partial detection of 'Hey Max'.")
            handleDetection()
        }
    }

    private fun handleDetection() {
        if (isCallAudioActive(audioManager)) {
            Timber.d("WakeWordManager: Skipping wake-word trigger during active call/VoIP audio mode.")
            return
        }
        val (detached, previousFocus, nextFocus) = synchronized(voskLock) {
            if (!isRunning.get()) return
            val currentTime = System.currentTimeMillis()
            if (currentTime - lastTriggerTime < TRIGGER_COOLDOWN_MS) {
                Timber.v("WakeWordManager: Detection ignored due to cooldown.")
                return
            }

            lastTriggerTime = currentTime
            isRunning.set(false)
            Timber.i("WakeWordManager: Triggering Max AI.")
            val prevFocus = audioFocusRequest
            val focus = buildAudioFocusRequest()
            audioFocusRequest = focus
            Triple(detachRecognitionLocked(), prevFocus, focus)
        }

        // Dispatch teardown and audio focus off Vosk's callback thread to avoid HAL/lock deadlocks.
        managerScope.launch {
            previousFocus?.let { prev ->
                runCatching { audioManager.abandonAudioFocusRequest(prev) }
            }
            closeRecognitionResources(detached)
        }

        val focusResult = runCatching { audioManager.requestAudioFocus(nextFocus) }
            .getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        if (!isAudioFocusAcquired(focusResult)) {
            Timber.w("WakeWordManager: AudioFocus request returned $focusResult (not granted).")
            synchronized(voskLock) {
                if (audioFocusRequest === nextFocus) {
                    audioFocusRequest = null
                }
            }
        }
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

    private fun buildAudioFocusRequest(): AudioFocusRequest {
        val playbackAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        return AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(playbackAttributes)
            .setAcceptsDelayedFocusGain(true)
            .setOnAudioFocusChangeListener { }
            .build()
    }

    fun stop() {
        isRunning.set(false)
        startupJob?.cancel()
        startupJob = null
        val detached: RecognitionResources
        val modelToClose: Model?
        val focusToAbandon: AudioFocusRequest?
        synchronized(voskLock) {
            unpackInFlight = false
            detached = detachRecognitionLocked()
            modelToClose = model
            model = null
            focusToAbandon = audioFocusRequest
            audioFocusRequest = null
        }
        synchronized(resourceCloseLock) {
            runCatching { detached.service?.stop() }
            runCatching { detached.service?.shutdown() }
            runCatching { detached.recognizer?.close() }
            runCatching { modelToClose?.close() }
        }
        focusToAbandon?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
    }
}
