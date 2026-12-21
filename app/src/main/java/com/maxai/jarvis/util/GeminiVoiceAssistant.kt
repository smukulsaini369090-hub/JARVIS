package com.maxai.jarvis.util

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import com.maxai.jarvis.data.remote.GeminiRestClient
import com.maxai.jarvis.data.remote.OpenAiCompatibleClient
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.data.security.GeminiKeyManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GeminiVoiceAssistant @Inject constructor(
    @ApplicationContext private val context: Context,
    private val keyManager: GeminiKeyManager,
    private val geminiClient: GeminiRestClient,
    private val openAiClient: OpenAiCompatibleClient
) : RecognitionListener {

    constructor(context: Context, keyManager: GeminiKeyManager) : this(
        context,
        keyManager,
        GeminiRestClient.shared,
        OpenAiCompatibleClient.shared
    )

    constructor(
        context: Context,
        keyManager: GeminiKeyManager,
        geminiClient: GeminiRestClient
    ) : this(context, keyManager, geminiClient, OpenAiCompatibleClient.shared)

    // Disabled redundant SpeechRecognizer to avoid microphone conflicts
    // private var speechRecognizer: SpeechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
    private var tts: TextToSpeech? = null
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    
    private val _isListening = MutableStateFlow(false)
    val isListening = _isListening.asStateFlow()

    private val _response = MutableStateFlow("")
    val response = _response.asStateFlow()

    init {
        // speechRecognizer.setRecognitionListener(this)
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
            }
        }
    }

    fun startListening() {
        /*
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
        }
        speechRecognizer.startListening(intent)
        */
        _isListening.value = true
    }

    internal suspend fun resolveVoiceReply(
        prompt: String,
        isNetworkAvailable: () -> Boolean = { AiRepository.checkDeviceNetworkAvailable(context) }
    ): Pair<String, String>? = withContext(Dispatchers.IO) {
        if (isNetworkAvailable()) {
            val geminiKeys = runCatching { keyManager.getAllApiKeys() }.getOrDefault(emptyList())
            val fallbackCfg = runCatching { keyManager.getFallbackProviderConfig() }.getOrNull()
                ?.takeIf { !keyManager.isFallbackCoolingDown(it) }
            val hasLocal = runCatching { MessageParser.hasReadyLocalModel(context) }.getOrDefault(false)
            val hasExternalFallback = fallbackCfg != null || hasLocal

            if (geminiKeys.isNotEmpty()) {
                val gemResult = try {
                    geminiClient.generateContentResilient(
                        apiKeys = geminiKeys,
                        prompt = prompt,
                        keyManager = keyManager,
                        allowInlineQuotaWait = !hasExternalFallback,
                        hasExternalFallback = hasExternalFallback
                    )
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    Timber.w("GeminiVoiceAssistant: Gemini pool failed: ${PiiMaskingEngine.sanitizeDiagnostics(e.message)}")
                    null
                }
                if (gemResult != null && gemResult.text.isNotBlank()) {
                    return@withContext gemResult.text to gemResult.modelName
                }
            }

            if (fallbackCfg != null) {
                val fallbackResult = try {
                    openAiClient.generateChatCompletion(
                        config = fallbackCfg,
                        systemInstruction = "You are MAX AI, a concise voice assistant. Answer clearly in plain text.",
                        userPrompt = prompt,
                        keyManager = keyManager
                    )
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    Timber.w("GeminiVoiceAssistant: Secondary provider failed: ${PiiMaskingEngine.sanitizeDiagnostics(e.message)}")
                    null
                }
                if (fallbackResult != null && fallbackResult.text.isNotBlank()) {
                    return@withContext fallbackResult.text to fallbackResult.modelName
                }
            }
        }

        val localReply = runCatching { MessageParser.generateLocalChatReply(context, prompt) }
            .onFailure { if (it is CancellationException) throw it }
            .getOrNull()
        if (localReply != null && localReply.text.isNotBlank()) {
            return@withContext localReply.text to "local/${localReply.modelId}"
        }
        null
    }

    private suspend fun processWithGemini(prompt: String) = withContext(Dispatchers.IO) {
        val online = AiRepository.checkDeviceNetworkAvailable(context)
        val resolved = resolveVoiceReply(prompt) { online }
        val textResponse = resolved?.first

        if (!textResponse.isNullOrBlank()) {
            _response.value = textResponse
            withContext(Dispatchers.Main) {
                speak(textResponse)
            }
        } else {
            val errorMsg = if (!online) {
                "You're offline and no local AI model is ready."
            } else {
                "Unable to reach AI providers right now. Check your API keys or connection."
            }
            withContext(Dispatchers.Main) {
                speak(errorMsg)
            }
        }
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, null)
    }

    fun cleanup() {
        // speechRecognizer.destroy()
        tts?.shutdown()
        serviceScope.cancel()
    }

    // RecognitionListener Implementations
    override fun onResults(results: Bundle?) {
        _isListening.value = false
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        matches?.firstOrNull()?.let { prompt ->
            serviceScope.launch {
                processWithGemini(prompt)
            }
        }
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() { _isListening.value = false }
    override fun onError(error: Int) { _isListening.value = false }
    override fun onPartialResults(partialResults: Bundle?) {}
    override fun onEvent(eventType: Int, params: Bundle?) {}
}
