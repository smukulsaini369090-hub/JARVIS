package com.maxai.jarvis.util

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import com.google.ai.client.generativeai.GenerativeModel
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
    private val keyManager: GeminiKeyManager
) : RecognitionListener {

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

    private suspend fun processWithGemini(prompt: String) = withContext(Dispatchers.IO) {
        val apiKey = keyManager.getApiKey() ?: return@withContext
        val models = keyManager.getOrderedModelPipeline()
        var textResponse: String? = null
        
        for (modelName in models) {
            try {
                val model = GenerativeModel(modelName = modelName, apiKey = apiKey)
                val result = model.generateContent(prompt)
                textResponse = result.text
                if (!textResponse.isNullOrBlank()) {
                    keyManager.saveWorkingModel(modelName)
                    break
                }
            } catch (e: Exception) {
                Timber.w("GeminiVoiceAssistant: Model '$modelName' failed: ${e.message}")
            }
        }
        
        if (!textResponse.isNullOrBlank()) {
            _response.value = textResponse
            withContext(Dispatchers.Main) {
                speak(textResponse)
            }
        } else {
            withContext(Dispatchers.Main) {
                speak("Error connecting to Cloud AI. Please check your API key.")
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
