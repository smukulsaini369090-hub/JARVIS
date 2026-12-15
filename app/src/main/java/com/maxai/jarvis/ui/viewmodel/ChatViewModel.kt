package com.maxai.jarvis.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxai.jarvis.data.db.ChatDao
import com.maxai.jarvis.data.db.ChatSessionSummary
import com.maxai.jarvis.data.model.ChatMessageEntity
import com.maxai.jarvis.data.model.ChatSessionEntity
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.data.repository.ChatStreamEvent
import com.maxai.jarvis.data.repository.SystemRepository
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.data.security.SessionRollingSummaryStore
import com.maxai.jarvis.di.DefaultDirectDistributionPolicy
import com.maxai.jarvis.di.DistributionPolicy
import com.maxai.jarvis.overlay.MaxAiStatus
import com.maxai.jarvis.service.MaxWakeWordService
import com.maxai.jarvis.util.ConversationBudgeter
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.RestrictedSettingsHelper
import com.maxai.jarvis.util.ServiceUtils
import com.maxai.jarvis.util.VoiceAssistantController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    val hasGeminiKey: Boolean = false,
    val isIgnoringBatteryOptimizations: Boolean = false
)

@Immutable
data class ChatUiState(
    val sessionId: String = "",
    val activeSessionTitle: String = "New Conversation",
    val sessions: List<ChatSessionSummary> = emptyList(),
    val sessionSearchQuery: String = "",
    val messages: List<ChatMessageItem> = emptyList(),
    val followUpPrompts: List<String> = emptyList(),
    val isGenerating: Boolean = false,
    val isSpeaking: Boolean = false,
    val stage: AssistantStage = AssistantStage.READY,
    val voiceStatus: MaxAiStatus = MaxAiStatus.Idle,
    val livePartialTranscript: String? = null,
    val isSystemEdgeGlowShowing: Boolean = false,
    val accessibilityRecoveryNotice: String? = null,
    val readiness: JarvisReadiness = JarvisReadiness(),
    val starterPrompts: List<StarterPrompt> = DEFAULT_STARTER_PROMPTS,
    val isReadinessBannerDismissed: Boolean = false,
    val showRestrictedSettingsHelp: Boolean = false,
    val canSelfUpdate: Boolean = true,
    val supportsDirectRestrictedSettingsGuide: Boolean = true
)

internal data class RetryPlan(
    val prompt: String,
    val historyBeforePrompt: List<Pair<String, String>>,
    val keysToRemove: List<String>,
    val anchorTimestamp: Long,
    val nextMessageTimestamp: Long? = null
)

private data class SessionDrawerMeta(
    val sessions: List<ChatSessionSummary>,
    val query: String
)

private data class LiveVoiceState(
    val status: MaxAiStatus,
    val isSystemEdgeGlowShowing: Boolean,
    val isSpeaking: Boolean,
    val partialTranscript: String?,
    val accessibilityRecoveryNotice: String?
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
 * ViewModel managing persistent Room v7 multi-session chat history, cancellation-safe token streaming,
 * serialized SQLite mutations, zero-flicker stable message identity, per-message edit/regenerate/delete/TTS
 * actions, and live voice/service state.
 */
@HiltViewModel
class ChatViewModel private constructor(
    private val context: Context,
    private val chatDao: ChatDao,
    private val aiRepository: AiRepository,
    private val systemRepository: SystemRepository,
    private val geminiKeyManager: GeminiKeyManager,
    private val preferenceManager: PreferenceManager,
    private val voiceAssistantController: VoiceAssistantController,
    private val distributionPolicy: DistributionPolicy,
    @Suppress("UNUSED_PARAMETER") unusedMarker: Boolean
) : ViewModel() {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        chatDao: ChatDao,
        aiRepository: AiRepository,
        systemRepository: SystemRepository,
        geminiKeyManager: GeminiKeyManager,
        preferenceManager: PreferenceManager,
        voiceAssistantController: VoiceAssistantController,
        distributionPolicy: DistributionPolicy
    ) : this(
        context = context,
        chatDao = chatDao,
        aiRepository = aiRepository,
        systemRepository = systemRepository,
        geminiKeyManager = geminiKeyManager,
        preferenceManager = preferenceManager,
        voiceAssistantController = voiceAssistantController,
        distributionPolicy = distributionPolicy,
        unusedMarker = true
    )

    constructor(
        context: Context,
        chatDao: ChatDao,
        aiRepository: AiRepository,
        systemRepository: SystemRepository,
        geminiKeyManager: GeminiKeyManager,
        preferenceManager: PreferenceManager,
        voiceAssistantController: VoiceAssistantController
    ) : this(
        context = context,
        chatDao = chatDao,
        aiRepository = aiRepository,
        systemRepository = systemRepository,
        geminiKeyManager = geminiKeyManager,
        preferenceManager = preferenceManager,
        voiceAssistantController = voiceAssistantController,
        distributionPolicy = DefaultDirectDistributionPolicy,
        unusedMarker = false
    )

    private val _sessionId = MutableStateFlow(UUID.randomUUID().toString())
    private val _pendingMessages = MutableStateFlow<Map<String, ChatMessageItem>>(emptyMap())
    private val _isGenerating = MutableStateFlow(false)
    private val _readiness = MutableStateFlow(JarvisReadiness())
    private val _showRestrictedSettingsHelp = MutableStateFlow(false)
    private val _localBannerDismissed = MutableStateFlow(false)
    private val _sessionSearchQuery = MutableStateFlow("")

    private val dbMutex = Mutex()
    private var activeStreamJob: Job? = null
    private var activeStreamingKey: String? = null
    @Volatile
    private var activeStreamSessionId: String? = null
    @Volatile
    private var activeStreamTimestamp: Long = 0L
    @Volatile
    private var activeStreamBuffer: StringBuilder? = null
    private var lastAssignedTimestamp = 0L

    @Volatile
    private var hasSessionLock = false

    private val summaryStore: SessionRollingSummaryStore? by lazy {
        val appContext = context.applicationContext ?: return@lazy null
        runCatching { SessionRollingSummaryStore.get(appContext) }.getOrNull()
    }

    @Volatile
    private var isWakeStopPending = false

    @Volatile
    private var initiatedSpeechFromChat = false

    @OptIn(ExperimentalCoroutinesApi::class)
    private val persistedMessagesFlow = _sessionId.flatMapLatest { sessionId ->
        chatDao.observeMessagesForSession(sessionId).onEach { persisted ->
            persisted.maxOfOrNull { it.timestamp }?.let { advanceTimestampFloor(it) }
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

    @OptIn(ExperimentalCoroutinesApi::class)
    private val filteredSessionsFlow = combine(
        chatDao.observeSessionSummaries(),
        _sessionSearchQuery.flatMapLatest { query ->
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                flowOf("" to emptySet<String>())
            } else {
                chatDao.observeMatchingSessionIds(trimmed).map { ids -> trimmed to ids.toHashSet() }
            }
        }
    ) { allSessions, (query, matchingIds) ->
        val filtered = if (query.isEmpty()) {
            allSessions
        } else {
            allSessions.filter { it.sessionId in matchingIds }
        }
        SessionDrawerMeta(sessions = filtered, query = _sessionSearchQuery.value)
    }

    @Suppress("USELESS_ELVIS")
    val liveVoiceStatus: StateFlow<MaxAiStatus> =
        voiceAssistantController.status ?: MutableStateFlow(MaxAiStatus.Idle)

    @Suppress("USELESS_ELVIS")
    private val liveVoiceMetaFlow = combine(
        liveVoiceStatus
            .map(::normalizeVoiceStatusForUiState)
            .distinctUntilChanged(),
        voiceAssistantController.isSystemEdgeGlowActive ?: flowOf(false),
        voiceAssistantController.isSpeaking ?: flowOf(false),
        voiceAssistantController.partialRecognitionResult ?: flowOf(null),
        voiceAssistantController.accessibilityRecoveryNotice ?: flowOf(null)
    ) { voiceStatus, systemEdgeGlow, isSpeaking, partial, a11yRecovery ->
        LiveVoiceState(
            status = voiceStatus,
            isSystemEdgeGlowShowing = systemEdgeGlow,
            isSpeaking = isSpeaking,
            partialTranscript = partial,
            accessibilityRecoveryNotice = a11yRecovery
        )
    }

    private val coreChatFlow = combine(
        _sessionId,
        persistedMessagesFlow,
        _pendingMessages,
        _isGenerating
    ) { sessionId, persisted, pending, generating ->
        Triple(sessionId, mergeChatMessages(persisted, pending), generating)
    }

    private val persistedBannerDismissedFlow =
        runCatching { preferenceManager.isReadinessChecklistDismissed }.getOrNull()
            ?: flowOf(false)

    private val effectiveBannerDismissedFlow = combine(
        persistedBannerDismissedFlow,
        _localBannerDismissed,
        _showRestrictedSettingsHelp
    ) { persisted, local, restricted ->
        Triple(persisted || local, restricted, distributionPolicy)
    }

    val uiState: StateFlow<ChatUiState> = combine(
        coreChatFlow,
        liveVoiceMetaFlow,
        _readiness,
        filteredSessionsFlow,
        effectiveBannerDismissedFlow
    ) { (sessionId, merged, generating), voiceMeta, readiness, sessionMeta, (bannerDismissed, showRestricted, policy) ->
        val stage = resolveAssistantStage(generating, voiceMeta.status)
        val activeSession = sessionMeta.sessions.firstOrNull { it.sessionId == sessionId }
        val activeTitle = activeSession?.title
            ?: merged.firstOrNull { it.role == ChatRole.USER }?.let { deriveSessionTitle(it.content) }
            ?: "New Conversation"
        val lastAssistant = merged.lastOrNull { it.role == ChatRole.ASSISTANT && !it.isStreaming && !it.isError }
        val followUps = if (!generating && lastAssistant != null) {
            buildFollowUpSuggestions(lastAssistant.content)
        } else {
            emptyList()
        }

        ChatUiState(
            sessionId = sessionId,
            activeSessionTitle = activeTitle,
            sessions = sessionMeta.sessions,
            sessionSearchQuery = sessionMeta.query,
            messages = merged,
            followUpPrompts = followUps,
            isGenerating = generating,
            isSpeaking = voiceMeta.isSpeaking,
            stage = stage,
            voiceStatus = voiceMeta.status,
            livePartialTranscript = voiceMeta.partialTranscript,
            isSystemEdgeGlowShowing = voiceMeta.isSystemEdgeGlowShowing,
            accessibilityRecoveryNotice = voiceMeta.accessibilityRecoveryNotice,
            readiness = readiness,
            isReadinessBannerDismissed = bannerDismissed,
            showRestrictedSettingsHelp = showRestricted,
            canSelfUpdate = policy.canSelfUpdate,
            supportsDirectRestrictedSettingsGuide = policy.supportsDirectRestrictedSettingsGuide
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ChatUiState(sessionId = _sessionId.value)
    )

    init {
        runCatching { geminiKeyManager.hasValidKeyFlow }.getOrNull()
            ?.onEach { hasKey ->
                _readiness.update { it.copy(hasGeminiKey = hasKey) }
            }
            ?.launchIn(viewModelScope)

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
                val persistedForExisting = runCatching {
                    chatDao.observeMessagesForSession(existingSessionId).first()
                }.getOrDefault(emptyList())
                persistedForExisting.maxOfOrNull { it.timestamp }?.let { advanceTimestampFloor(it) }
                _sessionId.value = existingSessionId
                ensureSessionRecord(existingSessionId, titleCandidate = "Previous Conversation", now = nextTimestamp())
            }
            refreshReadiness()
        }
    }

    @Synchronized
    private fun advanceTimestampFloor(floor: Long) {
        if (floor > lastAssignedTimestamp) {
            lastAssignedTimestamp = floor
        }
    }

    @Synchronized
    private fun nextTimestamp(minFloor: Long = 0L): Long {
        val candidate = maxOf(System.currentTimeMillis(), minFloor)
        val next = if (candidate > lastAssignedTimestamp) candidate else lastAssignedTimestamp + 1L
        lastAssignedTimestamp = next
        return next
    }

    private suspend fun snapshotMessagesForSession(sessionId: String): List<ChatMessageItem> {
        val state = uiState.value
        if (state.sessionId == sessionId && state.messages.isNotEmpty()) {
            return state.messages
        }
        val persisted = runCatching { chatDao.observeMessagesForSession(sessionId).first() }.getOrDefault(emptyList())
        return mergeChatMessages(persisted, _pendingMessages.value)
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
            stopGeneration(persistPartial = true)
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
            ensureSessionRecord(sessionId = sessionId, titleCandidate = deriveSessionTitle(text), now = userTimestamp)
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

    fun dismissAccessibilityRecoveryNotice() {
        runCatching { voiceAssistantController.dismissAccessibilityRecoveryNotice() }
    }

    /**
     * Cancels in-flight token streaming cleanly. When [persistPartial] is true (user tapped Stop),
     * any partial tokens generated so far are finalized and persisted sequentially via [dbMutex].
     */
    fun stopGeneration(persistPartial: Boolean = true) {
        val streamKey = activeStreamingKey
        val capturedBuffer = activeStreamBuffer?.toString().orEmpty()
        activeStreamBuffer = null
        activeStreamJob?.cancel()
        activeStreamJob = null
        activeStreamingKey = null
        activeStreamSessionId = null
        activeStreamTimestamp = 0L
        _isGenerating.value = false

        if (streamKey != null) {
            val current = _pendingMessages.value[streamKey]
            if (current != null && current.isStreaming) {
                val sessionId = _sessionId.value
                val partialText = capturedBuffer.ifBlank { current.content }
                if (persistPartial && partialText.isNotBlank()) {
                    val finalized = current.copy(content = partialText, isStreaming = false)
                    _pendingMessages.update { it + (streamKey to finalized) }
                    viewModelScope.launch {
                        persistMessage(sessionId = sessionId, item = finalized)
                        touchSessionQuietly(sessionId, System.currentTimeMillis())
                    }
                } else {
                    _pendingMessages.update { it - streamKey }
                }
            }
        }
    }

    /**
     * Retries or regenerates the assistant turn associated with [errorStableKey] (which can belong
     * either to a failed ERROR card or a completed ASSISTANT message), keeping conversation flow clean.
     */
    fun retryMessage(errorStableKey: String) {
        hasSessionLock = true
        if (_isGenerating.value) {
            stopGeneration(persistPartial = false)
        }

        val sessionId = _sessionId.value
        viewModelScope.launch {
            val currentMessages = snapshotMessagesForSession(sessionId)
            val plan = resolveRetryPlan(currentMessages, errorStableKey) ?: return@launch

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
                    dbMutex.withLock {
                        plan.keysToRemove.forEach { key ->
                            runCatching { chatDao.deleteByStableKey(key) }
                        }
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
    }

    fun regenerateMessage(assistantStableKey: String) = retryMessage(assistantStableKey)

    /**
     * Atomically updates a sent USER message in Room via [ChatDao.applyEditedTurn], removes stale
     * subsequent turns, and streams a fresh response using the updated prompt without UI flicker.
     */
    fun editAndResendMessage(userStableKey: String, rawNewPrompt: String) {
        val updatedPrompt = rawNewPrompt.trim()
        if (updatedPrompt.isEmpty()) return

        hasSessionLock = true
        if (_isGenerating.value) {
            stopGeneration(persistPartial = false)
        }

        val sessionId = _sessionId.value
        viewModelScope.launch {
            val currentMessages = snapshotMessagesForSession(sessionId)
            val userIdx = currentMessages.indexOfFirst { it.stableKey == userStableKey && it.role == ChatRole.USER }
            if (userIdx == -1) return@launch

            val originalUser = currentMessages[userIdx]
            val trailingKeys = currentMessages.subList(userIdx + 1, currentMessages.size).map { it.stableKey }
            val historyBefore = currentMessages.subList(0, userIdx)
                .filter { !it.isError && it.content.isNotBlank() }
                .map { it.role.name to it.content }

            val updatedUser = originalUser.copy(content = updatedPrompt)
            val assistantKey = UUID.randomUUID().toString()
            val assistantTs = nextTimestamp(minFloor = originalUser.timestamp + 1L)
            val assistantPlaceholder = ChatMessageItem(
                stableKey = assistantKey,
                role = ChatRole.ASSISTANT,
                content = "",
                timestamp = assistantTs,
                isStreaming = true,
                isError = false
            )

            _pendingMessages.update {
                (it - trailingKeys.toSet()) + (userStableKey to updatedUser) + (assistantKey to assistantPlaceholder)
            }
            _isGenerating.value = true
            activeStreamingKey = assistantKey
            summaryStore?.clearSession(sessionId)

            activeStreamJob = viewModelScope.launch {
                val now = System.currentTimeMillis()
                withContext(NonCancellable) {
                    dbMutex.withLock {
                        runCatching {
                            chatDao.applyEditedTurn(
                                editedMessage = ChatMessageEntity(
                                    stableKey = updatedUser.stableKey,
                                    sessionId = sessionId,
                                    role = updatedUser.role.name.lowercase(),
                                    content = updatedUser.content,
                                    timestamp = updatedUser.timestamp,
                                    modelUsed = updatedUser.modelUsed,
                                    isError = updatedUser.isError
                                ),
                                keysToRemove = trailingKeys,
                                updatedAt = now
                            )
                        }.onFailure { e ->
                            Timber.e(e, "Failed atomic applyEditedTurn for $userStableKey")
                        }
                    }
                }
                streamAssistantResponse(
                    sessionId = sessionId,
                    prompt = updatedPrompt,
                    historySnapshot = historyBefore,
                    assistantKey = assistantKey,
                    assistantTimestamp = assistantTs
                )
            }
        }
    }

    /**
     * Removes an individual message cleanly from both pending memory and Room storage.
     */
    fun deleteMessage(stableKey: String) {
        if (activeStreamingKey == stableKey) {
            stopGeneration(persistPartial = false)
        }
        _pendingMessages.update { it - stableKey }
        viewModelScope.launch {
            withContext(NonCancellable) {
                dbMutex.withLock {
                    runCatching { chatDao.deleteByStableKey(stableKey) }
                        .onFailure { Timber.w(it, "Failed to delete message $stableKey") }
                }
            }
        }
    }

    /**
     * Switches the active conversation session cleanly without destroying historical sessions.
     */
    fun switchSession(sessionId: String) {
        if (_sessionId.value == sessionId) return
        hasSessionLock = true
        stopGeneration(persistPartial = true)
        _pendingMessages.value = emptyMap()
        _sessionId.value = sessionId
    }

    fun renameSession(sessionId: String, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            dbMutex.withLock {
                runCatching { chatDao.renameSession(sessionId, trimmed.take(80), System.currentTimeMillis()) }
                    .onFailure { Timber.w(it, "Failed to rename session $sessionId") }
            }
        }
    }

    fun togglePinSession(sessionId: String) {
        viewModelScope.launch {
            dbMutex.withLock {
                val existing = runCatching { chatDao.getSession(sessionId) }.getOrNull() ?: return@withLock
                runCatching { chatDao.setSessionPinned(sessionId, !existing.isPinned) }
                    .onFailure { Timber.w(it, "Failed to toggle pin for session $sessionId") }
            }
        }
    }

    fun deleteSession(sessionId: String) {
        val deletingActive = _sessionId.value == sessionId
        if (deletingActive) {
            stopGeneration(persistPartial = false)
            _pendingMessages.value = emptyMap()
        }
        summaryStore?.clearSession(sessionId)
        viewModelScope.launch {
            withContext(NonCancellable) {
                dbMutex.withLock {
                    runCatching { chatDao.deleteSessionWithMessages(sessionId) }
                        .onFailure { Timber.w(it, "Failed to delete session $sessionId") }
                }
            }
            if (deletingActive) {
                val fallbackSession = runCatching { chatDao.getLatestSessionId() }.getOrNull()
                _sessionId.value = fallbackSession?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            }
        }
    }

    fun setSessionSearchQuery(query: String) {
        _sessionSearchQuery.value = query
    }

    fun speakMessage(content: String) {
        val cleanText = stripMarkdownForSpeech(content)
        if (cleanText.isNotBlank()) {
            initiatedSpeechFromChat = true
            voiceAssistantController.speakText(cleanText)
        }
    }

    fun stopSpeaking() {
        initiatedSpeechFromChat = false
        voiceAssistantController.stopSpeaking()
    }

    /**
     * Starts a fresh conversation session without deleting historical sessions from Room.
     */
    fun startNewChat() {
        hasSessionLock = true
        stopGeneration(persistPartial = true)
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

    fun dismissReadinessBanner() {
        _localBannerDismissed.value = true
        viewModelScope.launch {
            runCatching { preferenceManager.setReadinessChecklistDismissed(true) }
        }
    }

    fun reopenReadinessChecklist() {
        _localBannerDismissed.value = false
        viewModelScope.launch {
            runCatching { preferenceManager.setReadinessChecklistDismissed(false) }
        }
        refreshReadiness()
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
            val isAccessibilityEnabled = runCatching { systemRepository.isAccessibilityEnabled() }.getOrDefault(false)
            val hasNotificationAccess = runCatching { systemRepository.hasNotificationAccess() }.getOrDefault(false)
            val installSource = runCatching { RestrictedSettingsHelper.detectInstallSource(context) }
                .getOrDefault(com.maxai.jarvis.util.InstallSourceKind.SIDELOAD_OR_PACKAGE_INSTALLER)

            _showRestrictedSettingsHelp.value = RestrictedSettingsHelper.shouldShowRestrictedSettingsHelp(
                supportsDirectRestrictedSettingsGuide = distributionPolicy.supportsDirectRestrictedSettingsGuide,
                installSourceKind = installSource,
                isAccessibilityEnabled = isAccessibilityEnabled,
                hasNotificationAccess = hasNotificationAccess
            )

            _readiness.value = JarvisReadiness(
                hasOverlayPermission = runCatching { systemRepository.hasOverlayPermission() }.getOrDefault(false),
                isAccessibilityEnabled = isAccessibilityEnabled,
                hasMicrophonePermission = runCatching { systemRepository.hasMicrophonePermission() }.getOrDefault(false),
                isWakeWordRunning = isWakeRunning,
                isWakeWordEnabled = wakePref,
                hasGeminiKey = runCatching { geminiKeyManager.hasValidKey() }.getOrDefault(false),
                isIgnoringBatteryOptimizations = runCatching { systemRepository.isIgnoringBatteryOptimizations() }.getOrDefault(false)
            )
        }
    }

    private suspend fun ensureSessionRecord(sessionId: String, titleCandidate: String, now: Long) {
        withContext(NonCancellable) {
            dbMutex.withLock {
                runCatching {
                    val inserted = chatDao.insertSessionIfAbsent(
                        ChatSessionEntity(
                            sessionId = sessionId,
                            title = titleCandidate,
                            createdAt = now,
                            updatedAt = now,
                            isPinned = false
                        )
                    )
                    if (inserted == -1L) {
                        chatDao.touchSession(sessionId, now)
                    }
                }.onFailure { Timber.w(it, "Failed to ensure session record $sessionId") }
            }
        }
    }

    private suspend fun touchSessionQuietly(sessionId: String, now: Long) {
        withContext(NonCancellable) {
            dbMutex.withLock {
                runCatching { chatDao.touchSession(sessionId, now) }
            }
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
        activeStreamBuffer = buffer
        activeStreamSessionId = sessionId
        activeStreamTimestamp = assistantTimestamp
        var activeModel: String? = null
        var completedOrErrored = false
        var lastUiFlushNs = 0L
        var dirty = false
        var pendingFlushJob: Job? = null
        val flushIntervalNs = 32_000_000L

        fun flushBufferToPending() {
            dirty = false
            lastUiFlushNs = System.nanoTime()
            val snapshot = buffer.toString()
            updatePending(assistantKey) { item ->
                item.copy(content = snapshot, modelUsed = activeModel)
            }
        }

        try {
            val directCommandResult = runCatching {
                voiceAssistantController.executeDirectCommandFromChat(prompt)
            }.getOrNull()
            if (!directCommandResult.isNullOrBlank()) {
                completedOrErrored = true
                if (activeStreamingKey == assistantKey) {
                    activeStreamingKey = null
                    activeStreamBuffer = null
                    activeStreamJob = null
                    _isGenerating.value = false
                }
                val directItem = ChatMessageItem(
                    stableKey = assistantKey,
                    role = ChatRole.ASSISTANT,
                    content = directCommandResult,
                    timestamp = assistantTimestamp,
                    modelUsed = "device-command",
                    isStreaming = false,
                    isError = false
                )
                _pendingMessages.update { it + (assistantKey to directItem) }
                persistMessage(sessionId = sessionId, item = directItem)
                touchSessionQuietly(sessionId, System.currentTimeMillis())
                return
            }

            val historyForRepo = prepareBudgetedHistoryForSession(sessionId, historySnapshot)

            coroutineScope {
                aiRepository.streamChatFlow(
                    prompt = prompt,
                    conversationHistory = historyForRepo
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
                            val nowNs = System.nanoTime()
                            if (lastUiFlushNs == 0L || nowNs - lastUiFlushNs >= flushIntervalNs) {
                                pendingFlushJob?.cancel()
                                pendingFlushJob = null
                                flushBufferToPending()
                            } else {
                                dirty = true
                                if (pendingFlushJob?.isActive != true) {
                                    pendingFlushJob = launch {
                                        delay(32L)
                                        if (dirty) {
                                            flushBufferToPending()
                                        }
                                    }
                                }
                            }
                        }
                        is ChatStreamEvent.Completed -> {
                            pendingFlushJob?.cancel()
                            pendingFlushJob = null
                            dirty = false
                            completedOrErrored = true
                            if (activeStreamingKey == assistantKey) {
                                activeStreamingKey = null
                                activeStreamBuffer = null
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
                            touchSessionQuietly(sessionId, System.currentTimeMillis())
                        }
                        is ChatStreamEvent.Error -> {
                            pendingFlushJob?.cancel()
                            pendingFlushJob = null
                            dirty = false
                            completedOrErrored = true
                            if (activeStreamingKey == assistantKey) {
                                activeStreamingKey = null
                                activeStreamBuffer = null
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
                pendingFlushJob?.cancel()
                if (dirty && !completedOrErrored) {
                    flushBufferToPending()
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
                pendingFlushJob?.cancel()
                if (!completedOrErrored && buffer.isEmpty()) {
                    _pendingMessages.update { it - assistantKey }
                }
                if (activeStreamingKey == assistantKey) {
                    activeStreamingKey = null
                    activeStreamBuffer = null
                    activeStreamSessionId = null
                    activeStreamTimestamp = 0L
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
            dbMutex.withLock {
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
    }

    internal fun persistInterruptedStreamOnClear(
        persistScope: kotlinx.coroutines.CoroutineScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
        )
    ) {
        val streamKey = activeStreamingKey
        val sessionId = activeStreamSessionId
        val timestamp = activeStreamTimestamp
        val partial = activeStreamBuffer?.toString()?.trim().orEmpty()
        val wasStreaming = activeStreamJob?.isActive == true
        activeStreamJob?.cancel()
        activeStreamJob = null
        activeStreamingKey = null
        activeStreamSessionId = null
        activeStreamTimestamp = 0L
        activeStreamBuffer = null
        _isGenerating.value = false

        if (wasStreaming && streamKey != null && sessionId != null) {
            val interruptedItem = if (partial.isNotEmpty()) {
                ChatMessageItem(
                    stableKey = streamKey,
                    role = ChatRole.ASSISTANT,
                    content = partial,
                    timestamp = timestamp,
                    isStreaming = false,
                    isError = false
                )
            } else {
                ChatMessageItem(
                    stableKey = streamKey,
                    role = ChatRole.ERROR,
                    content = "Response interrupted before completion. Tap Retry to try again.",
                    timestamp = timestamp,
                    isStreaming = false,
                    isError = true
                )
            }
            _pendingMessages.update { it + (streamKey to interruptedItem) }
            persistScope.launch {
                persistMessage(sessionId = sessionId, item = interruptedItem)
                touchSessionQuietly(sessionId, System.currentTimeMillis())
            }
        }
    }

    private fun prepareBudgetedHistoryForSession(
        sessionId: String,
        historySnapshot: List<Pair<String, String>>
    ): List<Pair<String, String>> {
        if (historySnapshot.isEmpty()) return emptyList()
        val store = summaryStore
        val prior = store?.getSummary(sessionId)
        val budgeted = ConversationBudgeter.budgetConversation(
            allTurns = historySnapshot,
            priorSummary = prior?.summary.orEmpty(),
            priorCompactedCount = prior?.compactedTurnCount ?: 0
        )
        if (store != null && budgeted.rollingSummary.isNotBlank() &&
            (budgeted.rollingSummary != prior?.summary || budgeted.compactedTurnCount != prior.compactedTurnCount)
        ) {
            store.saveSummary(
                sessionId = sessionId,
                summary = budgeted.rollingSummary,
                compactedTurnCount = budgeted.compactedTurnCount
            )
        }
        return budgeted.turnsForRepository
    }

    override fun onCleared() {
        persistInterruptedStreamOnClear()
        if (initiatedSpeechFromChat) {
            runCatching { voiceAssistantController.stopSpeaking() }
        }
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

internal fun normalizeVoiceStatusForUiState(status: MaxAiStatus): MaxAiStatus = when (status) {
    is MaxAiStatus.Listening -> MaxAiStatus.Listening(rms = 0f)
    is MaxAiStatus.Dictating -> MaxAiStatus.Dictating(rms = 0f)
    else -> status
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

internal fun deriveSessionTitle(rawPrompt: String): String {
    val clean = rawPrompt
        .replace(Regex("\\s+"), " ")
        .trim()
        .removePrefix("#")
        .trim()
    if (clean.length <= 44) return clean.ifEmpty { "Conversation" }
    val cut = clean.take(44)
    val lastSpace = cut.lastIndexOf(' ')
    return if (lastSpace > 20) "${cut.take(lastSpace)}..." else "$cut..."
}

internal fun stripMarkdownForSpeech(markdown: String): String {
    if (markdown.isBlank()) return ""
    return markdown
        .replace(Regex("```[\\s\\S]*?```"), " Code example. ")
        .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
        .replace(Regex("^\\s{0,3}[#>*\\-+]+\\s*", RegexOption.MULTILINE), "")
        .replace(Regex("[*_~`]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
}

internal fun buildFollowUpSuggestions(lastAssistantContent: String): List<String> {
    if (lastAssistantContent.isBlank()) return emptyList()
    val hasCode = lastAssistantContent.contains("```")
    val hasTable = lastAssistantContent.contains("\n|")
    val isLong = lastAssistantContent.length > 450

    return buildList {
        if (hasCode) {
            add("Explain line by line")
            add("Add unit tests")
        } else if (hasTable) {
            add("Recommend best option")
            add("Summarize key takeaways")
        } else if (isLong) {
            add("Summarize in 3 bullets")
            add("Give a concrete example")
        } else {
            add("Explain in more detail")
            add("Turn into action checklist")
        }
        add("Rewrite shorter")
    }.take(3)
}
