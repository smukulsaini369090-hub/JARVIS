package com.maxai.jarvis.data.repository

import android.content.Context
import com.google.firebase.appcheck.FirebaseAppCheck
import com.maxai.jarvis.data.model.NotificationCategory
import com.maxai.jarvis.data.remote.FallbackProviderException
import com.maxai.jarvis.data.remote.GeminiContentTurn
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
    private val clockMs: () -> Long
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
        clockMs = System::currentTimeMillis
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
        clockMs = System::currentTimeMillis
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
        @Suppress("UNUSED_PARAMETER") testMarker: Boolean
    ) : this(
        context = context,
        keyManager = keyManager,
        knowledgeDao = knowledgeDao,
        preferenceManager = preferenceManager,
        contextManager = contextManager,
        promptRegistry = promptRegistry,
        geminiClient = geminiClient,
        openAiClient = openAiClient,
        clockMs = clockMs
    )

    suspend fun saveKnowledge(category: String, content: String) {
        knowledgeDao.insertKnowledge(com.maxai.jarvis.data.model.Knowledge(category = category, content = content))
    }

    suspend fun parseCommand(command: String, history: String, entityContext: String): AiAction? {
        val cloudKeys = resolveGeminiKeys()
        val action = if (cloudKeys.isNotEmpty()) {
            MessageParser.parseWithCloud(
                context = context,
                command = command,
                apiKey = cloudKeys.first(),
                preferenceManager = preferenceManager,
                history = history,
                entityContext = entityContext,
                keyManager = keyManager,
                promptRegistry = promptRegistry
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
        val cloudKey = resolveGeminiKeys().firstOrNull()
        if (!cloudKey.isNullOrBlank()) {
            MessageParser.generateStreamWithGemini(
                apiKey = cloudKey,
                prompt = "You are MAX AI / JARVIS, an advanced AI Assistant. Answer concisely and conversationally for voice output: $command",
                keyManager = keyManager,
                onChunkReceived = onChunkReceived
            )
        }
    }

    /**
     * Streams conversational Markdown responses with token budgeting (`<= 400` memory tokens,
     * `<= 350` turn tokens), multi-key 429 rotation, `MAX_TOKENS` auto-continue, secondary
     * free-tier OpenAI-compatible fallback (`PiiMaskingEngine` sanitized), and offline fallback.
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

        val deadlineAtMs = clockMs() + GeminiRestClient.DEFAULT_TOTAL_DEADLINE_MS
        val geminiKeys = resolveGeminiKeys()
        val fallbackProvider = runCatching { keyManager.getFallbackProviderConfig() }.getOrNull()

        if (geminiKeys.isEmpty() && fallbackProvider == null) {
            if (tryEmitOfflineChatFallback(trimmed, summaryHint = "None") { emit(it) }) {
                return@flow
            }
            emit(
                ChatStreamEvent.Error(
                    message = "No AI API key configured and no offline chat model is downloaded. Open Cloud Key setup to add a Gemini key or free backup provider.",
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
        var activeModelName = runCatching { keyManager.getWorkingModel() }.getOrNull()
            ?: GeminiKeyManager.GEMINI_MODEL_PIPELINE.first()
        var lastCloudError: Throwable? = null
        var streamedFromCloud = false

        if (geminiKeys.isNotEmpty()) {
            val buffer = StringBuilder()
            try {
                val remainingMs = (deadlineAtMs - clockMs()).coerceAtLeast(1_000L)
                geminiClient.streamGenerateContentResilientFlow(
                    apiKeys = geminiKeys,
                    prompt = trimmed,
                    keyManager = keyManager,
                    systemInstruction = systemInstruction,
                    turns = geminiTurns,
                    totalDeadlineMs = remainingMs
                ).collect { event ->
                    when (event) {
                        is GeminiStreamEvent.Started -> {
                            activeModelName = event.modelName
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

        // Secondary free-tier OpenAI-compatible provider fallback (strictly PII-masked)
        val remainingAfterGeminiMs = deadlineAtMs - clockMs()
        if (fallbackProvider != null && remainingAfterGeminiMs > 1_200L) {
            val fallbackBuffer = StringBuilder()
            try {
                openAiClient.streamChatCompletion(
                    config = fallbackProvider,
                    systemInstruction = systemInstruction,
                    historyTurns = budgeted.turnsForRepository,
                    userPrompt = trimmed,
                    deadlineMs = remainingAfterGeminiMs
                ).collect { event ->
                    when (event) {
                        is GeminiStreamEvent.Started -> {
                            activeModelName = event.modelName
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
            } catch (e: FallbackProviderException) {
                Timber.w(e, "Secondary provider fallback failed: ${e.message}")
                if (lastCloudError == null) lastCloudError = e
            } catch (e: Exception) {
                Timber.w(e, "Secondary provider unexpected error: ${e.message}")
                if (lastCloudError == null) lastCloudError = e
            }
        }

        // Final tier: offline rule / downloaded local LLM fallback when cloud failed pre-token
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
        val offlineAction = runCatching {
            MessageParser.parseAsync(context, trimmedPrompt, history = summaryHint)
        }.getOrNull() ?: return false
        val reply = offlineAction.response?.takeIf { offlineAction.type == "CHAT" && it.isNotBlank() }
            ?: return false
        emitEvent(ChatStreamEvent.Started("on-device"))
        emitEvent(ChatStreamEvent.Chunk(reply))
        emitEvent(ChatStreamEvent.Completed(reply, "on-device"))
        return true
    }

    private fun resolveGeminiKeys(): List<String> {
        val pool = runCatching { keyManager.getAllApiKeys(clockMs()) }.getOrNull().orEmpty()
        val legacySingle = runCatching { keyManager.getApiKey() }.getOrNull()
        return (pool + listOfNotNull(legacySingle))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    suspend fun analyzeShoppingContext(screenDescription: String): Pair<String, String>? {
        val cloudKey = resolveGeminiKeys().firstOrNull() ?: return null
        return MessageParser.analyzeShopping(screenDescription, cloudKey, keyManager)
    }

    suspend fun classifyNotification(appName: String, title: String, content: String): NotificationCategory {
        val cloudKey = resolveGeminiKeys().firstOrNull() ?: return NotificationCategory.UNCERTAIN
        return MessageParser.classifyNotification(appName, title, content, cloudKey, keyManager)
    }

    fun forceUnload() {
        MessageParser.forceUnload()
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
