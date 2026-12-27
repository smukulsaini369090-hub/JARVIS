package com.maxai.jarvis.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxai.jarvis.overlay.MaxAiStatus
import com.maxai.jarvis.overlay.formatOverlayTranscriptPreview
import com.maxai.jarvis.ui.chat.SpatialChatComposer
import com.maxai.jarvis.ui.chat.SpatialChatTopBar
import com.maxai.jarvis.ui.chat.SpatialFollowUpRow
import com.maxai.jarvis.ui.chat.SpatialMessageRow
import com.maxai.jarvis.ui.chat.SpatialNoticePill
import com.maxai.jarvis.ui.chat.SpatialWelcomeCanvas
import com.maxai.jarvis.ui.components.ChatSessionsDrawerSheetContent
import com.maxai.jarvis.ui.components.MaxAiFieldDefaults
import com.maxai.jarvis.ui.components.ReadinessChecklistBanner
import com.maxai.jarvis.ui.components.SettingsReadinessSheetContent
import com.maxai.jarvis.ui.components.copyPlainText
import com.maxai.jarvis.ui.graphics.AuroraEdgeGlow
import com.maxai.jarvis.ui.studio.StudioAmbientBackdrop
import com.maxai.jarvis.ui.studio.rememberStudioTokens
import com.maxai.jarvis.ui.theme.MaxColors
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.viewmodel.AssistantStage
import com.maxai.jarvis.ui.viewmodel.ChatMessageItem
import com.maxai.jarvis.ui.viewmodel.ChatViewModel
import com.maxai.jarvis.ui.viewmodel.JarvisReadiness
import com.maxai.jarvis.util.OEMManager
import kotlinx.coroutines.launch
import timber.log.Timber

private enum class PendingMicRequest { NONE, VOICE_OVERLAY, WAKE_WORD }

internal enum class ChatEscapeAction {
    CLOSE_DRAWER,
    STOP_GENERATION,
    STOP_SPEAKING,
    STOP_VOICE,
    NONE
}

internal fun resolveChatEscapeAction(
    isModalDrawerOpen: Boolean,
    isGenerating: Boolean,
    isSpeaking: Boolean,
    stage: AssistantStage,
    voiceStatus: MaxAiStatus
): ChatEscapeAction = when {
    isModalDrawerOpen -> ChatEscapeAction.CLOSE_DRAWER
    isGenerating -> ChatEscapeAction.STOP_GENERATION
    isSpeaking -> ChatEscapeAction.STOP_SPEAKING
    stage == AssistantStage.LISTENING ||
        stage == AssistantStage.PROCESSING ||
        voiceStatus is MaxAiStatus.Listening ||
        voiceStatus is MaxAiStatus.Dictating ||
        voiceStatus is MaxAiStatus.Processing ||
        voiceStatus is MaxAiStatus.Executing -> ChatEscapeAction.STOP_VOICE
    else -> ChatEscapeAction.NONE
}

internal fun resolveReadinessIndicatorReady(readiness: JarvisReadiness): Boolean =
    readiness.hasGeminiKey &&
        readiness.hasMicrophonePermission &&
        readiness.hasOverlayPermission &&
        readiness.isAccessibilityEnabled

internal fun resolveChatTopBarDotColor(
    stage: AssistantStage,
    hasGeminiKey: Boolean,
    colors: MaxColors
): Color = when {
    stage == AssistantStage.ERROR -> colors.dangerText
    stage == AssistantStage.LISTENING -> colors.accentSecondary
    stage == AssistantStage.PROCESSING || stage == AssistantStage.STREAMING -> colors.accentText
    !hasGeminiKey -> colors.warning
    else -> colors.success
}

/**
 * Spatial v2.0 MAX AI Conversational Workspace.
 * Preserves Room v7 history drawer, streaming Markdown, model provenance, voice overlay,
 * readiness checklist, edit/resend, regenerate, and zero-lag navigation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    onBack: () -> Unit,
    onOpenCommandLibrary: () -> Unit,
    onOpenGeminiSetup: () -> Unit,
    initialDraft: String? = null,
    onInitialDraftConsumed: () -> Unit = {},
    viewModel: ChatViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MaxTheme.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var inputText by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(initialDraft) {
        if (!initialDraft.isNullOrBlank()) {
            inputText = initialDraft
            onInitialDraftConsumed()
        }
    }

    var showReadinessSheet by rememberSaveable { mutableStateOf(false) }
    var pendingMicRequest by remember { mutableStateOf(PendingMicRequest.NONE) }
    var editingKey by rememberSaveable { mutableStateOf<String?>(null) }
    var editDraft by rememberSaveable { mutableStateOf("") }
    var deletingMessage by remember { mutableStateOf<ChatMessageItem?>(null) }
    var activeSpokenKey by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.isSpeaking) {
        if (!uiState.isSpeaking) activeSpokenKey = null
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingMicRequest
        pendingMicRequest = PendingMicRequest.NONE
        viewModel.refreshReadiness()
        if (granted) {
            when (action) {
                PendingMicRequest.VOICE_OVERLAY -> viewModel.toggleVoiceOverlay()
                PendingMicRequest.WAKE_WORD -> viewModel.toggleWakeWordService()
                PendingMicRequest.NONE -> Unit
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshReadiness()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun requestOrRunVoice() {
        if (uiState.readiness.hasMicrophonePermission) {
            viewModel.toggleVoiceOverlay()
        } else {
            pendingMicRequest = PendingMicRequest.VOICE_OVERLAY
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(uiState.messages.size, uiState.isGenerating) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    val activeModelLabel = remember(uiState.messages) {
        uiState.messages.lastOrNull { !it.modelUsed.isNullOrBlank() }?.modelUsed
    }

    val drawerState = rememberDrawerState(DrawerValue.Closed)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("chat_screen")
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    when (
                        resolveChatEscapeAction(
                            isModalDrawerOpen = drawerState.isOpen,
                            isGenerating = uiState.isGenerating,
                            isSpeaking = uiState.isSpeaking,
                            stage = uiState.stage,
                            voiceStatus = uiState.voiceStatus
                        )
                    ) {
                        ChatEscapeAction.CLOSE_DRAWER -> { scope.launch { drawerState.close() }; true }
                        ChatEscapeAction.STOP_GENERATION -> { viewModel.stopGeneration(persistPartial = true); true }
                        ChatEscapeAction.STOP_SPEAKING -> { viewModel.stopSpeaking(); activeSpokenKey = null; true }
                        ChatEscapeAction.STOP_VOICE -> { viewModel.toggleVoiceOverlay(); true }
                        ChatEscapeAction.NONE -> false
                    }
                } else {
                    false
                }
            }
    ) {
        val isWide = maxWidth >= 840.dp

        val drawerContent: @Composable () -> Unit = {
            ChatSessionsDrawerSheetContent(
                isPermanent = isWide,
                sessions = uiState.sessions,
                activeSessionId = uiState.sessionId,
                searchQuery = uiState.sessionSearchQuery,
                onSearchQueryChange = viewModel::setSessionSearchQuery,
                onNewChat = {
                    viewModel.startNewChat()
                    if (!isWide) scope.launch { drawerState.close() }
                },
                onSelectSession = { sessionId ->
                    viewModel.switchSession(sessionId)
                    if (!isWide) scope.launch { drawerState.close() }
                },
                onTogglePinSession = viewModel::togglePinSession,
                onRenameSession = viewModel::renameSession,
                onDeleteSession = viewModel::deleteSession
            )
        }

        val workspaceContent: @Composable () -> Unit = {
            Box(modifier = Modifier.fillMaxSize()) {
                StudioAmbientBackdrop(subtle = true)
                if (!uiState.isSystemEdgeGlowShowing && uiState.voiceStatus !is MaxAiStatus.Idle) {
                    AuroraEdgeGlow(status = uiState.voiceStatus)
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    SpatialChatTopBar(
                        title = uiState.activeSessionTitle,
                        stage = uiState.stage,
                        hasGeminiKey = uiState.readiness.hasGeminiKey,
                        isPermanentDrawer = isWide,
                        activeModelLabel = activeModelLabel,
                        onBack = onBack,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onNewChat = viewModel::startNewChat,
                        onOpenGeminiSetup = onOpenGeminiSetup,
                        onOpenCommandLibrary = onOpenCommandLibrary,
                        onOpenReadiness = {
                            viewModel.reopenReadinessChecklist()
                            showReadinessSheet = true
                        }
                    )

                    val showReadinessBanner = !uiState.isReadinessBannerDismissed &&
                        (!resolveReadinessIndicatorReady(uiState.readiness) || uiState.showRestrictedSettingsHelp)

                    if (showReadinessBanner) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            ReadinessChecklistBanner(
                                readiness = uiState.readiness,
                                showRestrictedSettingsHint = uiState.showRestrictedSettingsHelp,
                                onOpenChecklist = { showReadinessSheet = true },
                                onDismiss = viewModel::dismissReadinessBanner
                            )
                        }
                    }

                    val recoveryNotice = uiState.accessibilityRecoveryNotice
                    AnimatedVisibility(visible = !recoveryNotice.isNullOrBlank(), enter = fadeIn(), exit = fadeOut()) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            SpatialNoticePill(
                                text = recoveryNotice.orEmpty(),
                                isWarning = true,
                                onDismiss = viewModel::dismissAccessibilityRecoveryNotice
                            )
                        }
                    }

                    val partialTranscript = uiState.livePartialTranscript?.let { formatOverlayTranscriptPreview(it) }
                    AnimatedVisibility(visible = !partialTranscript.isNullOrBlank(), enter = fadeIn(), exit = fadeOut()) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            SpatialNoticePill(text = "Hearing: \"${partialTranscript.orEmpty()}\"")
                        }
                    }

                    if (uiState.messages.isEmpty()) {
                        Box(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            SpatialWelcomeCanvas(
                                starterPrompts = uiState.starterPrompts,
                                hasApiKey = uiState.readiness.hasGeminiKey,
                                voiceStatus = uiState.voiceStatus,
                                onSelectPrompt = { prompt ->
                                    inputText = ""
                                    viewModel.sendMessage(prompt)
                                },
                                onOpenGeminiSetup = onOpenGeminiSetup
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(top = MaxSpacing.sm, bottom = MaxSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(
                                items = uiState.messages,
                                key = { it.stableKey }
                            ) { message ->
                                SpatialMessageRow(
                                    message = message,
                                    isSpeakingThis = uiState.isSpeaking && activeSpokenKey == message.stableKey,
                                    onCopy = { copyPlainText(context, "MAX AI Message", message.content) },
                                    onSpeakToggle = {
                                        if (uiState.isSpeaking && activeSpokenKey == message.stableKey) {
                                            viewModel.stopSpeaking()
                                            activeSpokenKey = null
                                        } else {
                                            activeSpokenKey = message.stableKey
                                            viewModel.speakMessage(message.content)
                                        }
                                    },
                                    onRetry = { viewModel.retryMessage(message.stableKey) },
                                    onEdit = {
                                        editingKey = message.stableKey
                                        editDraft = message.content
                                    },
                                    onDelete = { deletingMessage = message }
                                )
                            }
                        }
                    }

                    if (!uiState.isGenerating && uiState.followUpPrompts.isNotEmpty()) {
                        SpatialFollowUpRow(
                            prompts = uiState.followUpPrompts,
                            onSelect = { prompt ->
                                inputText = ""
                                viewModel.sendMessage(prompt)
                            }
                        )
                    }

                    SpatialChatComposer(
                        text = inputText,
                        isGenerating = uiState.isGenerating,
                        onTextChange = { inputText = it },
                        onSend = {
                            val toSend = inputText.trim()
                            if (toSend.isNotEmpty()) {
                                inputText = ""
                                viewModel.sendMessage(toSend)
                            }
                        },
                        onStop = { viewModel.stopGeneration(persistPartial = true) },
                        onVoiceClick = ::requestOrRunVoice,
                        onOpenCommands = onOpenCommandLibrary
                    )
                }
            }
        }

        if (isWide) {
            PermanentNavigationDrawer(drawerContent = drawerContent) {
                workspaceContent()
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                scrimColor = colors.scrim,
                drawerContent = drawerContent
            ) {
                workspaceContent()
            }
        }
    }

    if (showReadinessSheet) {
        val studioTokens = rememberStudioTokens()
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showReadinessSheet = false },
            sheetState = sheetState,
            containerColor = studioTokens.sheetSurface,
            scrimColor = colors.scrim,
            shape = RoundedCornerShape(topStart = studioTokens.cardRadius, topEnd = studioTokens.cardRadius)
        ) {
            SettingsReadinessSheetContent(
                hasGeminiKey = uiState.readiness.hasGeminiKey,
                hasMicrophonePermission = uiState.readiness.hasMicrophonePermission,
                hasOverlayPermission = uiState.readiness.hasOverlayPermission,
                isAccessibilityEnabled = uiState.readiness.isAccessibilityEnabled,
                isIgnoringBatteryOptimizations = uiState.readiness.isIgnoringBatteryOptimizations,
                showRestrictedSettingsHelp = uiState.showRestrictedSettingsHelp,
                onOpenGeminiSetup = {
                    showReadinessSheet = false
                    onOpenGeminiSetup()
                },
                onRequestMicrophone = {
                    showReadinessSheet = false
                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onOpenOverlaySettings = {
                    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    runCatching { context.startActivity(intent) }
                        .onFailure { Timber.w(it, "Unable to open overlay settings") }
                },
                onOpenAccessibilitySettings = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        .onFailure { Timber.w(it, "Unable to open accessibility settings") }
                },
                onOpenAutostartSettings = {
                    OEMManager.openAutostartSettings(context)
                },
                onOpenAppInfo = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    runCatching { context.startActivity(intent) }
                        .onFailure { Timber.w(it, "Unable to open app details") }
                }
            )
        }
    }

    val currentEditKey = editingKey
    if (currentEditKey != null) {
        AlertDialog(
            onDismissRequest = { editingKey = null },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Edit prompt") },
            text = {
                OutlinedTextField(
                    value = editDraft,
                    onValueChange = { editDraft = it },
                    label = { Text("Prompt") },
                    maxLines = 6,
                    colors = MaxAiFieldDefaults.outlinedColors(colors),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleaned = editDraft.trim()
                        if (cleaned.isNotEmpty()) viewModel.editAndResendMessage(currentEditKey, cleaned)
                        editingKey = null
                    }
                ) {
                    Text("Resend", color = colors.accentText, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingKey = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    val targetDelete = deletingMessage
    if (targetDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingMessage = null },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Delete message?") },
            text = { Text("This removes the message from your encrypted local history.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteMessage(targetDelete.stableKey)
                        deletingMessage = null
                    }
                ) {
                    Text("Delete", color = colors.dangerText, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingMessage = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}
