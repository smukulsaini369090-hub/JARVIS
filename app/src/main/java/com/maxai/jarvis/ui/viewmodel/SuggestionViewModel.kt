package com.maxai.jarvis.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxai.jarvis.data.remote.GeminiInvalidApiKeyException
import com.maxai.jarvis.data.remote.GeminiQuotaExceededException
import com.maxai.jarvis.data.remote.GeminiRestClient
import com.maxai.jarvis.data.remote.OpenAiCompatibleClient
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
class SuggestionViewModel private constructor(
    private val keyManager: GeminiKeyManager,
    private val geminiClient: GeminiRestClient,
    private val openAiClient: OpenAiCompatibleClient,
    private val isNetworkAvailable: () -> Boolean
) : ViewModel() {

    @Inject
    constructor(
        keyManager: GeminiKeyManager,
        geminiClient: GeminiRestClient,
        openAiClient: OpenAiCompatibleClient
    ) : this(keyManager, geminiClient, openAiClient, isNetworkAvailable = { true })

    constructor(
        keyManager: GeminiKeyManager,
        geminiClient: GeminiRestClient
    ) : this(keyManager, geminiClient, OpenAiCompatibleClient.shared, isNetworkAvailable = { true })

    constructor(keyManager: GeminiKeyManager) : this(
        keyManager,
        GeminiRestClient.shared,
        OpenAiCompatibleClient.shared,
        isNetworkAvailable = { true }
    )

    internal constructor(
        keyManager: GeminiKeyManager,
        geminiClient: GeminiRestClient,
        openAiClient: OpenAiCompatibleClient,
        isNetworkAvailable: () -> Boolean,
        @Suppress("UNUSED_PARAMETER") testMarker: Boolean
    ) : this(keyManager, geminiClient, openAiClient, isNetworkAvailable)

    private val _uiState = MutableStateFlow<SuggestionUiState>(SuggestionUiState.Idle)
    val uiState = _uiState.asStateFlow()

    fun submitSuggestion(content: String) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return

        viewModelScope.launch {
            _uiState.value = SuggestionUiState.Submitting

            if (!isNetworkAvailable()) {
                _uiState.value = SuggestionUiState.Error(
                    "You're offline. Reconnect to the internet or send feedback directly via email."
                )
                return@launch
            }

            val (geminiKeys, fallbackCfg) = withContext(Dispatchers.IO) {
                val keys = runCatching { keyManager.getAllApiKeys() }.getOrDefault(emptyList())
                val fallback = runCatching { keyManager.getFallbackProviderConfig() }.getOrNull()
                    ?.takeIf { !keyManager.isFallbackCoolingDown(it) }
                keys to fallback
            }
            if (geminiKeys.isEmpty() && fallbackCfg == null) {
                _uiState.value = SuggestionUiState.Error(
                    "Set up your Gemini API key or backup provider in AI Model & API Setup, or send directly via email."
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
                var rawText: String? = null
                if (geminiKeys.isNotEmpty()) {
                    try {
                        val result = withTimeout(if (fallbackCfg != null) 9_000L else 15_000L) {
                            geminiClient.generateContentResilient(
                                apiKeys = geminiKeys,
                                prompt = prompt,
                                keyManager = keyManager,
                                allowInlineQuotaWait = (fallbackCfg == null),
                                hasExternalFallback = (fallbackCfg != null)
                            )
                        }
                        rawText = result.text
                    } catch (t: TimeoutCancellationException) {
                        firstFailure = t
                        Timber.w(t, "Suggestion moderation timed out on Gemini")
                    } catch (c: CancellationException) {
                        throw c
                    } catch (k: GeminiInvalidApiKeyException) {
                        invalidKey = true
                        firstFailure = k
                    } catch (q: GeminiQuotaExceededException) {
                        quotaHit = true
                        firstFailure = q
                    } catch (e: Exception) {
                        firstFailure = e
                        Timber.w(e, "Suggestion moderation failed on Gemini")
                    }
                }

                if (rawText.isNullOrBlank() && fallbackCfg != null) {
                    try {
                        rawText = withTimeout(6_000L) {
                            openAiClient.generateChatCompletion(
                                config = fallbackCfg,
                                systemInstruction = "Respond strictly with SAFE or BLOCKED.",
                                userPrompt = prompt,
                                keyManager = keyManager
                            ).text
                        }
                    } catch (c: CancellationException) {
                        throw c
                    } catch (e: Exception) {
                        if (firstFailure == null) firstFailure = e
                        Timber.w(e, "Suggestion moderation fallback failed")
                    }
                }

                rawText?.takeIf { it.isNotBlank() }?.let { parseModerationVerdict(it) }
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
                        SuggestionUiState.Error("Unable to reach AI safety check right now. Check connection or API keys.")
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
