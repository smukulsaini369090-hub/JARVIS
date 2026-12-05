package com.maxai.jarvis.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxai.jarvis.data.db.ChatDao
import com.maxai.jarvis.data.model.ChatMessageEntity
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.data.repository.ChatStreamEvent
import com.maxai.jarvis.data.repository.SystemRepository
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.overlay.MaxAiStatus
import com.maxai.jarvis.service.MaxWakeWordService
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.ServiceUtils
import com.maxai.jarvis.util.VoiceAssistantController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/**
 * High-level live assistant stage displayed in the ChatScreen top bar and input status.
 */
enum class AssistantStage(val label: String) {
    READY("Ready"),
    LISTENING("Listening"),
    PROCESSING("Processing"),
    STREAMING("Responding"),
    ERROR("Needs attention")
}

enum class ChatRole {
    USER,
    ASSISTANT,
    ERROR;

    companion object {
        fun fromStorage(raw: String): ChatRole = when (raw.lowercase()) {
            "user" -> USER
            "error" -> ERROR
            else -> ASSISTANT
        }
    }
}

@Immutable
data class ChatMessageItem(
    val stableKey: String,
    val role: ChatRole,
    val content: String,
    val timestamp: Long,
    val modelUsed: String? = null,
    val isStreaming: Boolean = false,
    val isError: Boolean = false
)

@Immutable
data class StarterPrompt(
    val title: String,
    val prompt: String
)

@Immutable
data class JarvisReadiness(
    val hasOverlayPermission: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val hasMicrophonePermission: Boolean = false,
    val isWakeWordRunning: Boolean = false,
    val isWakeWordEnabled: Boolean = false,
    val hasGeminiKey: Boolean = false
)

@Immutable
data class ChatUiState(
    val sessionId: String = "",
    val messages: List<ChatMessageItem> = emptyList(),
    val isGenerating: Boolean = false,
    val stage: AssistantStage = AssistantStage.READY,
    val voiceStatus: MaxAiStatus = MaxAiStatus.Idle,
    val isSystemEdgeGlowShowing: Boolean = false,
    val readiness: JarvisReadiness = JarvisReadiness(),
    val starterPrompts: List<StarterPrompt> = DEFAULT_STARTER_PROMPTS
)

internal data class RetryPlan(
    val prompt: String,
    val historyBeforePrompt: List<Pair<String, String>>,
    val keysToRemove: List<String>,
    val anchorTimestamp: Long,
    val nextMessageTimestamp: Long? = null
)

val DEFAULT_STARTER_PROMPTS = listOf(
    StarterPrompt(
        title = "Explain structured concurrency",
        prompt = "Give a concise Kotlin example showing structured concurrency with viewModelScope and Job cancellation."
    ),
    StarterPrompt(
        title = "Summarize Jarvis capabilities",
        prompt = "List the offline wake-word, accessibility automation, and privacy guardrails available in MAX AI."
    ),
    StarterPrompt(
        title = "Draft a focus checklist",
        prompt = "Create a crisp 5-step morning engineering checklist in Markdown."
    )
)

/**
 * ViewModel managing persistent Room v6 chat sessions, cancellation-safe token streaming,
 * zero-flicker stable message identity across optimistic-to-persisted handoff, and live voice/service state.
 */
@HiltViewModel
class ChatViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val chatDao: ChatDao,
    private val aiRepository: AiRepository,
    private val systemRepository: SystemRepository,
    private val geminiKeyManager: GeminiKeyManager,
    private val preferenceManager: PreferenceManager,
    private val voiceAssistantController: VoiceAssistantController
) : ViewModel() {

    private val _sessionId = MutableStateFlow(UUID.randomUUID().toString())
    private val _pendingMessages = MutableStateFlow<Map<String, ChatMessageItem>>(emptyMap())
    private val _isGenerating = MutableStateFlow(false)
    private val _readiness = MutableStateFlow(JarvisReadiness())

    private var activeStreamJob: Job? = null
    private var activeStreamingKey: String? = null
    private var lastAssignedTimestamp = 0L

    @Volatile
    private var hasSessionLock = false

    @Volatile
    private var isWakeStopPending = false

    @OptIn(ExperimentalCoroutinesApi::class)
    private val persistedMessagesFlow = _sessionId.flatMapLatest { sessionId ->
        chatDao.observeMessagesForSession(sessionId).onEach { persisted ->
            val persistedKeys = persisted.asSequence().map { it.stableKey }.toHashSet()
            // Evict only settled non-streaming messages once Room has already emitted that stableKey.
            _pendingMessages.update { currentPending ->
                if (currentPending.isEmpty()) {
                    currentPending
                } else {
                    currentPending.filterValues { item ->
                        item.isStreaming || item.stableKey !in persistedKeys
                    }
                }
            }
        }
    }

    private val liveVoiceMetaFlow = combine(
        voiceAssistantController.status,
        voiceAssistantController.isSystemEdgeGlowActive
    ) { voiceStatus, systemEdgeGlow ->
        voiceStatus to systemEdgeGlow
    }

    val uiState: StateFlow<ChatUiState> = combine(
        _sessionId,
        persistedMessagesFlow,
        _pendingMessages,
        _isGenerating,
        liveVoiceMetaFlow,
        _readiness
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val sessionId = values[0] as String
        @Suppress("UNCHECKED_CAST")
        val persisted = values[1] as List<ChatMessageEntity>
        @Suppress("UNCHECKED_CAST")
        val pending = values[2] as Map<String, ChatMessageItem>
        val generating = values[3] as Boolean
        @Suppress("UNCHECKED_CAST")
        val voiceMeta = values[4] as Pair<MaxAiStatus, Boolean>
        val readiness = values[5] as JarvisReadiness

        val voiceStatus = voiceMeta.first
        val systemEdgeGlow = voiceMeta.second

        val merged = mergeChatMessages(persisted, pending)
        val stage = resolveAssistantStage(generating, voiceStatus)

        ChatUiState(
            sessionId = sessionId,
            messages = merged,
            isGenerating = generating,
            stage = stage,
            voiceStatus = voiceStatus,
            isSystemEdgeGlowShowing = systemEdgeGlow,
            readiness = readiness
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ChatUiState(sessionId = _sessionId.value)
    )

    init {
        MaxWakeWordService.isRunning
            .drop(1)
            .onEach { running ->
                if (!running) {
                    isWakeStopPending = false
                }
                val resolved = if (isWakeStopPending) false else running
                _readiness.update { it.copy(isWakeWordRunning = resolved) }
            }
            .launchIn(viewModelScope)

        viewModelScope.launch {
            val existingSessionId = runCatching { chatDao.getLatestSessionId() }.getOrNull()
            if (!hasSessionLock &&
                !existingSessionId.isNullOrBlank() &&
                _pendingMessages.value.isEmpty() &&
                !_isGenerating.value
            ) {
                _sessionId.value = existingSessionId
            }
            refreshReadiness()
        }
    }

    @Synchronized
    private fun nextTimestamp(minFloor: Long = 0L): Long {
        val candidate = maxOf(System.currentTimeMillis(), minFloor)
        val next = if (candidate > lastAssignedTimestamp) candidate else lastAssignedTimestamp + 1L
        lastAssignedTimestamp = next
        return next
    }

    /**
     * Sends [rawText] to the active session, creating optimistic USER and streaming ASSISTANT items
     * whose [ChatMessageItem.stableKey] values carry straight into Room persistence without key swaps.
     */
    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return

        hasSessionLock = true
        if (_isGenerating.value) {
            stopGeneration()
        }

        val sessionId = _sessionId.value
        val userTimestamp = nextTimestamp()
        val assistantTimestamp = nextTimestamp(minFloor = userTimestamp + 1L)
        val userKey = UUID.randomUUID().toString()
        val assistantKey = UUID.randomUUID().toString()

        val historySnapshot = uiState.value.messages
            .filter { !it.isError && it.content.isNotBlank() }
            .map { it.role.name to it.content }

        val userItem = ChatMessageItem(
            stableKey = userKey,
            role = ChatRole.USER,
            content = text,
            timestamp = userTimestamp,
            isStreaming = false,
            isError = false
        )
        val assistantItem = ChatMessageItem(
            stableKey = assistantKey,
            role = ChatRole.ASSISTANT,
            content = "",
            timestamp = assistantTimestamp,
            isStreaming = true,
            isError = false
        )

        _pendingMessages.update { it + (userKey to userItem) + (assistantKey to assistantItem) }
        _isGenerating.value = true
        activeStreamingKey = assistantKey

        activeStreamJob = viewModelScope.launch {
            persistMessage(sessionId = sessionId, item = userItem)
            streamAssistantResponse(
                sessionId = sessionId,
                prompt = text,
                historySnapshot = historySnapshot,
                assistantKey = assistantKey,
                assistantTimestamp = assistantTimestamp
            )
        }
    }

    /**
     * Cancels in-flight token streaming cleanly and persists any partial text received so far.
     */
    fun stopGeneration() {
        val streamKey = activeStreamingKey
        activeStreamJob?.cancel()
        activeStreamJob = null
        activeStreamingKey = null
        _isGenerating.value = false

        if (streamKey != null) {
            val current = _pendingMessages.value[streamKey]
            if (current != null && current.isStreaming) {
                val sessionId = _sessionId.value
                if (current.content.isNotBlank()) {
                    val finalized = current.copy(isStreaming = false)
                    _pendingMessages.update { it + (streamKey to finalized) }
                    viewModelScope.launch {
                        persistMessage(sessionId = sessionId, item = finalized)
                    }
                } else {
                    _pendingMessages.update { it - streamKey }
                }
            }
        }
    }

    /**
     * Retries the user prompt immediately preceding [errorStableKey], removing the failed card
     * and any broken partial fragment from that same turn while keeping chronological order.
     */
    fun retryMessage(errorStableKey: String) {
        hasSessionLock = true
        val currentMessages = uiState.value.messages
        val plan = resolveRetryPlan(currentMessages, errorStableKey) ?: return

        if (_isGenerating.value) {
            stopGeneration()
        }

        val sessionId = _sessionId.value
        val newAssistantKey = UUID.randomUUID().toString()
        val placeholder = ChatMessageItem(
            stableKey = newAssistantKey,
            role = ChatRole.ASSISTANT,
            content = "",
            timestamp = plan.anchorTimestamp,
            isStreaming = true,
            isError = false
        )

        _pendingMessages.update { (it - plan.keysToRemove.toSet()) + (newAssistantKey to placeholder) }
        _isGenerating.value = true
        activeStreamingKey = newAssistantKey

        activeStreamJob = viewModelScope.launch {
            withContext(NonCancellable) {
                plan.keysToRemove.forEach { key ->
                    runCatching { chatDao.deleteByStableKey(key) }
                }
            }
            streamAssistantResponse(
                sessionId = sessionId,
                prompt = plan.prompt,
                historySnapshot = plan.historyBeforePrompt,
                assistantKey = newAssistantKey,
                assistantTimestamp = plan.anchorTimestamp,
                nextAfterRetryTimestamp = plan.nextMessageTimestamp
            )
        }
    }

    /**
     * Starts a fresh conversation session without deleting historical sessions from Room.
     */
    fun startNewChat() {
        hasSessionLock = true
        stopGeneration()
        _pendingMessages.value = emptyMap()
        _sessionId.value = UUID.randomUUID().toString()
    }

    /**
     * Toggles the Jarvis voice assistant overlay/listening session from Chat controls.
     */
    fun toggleVoiceOverlay() {
        refreshReadiness()
        voiceAssistantController.toggleVoiceFromUi()
    }

    /**
     * Starts or stops the offline Vosk wake-word foreground service and updates user preference.
     */
    fun toggleWakeWordService() {
        viewModelScope.launch {
            val currentlyRunning = MaxWakeWordService.isRunning.value ||
                runCatching { ServiceUtils.isServiceRunning(context, MaxWakeWordService::class.java) }.getOrDefault(false)
            val intent = Intent(context, MaxWakeWordService::class.java)
            if (currentlyRunning) {
                isWakeStopPending = true
                preferenceManager.setWakeWordEnabled(false)
                _readiness.update { it.copy(isWakeWordEnabled = false, isWakeWordRunning = false) }
                runCatching { context.stopService(intent) }
                    .onFailure {
                        isWakeStopPending = false
                        Timber.w(it, "Failed to stop MaxWakeWordService")
                    }
            } else {
                isWakeStopPending = false
                preferenceManager.setWakeWordEnabled(true)
                if (systemRepository.hasMicrophonePermission()) {
                    _readiness.update { it.copy(isWakeWordEnabled = true, isWakeWordRunning = true) }
                    runCatching { context.startForegroundService(intent) }
                        .onFailure {
                            Timber.w(it, "Failed to start MaxWakeWordService")
                            _readiness.update { prev -> prev.copy(isWakeWordRunning = false) }
                        }
                }
            }
            refreshReadiness()
        }
    }

    /**
     * Refreshes permission and service readiness badges for the Jarvis Engine Readiness sheet.
     */
    fun refreshReadiness() {
        viewModelScope.launch {
            val wakePref = runCatching { preferenceManager.isWakeWordEnabled.first() }.getOrDefault(false)
            val serviceActive = MaxWakeWordService.isRunning.value ||
                runCatching { ServiceUtils.isServiceRunning(context, MaxWakeWordService::class.java) }.getOrDefault(false)
            if (!serviceActive) {
                isWakeStopPending = false
            }
            val isWakeRunning = if (isWakeStopPending) false else serviceActive

            _readiness.value = JarvisReadiness(
                hasOverlayPermission = runCatching { systemRepository.hasOverlayPermission() }.getOrDefault(false),
                isAccessibilityEnabled = runCatching { systemRepository.isAccessibilityEnabled() }.getOrDefault(false),
                hasMicrophonePermission = runCatching { systemRepository.hasMicrophonePermission() }.getOrDefault(false),
                isWakeWordRunning = isWakeRunning,
                isWakeWordEnabled = wakePref,
                hasGeminiKey = runCatching { geminiKeyManager.hasValidKey() }.getOrDefault(false)
            )
        }
    }

    private suspend fun streamAssistantResponse(
        sessionId: String,
        prompt: String,
        historySnapshot: List<Pair<String, String>>,
        assistantKey: String,
        assistantTimestamp: Long,
        nextAfterRetryTimestamp: Long? = null
    ) {
        val buffer = StringBuilder()
        var activeModel: String? = null
        var completedOrErrored = false

        try {
            aiRepository.streamChatFlow(
                prompt = prompt,
                conversationHistory = historySnapshot
            ).collect { event ->
                when (event) {
                    is ChatStreamEvent.Started -> {
                        activeModel = event.modelName
                        updatePending(assistantKey) { item ->
                            item.copy(modelUsed = event.modelName)
                        }
                    }
                    is ChatStreamEvent.Chunk -> {
                        buffer.append(event.text)
                        val snapshot = buffer.toString()
                        updatePending(assistantKey) { item ->
                            item.copy(content = snapshot, modelUsed = activeModel)
                        }
                    }
                    is ChatStreamEvent.Completed -> {
                        completedOrErrored = true
                        if (activeStreamingKey == assistantKey) {
                            activeStreamingKey = null
                            activeStreamJob = null
                            _isGenerating.value = false
                        }
                        val finalItem = ChatMessageItem(
                            stableKey = assistantKey,
                            role = ChatRole.ASSISTANT,
                            content = event.fullText,
                            timestamp = assistantTimestamp,
                            modelUsed = event.modelName,
                            isStreaming = false,
                            isError = false
                        )
                        _pendingMessages.update { it + (assistantKey to finalItem) }
                        persistMessage(sessionId = sessionId, item = finalItem)
                    }
                    is ChatStreamEvent.Error -> {
                        completedOrErrored = true
                        if (activeStreamingKey == assistantKey) {
                            activeStreamingKey = null
                            activeStreamJob = null
                            _isGenerating.value = false
                        }
                        val partialContent = buffer.toString().trim()
                        if (partialContent.isNotEmpty()) {
                            val partialItem = ChatMessageItem(
                                stableKey = assistantKey,
                                role = ChatRole.ASSISTANT,
                                content = partialContent,
                                timestamp = assistantTimestamp,
                                modelUsed = activeModel,
                                isStreaming = false,
                                isError = false
                            )
                            val errorKey = UUID.randomUUID().toString()
                            val errorTimestamp = when {
                                nextAfterRetryTimestamp != null && assistantTimestamp + 1L < nextAfterRetryTimestamp ->
                                    assistantTimestamp + 1L
                                nextAfterRetryTimestamp != null ->
                                    assistantTimestamp
                                else ->
                                    nextTimestamp(minFloor = assistantTimestamp + 1L)
                            }
                            val errorItem = ChatMessageItem(
                                stableKey = errorKey,
                                role = ChatRole.ERROR,
                                content = event.message,
                                timestamp = errorTimestamp,
                                isStreaming = false,
                                isError = true
                            )
                            _pendingMessages.update { it + (assistantKey to partialItem) + (errorKey to errorItem) }
                            persistMessage(sessionId = sessionId, item = partialItem)
                            persistMessage(sessionId = sessionId, item = errorItem)
                        } else {
                            val errorItem = ChatMessageItem(
                                stableKey = assistantKey,
                                role = ChatRole.ERROR,
                                content = event.message,
                                timestamp = assistantTimestamp,
                                isStreaming = false,
                                isError = true
                            )
                            _pendingMessages.update { it + (assistantKey to errorItem) }
                            persistMessage(sessionId = sessionId, item = errorItem)
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Unexpected ChatViewModel streaming failure")
            if (!completedOrErrored) {
                val errItem = ChatMessageItem(
                    stableKey = assistantKey,
                    role = ChatRole.ERROR,
                    content = "Failed to generate response. Please try again.",
                    timestamp = assistantTimestamp,
                    isStreaming = false,
                    isError = true
                )
                _pendingMessages.update { it + (assistantKey to errItem) }
                persistMessage(sessionId = sessionId, item = errItem)
            }
        } finally {
            withContext(NonCancellable) {
                if (!completedOrErrored && buffer.isEmpty()) {
                    _pendingMessages.update { it - assistantKey }
                }
                if (activeStreamingKey == assistantKey) {
                    activeStreamingKey = null
                    activeStreamJob = null
                    _isGenerating.value = false
                }
            }
        }
    }

    private fun updatePending(key: String, transform: (ChatMessageItem) -> ChatMessageItem) {
        _pendingMessages.update { map ->
            val existing = map[key] ?: return@update map
            map + (key to transform(existing))
        }
    }

    private suspend fun persistMessage(sessionId: String, item: ChatMessageItem) {
        withContext(NonCancellable) {
            runCatching {
                chatDao.upsertMessage(
                    ChatMessageEntity(
                        stableKey = item.stableKey,
                        sessionId = sessionId,
                        role = item.role.name.lowercase(),
                        content = item.content,
                        timestamp = item.timestamp,
                        modelUsed = item.modelUsed,
                        isError = item.isError
                    )
                )
            }.onFailure { e ->
                Timber.e(e, "Failed to persist chat message ${item.stableKey}")
            }
        }
    }

    override fun onCleared() {
        activeStreamJob?.cancel()
        super.onCleared()
    }
}

/**
 * Pure merge helper unifying persisted Room rows with in-flight optimistic/streaming rows
 * under the exact same [ChatMessageItem.stableKey] so LazyColumn identity never swaps.
 */
internal fun mergeChatMessages(
    persisted: List<ChatMessageEntity>,
    pending: Map<String, ChatMessageItem>
): List<ChatMessageItem> {
    if (persisted.isEmpty() && pending.isEmpty()) return emptyList()

    val byKey = LinkedHashMap<String, ChatMessageItem>(persisted.size + pending.size)
    for (entity in persisted) {
        byKey[entity.stableKey] = ChatMessageItem(
            stableKey = entity.stableKey,
            role = ChatRole.fromStorage(entity.role),
            content = entity.content,
            timestamp = entity.timestamp,
            modelUsed = entity.modelUsed,
            isStreaming = false,
            isError = entity.isError
        )
    }
    for ((key, pendingItem) in pending) {
        byKey[key] = pendingItem
    }
    return byKey.values.sortedWith(
        compareBy<ChatMessageItem> { it.timestamp }
            .thenBy { it.role.ordinal }
            .thenBy { it.stableKey }
    )
}

/**
 * Finds the most recent USER prompt before [errorStableKey] for clean Retry execution.
 */
internal fun findRetryPrompt(
    messages: List<ChatMessageItem>,
    errorStableKey: String
): String? = resolveRetryPlan(messages, errorStableKey)?.prompt

internal fun resolveRetryPlan(
    messages: List<ChatMessageItem>,
    errorStableKey: String
): RetryPlan? {
    val errIndex = messages.indexOfFirst { it.stableKey == errorStableKey }
    if (errIndex <= 0) return null

    var userIndex = -1
    for (i in (errIndex - 1) downTo 0) {
        val candidate = messages[i]
        if (candidate.role == ChatRole.USER && candidate.content.isNotBlank()) {
            userIndex = i
            break
        }
    }
    if (userIndex == -1) return null

    val historyBeforePrompt = messages.subList(0, userIndex)
        .filter { !it.isError && it.content.isNotBlank() }
        .map { it.role.name to it.content }

    val keysToRemove = messages.subList(userIndex + 1, errIndex + 1).map { it.stableKey }
    val firstRemovedTimestamp = messages[userIndex + 1].timestamp
    val nextMessageTimestamp = messages.getOrNull(errIndex + 1)?.timestamp
    return RetryPlan(
        prompt = messages[userIndex].content,
        historyBeforePrompt = historyBeforePrompt,
        keysToRemove = keysToRemove,
        anchorTimestamp = firstRemovedTimestamp,
        nextMessageTimestamp = nextMessageTimestamp
    )
}

/**
 * Resolves live [AssistantStage] from active text generation + voice overlay status.
 */
internal fun resolveAssistantStage(
    isGenerating: Boolean,
    voiceStatus: MaxAiStatus
): AssistantStage = when {
    isGenerating -> AssistantStage.STREAMING
    voiceStatus is MaxAiStatus.Listening || voiceStatus is MaxAiStatus.Dictating -> AssistantStage.LISTENING
    voiceStatus is MaxAiStatus.Processing || voiceStatus is MaxAiStatus.Executing -> AssistantStage.PROCESSING
    voiceStatus is MaxAiStatus.Error -> AssistantStage.ERROR
    else -> AssistantStage.READY
}
