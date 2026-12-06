package com.maxai.jarvis.data.repository

import android.content.Context
import com.google.firebase.appcheck.FirebaseAppCheck
import com.maxai.jarvis.data.model.NotificationCategory
import com.maxai.jarvis.data.remote.GeminiInvalidApiKeyException
import com.maxai.jarvis.data.remote.GeminiModelUnavailableException
import com.maxai.jarvis.data.remote.GeminiQuotaExceededException
import com.maxai.jarvis.data.remote.GeminiRestClient
import com.maxai.jarvis.data.remote.GeminiStreamEvent
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.util.AiAction
import com.maxai.jarvis.util.ContextManager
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
class AiRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val keyManager: GeminiKeyManager,
    private val knowledgeDao: com.maxai.jarvis.data.db.KnowledgeDao,
    private val preferenceManager: PreferenceManager,
    private val contextManager: ContextManager,
    private val promptRegistry: SystemPromptRegistry,
    private val geminiClient: GeminiRestClient
) {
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
        geminiClient = GeminiRestClient.shared
    )
    suspend fun saveKnowledge(category: String, content: String) {
        knowledgeDao.insertKnowledge(com.maxai.jarvis.data.model.Knowledge(category = category, content = content))
    }

    suspend fun parseCommand(command: String, history: String, entityContext: String): AiAction? {
        val cloudKey = keyManager.getApiKey()
        val action = if (!cloudKey.isNullOrBlank()) {
            MessageParser.parseWithCloud(context, command, cloudKey, preferenceManager, history, entityContext, keyManager, promptRegistry)
        } else {
            MessageParser.parseAsync(context, command, history, entityContext)
        }
        if (action != null) {
            contextManager.recordTurn(command, action)
        }
        return action
    }

    suspend fun streamChat(command: String, onChunkReceived: (String) -> Unit) {
        val cloudKey = keyManager.getApiKey()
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
     * Streams conversational Markdown responses over [GeminiKeyManager.getOrderedModelPipeline],
     * propagating cancellation immediately, falling back cleanly when offline or without a key,
     * and emitting structured [ChatStreamEvent] progress/error states.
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

        val cloudKey = runCatching { keyManager.getApiKey() }.getOrNull()
        if (cloudKey.isNullOrBlank()) {
            val offlineAction = runCatching { MessageParser.parseAsync(context, trimmed) }.getOrNull()
            val offlineChatResponse = offlineAction?.response?.takeIf { offlineAction.type == "CHAT" && it.isNotBlank() }
            if (offlineChatResponse != null) {
                emit(ChatStreamEvent.Started("on-device"))
                emit(ChatStreamEvent.Chunk(offlineChatResponse))
                emit(ChatStreamEvent.Completed(offlineChatResponse, "on-device"))
            } else {
                emit(
                    ChatStreamEvent.Error(
                        message = "No Gemini API key configured. Open Cloud Key setup to connect Gemini streaming.",
                        recoverable = true
                    )
                )
            }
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
        val memorySummary = runCatching { MemoryManager.getAllFactsSummary(context) }.getOrDefault("None")
        val activePromptVersion = runCatching { promptRegistry.activeVersion.value }
            .getOrNull() ?: PromptVersion.VERSION_A_VERBOSE
        val fullPrompt = buildConversationalPrompt(
            userMessage = trimmed,
            conversationHistory = conversationHistory,
            memorySummary = memorySummary,
            isJarvisPersona = isJarvis,
            promptVersion = activePromptVersion
        )

        val startedAt = System.currentTimeMillis()
        var emittedStart = false
        var activeModelName = keyManager.getWorkingModel()
        val buffer = StringBuilder()

        try {
            geminiClient.streamGenerateContentFlow(
                apiKey = cloudKey,
                prompt = fullPrompt,
                keyManager = keyManager
            ).collect { event ->
                when (event) {
                    is GeminiStreamEvent.Started -> {
                        emittedStart = true
                        activeModelName = event.modelName
                        emit(ChatStreamEvent.Started(event.modelName))
                    }
                    is GeminiStreamEvent.Chunk -> {
                        buffer.append(event.text)
                        emit(ChatStreamEvent.Chunk(event.text))
                    }
                    is GeminiStreamEvent.Completed -> {
                        val latencyMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                        runCatching {
                            promptRegistry.updateMetrics(latencyMs = latencyMs, promptLength = fullPrompt.length)
                        }
                        emit(ChatStreamEvent.Completed(event.fullText, event.modelName))
                    }
                }
            }
            if (buffer.isNotEmpty()) return@flow
        } catch (e: CancellationException) {
            throw e
        } catch (e: GeminiRestClient.StreamAwareException) {
            val root = e.original
            if (root is GeminiInvalidApiKeyException) {
                Timber.e(root, "Gemini API key rejected on $activeModelName")
                emit(
                    ChatStreamEvent.Error(
                        message = if (e.hadEmittedOutput) {
                            "Response interrupted: Gemini API key was rejected."
                        } else {
                            "Gemini API key was rejected. Verify your key in Cloud Key setup."
                        },
                        recoverable = true
                    )
                )
                return@flow
            }
            if (e.hadEmittedOutput) {
                emit(
                    ChatStreamEvent.Error(
                        message = if (root is GeminiQuotaExceededException) {
                            "Response interrupted due to API quota limits. Tap Retry to continue."
                        } else {
                            "Response interrupted while streaming. Tap Retry to try again."
                        },
                        recoverable = true
                    )
                )
                return@flow
            }
            emit(ChatStreamEvent.Error(message = mapStreamFailureToMessage(root), recoverable = true))
            return@flow
        } catch (e: GeminiInvalidApiKeyException) {
            Timber.e(e, "Gemini API key rejected")
            emit(
                ChatStreamEvent.Error(
                    message = "Gemini API key was rejected. Verify your key in Cloud Key setup.",
                    recoverable = true
                )
            )
            return@flow
        } catch (e: Exception) {
            Timber.w(e, "Gemini streaming pipeline failed")
            emit(ChatStreamEvent.Error(message = mapStreamFailureToMessage(e), recoverable = true))
            return@flow
        }

        emit(ChatStreamEvent.Error(message = mapStreamFailureToMessage(null), recoverable = true))
    }.flowOn(Dispatchers.IO)

    suspend fun analyzeShoppingContext(screenDescription: String): Pair<String, String>? {
        val cloudKey = keyManager.getApiKey() ?: return null
        return MessageParser.analyzeShopping(screenDescription, cloudKey, keyManager)
    }

    suspend fun classifyNotification(appName: String, title: String, content: String): NotificationCategory {
        val cloudKey = keyManager.getApiKey() ?: return NotificationCategory.UNCERTAIN
        return MessageParser.classifyNotification(appName, title, content, cloudKey, keyManager)
    }

    fun forceUnload() {
        MessageParser.forceUnload()
    }
}

internal fun mapStreamFailureToMessage(error: Throwable?): String = when {
    error is GeminiQuotaExceededException ->
        "All Gemini models hit quota limits right now. Wait a moment and retry."
    error is GeminiInvalidApiKeyException ->
        "Gemini API key was rejected. Verify your key in Cloud Key setup."
    error is GeminiModelUnavailableException ->
        "No compatible Gemini model is active for this key right now. Re-verify your key in Cloud Key setup."
    error is java.io.IOException ->
        "Network connection unavailable. Check your internet connection and retry."
    else -> "Unable to reach Gemini right now. Check your connection and retry."
}

/**
 * Pure helper constructing the conversational Markdown prompt from recent turns and user memory.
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

    val historyWindow = if (concise) 4 else 8
    val historyBlock = if (conversationHistory.isEmpty()) {
        "None"
    } else {
        conversationHistory.takeLast(historyWindow).joinToString("\n") { (role, text) ->
            val label = if (role.equals("user", ignoreCase = true)) "User" else "Assistant"
            "$label: $text"
        }
    }

    return buildString {
        appendLine(persona)
        if (memorySummary.isNotBlank() && memorySummary != "None") {
            appendLine()
            appendLine(if (concise) "Memory:" else "Known preferences/memory:")
            appendLine(memorySummary)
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
