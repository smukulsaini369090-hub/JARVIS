package com.maxai.jarvis.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.firebase.appcheck.FirebaseAppCheck
import com.maxai.jarvis.data.model.NotificationCategory
import com.maxai.jarvis.data.remote.FallbackProviderException
import com.maxai.jarvis.data.remote.GeminiContentTurn
import com.maxai.jarvis.data.remote.GeminiGenerationResult
import com.maxai.jarvis.data.remote.GeminiInvalidApiKeyException
import com.maxai.jarvis.data.remote.GeminiModelUnavailableException
import com.maxai.jarvis.data.remote.GeminiQuotaExceededException
import com.maxai.jarvis.data.remote.GeminiRestClient
import com.maxai.jarvis.data.remote.GeminiStreamEvent
import com.maxai.jarvis.data.remote.OpenAiCompatibleClient
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.util.AiAction
import com.maxai.jarvis.util.ContextManager
import com.maxai.jarvis.util.ConversationBudgeter
import com.maxai.jarvis.util.MemoryManager
import com.maxai.jarvis.util.MessageParser
import com.maxai.jarvis.util.PiiMaskingEngine
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.PromptVersion
import com.maxai.jarvis.util.SystemPromptRegistry
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Discrete token/lifecycle events emitted while streaming conversational responses in chat.
 */
sealed interface ChatStreamEvent {
    data class Started(val modelName: String) : ChatStreamEvent
    data class Chunk(val text: String) : ChatStreamEvent
    data class Completed(val fullText: String, val modelName: String) : ChatStreamEvent
    data class Error(val message: String, val recoverable: Boolean = true) : ChatStreamEvent
}

@Singleton
class AiRepository private constructor(
    private val context: Context,
    private val keyManager: GeminiKeyManager,
    private val knowledgeDao: com.maxai.jarvis.data.db.KnowledgeDao,
    private val preferenceManager: PreferenceManager,
    private val contextManager: ContextManager,
    private val promptRegistry: SystemPromptRegistry,
    private val geminiClient: GeminiRestClient,
    private val openAiClient: OpenAiCompatibleClient,
    private val clockMs: () -> Long,
    private val isNetworkAvailable: () -> Boolean
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        keyManager: GeminiKeyManager,
        knowledgeDao: com.maxai.jarvis.data.db.KnowledgeDao,
        preferenceManager: PreferenceManager,
        contextManager: ContextManager,
        promptRegistry: SystemPromptRegistry,
        geminiClient: GeminiRestClient,
        openAiClient: OpenAiCompatibleClient
    ) : this(
        context = context,
        keyManager = keyManager,
        knowledgeDao = knowledgeDao,
        preferenceManager = preferenceManager,
        contextManager = contextManager,
        promptRegistry = promptRegistry,
        geminiClient = geminiClient,
        openAiClient = openAiClient,
        clockMs = System::currentTimeMillis,
        isNetworkAvailable = { checkDeviceNetworkAvailable(context) }
    )

    constructor(
        context: Context,
        keyManager: GeminiKeyManager,
        knowledgeDao: com.maxai.jarvis.data.db.KnowledgeDao,
        preferenceManager: PreferenceManager,
        contextManager: ContextManager,
        promptRegistry: SystemPromptRegistry
    ) : this(
        context = context,
        keyManager = keyManager,
        knowledgeDao = knowledgeDao,
        preferenceManager = preferenceManager,
        contextManager = contextManager,
        promptRegistry = promptRegistry,
        geminiClient = GeminiRestClient.shared,
        openAiClient = OpenAiCompatibleClient.shared,
        clockMs = System::currentTimeMillis,
        isNetworkAvailable = { checkDeviceNetworkAvailable(context) }
    )

    internal constructor(
        context: Context,
        keyManager: GeminiKeyManager,
        knowledgeDao: com.maxai.jarvis.data.db.KnowledgeDao,
        preferenceManager: PreferenceManager,
        contextManager: ContextManager,
        promptRegistry: SystemPromptRegistry,
        geminiClient: GeminiRestClient,
        openAiClient: OpenAiCompatibleClient,
        clockMs: () -> Long,
        @Suppress("UNUSED_PARAMETER") testMarker: Boolean,
        isNetworkAvailable: () -> Boolean = { true }
    ) : this(
        context = context,
        keyManager = keyManager,
        knowledgeDao = knowledgeDao,
        preferenceManager = preferenceManager,
        contextManager = contextManager,
        promptRegistry = promptRegistry,
        geminiClient = geminiClient,
        openAiClient = openAiClient,
        clockMs = clockMs,
        isNetworkAvailable = isNetworkAvailable
    )

    suspend fun saveKnowledge(category: String, content: String) {
        knowledgeDao.insertKnowledge(com.maxai.jarvis.data.model.Knowledge(category = category, content = content))
    }

    suspend fun parseCommand(command: String, history: String, entityContext: String): AiAction? {
        val cloudKeys = resolveGeminiKeys()
        val fallbackProvider = runCatching { keyManager.getFallbackProviderConfig() }.getOrNull()
        val hasAnyCloud = cloudKeys.isNotEmpty() || fallbackProvider != null
        val action = if (hasAnyCloud && isNetworkAvailable()) {
            MessageParser.parseWithCloud(
                context = context,
                command = command,
                apiKey = cloudKeys.firstOrNull().orEmpty(),
                preferenceManager = preferenceManager,
                history = history,
                entityContext = entityContext,
                keyManager = keyManager,
                promptRegistry = promptRegistry,
                geminiClient = geminiClient,
                openAiClient = openAiClient,
                isNetworkAvailable = isNetworkAvailable
            )
        } else {
            MessageParser.parseAsync(context, command, history, entityContext)
        }
        if (action != null) {
            contextManager.recordTurn(command, action)
        }
        return action
    }

    suspend fun streamChat(command: String, onChunkReceived: (String) -> Unit) {
        streamChatFlow(
            prompt = command,
            conversationHistory = emptyList()
        ).collect { event ->
            if (event is ChatStreamEvent.Chunk && event.text.isNotBlank()) {
                onChunkReceived(event.text)
            }
        }
    }

    /**
     * Non-streaming resilient text completion across Tier 1/2 Gemini keys and Tier 3 PII-masked
     * OpenAI-compatible fallback with instant offline short-circuiting.
     */
    suspend fun generateTextResilient(
        prompt: String,
        systemInstruction: String = "",
        maxOutputTokens: Int? = null,
        totalDeadlineMs: Long = GeminiRestClient.DEFAULT_TOTAL_DEADLINE_MS
    ): GeminiGenerationResult {
        if (!isNetworkAvailable()) {
            throw java.io.IOException("Device is offline.")
        }
        val deadlineAtMs = clockMs() + totalDeadlineMs.coerceAtLeast(1_500L)
        val geminiKeys = resolveGeminiKeys()
        val fallbackProvider = runCatching { keyManager.getFallbackProviderConfig() }.getOrNull()
            ?.takeIf { !keyManager.isFallbackCoolingDown(it, clockMs()) }
        val hasExternalFallback = fallbackProvider != null
        var lastError: Throwable? = null

        if (geminiKeys.isNotEmpty()) {
            val geminiBudget = if (hasExternalFallback) {
                (deadlineAtMs - clockMs() - TIER3_RESERVED_DEADLINE_MS).coerceAtLeast(3_000L)
            } else {
                (deadlineAtMs - clockMs()).coerceAtLeast(1_000L)
            }
            try {
                return geminiClient.generateContentResilient(
                    apiKeys = geminiKeys,
                    prompt = prompt,
                    keyManager = keyManager,
                    systemInstruction = systemInstruction.takeIf { it.isNotBlank() },
                    maxOutputTokens = maxOutputTokens,
                    totalDeadlineMs = geminiBudget,
                    allowInlineQuotaWait = !hasExternalFallback,
                    hasExternalFallback = hasExternalFallback
                )
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                lastError = e
            }
        }

        if (fallbackProvider != null) {
            return openAiClient.generateChatCompletion(
                config = fallbackProvider,
                systemInstruction = systemInstruction,
                historyTurns = emptyList(),
                userPrompt = prompt,
                maxTokens = maxOutputTokens,
                keyManager = keyManager
            )
        }

        throw (lastError ?: GeminiInvalidApiKeyException("No AI API key configured."))
    }

    /**
     * Streams conversational Markdown responses with `< 50 ms` offline short-circuit,
     * token budgeting (`<= 400` memory tokens, `<= 350` turn tokens), multi-key 429/401 rotation,
     * reserved Tier 3 budget, secondary OpenAI-compatible fallback (`PiiMaskingEngine` sanitized
     * SSE + plain JSON), and clean Tier 4 on-device local model fallback with exact provenance.
     */
    fun streamChatFlow(
        prompt: String,
        conversationHistory: List<Pair<String, String>> = emptyList()
    ): Flow<ChatStreamEvent> = flow {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) {
            emit(ChatStreamEvent.Error("Enter a message to send.", recoverable = false))
            return@flow
        }

        // Fast Airplane Mode / Offline short-circuit (< 50 ms) — never stall on DNS/cloud timeouts.
        if (!isNetworkAvailable()) {
            if (tryEmitOfflineChatFallback(trimmed, summaryHint = "None") { emit(it) }) {
                return@flow
            }
            emit(
                ChatStreamEvent.Error(
                    message = OFFLINE_NO_LOCAL_MODEL_MESSAGE,
                    recoverable = true
                )
            )
            return@flow
        }

        val now = clockMs()
        val deadlineAtMs = now + GeminiRestClient.DEFAULT_TOTAL_DEADLINE_MS
        val geminiKeys = resolveGeminiKeys()
        val rawFallbackProvider = runCatching { keyManager.getFallbackProviderConfig() }.getOrNull()
        val fallbackCoolingDown = rawFallbackProvider != null &&
            runCatching { keyManager.isFallbackCoolingDown(rawFallbackProvider, now) }.getOrDefault(false)
        val activeFallback = rawFallbackProvider?.takeIf { !fallbackCoolingDown }
        val hasLocalModel = runCatching { MessageParser.hasReadyLocalModel(context) }.getOrDefault(false)

        if (geminiKeys.isEmpty() && rawFallbackProvider == null) {
            if (tryEmitOfflineChatFallback(trimmed, summaryHint = "None") { emit(it) }) {
                return@flow
            }
            emit(
                ChatStreamEvent.Error(
                    message = "No AI API key configured and no offline chat model is downloaded. Open Cloud Key setup to add a Gemini key, free backup provider, or download SmolLM 135M.",
                    recoverable = true
                )
            )
            return@flow
        }

        // Acquire App Check best-effort so non-Firebase debug/test environments stay functional.
        runCatching {
            FirebaseAppCheck.getInstance().getAppCheckToken(false).await()
        }.onFailure { e ->
            if (e is CancellationException) throw e
            Timber.d("Chat stream proceeding without App Check token: ${e.message}")
        }

        val isJarvis = runCatching { preferenceManager.isJarvisVoiceEnabled.first() }.getOrDefault(false)
        val rawMemory = runCatching { MemoryManager.getAllFactsSummary(context) }.getOrDefault("None")
        val cappedMemory = ConversationBudgeter.capMemorySummary(rawMemory)
        val activePromptVersion = runCatching { promptRegistry.activeVersion.value }
            .getOrNull() ?: PromptVersion.VERSION_A_VERBOSE
        val concise = activePromptVersion == PromptVersion.VERSION_B_CONCISE

        val incomingRollingSummary = conversationHistory
            .firstOrNull { it.first.equals(ConversationBudgeter.ROLLING_SUMMARY_ROLE, ignoreCase = true) }
            ?.second
            ?.trim()
            .orEmpty()
        val rawTurnsOnly = conversationHistory
            .filter { !it.first.equals(ConversationBudgeter.ROLLING_SUMMARY_ROLE, ignoreCase = true) }

        val budgeted = ConversationBudgeter.budgetConversation(
            allTurns = rawTurnsOnly,
            priorSummary = incomingRollingSummary,
            priorCompactedCount = 0,
            concise = concise
        )
        val systemInstruction = buildSystemInstruction(
            memorySummary = cappedMemory,
            rollingSummary = budgeted.rollingSummary,
            isJarvisPersona = isJarvis,
            promptVersion = activePromptVersion
        )
        val geminiTurns = budgeted.recentTurns.map { (role, text) ->
            val modelRole = if (role.equals("user", ignoreCase = true)) "user" else "model"
            GeminiContentTurn(role = modelRole, text = text)
        }
        val legacyFullPrompt = buildConversationalPrompt(
            userMessage = trimmed,
            conversationHistory = budgeted.turnsForRepository,
            memorySummary = cappedMemory,
            isJarvisPersona = isJarvis,
            promptVersion = activePromptVersion
        )

        val startedAt = clockMs()
        var lastCloudError: Throwable? = null
        var streamedFromCloud = false
        val hasExternalFallback = activeFallback != null || hasLocalModel

        if (geminiKeys.isNotEmpty()) {
            val buffer = StringBuilder()
            try {
                val totalRemaining = (deadlineAtMs - clockMs()).coerceAtLeast(1_000L)
                // Reserve dedicated budget so Tier 1/2 Gemini can never starve Tier 3 fallback.
                val geminiDeadlineMs = if (activeFallback != null) {
                    (totalRemaining - TIER3_RESERVED_DEADLINE_MS).coerceAtLeast(3_000L)
                } else {
                    totalRemaining
                }
                geminiClient.streamGenerateContentResilientFlow(
                    apiKeys = geminiKeys,
                    prompt = trimmed,
                    keyManager = keyManager,
                    systemInstruction = systemInstruction,
                    turns = geminiTurns,
                    totalDeadlineMs = geminiDeadlineMs,
                    allowInlineQuotaWait = !hasExternalFallback,
                    hasExternalFallback = hasExternalFallback
                ).collect { event ->
                    when (event) {
                        is GeminiStreamEvent.Started -> {
                            emit(ChatStreamEvent.Started(event.modelName))
                        }
                        is GeminiStreamEvent.Chunk -> {
                            buffer.append(event.text)
                            emit(ChatStreamEvent.Chunk(event.text))
                        }
                        is GeminiStreamEvent.Completed -> {
                            streamedFromCloud = true
                            val latencyMs = (clockMs() - startedAt).coerceAtLeast(1L)
                            runCatching {
                                promptRegistry.updateMetrics(latencyMs = latencyMs, promptLength = legacyFullPrompt.length)
                            }
                            emit(ChatStreamEvent.Completed(event.fullText, event.modelName))
                        }
                    }
                }
                if (streamedFromCloud || buffer.isNotEmpty()) return@flow
            } catch (c: CancellationException) {
                throw c
            } catch (e: GeminiRestClient.StreamAwareException) {
                val root = e.original
                lastCloudError = root
                if (e.hadEmittedOutput) {
                    val interruptionMsg = when (root) {
                        is GeminiInvalidApiKeyException -> "Response interrupted: Gemini API key was rejected."
                        is GeminiQuotaExceededException -> "Response interrupted due to API quota limits. Tap Retry to continue."
                        else -> "Response interrupted while streaming. Tap Retry to try again."
                    }
                    emit(ChatStreamEvent.Error(message = interruptionMsg, recoverable = true))
                    return@flow
                }
            } catch (e: Exception) {
                lastCloudError = e
                Timber.w(e, "Gemini multi-key stream pipeline failed; checking fallbacks")
            }
        }

        // Tier 3: Secondary free-tier OpenAI-compatible provider fallback (strictly PII-masked)
        val remainingAfterGeminiMs = (deadlineAtMs - clockMs()).coerceAtLeast(MIN_TIER3_ATTEMPT_MS)
        if (activeFallback != null) {
            val fallbackBuffer = StringBuilder()
            try {
                openAiClient.streamChatCompletion(
                    config = activeFallback,
                    systemInstruction = systemInstruction,
                    historyTurns = budgeted.turnsForRepository,
                    userPrompt = trimmed,
                    deadlineMs = remainingAfterGeminiMs,
                    keyManager = keyManager
                ).collect { event ->
                    when (event) {
                        is GeminiStreamEvent.Started -> {
                            emit(ChatStreamEvent.Started(event.modelName))
                        }
                        is GeminiStreamEvent.Chunk -> {
                            fallbackBuffer.append(event.text)
                            emit(ChatStreamEvent.Chunk(event.text))
                        }
                        is GeminiStreamEvent.Completed -> {
                            streamedFromCloud = true
                            val latencyMs = (clockMs() - startedAt).coerceAtLeast(1L)
                            runCatching {
                                promptRegistry.updateMetrics(latencyMs = latencyMs, promptLength = legacyFullPrompt.length)
                            }
                            emit(ChatStreamEvent.Completed(event.fullText, event.modelName))
                        }
                    }
                }
                if (streamedFromCloud || fallbackBuffer.isNotEmpty()) return@flow
            } catch (c: CancellationException) {
                throw c
            } catch (e: GeminiRestClient.StreamAwareException) {
                lastCloudError = e.original
                if (e.hadEmittedOutput) {
                    emit(ChatStreamEvent.Error(message = "Response interrupted from backup provider. Tap Retry to try again.", recoverable = true))
                    return@flow
                }
            } catch (e: FallbackProviderException) {
                Timber.w(e, "Secondary provider fallback failed: ${PiiMaskingEngine.sanitizeDiagnostics(e.message)}")
                lastCloudError = e
            } catch (e: Exception) {
                Timber.w(e, "Secondary provider unexpected error: ${PiiMaskingEngine.sanitizeDiagnostics(e.message)}")
                if (lastCloudError == null) lastCloudError = e
            }
        } else if (rawFallbackProvider != null && fallbackCoolingDown && lastCloudError == null) {
            lastCloudError = FallbackProviderException("Secondary backup provider is cooling down after a recent error.")
        }

        // Tier 4: On-device local model fallback when all cloud tiers fail pre-token
        val offlineSummaryHint = budgeted.rollingSummary.ifBlank { "None" }
        if (tryEmitOfflineChatFallback(trimmed, summaryHint = offlineSummaryHint) { emit(it) }) {
            return@flow
        }

        emit(ChatStreamEvent.Error(message = mapStreamFailureToMessage(lastCloudError), recoverable = true))
    }.flowOn(Dispatchers.IO)

    private suspend fun tryEmitOfflineChatFallback(
        trimmedPrompt: String,
        summaryHint: String,
        emitEvent: suspend (ChatStreamEvent) -> Unit
    ): Boolean {
        val localReply = runCatching {
            MessageParser.generateLocalChatReply(context, trimmedPrompt, historySummary = summaryHint)
        }.onFailure { if (it is CancellationException) throw it }
            .getOrNull() ?: return false
        if (localReply.text.isBlank()) return false
        val modelBadge = "local/${localReply.modelId}"
        emitEvent(ChatStreamEvent.Started(modelBadge))
        emitEvent(ChatStreamEvent.Chunk(localReply.text))
        emitEvent(ChatStreamEvent.Completed(localReply.text, modelBadge))
        return true
    }

    private fun resolveGeminiKeys(): List<String> =
        runCatching { keyManager.getAllApiKeys(clockMs()) }.getOrNull().orEmpty()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    suspend fun analyzeShoppingContext(screenDescription: String): Pair<String, String>? {
        if (!isNetworkAvailable()) return null
        val cloudKey = resolveGeminiKeys().firstOrNull() ?: return null
        return MessageParser.analyzeShopping(screenDescription, cloudKey, keyManager)
    }

    suspend fun classifyNotification(appName: String, title: String, content: String): NotificationCategory {
        if (!isNetworkAvailable()) return NotificationCategory.UNCERTAIN
        val cloudKey = resolveGeminiKeys().firstOrNull() ?: return NotificationCategory.UNCERTAIN
        return MessageParser.classifyNotification(appName, title, content, cloudKey, keyManager)
    }

    fun forceUnload() {
        MessageParser.forceUnload()
    }

    companion object {
        internal const val TIER3_RESERVED_DEADLINE_MS = 6_000L
        private const val MIN_TIER3_ATTEMPT_MS = 4_000L
        internal const val OFFLINE_NO_LOCAL_MODEL_MESSAGE =
            "You're offline and no local AI model is ready. Reconnect to the internet or download SmolLM 135M in AI Model Setup."

        internal fun checkDeviceNetworkAvailable(context: Context): Boolean {
            return runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    ?: return true
                val activeNetwork = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }.getOrDefault(true)
        }
    }
}

internal fun mapStreamFailureToMessage(error: Throwable?): String = when (error) {
    is GeminiQuotaExceededException ->
        "All configured Gemini keys & models hit quota limits right now. Add a backup Gemini key or free Groq/Cerebras fallback in AI Model Setup, or retry shortly."
    is GeminiInvalidApiKeyException ->
        "Gemini API key was rejected. Verify your key in Cloud Key setup."
    is GeminiModelUnavailableException ->
        "No compatible Gemini model is active for this key right now. Re-verify your key in Cloud Key setup."
    is FallbackProviderException ->
        "Primary and backup AI providers could not complete the request (${error.message}). Check keys or retry."
    is java.io.IOException ->
        "Network connection unavailable. Check your internet connection or download the optional local model in Settings."
    else -> "Unable to reach AI providers right now. Check your connection or backup keys and retry."
}

internal fun buildSystemInstruction(
    memorySummary: String,
    rollingSummary: String,
    isJarvisPersona: Boolean,
    promptVersion: PromptVersion = PromptVersion.VERSION_A_VERBOSE
): String {
    val concise = promptVersion == PromptVersion.VERSION_B_CONCISE
    val persona = when {
        concise && isJarvisPersona ->
            "MAX AI (JARVIS): concise, polite British tone. Reply in clean Markdown with tagged code fences."
        concise ->
            "MAX AI: concise technical Android assistant. Reply in clean Markdown with tagged code fences."
        isJarvisPersona ->
            "You are MAX AI (JARVIS persona), a crisp, polite, deeply capable Android assistant. Respond concisely in clean Markdown, using fenced code blocks with language tags for code."
        else ->
            "You are MAX AI, a helpful, concise, technical Android assistant. Format structured answers in clean Markdown and use fenced code blocks with language tags for code."
    }
    val cappedMemory = ConversationBudgeter.capMemorySummary(memorySummary)
    val cappedSummary = ConversationBudgeter.capToTokenBudget(
        rollingSummary,
        ConversationBudgeter.MAX_ROLLING_SUMMARY_TOKENS,
        keepHeadAndTail = false
    )
    return buildString {
        append(persona)
        if (cappedMemory.isNotBlank() && cappedMemory != "None") {
            append("\n\nMemory:\n")
            append(cappedMemory)
        }
        if (cappedSummary.isNotBlank()) {
            append("\n\nSession summary:\n")
            append(cappedSummary)
        }
    }
}

/**
 * Pure helper constructing the conversational Markdown prompt with strict token budgets on memory
 * (`<= 400` tokens) and individual turns (`<= 350` tokens).
 */
internal fun buildConversationalPrompt(
    userMessage: String,
    conversationHistory: List<Pair<String, String>>,
    memorySummary: String,
    isJarvisPersona: Boolean,
    promptVersion: PromptVersion = PromptVersion.VERSION_A_VERBOSE
): String {
    val concise = promptVersion == PromptVersion.VERSION_B_CONCISE
    val persona = when {
        concise && isJarvisPersona ->
            "MAX AI (JARVIS): concise, polite British tone. Reply in clean Markdown with tagged code fences."
        concise ->
            "MAX AI: concise technical Android assistant. Reply in clean Markdown with tagged code fences."
        isJarvisPersona ->
            "You are MAX AI (JARVIS persona), a crisp, polite, deeply capable Android assistant. Respond concisely in clean Markdown, using fenced code blocks with language tags for code."
        else ->
            "You are MAX AI, a helpful, concise, technical Android assistant. Format structured answers in clean Markdown and use fenced code blocks with language tags for code."
    }

    val cappedMemory = ConversationBudgeter.capMemorySummary(memorySummary)
    val rollingSummary = conversationHistory
        .firstOrNull { it.first.equals(ConversationBudgeter.ROLLING_SUMMARY_ROLE, ignoreCase = true) }
        ?.second
        ?.let {
            ConversationBudgeter.capToTokenBudget(
                it,
                ConversationBudgeter.MAX_ROLLING_SUMMARY_TOKENS,
                keepHeadAndTail = false
            )
        }
        .orEmpty()

    val historyWindow = if (concise) ConversationBudgeter.CONCISE_VERBATIM_TURNS else 8
    val cleanTurns = conversationHistory.filter {
        !it.first.equals(ConversationBudgeter.ROLLING_SUMMARY_ROLE, ignoreCase = true)
    }
    val historyBlock = if (cleanTurns.isEmpty()) {
        "None"
    } else {
        cleanTurns.takeLast(historyWindow).joinToString("\n") { (role, text) ->
            val label = if (role.equals("user", ignoreCase = true)) "User" else "Assistant"
            val cappedTurn = ConversationBudgeter.capTurnContent(text)
            "$label: $cappedTurn"
        }
    }

    return buildString {
        appendLine(persona)
        if (cappedMemory.isNotBlank() && cappedMemory != "None") {
            appendLine()
            appendLine(if (concise) "Memory:" else "Known preferences/memory:")
            appendLine(cappedMemory)
        }
        if (rollingSummary.isNotBlank()) {
            appendLine()
            appendLine("Session summary:")
            appendLine(rollingSummary)
        }
        if (historyBlock != "None") {
            appendLine()
            appendLine(if (concise) "Recent:" else "Recent conversation:")
            appendLine(historyBlock)
        }
        appendLine()
        appendLine(if (concise) "Query:" else "User message:")
        append(userMessage)
    }
}
