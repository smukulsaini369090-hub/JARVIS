package com.maxai.jarvis.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.ai.client.generativeai.GenerativeModel
import com.maxai.jarvis.data.security.GeminiKeyManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class SuggestionViewModel @Inject constructor(
    private val keyManager: GeminiKeyManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow<SuggestionUiState>(SuggestionUiState.Idle)
    val uiState = _uiState.asStateFlow()

    fun submitSuggestion(content: String) {
        if (content.isBlank()) return

        viewModelScope.launch {
            _uiState.value = SuggestionUiState.Submitting
            
            val apiKey = keyManager.getApiKey()
            if (apiKey.isNullOrBlank()) {
                _uiState.value = SuggestionUiState.Error("Sir, please set up your Gemini API Key in settings first.")
                return@launch
            }

            try {
                val model = GenerativeModel(modelName = "gemini-1.5-flash", apiKey = apiKey)
                
                val prompt = """
                    You are a content moderator for an AI Assistant app named MAX AI. 
                    User has submitted a feature suggestion or feedback: "$content"
                    
                    TASK: Check if this content contains:
                    1. Nudity or sexual content.
                    2. Hate speech or severe offensive words.
                    3. Illegal activities.
                    
                    RULES:
                    - If the content is inappropriate, respond ONLY with "BLOCKED".
                    - If the content is a genuine feature request or polite feedback, respond ONLY with "SAFE".
                    - Be strict about sexual content.
                    
                    RESPONSE:
                """.trimIndent()

                val response = model.generateContent(prompt).text?.trim() ?: "BLOCKED"
                
                if (response == "SAFE") {
                    // Here you would normally send to your backend (Firebase/API)
                    Timber.i("USER SUGGESTION ACCEPTED: $content")
                    _uiState.value = SuggestionUiState.Success
                } else {
                    Timber.w("USER SUGGESTION BLOCKED: $content")
                    _uiState.value = SuggestionUiState.Blocked
                }
            } catch (_: com.google.ai.client.generativeai.type.QuotaExceededException) {
                _uiState.value = SuggestionUiState.Error("AI Quota exceeded. Please try again in a minute.")
            } catch (e: Exception) {
                Timber.e(e, "Moderation Error")
                _uiState.value = SuggestionUiState.Error("Communication error with MAX AI Brain. Try again.")
            }
        }
    }

    fun resetState() {
        _uiState.value = SuggestionUiState.Idle
    }
}

sealed class SuggestionUiState {
    object Idle : SuggestionUiState()
    object Submitting : SuggestionUiState()
    object Success : SuggestionUiState()
    object Blocked : SuggestionUiState()
    data class Error(val message: String) : SuggestionUiState()
}
