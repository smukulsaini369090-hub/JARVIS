package com.maxai.jarvis.data.repository

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.maxai.jarvis.service.MaxWakeWordService
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.ServiceUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@Singleton
class SpeechRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferenceManager: PreferenceManager
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var isCurrentlyListening = false
    
    private val repositoryScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var watchdogJob: Job? = null
    
    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking = _isSpeaking.asStateFlow()

    private val _recognitionResults = MutableStateFlow<String?>(null)
    val recognitionResults = _recognitionResults.asStateFlow()

    private val _partialResults = MutableStateFlow<String?>(null)
    val partialResults = _partialResults.asStateFlow()

    private val _recognitionError = MutableStateFlow<Int?>(null)
    val recognitionError = _recognitionError.asStateFlow()

    private val _rms = MutableStateFlow(0f)
    val rms = _rms.asStateFlow()

    private val _isMicActive = MutableStateFlow(false)
    val isMicActive = _isMicActive.asStateFlow()

    private val _ttsStatusNotice = MutableStateFlow<String?>(null)
    val ttsStatusNotice = _ttsStatusNotice.asStateFlow()

    private var isTtsReady = false
    private val micMutex = Mutex()
    private val micGeneration = AtomicLong(0L)
    @Volatile
    private var activeMicGeneration: Long = 0L

    init {
        // Lazy TTS: avoid blocking cold startup by deferring TextToSpeech binding until first speak().
        observeSettings()
    }

    private fun observeSettings() {
        repositoryScope.launch {
            preferenceManager.isJarvisVoiceEnabled.collect { enabled ->
                if (enabled) applyJarvisTuning()
                else resetToDefaultTuning()
            }
        }
    }

    private fun initializeTts() {
        tts?.shutdown()
        tts = TextToSpeech(context, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isTtsReady = true
            
            repositoryScope.launch {
                val isJarvis = preferenceManager.isJarvisVoiceEnabled.first()
                if (isJarvis) applyJarvisTuning()
                else resetToDefaultTuning()
            }

            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { 
                    _isSpeaking.value = true 
                    Timber.d("TTS started: $utteranceId")
                }
                override fun onDone(utteranceId: String?) { 
                    _isSpeaking.value = false 
                    Timber.d("TTS done: $utteranceId")
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false 
                    Timber.e("TTS error: $utteranceId")
                }
                override fun onError(utteranceId: String?, errorCode: Int) {
                    _isSpeaking.value = false
                    Timber.e("TTS error ($errorCode): $utteranceId")
                }
            })
        } else {
            isTtsReady = false
            Timber.e("TTS Initialization failed")
        }
    }

    fun speak(text: String, queueMode: Int = TextToSpeech.QUEUE_FLUSH) {
        if (text.isBlank()) return
        _isSpeaking.value = true
        _ttsStatusNotice.value = null

        repositoryScope.launch {
            withContext(Dispatchers.Main) {
                if (tts == null) {
                    _ttsStatusNotice.value = "Starting voice engine..."
                    initializeTts()
                }
            }

            // Wait up to 3 seconds for TTS to be ready if it's currently initializing
            var retry = 0
            while (!isTtsReady && retry < 30) {
                delay(100.milliseconds)
                retry++
            }

            if (!isTtsReady) {
                Timber.e("SpeechRepository: TTS not ready after waiting, re-initializing")
                _ttsStatusNotice.value = "Voice engine is still starting — reply shown in text."
                _isSpeaking.value = false
                withContext(Dispatchers.Main) { initializeTts() }
                return@launch
            }
            _ttsStatusNotice.value = null

            withContext(Dispatchers.Main) {
                val result = tts?.speak(text, queueMode, null, "MaxAiTTS_${System.currentTimeMillis()}")
                if (result == TextToSpeech.ERROR) {
                    Timber.e("TTS speak call failed, potentially service disconnected")
                    isTtsReady = false
                    _isSpeaking.value = false
                    initializeTts()
                }
            }
        }
    }

    /**
     * Suspends until TTS playback finishes speaking, guaranteeing that VoiceAssistantController
     * stays in Executing state and does not jump back to Listening prematurely.
     */
    suspend fun speakAndWait(text: String, queueMode: Int = TextToSpeech.QUEUE_FLUSH) {
        if (text.isBlank()) return
        speak(text, queueMode)
        
        // Wait up to 1 second for TTS to start
        var startWait = 0
        while (!_isSpeaking.value && startWait < 10) {
            delay(100.milliseconds)
            startWait++
        }
        
        // Wait until TTS completes speaking (or max timeout 30s)
        var maxWait = 0
        while (_isSpeaking.value && maxWait < 300) {
            delay(100.milliseconds)
            maxWait++
        }
    }

    fun stopSpeaking() {
        tts?.stop()
        _isSpeaking.value = false
    }

    fun setSpeechRate(rate: Float) {
        tts?.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
        Timber.d("Speech rate set to: $rate")
    }

    private fun applyJarvisTuning() {
        tts?.let { engine ->
            engine.setLanguage(Locale.UK) // Sophisticated British accent
            engine.setPitch(0.85f) // Slightly lower pitch for that calm, deep Jarvis vibe
            engine.setSpeechRate(1.05f) // Just a bit faster for intelligent responsiveness
            
            // Try to find a high-quality Male voice
            val voice = engine.voices?.find { 
                it.name.lowercase().contains("male") || it.name.lowercase().contains("en-gb-x-gbd-local")
            } ?: engine.voices?.find { it.locale == Locale.UK }
            
            voice?.let { engine.voice = it }
            Timber.i("SpeechRepository: Jarvis Voice Tuning applied.")
        }
    }

    private fun resetToDefaultTuning() {
        tts?.let { engine ->
            val locale = if (Locale.getDefault().language == "hi") {
                Locale.forLanguageTag("hi-IN")
            } else {
                Locale.forLanguageTag("en-IN")
            }
            engine.setLanguage(locale)
            engine.setPitch(1.0f)
            engine.setSpeechRate(1.0f)
            Timber.i("SpeechRepository: Default Voice Tuning restored.")
        }
    }

    private fun getOrInitializeRecognizer(): SpeechRecognizer? {
        if (speechRecognizer != null) return speechRecognizer
        
        try {
            // Use default recognizer - more stable on OEM devices like Realme
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
            
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    Timber.d("SpeechRecognizer: onReadyForSpeech")
                    stopWatchdog()
                    _isMicActive.value = true
                    _rms.value = 0f
                    broadcastMicState(true)
                }
                
                override fun onBeginningOfSpeech() {
                    Timber.d("SpeechRecognizer: onBeginningOfSpeech")
                }
                
                override fun onRmsChanged(rmsdB: Float) {
                    _rms.value = rmsdB
                }
                
                override fun onBufferReceived(buffer: ByteArray?) {}
                
                override fun onEndOfSpeech() {
                    Timber.d("SpeechRecognizer: onEndOfSpeech")
                    _isMicActive.value = false
                }
                
                override fun onError(error: Int) {
                    if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        Timber.d("SpeechRecognizer Timeout/No-Match (Expected)")
                    } else {
                        Timber.e("SpeechRecognizer Error: $error")
                    }
                    val needsDestroy = error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                        error == SpeechRecognizer.ERROR_CLIENT ||
                        error == SpeechRecognizer.ERROR_SERVER ||
                        error == 10 // TOO_MANY_REQUESTS
                    resetState(emitMicReleased = !needsDestroy)
                    _recognitionError.value = error

                    if (needsDestroy) {
                        Timber.w("Critical SpeechRecognizer error ($error), destroying instance...")
                        repositoryScope.launch(Dispatchers.Main) {
                            micMutex.withLock {
                                destroyRecognizer()
                                broadcastMicState(false)
                            }
                        }
                    }
                }
                
                override fun onResults(results: Bundle?) {
                    Timber.d("SpeechRecognizer: onResults")
                    val data = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val result = data?.firstOrNull()
                    resetState()
                    _partialResults.value = null
                    _recognitionResults.value = result
                }
                
                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = extractPartialTranscript(partialResults)
                    if (partial != null) {
                        _partialResults.value = partial
                    }
                }
                
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        } catch (e: Exception) {
            Timber.e(e, "SpeechRepository: Failed to create SpeechRecognizer")
            resetState()
        }
        return speechRecognizer
    }

    suspend fun startListening() = withContext(Dispatchers.Main) {
        micMutex.withLock {
            if (isCurrentlyListening) {
                Timber.d("SpeechRepository: Already listening, ignoring request.")
                return@withLock
            }

            // 1. Availability Checks
            if (context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                _recognitionError.value = SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                return@withLock
            }

            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _recognitionError.value = 999
                return@withLock
            }

            // PRE-EMPTIVE MIC RELEASE BROADCAST: Signal Vosk/WakeWordService to yield mic before Android SpeechRecognizer starts
            activeMicGeneration = micGeneration.incrementAndGet()
            broadcastMicState(true)

            val recognizer = getOrInitializeRecognizer()
            if (recognizer == null) {
                broadcastMicState(false)
                _recognitionError.value = SpeechRecognizer.ERROR_CLIENT
                return@withLock
            }

            isCurrentlyListening = true
            _recognitionResults.value = null
            _partialResults.value = null
            _recognitionError.value = null

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES, arrayListOf("en-IN", "hi-IN"))
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }

            startWatchdog()

            try {
                recognizer.startListening(intent)
                Timber.d("SpeechRepository: startListening() called successfully")
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                Timber.e(e, "SpeechRepository: Runtime error in startListening")
                resetState(emitMicReleased = false)
                destroyRecognizer()
                broadcastMicState(false)
                _recognitionError.value = SpeechRecognizer.ERROR_CLIENT
            }
        }
    }

    private fun startWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = repositoryScope.launch {
            delay(5.seconds)
            micMutex.withLock {
                if (isCurrentlyListening && !_isMicActive.value) {
                    Timber.w("SpeechRepository: Watchdog triggered - Recognizer timed out during initialization")
                    resetState(emitMicReleased = false)
                    destroyRecognizer()
                    broadcastMicState(false)
                    _recognitionError.value = SpeechRecognizer.ERROR_NETWORK_TIMEOUT
                }
            }
        }
    }

    private fun stopWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = null
    }

    private fun resetState(emitMicReleased: Boolean = true) {
        stopWatchdog()
        isCurrentlyListening = false
        _isMicActive.value = false
        _rms.value = 0f
        _partialResults.value = null
        _recognitionError.value = null
        if (emitMicReleased) {
            broadcastMicState(false)
        }
    }

    private fun destroyRecognizer() {
        try {
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Timber.e(e, "Error destroying SpeechRecognizer")
        } finally {
            speechRecognizer = null
        }
    }

    fun cancelListening() {
        repositoryScope.launch(Dispatchers.Main) {
            micMutex.withLock {
                runCatching { speechRecognizer?.cancel() }
                resetState(emitMicReleased = true)
            }
        }
    }

    fun sendMicHeartbeat() {
        val intent = Intent(MaxWakeWordService.ACTION_MIC_HEARTBEAT).apply {
            setPackage(context.packageName)
            putExtra(MaxWakeWordService.EXTRA_SESSION_GENERATION, activeMicGeneration)
        }
        context.sendBroadcast(intent, ServiceUtils.INTERNAL_COMMAND_PERMISSION)
    }

    private fun broadcastMicState(isOccupied: Boolean) {
        val action = if (isOccupied) "com.maxai.jarvis.MIC_OCCUPIED" else "com.maxai.jarvis.MIC_RELEASED"
        val intent = Intent(action).apply {
            setPackage(context.packageName)
            putExtra(MaxWakeWordService.EXTRA_SESSION_GENERATION, activeMicGeneration)
        }
        context.sendBroadcast(intent, ServiceUtils.INTERNAL_COMMAND_PERMISSION)
    }

    fun shutdown() {
        repositoryScope.launch(Dispatchers.Main) {
            tts?.shutdown()
            destroyRecognizer()
            repositoryScope.cancel()
        }
    }

    companion object {
        internal fun extractPartialTranscript(partialResults: Bundle?): String? {
            if (partialResults == null) return null
            val stable = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            val unstable = partialResults.getStringArrayList("android.speech.extra.UNSTABLE_TEXT")?.firstOrNull()
            return combinePartialSegments(stable, unstable)
        }

        internal fun combinePartialSegments(stableSegment: String?, unstableSegment: String?): String? {
            val stable = stableSegment?.trim().orEmpty()
            val unstable = unstableSegment?.trim().orEmpty()
            return when {
                stable.isEmpty() -> unstable.ifEmpty { null }
                unstable.isEmpty() -> stable
                stable.equals(unstable, ignoreCase = true) || stable.endsWith(unstable, ignoreCase = true) -> stable
                else -> "$stable $unstable"
            }
        }
    }
}
