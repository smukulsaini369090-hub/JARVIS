package com.maxai.jarvis.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.InvalidAPIKeyException
import com.google.ai.client.generativeai.type.QuotaExceededException
import com.maxai.jarvis.data.security.GeminiKeyManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import timber.log.Timber
import javax.inject.Inject

internal enum class ModerationDecision {
    SAFE,
    BLOCKED
}

internal fun parseModerationVerdict(rawResponse: String?): ModerationDecision {
    val normalized = rawResponse?.trim()?.uppercase() ?: return ModerationDecision.BLOCKED
    if (normalized.contains("BLOCKED")) return ModerationDecision.BLOCKED
    if (normalized == "SAFE" || normalized.startsWith("SAFE")) return ModerationDecision.SAFE
    return ModerationDecision.BLOCKED
}

@HiltViewModel
class SuggestionViewModel @Inject constructor(
    private val keyManager: GeminiKeyManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow<SuggestionUiState>(SuggestionUiState.Idle)
    val uiState = _uiState.asStateFlow()

    fun submitSuggestion(content: String) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return

        viewModelScope.launch {
            _uiState.value = SuggestionUiState.Submitting

            val apiKey = withContext(Dispatchers.IO) { keyManager.getApiKey() }
            if (apiKey.isNullOrBlank()) {
                _uiState.value = SuggestionUiState.Error(
                    "Set up your Gemini API key first in AI Model & API Setup, or send directly via email."
                )
                return@launch
            }

            val prompt = """
                You are a content safety check for MAX AI Assistant feature feedback.
                User feedback: "$trimmed"

                Respond strictly with "SAFE" if it is polite product feedback or a feature request.
                Respond strictly with "BLOCKED" if it contains explicit sexual content, hate speech, or illegal instructions.
            """.trimIndent()

            var quotaHit = false
            var invalidKey = false
            var firstFailure: Throwable? = null
            val verdict = withContext(Dispatchers.IO) {
                for (modelName in keyManager.getOrderedModelPipeline()) {
                    try {
                        val raw = withTimeout(12_000L) {
                            GenerativeModel(modelName = modelName, apiKey = apiKey)
                                .generateContent(prompt)
                                .text
                        }
                        keyManager.saveWorkingModel(modelName)
                        return@withContext parseModerationVerdict(raw)
                    } catch (t: TimeoutCancellationException) {
                        if (firstFailure == null) firstFailure = t
                        Timber.w(t, "Suggestion moderation timed out on $modelName")
                    } catch (c: CancellationException) {
                        throw c
                    } catch (k: InvalidAPIKeyException) {
                        invalidKey = true
                        if (firstFailure == null) firstFailure = k
                        break
                    } catch (q: QuotaExceededException) {
                        quotaHit = true
                        if (firstFailure == null) firstFailure = q
                    } catch (e: Exception) {
                        if (firstFailure == null) firstFailure = e
                        Timber.w(e, "Suggestion moderation fallback from $modelName")
                    }
                }
                null
            }

            _uiState.value = when (verdict) {
                ModerationDecision.SAFE -> SuggestionUiState.Success(trimmed)
                ModerationDecision.BLOCKED -> SuggestionUiState.Blocked
                null -> when {
                    invalidKey -> SuggestionUiState.Error(
                        "Invalid Gemini API key. Verify your key in AI Model & API Setup."
                    )
                    quotaHit -> SuggestionUiState.Error("Gemini quota exceeded. Try again shortly.")
                    else -> {
                        Timber.e(firstFailure, "Suggestion moderation pipeline failed")
                        SuggestionUiState.Error("Unable to reach Gemini safety check right now. Check connection or API key.")
                    }
                }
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
    data class Success(val approvedSuggestion: String = "") : SuggestionUiState()
    object Blocked : SuggestionUiState()
    data class Error(val message: String) : SuggestionUiState()
}
