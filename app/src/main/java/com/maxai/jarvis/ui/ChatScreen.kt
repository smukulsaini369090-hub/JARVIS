package com.maxai.jarvis.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.StateFlow
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.maxai.jarvis.R
import com.maxai.jarvis.overlay.MaxAiStatus
import com.maxai.jarvis.overlay.formatOverlayTranscriptPreview
import com.maxai.jarvis.ui.components.ChatSessionsDrawerSheetContent
import com.maxai.jarvis.ui.components.GroupedInsetContainer
import com.maxai.jarvis.ui.components.IconWell
import com.maxai.jarvis.ui.components.MarkdownRenderer
import com.maxai.jarvis.ui.components.MaxAiFieldDefaults
import com.maxai.jarvis.ui.components.ReadinessChecklistBanner
import com.maxai.jarvis.ui.components.ReadinessExtrasSection
import com.maxai.jarvis.ui.components.ThinkingDotsIndicator
import com.maxai.jarvis.ui.components.copyPlainText
import com.maxai.jarvis.ui.components.formatMessageTime
import com.maxai.jarvis.util.OEMManager
import com.maxai.jarvis.util.RestrictedSettingsHelper
import com.maxai.jarvis.ui.graphics.AudioReactiveOrb
import com.maxai.jarvis.ui.graphics.AuroraEdgeGlow
import com.maxai.jarvis.ui.theme.MaxColors
import com.maxai.jarvis.ui.theme.MaxPalette
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.MotionSpecs
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.floatingChromeGlass
import com.maxai.jarvis.ui.viewmodel.AssistantStage
import com.maxai.jarvis.ui.viewmodel.ChatMessageItem
import com.maxai.jarvis.ui.viewmodel.ChatRole
import com.maxai.jarvis.ui.viewmodel.ChatUiState
import com.maxai.jarvis.ui.viewmodel.ChatViewModel
import com.maxai.jarvis.ui.viewmodel.JarvisReadiness
import com.maxai.jarvis.ui.viewmodel.StarterPrompt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class PendingMicAction {
    NONE,
    VOICE_OVERLAY,
    WAKE_WORD
}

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

@Immutable
private data class WorkspaceRenderArgs(
    val uiState: ChatUiState,
    val activeSpokenKey: String?,
    val isDrawerOpen: Boolean
)

/**
 * Full MAX AI conversational workspace featuring Room v7 multi-session history drawer,
 * streaming GFM Markdown with column-aligned tables/checklists/callouts/syntax highlighting,
 * per-message actions, live voice transcript preview, hardware shortcuts, and Jarvis readiness.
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
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val inputTextState = rememberSaveable { mutableStateOf("") }
    LaunchedEffect(initialDraft) {
        if (!initialDraft.isNullOrBlank()) {
            inputTextState.value = initialDraft
            onInitialDraftConsumed()
        }
    }

    var showReadinessSheet by rememberSaveable { mutableStateOf(false) }
    var pendingMicAction by remember { mutableStateOf(PendingMicAction.NONE) }
    var editingUserKey by rememberSaveable { mutableStateOf<String?>(null) }
    var editDraft by rememberSaveable { mutableStateOf("") }
    var activeSpokenKey by rememberSaveable { mutableStateOf<String?>(null) }

    val editingUserMessage = remember(uiState.messages, editingUserKey) {
        editingUserKey?.let { key -> uiState.messages.firstOrNull { it.stableKey == key } }
    }

    LaunchedEffect(uiState.isSpeaking) {
        if (!uiState.isSpeaking) {
            activeSpokenKey = null
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingMicAction
        pendingMicAction = PendingMicAction.NONE
        viewModel.refreshReadiness()
        if (granted) {
            when (action) {
                PendingMicAction.VOICE_OVERLAY -> viewModel.toggleVoiceOverlay()
                PendingMicAction.WAKE_WORD -> viewModel.toggleWakeWordService()
                PendingMicAction.NONE -> Unit
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshReadiness()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val modalDrawerState = rememberDrawerState(DrawerValue.Closed)
    var isDesktopDrawerOpen by rememberSaveable { mutableStateOf(true) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("chat_screen")
    ) {
        val isWideScreen = maxWidth >= 840.dp
        val effectiveDrawerOpen = if (isWideScreen) isDesktopDrawerOpen else modalDrawerState.isOpen

        BackHandler(enabled = !isWideScreen && modalDrawerState.isOpen) {
            coroutineScope.launch { modalDrawerState.close() }
        }

        val drawerContent: @Composable () -> Unit = {
            ChatSessionsDrawerSheetContent(
                isPermanent = isWideScreen,
                sessions = uiState.sessions,
                activeSessionId = uiState.sessionId,
                searchQuery = uiState.sessionSearchQuery,
                onSearchQueryChange = { viewModel.setSessionSearchQuery(it) },
                onNewChat = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.startNewChat()
                    if (!isWideScreen) coroutineScope.launch { modalDrawerState.close() }
                },
                onSelectSession = { sid ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.switchSession(sid)
                    if (!isWideScreen) coroutineScope.launch { modalDrawerState.close() }
                },
                onTogglePinSession = { sid -> viewModel.togglePinSession(sid) },
                onRenameSession = { sid, title -> viewModel.renameSession(sid, title) },
                onDeleteSession = { sid -> viewModel.deleteSession(sid) }
            )
        }

        val toggleDrawerAction = remember(isWideScreen) {
            {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (isWideScreen) {
                    isDesktopDrawerOpen = !isDesktopDrawerOpen
                } else {
                    coroutineScope.launch {
                        if (modalDrawerState.isOpen) modalDrawerState.close() else modalDrawerState.open()
                    }
                }
                Unit
            }
        }
        val currentToggleDrawerAction by rememberUpdatedState(toggleDrawerAction)
        val currentOnBack by rememberUpdatedState(onBack)
        val currentOnOpenCommandLibrary by rememberUpdatedState(onOpenCommandLibrary)
        val currentOnOpenGeminiSetup by rememberUpdatedState(onOpenGeminiSetup)

        // Preserve LazyListState, scroll offsets, and child Compose slots when switching drawer modes
        val movableWorkspace = remember {
            movableContentOf<WorkspaceRenderArgs> { args ->
                ChatWorkspaceContent(
                    uiState = args.uiState,
                    liveVoiceStatusFlow = viewModel.liveVoiceStatus,
                    inputTextState = inputTextState,
                    activeSpokenKey = args.activeSpokenKey,
                    isDrawerOpen = args.isDrawerOpen,
                    onToggleSpeak = { msg ->
                        if (args.uiState.isSpeaking && args.activeSpokenKey == msg.stableKey) {
                            viewModel.stopSpeaking()
                            activeSpokenKey = null
                        } else {
                            activeSpokenKey = msg.stableKey
                            viewModel.speakMessage(msg.content)
                        }
                    },
                    onBack = { currentOnBack() },
                    onToggleDrawer = { currentToggleDrawerAction() },
                    onOpenReadiness = {
                        viewModel.refreshReadiness()
                        showReadinessSheet = true
                    },
                    onNewChat = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.startNewChat()
                    },
                    onSendPrompt = { prompt ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.sendMessage(prompt)
                    },
                    onStopGeneration = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.stopGeneration()
                    },
                    onRetry = { stableKey ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.retryMessage(stableKey)
                    },
                    onRegenerate = { stableKey ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.regenerateMessage(stableKey)
                    },
                    onRequestEditUserMessage = { msg ->
                        editingUserKey = msg.stableKey
                        editDraft = msg.content
                    },
                    onDeleteMessage = { stableKey ->
                        viewModel.deleteMessage(stableKey)
                    },
                    onShareText = { body ->
                        sharePlainText(context, body)
                    },
                    onMicClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (args.uiState.readiness.hasMicrophonePermission) {
                            viewModel.toggleVoiceOverlay()
                        } else {
                            pendingMicAction = PendingMicAction.VOICE_OVERLAY
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onOpenCommandLibrary = { currentOnOpenCommandLibrary() },
                    onOpenGeminiSetup = { currentOnOpenGeminiSetup() },
                    onDismissReadinessBanner = { viewModel.dismissReadinessBanner() },
                    onOpenAccessibilitySettings = {
                        viewModel.dismissAccessibilityRecoveryNotice()
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                    },
                    onDismissAccessibilityRecovery = { viewModel.dismissAccessibilityRecoveryNotice() }
                )
            }
        }

        val workspaceArgs = WorkspaceRenderArgs(
            uiState = uiState,
            activeSpokenKey = activeSpokenKey,
            isDrawerOpen = effectiveDrawerOpen
        )

        val drawerShellModifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when {
                        event.key == Key.Escape -> {
                            when (
                                resolveChatEscapeAction(
                                    isModalDrawerOpen = !isWideScreen && modalDrawerState.isOpen,
                                    isGenerating = uiState.isGenerating,
                                    isSpeaking = uiState.isSpeaking,
                                    stage = uiState.stage,
                                    voiceStatus = uiState.voiceStatus
                                )
                            ) {
                                ChatEscapeAction.CLOSE_DRAWER -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    coroutineScope.launch { modalDrawerState.close() }
                                    true
                                }
                                ChatEscapeAction.STOP_GENERATION -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.stopGeneration()
                                    true
                                }
                                ChatEscapeAction.STOP_SPEAKING -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.stopSpeaking()
                                    true
                                }
                                ChatEscapeAction.STOP_VOICE -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.toggleVoiceOverlay()
                                    true
                                }
                                ChatEscapeAction.NONE -> false
                            }
                        }
                        event.isCtrlPressed && event.key == Key.N -> {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.startNewChat()
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }

        if (isWideScreen) {
            if (isDesktopDrawerOpen) {
                PermanentNavigationDrawer(
                    modifier = drawerShellModifier,
                    drawerContent = drawerContent
                ) {
                    movableWorkspace(workspaceArgs)
                }
            } else {
                Box(modifier = drawerShellModifier) {
                    movableWorkspace(workspaceArgs)
                }
            }
        } else {
            ModalNavigationDrawer(
                modifier = drawerShellModifier,
                drawerState = modalDrawerState,
                drawerContent = drawerContent
            ) {
                movableWorkspace(workspaceArgs)
            }
        }
    }

    editingUserMessage?.let { target ->
        AlertDialog(
            onDismissRequest = { editingUserKey = null },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Edit Message", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = editDraft,
                        onValueChange = { editDraft = it },
                        minLines = 2,
                        maxLines = 6,
                        label = { Text("Updated prompt") },
                        colors = MaxAiFieldDefaults.outlinedColors(colors),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.editAndResendMessage(target.stableKey, editDraft)
                        editingUserKey = null
                    },
                    enabled = editDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text("Update & Resend")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingUserKey = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    if (showReadinessSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showReadinessSheet = false },
            sheetState = sheetState,
            containerColor = colors.surface,
            contentColor = colors.textPrimary
        ) {
            JarvisReadinessSheetContent(
                readiness = uiState.readiness,
                showRestrictedSettingsHelp = uiState.showRestrictedSettingsHelp,
                onOpenOverlaySettings = {
                    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                        data = "package:${context.packageName}".toUri()
                    }
                    runCatching { context.startActivity(intent) }
                },
                onOpenAccessibilitySettings = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                },
                onRequestMicrophone = {
                    if (uiState.readiness.hasMicrophonePermission) {
                        openAppPermissionSettings(context)
                    } else {
                        pendingMicAction = PendingMicAction.NONE
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onOpenGeminiSetup = {
                    showReadinessSheet = false
                    onOpenGeminiSetup()
                },
                onToggleWakeWordService = {
                    if (!uiState.readiness.hasMicrophonePermission && !uiState.readiness.isWakeWordRunning) {
                        pendingMicAction = PendingMicAction.WAKE_WORD
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        viewModel.toggleWakeWordService()
                    }
                },
                onOpenAutostartSettings = {
                    OEMManager.openAutostartSettings(context)
                },
                onOpenAppInfo = {
                    RestrictedSettingsHelper.openAppDetailsSettings(context)
                }
            )
        }
    }
}

@Composable
private fun ChatWorkspaceContent(
    uiState: ChatUiState,
    liveVoiceStatusFlow: StateFlow<MaxAiStatus>,
    inputTextState: MutableState<String>,
    activeSpokenKey: String?,
    isDrawerOpen: Boolean,
    onToggleSpeak: (ChatMessageItem) -> Unit,
    onBack: () -> Unit,
    onToggleDrawer: () -> Unit,
    onOpenReadiness: () -> Unit,
    onNewChat: () -> Unit,
    onSendPrompt: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onRetry: (String) -> Unit,
    onRegenerate: (String) -> Unit,
    onRequestEditUserMessage: (ChatMessageItem) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onShareText: (String) -> Unit,
    onMicClick: () -> Unit,
    onOpenCommandLibrary: () -> Unit,
    onOpenGeminiSetup: () -> Unit,
    onDismissReadinessBanner: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onDismissAccessibilityRecovery: () -> Unit
) {
    val colors = MaxTheme.colors
    val reducedMotion = MaxTheme.reducedMotion
    val layoutDirection = LocalLayoutDirection.current
    val coroutineScope = rememberCoroutineScope()

    val listState = rememberLazyListState()
    var autoFollow by remember { mutableStateOf(true) }

    LaunchedEffect(uiState.sessionId) {
        autoFollow = true
    }

    val isAtBottom by remember {
        derivedStateOf {
            if (listState.layoutInfo.totalItemsCount == 0) {
                true
            } else {
                !listState.canScrollForward
            }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            Triple(
                listState.isScrollInProgress,
                listState.lastScrolledBackward,
                !listState.canScrollForward
            )
        }.collect { (scrolling, scrolledBack, reachedBottom) ->
            if (scrolling && scrolledBack) {
                autoFollow = false
            } else if (reachedBottom) {
                autoFollow = true
            }
        }
    }

    var previousCount by remember { mutableIntStateOf(0) }
    val currentAutoFollow by rememberUpdatedState(autoFollow)
    val currentMessagesCount by rememberUpdatedState(uiState.messages.size)
    val currentLastContentLength by rememberUpdatedState(uiState.messages.lastOrNull()?.content?.length ?: 0)

    LaunchedEffect(uiState.sessionId, uiState.messages.size, uiState.isGenerating) {
        val count = uiState.messages.size
        if (count > 0) {
            val userAddedMessage = count > previousCount && uiState.messages.lastOrNull()?.role != ChatRole.ERROR
            if (userAddedMessage) {
                autoFollow = true
            }
            if (autoFollow || userAddedMessage) {
                val bottomAnchorIndex = count
                if (uiState.isGenerating) {
                    listState.scrollToItem(bottomAnchorIndex)
                } else {
                    listState.animateScrollToItem(bottomAnchorIndex)
                }
            }
        } else {
            autoFollow = true
        }
        previousCount = count
    }

    LaunchedEffect(uiState.sessionId, uiState.isGenerating, listState) {
        if (!uiState.isGenerating) return@LaunchedEffect
        var lastScrolledLength = -1
        snapshotFlow { currentLastContentLength }
            .collect { length ->
                if (length != lastScrolledLength && currentAutoFollow && currentMessagesCount > 0) {
                    lastScrolledLength = length
                    listState.scrollToItem(currentMessagesCount)
                }
            }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        VisualVibe.LiquidBackground()

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing.only(
                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
            ),
            topBar = {
                ChatTopBar(
                    stage = uiState.stage,
                    sessionTitle = uiState.activeSessionTitle,
                    readiness = uiState.readiness,
                    isDrawerOpen = isDrawerOpen,
                    onBack = onBack,
                    onToggleDrawer = onToggleDrawer,
                    onOpenReadiness = onOpenReadiness,
                    onNewChat = onNewChat
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = innerPadding.calculateTopPadding(),
                        start = innerPadding.calculateStartPadding(layoutDirection),
                        end = innerPadding.calculateEndPadding(layoutDirection)
                    )
            ) {
                if (!uiState.isReadinessBannerDismissed) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        ReadinessChecklistBanner(
                            readiness = uiState.readiness,
                            showRestrictedSettingsHint = uiState.showRestrictedSettingsHelp,
                            onOpenChecklist = onOpenReadiness,
                            onDismiss = onDismissReadinessBanner
                        )
                    }
                }
                uiState.accessibilityRecoveryNotice?.let { noticeText ->
                    AccessibilityRecoveryCard(
                        message = noticeText,
                        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                        onDismiss = onDismissAccessibilityRecovery
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (uiState.messages.isEmpty()) {
                        ChatEmptyState(
                            readiness = uiState.readiness,
                            starterPrompts = uiState.starterPrompts,
                            onSelectStarter = onSendPrompt,
                            onOpenGeminiSetup = onOpenGeminiSetup,
                            onOpenCommandLibrary = onOpenCommandLibrary
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                horizontal = MaxSpacing.screenHorizontal,
                                vertical = MaxSpacing.lg
                            ),
                            verticalArrangement = Arrangement.spacedBy(MaxSpacing.lg)
                        ) {
                            items(
                                items = uiState.messages,
                                key = { it.stableKey },
                                contentType = { it.role }
                            ) { item ->
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .widthIn(max = MaxSpacing.readingMaxWidth)
                                            .fillMaxWidth()
                                    ) {
                                        when (item.role) {
                                            ChatRole.USER -> UserMessageBubble(
                                                message = item,
                                                onEdit = { onRequestEditUserMessage(item) },
                                                onDelete = { onDeleteMessage(item.stableKey) }
                                            )
                                            ChatRole.ASSISTANT -> AssistantMessageBlock(
                                                message = item,
                                                stage = uiState.stage,
                                                isCurrentlySpoken = uiState.isSpeaking && activeSpokenKey == item.stableKey,
                                                onToggleSpeak = { onToggleSpeak(item) },
                                                onRegenerate = { onRegenerate(item.stableKey) },
                                                onShare = { onShareText(item.content) }
                                            )
                                            ChatRole.ERROR -> ChatErrorCard(
                                                message = item,
                                                onRetry = { onRetry(item.stableKey) },
                                                onOpenGeminiSetup = onOpenGeminiSetup
                                            )
                                        }
                                    }
                                }
                            }
                            item(key = "chat_bottom_anchor", contentType = "anchor") {
                                Spacer(Modifier.height(1.dp))
                            }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = !isAtBottom && uiState.messages.isNotEmpty(),
                        enter = fadeIn(
                            animationSpec = MotionSpecs.iosFloatSpring(reducedMotion)
                        ) + scaleIn(
                            initialScale = 0.86f,
                            animationSpec = MotionSpecs.iosFloatSpring(reducedMotion)
                        ),
                        exit = fadeOut(
                            animationSpec = MotionSpecs.standardTween(
                                durationMs = MotionSpecs.FeedbackDurationMs,
                                reducedMotion = reducedMotion
                            )
                        ) + scaleOut(
                            targetScale = 0.86f,
                            animationSpec = MotionSpecs.standardTween(
                                durationMs = MotionSpecs.FeedbackDurationMs,
                                reducedMotion = reducedMotion
                            )
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = MaxSpacing.lg, bottom = MaxSpacing.sm)
                    ) {
                        SmallFloatingActionButton(
                            onClick = {
                                autoFollow = true
                                coroutineScope.launch {
                                    listState.animateScrollToItem(uiState.messages.size)
                                }
                            },
                            modifier = Modifier.defaultMinSize(
                                minWidth = MaxSpacing.touchTargetMin,
                                minHeight = MaxSpacing.touchTargetMin
                            ),
                            shape = CircleShape,
                            containerColor = colors.surfaceElevated,
                            contentColor = colors.textPrimary
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.chat_scroll_to_bottom)
                            )
                        }
                    }
                }

                if (uiState.followUpPrompts.isNotEmpty() && !uiState.isGenerating) {
                    FollowUpPromptStrip(
                        prompts = uiState.followUpPrompts,
                        onSelectPrompt = onSendPrompt
                    )
                }

                val livePartial = uiState.livePartialTranscript
                if (uiState.stage == AssistantStage.LISTENING && !livePartial.isNullOrBlank()) {
                    LiveTranscriptCaption(transcript = livePartial)
                }

                ChatInputBar(
                    inputTextState = inputTextState,
                    isGenerating = uiState.isGenerating,
                    stage = uiState.stage,
                    onSendPrompt = onSendPrompt,
                    onStopGeneration = onStopGeneration,
                    onMicClick = onMicClick
                )
            }
        }

        ChatInAppEdgeGlowOverlay(
            stage = uiState.stage,
            isSystemEdgeGlowShowing = uiState.isSystemEdgeGlowShowing,
            liveVoiceStatusFlow = liveVoiceStatusFlow
        )
    }
}

@Composable
private fun ChatInAppEdgeGlowOverlay(
    stage: AssistantStage,
    isSystemEdgeGlowShowing: Boolean,
    liveVoiceStatusFlow: StateFlow<MaxAiStatus>
) {
    val liveVoiceStatus by liveVoiceStatusFlow.collectAsStateWithLifecycle()
    val inAppAuraStatus = when {
        liveVoiceStatus != MaxAiStatus.Idle && !isSystemEdgeGlowShowing -> liveVoiceStatus
        liveVoiceStatus == MaxAiStatus.Idle && stage == AssistantStage.STREAMING ->
            MaxAiStatus.Processing(0.45f)
        else -> MaxAiStatus.Idle
    }
    if (inAppAuraStatus != MaxAiStatus.Idle) {
        AuroraEdgeGlow(
            status = inAppAuraStatus,
            cornerRadius = 12.dp,
            modifier = Modifier.fillMaxSize()
        )
    }
}

internal fun resolveReadinessIndicatorReady(readiness: JarvisReadiness): Boolean =
    readiness.hasOverlayPermission &&
        readiness.isAccessibilityEnabled &&
        readiness.hasMicrophonePermission &&
        readiness.hasGeminiKey

internal fun resolveChatTopBarDotColor(
    stage: AssistantStage,
    hasGeminiKey: Boolean,
    colors: MaxColors
): Color = when (stage) {
    AssistantStage.READY -> if (hasGeminiKey) colors.success else colors.warning
    AssistantStage.LISTENING -> if (colors.isDark) MaxPalette.AuroraCyan else colors.accent
    AssistantStage.PROCESSING -> if (colors.isDark) MaxPalette.AuroraBlue else colors.accent
    AssistantStage.STREAMING -> if (colors.isDark) MaxPalette.AuroraCyan else colors.accent
    AssistantStage.ERROR -> colors.dangerText
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatTopBar(
    stage: AssistantStage,
    sessionTitle: String,
    readiness: JarvisReadiness,
    isDrawerOpen: Boolean,
    onBack: () -> Unit,
    onToggleDrawer: () -> Unit,
    onOpenReadiness: () -> Unit,
    onNewChat: () -> Unit
) {
    val colors = MaxTheme.colors
    val stageColor = resolveChatTopBarDotColor(stage, readiness.hasGeminiKey, colors)
    val coreReady = resolveReadinessIndicatorReady(readiness)
    val statusText = if (stage == AssistantStage.READY && !readiness.hasGeminiKey) {
        "${stringResource(R.string.chat_brand_title)} • Local mode"
    } else {
        "${stringResource(R.string.chat_brand_title)} • ${stage.label}"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .floatingChromeGlass(shape = RoundedCornerShape(0.dp), borderWidth = 0.75.dp),
        color = Color.Transparent,
        contentColor = colors.textPrimary
    ) {
        TopAppBar(
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = sessionTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceRaised.copy(alpha = 0.8f),
                        border = BorderStroke(0.5.dp, colors.borderHairline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                modifier = Modifier.size(6.dp),
                                shape = CircleShape,
                                color = stageColor
                            ) {}
                            Text(
                                text = statusText,
                                style = MaxTypographyExtras.TabularLabel,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.defaultMinSize(
                        minWidth = MaxSpacing.touchTargetMin,
                        minHeight = MaxSpacing.touchTargetMin
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Navigate back",
                        tint = colors.textPrimary
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = onToggleDrawer,
                    modifier = Modifier.defaultMinSize(
                        minWidth = MaxSpacing.touchTargetMin,
                        minHeight = MaxSpacing.touchTargetMin
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forum,
                        contentDescription = if (isDrawerOpen) "Close conversation drawer" else "Open conversation drawer",
                        tint = colors.textPrimary
                    )
                }
                IconButton(
                    onClick = onOpenReadiness,
                    modifier = Modifier.defaultMinSize(
                        minWidth = MaxSpacing.touchTargetMin,
                        minHeight = MaxSpacing.touchTargetMin
                    )
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.chat_readiness_title),
                            tint = colors.textPrimary
                        )
                        Surface(
                            modifier = Modifier.size(8.dp),
                            shape = CircleShape,
                            color = if (coreReady) colors.success else colors.warning
                        ) {}
                    }
                }
                IconButton(
                    onClick = onNewChat,
                    modifier = Modifier.defaultMinSize(
                        minWidth = MaxSpacing.touchTargetMin,
                        minHeight = MaxSpacing.touchTargetMin
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddComment,
                        contentDescription = stringResource(R.string.chat_new_session),
                        tint = colors.textPrimary
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                titleContentColor = colors.textPrimary
            )
        )
    }
}

@Composable
private fun FollowUpPromptStrip(
    prompts: List<String>,
    onSelectPrompt: (String) -> Unit
) {
    val colors = MaxTheme.colors
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = MaxSpacing.readingMaxWidth)
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
        ) {
            prompts.forEach { label ->
                SuggestionChip(
                    onClick = { onSelectPrompt(label) },
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = colors.accentText,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = { Text(label, maxLines = 1) },
                    shape = RoundedCornerShape(MaxRadii.pill),
                    colors = SuggestionChipDefaults.suggestionChipColors(
                        containerColor = colors.surfaceRaised,
                        labelColor = colors.textPrimary
                    ),
                    border = BorderStroke(1.dp, colors.borderHairline)
                )
            }
        }
    }
}

@Composable
private fun LiveTranscriptCaption(transcript: String) {
    val colors = MaxTheme.colors
    val displayTranscript = remember(transcript) {
        formatOverlayTranscriptPreview(transcript, maxChars = 140) ?: transcript
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.xs),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = MaxSpacing.readingMaxWidth)
                .fillMaxWidth(),
            shape = RoundedCornerShape(MaxRadii.control),
            color = colors.accentSubtle,
            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = MaxSpacing.md, vertical = MaxSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = colors.onAccentSubtle,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = displayTranscript,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onAccentSubtle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun ChatEmptyState(
    readiness: JarvisReadiness,
    starterPrompts: List<StarterPrompt>,
    onSelectStarter: (String) -> Unit,
    onOpenGeminiSetup: () -> Unit,
    onOpenCommandLibrary: () -> Unit
) {
    val colors = MaxTheme.colors

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.xl),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = MaxSpacing.readingMaxWidth)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(MaxSpacing.lg)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
            ) {
                AudioReactiveOrb(
                    status = MaxAiStatus.Idle,
                    orbSize = 54.dp
                )
                Spacer(Modifier.height(MaxSpacing.xs))
                Text(
                    text = stringResource(R.string.chat_empty_headline),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.chat_empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }

            GroupedInsetContainer {
                starterPrompts.forEachIndexed { idx, starter ->
                    if (idx > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 60.dp),
                            thickness = 0.75.dp,
                            color = colors.dividerInset
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .combinedClickable(onClick = { onSelectStarter(starter.prompt) })
                            .padding(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                    ) {
                        IconWell(
                            icon = if (idx % 2 == 0) Icons.Rounded.AutoAwesome else Icons.Rounded.Explore,
                            containerColor = colors.accentSubtle,
                            tint = colors.accentText,
                            size = 32.dp,
                            iconSize = 18.dp
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = starter.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary
                            )
                            Text(
                                text = starter.prompt,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
            ) {
                if (!readiness.hasGeminiKey) {
                    Button(
                        onClick = onOpenGeminiSetup,
                        modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                        shape = RoundedCornerShape(MaxRadii.control),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        )
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(MaxSpacing.xs))
                        Text("Configure Cloud Key")
                    }
                }
                OutlinedButton(
                    onClick = onOpenCommandLibrary,
                    modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                    shape = RoundedCornerShape(MaxRadii.control),
                    border = BorderStroke(1.dp, colors.borderStrong),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary)
                ) {
                    Icon(Icons.Rounded.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(MaxSpacing.xs))
                    Text("Command Library")
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UserMessageBubble(
    message: ChatMessageItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaxTheme.colors
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box {
            Surface(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .combinedClickable(
                        onClick = {},
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuExpanded = true
                        }
                    )
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction("Copy message") {
                                copyPlainText(context, label = "User Prompt", text = message.content)
                                true
                            },
                            CustomAccessibilityAction("Edit and resend") {
                                onEdit()
                                true
                            },
                            CustomAccessibilityAction("Delete message") {
                                onDelete()
                                true
                            }
                        )
                    },
                shape = RoundedCornerShape(
                    topStart = MaxRadii.group,
                    topEnd = MaxRadii.group,
                    bottomStart = MaxRadii.group,
                    bottomEnd = MaxRadii.inner
                ),
                color = colors.accentSubtle,
                border = BorderStroke(0.75.dp, colors.accentText.copy(alpha = 0.22f))
            ) {
                SelectionContainer {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onAccentSubtle,
                        modifier = Modifier.padding(
                            horizontal = MaxSpacing.lg,
                            vertical = MaxSpacing.md
                        )
                    )
                }
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Copy") },
                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        copyPlainText(context, label = "User Prompt", text = message.content)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                )
                DropdownMenuItem(
                    text = { Text("Edit & Resend") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onEdit()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Delete", color = colors.dangerText) },
                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = colors.dangerText) },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }

        Text(
            text = formatMessageTime(message.timestamp),
            style = MaxTypographyExtras.TabularLabel,
            color = colors.textMuted,
            modifier = Modifier.padding(end = 4.dp)
        )
    }
}

@Composable
private fun AssistantMessageBlock(
    message: ChatMessageItem,
    stage: AssistantStage,
    isCurrentlySpoken: Boolean,
    onToggleSpeak: () -> Unit,
    onRegenerate: () -> Unit,
    onShare: () -> Unit
) {
    val colors = MaxTheme.colors
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
        ) {
            AudioReactiveOrb(
                status = if (message.isStreaming) MaxAiStatus.Processing(0.45f) else MaxAiStatus.Idle,
                orbSize = 20.dp
            )
            Text(
                text = stringResource(R.string.chat_brand_title),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            message.modelUsed?.let { model ->
                Text(
                    text = model,
                    style = MaxTypographyExtras.CodeLanguageLabel,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            Text(
                text = formatMessageTime(message.timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
        }

        if (message.isStreaming && message.content.isEmpty()) {
            ThinkingDotsIndicator(
                label = if (stage == AssistantStage.STREAMING) "Thinking…" else "${stage.label}…",
                modifier = Modifier.padding(vertical = MaxSpacing.xs)
            )
        } else {
            MarkdownRenderer(
                markdown = message.content,
                isStreaming = message.isStreaming
            )
        }

        if (!message.isStreaming && message.content.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        copyPlainText(context, label = "MAX AI Response", text = message.content)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        copied = true
                    },
                    modifier = Modifier.defaultMinSize(
                        minWidth = MaxSpacing.touchTargetMin,
                        minHeight = MaxSpacing.touchTargetMin
                    ),
                    contentPadding = PaddingValues(horizontal = MaxSpacing.sm, vertical = MaxSpacing.xs)
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = if (copied) "Response copied" else "Copy response",
                        modifier = Modifier.size(16.dp),
                        tint = if (copied) colors.success else colors.textMuted
                    )
                    Spacer(Modifier.width(MaxSpacing.xs))
                    Text(
                        text = if (copied) "Copied" else "Copy",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (copied) colors.success else colors.textMuted
                    )
                }

                IconButton(
                    onClick = onToggleSpeak,
                    modifier = Modifier.size(MaxSpacing.touchTargetMin)
                ) {
                    Icon(
                        imageVector = if (isCurrentlySpoken) {
                            Icons.Rounded.StopCircle
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        },
                        contentDescription = if (isCurrentlySpoken) "Stop reading response" else "Read response aloud",
                        modifier = Modifier.size(18.dp),
                        tint = if (isCurrentlySpoken) colors.accentText else colors.textMuted
                    )
                }

                IconButton(
                    onClick = onRegenerate,
                    modifier = Modifier.size(MaxSpacing.touchTargetMin)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Regenerate response",
                        modifier = Modifier.size(18.dp),
                        tint = colors.textMuted
                    )
                }

                IconButton(
                    onClick = onShare,
                    modifier = Modifier.size(MaxSpacing.touchTargetMin)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share response",
                        modifier = Modifier.size(18.dp),
                        tint = colors.textMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatErrorCard(
    message: ChatMessageItem,
    onRetry: () -> Unit,
    onOpenGeminiSetup: () -> Unit
) {
    val colors = MaxTheme.colors
    val mentionsKey = message.content.contains("key", ignoreCase = true)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(MaxRadii.card),
        color = colors.dangerContainer,
        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(MaxSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = "Error",
                    tint = colors.dangerText,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onDangerContainer,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)) {
                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier.defaultMinSize(
                        minWidth = MaxSpacing.touchTargetMin,
                        minHeight = MaxSpacing.touchTargetMin
                    ),
                    shape = RoundedCornerShape(MaxRadii.control),
                    border = BorderStroke(1.dp, colors.dangerText.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onDangerContainer)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(MaxSpacing.xs))
                    Text("Retry")
                }
                if (mentionsKey) {
                    TextButton(
                        onClick = onOpenGeminiSetup,
                        modifier = Modifier.defaultMinSize(
                            minWidth = MaxSpacing.touchTargetMin,
                            minHeight = MaxSpacing.touchTargetMin
                        )
                    ) {
                        Text("Cloud Key setup", color = colors.accentText)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatInputBar(
    inputTextState: MutableState<String>,
    isGenerating: Boolean,
    stage: AssistantStage,
    onSendPrompt: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onMicClick: () -> Unit
) {
    val text = inputTextState.value
    val onTextChange: (String) -> Unit = remember(inputTextState) {
        { updated -> inputTextState.value = updated }
    }
    val onSend: () -> Unit = remember(inputTextState, onSendPrompt) {
        {
            val prompt = inputTextState.value.trim()
            if (prompt.isNotEmpty()) {
                inputTextState.value = ""
                onSendPrompt(prompt)
            }
        }
    }
    val colors = MaxTheme.colors
    val isListening = stage == AssistantStage.LISTENING || stage == AssistantStage.PROCESSING
    val sendEnabled = text.isNotBlank()
    val listeningInkColor = if (colors.isDark) MaxPalette.AuroraCyan else colors.accentText
    val listeningBorderColor = if (colors.isDark) {
        MaxPalette.AuroraCyan.copy(alpha = 0.5f)
    } else {
        colors.accent.copy(alpha = 0.7f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = MaxSpacing.md, vertical = MaxSpacing.sm),
        contentAlignment = Alignment.Center
    ) {
        val capsuleShape = RoundedCornerShape(MaxRadii.composer)
        Surface(
            modifier = Modifier
                .widthIn(max = MaxSpacing.readingMaxWidth)
                .fillMaxWidth()
                .floatingChromeGlass(shape = capsuleShape, borderWidth = if (isListening) 1.25.dp else 0.75.dp),
            shape = capsuleShape,
            color = Color.Transparent,
            border = if (isListening) BorderStroke(1.25.dp, listeningBorderColor) else null
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MaxSpacing.sm, vertical = 6.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
            ) {
                IconButton(
                    onClick = onMicClick,
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = MaxSpacing.touchTargetMin,
                            minHeight = MaxSpacing.touchTargetMin
                        )
                        .background(
                            color = if (isListening) colors.accentSubtle else Color.Transparent,
                            shape = CircleShape
                        )
                        .semantics {
                            contentDescription = if (isListening) "Stop voice input" else "Start voice input"
                        }
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = if (isListening) listeningInkColor else colors.textSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                        .padding(horizontal = MaxSpacing.xs, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    val hintText = if (isListening) {
                        "Listening — speak now…"
                    } else {
                        stringResource(R.string.chat_input_placeholder)
                    }
                    if (text.isEmpty()) {
                        Text(
                            text = hintText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = onTextChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                contentDescription = "Message MAX AI"
                            }
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown) {
                                    when {
                                        event.key == Key.Escape && isGenerating -> {
                                            onStopGeneration()
                                            true
                                        }
                                        (event.key == Key.Enter || event.key == Key.NumPadEnter) &&
                                            (!event.isShiftPressed || event.isCtrlPressed) &&
                                            !isGenerating &&
                                            text.isNotBlank() -> {
                                            onSend()
                                            true
                                        }
                                        else -> false
                                    }
                                } else {
                                    false
                                }
                            },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.accentText),
                        maxLines = 5,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences
                        )
                    )
                }

                val composerReducedMotion = MaxTheme.reducedMotion
                AnimatedContent(
                    targetState = isGenerating,
                    transitionSpec = {
                        fadeIn(MotionSpecs.standardTween(140, composerReducedMotion)) togetherWith
                            fadeOut(MotionSpecs.standardTween(140, composerReducedMotion))
                    },
                    label = "sendStopMorph"
                ) { generating ->
                    if (generating) {
                        FilledIconButton(
                            onClick = onStopGeneration,
                            modifier = Modifier.defaultMinSize(
                                minWidth = MaxSpacing.touchTargetMin,
                                minHeight = MaxSpacing.touchTargetMin
                            ),
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = colors.dangerContainer,
                                contentColor = colors.onDangerContainer
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Stop generation"
                            )
                        }
                    } else {
                        FilledIconButton(
                            onClick = onSend,
                            enabled = sendEnabled,
                            modifier = Modifier.defaultMinSize(
                                minWidth = MaxSpacing.touchTargetMin,
                                minHeight = MaxSpacing.touchTargetMin
                            ),
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent,
                                disabledContainerColor = colors.surfaceElevated,
                                disabledContentColor = colors.textMuted
                            )
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send message"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JarvisReadinessSheetContent(
    readiness: JarvisReadiness,
    showRestrictedSettingsHelp: Boolean,
    onOpenOverlaySettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestMicrophone: () -> Unit,
    onOpenGeminiSetup: () -> Unit,
    onToggleWakeWordService: () -> Unit,
    onOpenAutostartSettings: () -> Unit,
    onOpenAppInfo: () -> Unit
) {
    val colors = MaxTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.md),
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
    ) {
        Text(
            text = stringResource(R.string.chat_readiness_title),
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary
        )
        Text(
            text = "Live permissions and background service health for voice and screen automation.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        ReadinessRow(
            icon = Icons.Rounded.Layers,
            title = "Overlay permission",
            statusLabel = if (readiness.hasOverlayPermission) "Ready" else "Optional",
            isReady = readiness.hasOverlayPermission,
            actionLabel = if (readiness.hasOverlayPermission) "Review" else "Enable",
            onAction = onOpenOverlaySettings,
            isOptional = true
        )
        ReadinessRow(
            icon = Icons.Rounded.AccessibilityNew,
            title = "Accessibility service",
            statusLabel = if (readiness.isAccessibilityEnabled) "Active" else "Optional",
            isReady = readiness.isAccessibilityEnabled,
            actionLabel = if (readiness.isAccessibilityEnabled) "Settings" else "Enable",
            onAction = onOpenAccessibilitySettings,
            isOptional = true
        )
        ReadinessRow(
            icon = Icons.Rounded.Mic,
            title = "Microphone",
            statusLabel = if (readiness.hasMicrophonePermission) "Granted" else "Required",
            isReady = readiness.hasMicrophonePermission,
            actionLabel = if (readiness.hasMicrophonePermission) "Manage" else "Grant",
            onAction = onRequestMicrophone
        )
        ReadinessRow(
            icon = Icons.Rounded.Key,
            title = "Cloud Gemini key",
            statusLabel = if (readiness.hasGeminiKey) "Configured" else "Missing",
            isReady = readiness.hasGeminiKey,
            actionLabel = if (readiness.hasGeminiKey) "Edit" else "Setup",
            onAction = onOpenGeminiSetup
        )

        HorizontalDivider(color = colors.borderHairline)

        Surface(
            shape = RoundedCornerShape(MaxRadii.card),
            color = colors.surfaceRaised,
            border = BorderStroke(1.dp, colors.borderHairline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Wake-word service",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (readiness.isWakeWordRunning) "Running (offline Vosk)" else "Stopped",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (readiness.isWakeWordRunning) colors.success else colors.textMuted
                    )
                }
                Button(
                    onClick = onToggleWakeWordService,
                    modifier = Modifier.defaultMinSize(
                        minWidth = MaxSpacing.touchTargetMin,
                        minHeight = MaxSpacing.touchTargetMin
                    ),
                    shape = RoundedCornerShape(MaxRadii.control),
                    colors = if (readiness.isWakeWordRunning) {
                        ButtonDefaults.buttonColors(
                            containerColor = colors.dangerContainer,
                            contentColor = colors.onDangerContainer
                        )
                    } else {
                        ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        )
                    }
                ) {
                    Text(if (readiness.isWakeWordRunning) "Stop" else "Start")
                }
            }
        }

        ReadinessExtrasSection(
            isIgnoringBatteryOptimizations = readiness.isIgnoringBatteryOptimizations,
            showRestrictedSettingsHelp = showRestrictedSettingsHelp,
            onOpenAutostartSettings = onOpenAutostartSettings,
            onOpenAppInfo = onOpenAppInfo
        )

        Spacer(Modifier.height(MaxSpacing.sm))
    }
}

@Composable
private fun AccessibilityRecoveryCard(
    message: String,
    onOpenAccessibilitySettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaxTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.xs),
        shape = RoundedCornerShape(MaxRadii.card),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.accentText.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md),
            verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccessibilityNew,
                    contentDescription = null,
                    tint = colors.accentText,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(
                        minWidth = MaxSpacing.touchTargetMin,
                        minHeight = MaxSpacing.touchTargetMin
                    )
                ) {
                    Text("Dismiss", color = colors.textSecondary)
                }
                Spacer(Modifier.width(MaxSpacing.sm))
                Button(
                    onClick = onOpenAccessibilitySettings,
                    modifier = Modifier.defaultMinSize(
                        minWidth = MaxSpacing.touchTargetMin,
                        minHeight = MaxSpacing.touchTargetMin
                    ),
                    shape = RoundedCornerShape(MaxRadii.control),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text("Enable Accessibility")
                }
            }
        }
    }
}

@Composable
private fun ReadinessRow(
    icon: ImageVector,
    title: String,
    statusLabel: String,
    isReady: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    isOptional: Boolean = false
) {
    val colors = MaxTheme.colors
    Surface(
        onClick = onAction,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(MaxRadii.card),
        color = colors.surfaceRaised,
        border = BorderStroke(1.dp, colors.borderHairline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                .padding(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isReady) colors.success else colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary
                )
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        isReady -> colors.success
                        isOptional -> colors.textSecondary
                        else -> colors.warningText
                    }
                )
            }
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = colors.accentText
            )
        }
    }
}

private fun openAppPermissionSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
    }
    runCatching { context.startActivity(intent) }
}

private fun sharePlainText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Share response"))
    }
}
