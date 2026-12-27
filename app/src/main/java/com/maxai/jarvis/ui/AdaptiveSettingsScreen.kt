package com.maxai.jarvis.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.maxai.jarvis.BuildConfig
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.ui.components.AppUpdateDialog
import com.maxai.jarvis.ui.components.RestrictedSettingsGuideCard
import com.maxai.jarvis.ui.components.SettingsReadinessSheetContent
import com.maxai.jarvis.ui.components.ThemeSwatchPicker
import com.maxai.jarvis.ui.components.iosPressScale
import com.maxai.jarvis.ui.settings.GroupedSettingsNavRow
import com.maxai.jarvis.ui.settings.GroupedSettingsToggleRow
import com.maxai.jarvis.ui.settings.UserMonogramAvatar
import com.maxai.jarvis.ui.studio.StudioAmbientBackdrop
import com.maxai.jarvis.ui.studio.StudioBrandMarkTile
import com.maxai.jarvis.ui.studio.StudioDivider
import com.maxai.jarvis.ui.studio.StudioGlassCard
import com.maxai.jarvis.ui.studio.StudioGradientButton
import com.maxai.jarvis.ui.studio.StudioReveal
import com.maxai.jarvis.ui.studio.StudioSearchBar
import com.maxai.jarvis.ui.studio.StudioSectionLabel
import com.maxai.jarvis.ui.studio.rememberStudioTokens
import com.maxai.jarvis.ui.studio.studioGlassSurface
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.MotionSpecs
import com.maxai.jarvis.ui.viewmodel.SettingsUpdateState
import com.maxai.jarvis.ui.viewmodel.SettingsViewModel
import com.maxai.jarvis.util.CompatibilityManager
import com.maxai.jarvis.util.OEMManager
import com.maxai.jarvis.util.RestrictedSettingsHelper
import com.maxai.jarvis.util.SystemPromptRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Studio DNA Settings Hub calibrated 1:1 with SplashScreen.kt and JarvisAuthScreen.kt:
 * Obsidian pitch-black AMOLED (#000000) with Violet/Champagne orbs in dark mode,
 * Warm Porcelain Alabaster (#F8F7F4) with Indigo/Sky orbs in light mode,
 * single-level floating glass cards with 1dp top specular rim, and calm breathing room.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AdaptiveSettingsScreen(
    onNavigateToChat: () -> Unit = {},
    onNavigateToLibrary: () -> Unit,
    onNavigateToGemini: () -> Unit,
    onNavigateToKnowledgeBase: () -> Unit,
    onNavigateToSuggestions: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToHelp: () -> Unit,
    onNavigateToPrivacy: () -> Unit = {},
    onNavigateToTerms: () -> Unit = {},
    geminiKeyManager: GeminiKeyManager? = null,
    promptRegistry: SystemPromptRegistry? = null,
    onSelectCommandForChat: (String) -> Unit = { onNavigateToChat() },
    onCreateCustomCommand: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val navigator = rememberListDetailPaneScaffoldNavigator<String>()
    val coroutineScope = rememberCoroutineScope()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val isDualPane = navigator.scaffoldDirective.maxHorizontalPartitions > 1
    val saveableStateHolder = rememberSaveableStateHolder()
    val parentViewModelStoreOwner = LocalViewModelStoreOwner.current
    val paneViewModelStores = remember { mutableMapOf<String, ViewModelStore>() }
    val reactiveHasGeminiKey by (
        geminiKeyManager?.hasValidKeyFlow ?: MutableStateFlow(false)
    ).collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        onDispose {
            paneViewModelStores.values.forEach { it.clear() }
            paneViewModelStores.clear()
        }
    }

    fun openDetailOrNavigate(detailKey: String, compactNavigate: () -> Unit) {
        if (isDualPane) {
            if (navigator.currentDestination?.contentKey == detailKey) return
            paneViewModelStores.remove(detailKey)?.clear()
            saveableStateHolder.removeState(detailKey)
            coroutineScope.launch {
                navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, detailKey)
            }
        } else {
            compactNavigate()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshStatus()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ListDetailPaneScaffold(
        directive = navigator.scaffoldDirective,
        value = navigator.scaffoldValue,
        listPane = {
            AnimatedPane {
                SettingsListPane(
                    status = status,
                    hasGeminiKey = reactiveHasGeminiKey,
                    selectedDetailKey = if (isDualPane) navigator.currentDestination?.contentKey else null,
                    onNavigateToChat = onNavigateToChat,
                    onNavigateToLibrary = { openDetailOrNavigate("library", onNavigateToLibrary) },
                    onNavigateToGemini = { openDetailOrNavigate("gemini", onNavigateToGemini) },
                    onNavigateToKnowledgeBase = { openDetailOrNavigate("knowledge", onNavigateToKnowledgeBase) },
                    onNavigateToSuggestions = { openDetailOrNavigate("suggestions", onNavigateToSuggestions) },
                    onNavigateToProfile = { openDetailOrNavigate("profile", onNavigateToProfile) },
                    onNavigateToHelp = { openDetailOrNavigate("help", onNavigateToHelp) },
                    onNavigateToPrivacy = { openDetailOrNavigate("privacy", onNavigateToPrivacy) },
                    onNavigateToTerms = { openDetailOrNavigate("terms", onNavigateToTerms) },
                    onCreateCustomCommand = onCreateCustomCommand,
                    settingsViewModel = viewModel
                )
            }
        },
        detailPane = {
            AnimatedPane {
                val activeKey = navigator.currentDestination?.contentKey
                val backToList: () -> Unit = {
                    coroutineScope.launch { navigator.navigateBack() }
                }
                if (activeKey == null) {
                    WelcomeDetailPane(onNavigateToChat = onNavigateToChat, onNavigateToGemini = onNavigateToGemini)
                } else {
                    val owner = remember(activeKey) {
                        val store = paneViewModelStores.getOrPut(activeKey) { ViewModelStore() }
                        object : ViewModelStoreOwner {
                            override val viewModelStore: ViewModelStore = store
                        }
                    }
                    CompositionLocalProvider(
                        LocalViewModelStoreOwner provides (if (isDualPane) owner else (parentViewModelStoreOwner ?: owner))
                    ) {
                        saveableStateHolder.SaveableStateProvider(activeKey) {
                            when (activeKey) {
                                "library" -> CommandsLibraryScreen(
                                    onBack = backToList,
                                    onCommandSelected = onSelectCommandForChat,
                                    onCreateCustomCommand = onCreateCustomCommand
                                )
                                "gemini" -> if (geminiKeyManager != null) {
                                    GeminiSetupScreen(
                                        keyManager = geminiKeyManager,
                                        onBack = backToList,
                                        onNavigateToEval = { openDetailOrNavigate("eval") {} }
                                    )
                                } else {
                                    WelcomeDetailPane(onNavigateToChat = onNavigateToChat, onNavigateToGemini = onNavigateToGemini)
                                }
                                "eval" -> if (promptRegistry != null) {
                                    EvalDashboardScreen(promptRegistry = promptRegistry, onBack = backToList)
                                } else {
                                    WelcomeDetailPane(onNavigateToChat = onNavigateToChat, onNavigateToGemini = onNavigateToGemini)
                                }
                                "knowledge" -> KnowledgeBaseScreen(onBack = backToList)
                                "suggestions" -> SuggestionScreen(onBack = backToList)
                                "profile" -> ProfileScreen(onBack = backToList, onNavigateToPersonalDetails = {})
                                "help" -> HelpScreen(onBack = backToList, onNavigateToReport = {})
                                "privacy" -> PrivacyPolicyScreen(onBack = backToList)
                                "terms" -> TermsOfServiceScreen(onBack = backToList)
                                else -> WelcomeDetailPane(onNavigateToChat = onNavigateToChat, onNavigateToGemini = onNavigateToGemini)
                            }
                        }
                    }
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsListPane(
    status: SettingsViewModel.SystemStatus,
    hasGeminiKey: Boolean = false,
    selectedDetailKey: String? = null,
    onNavigateToChat: () -> Unit = {},
    onNavigateToLibrary: () -> Unit,
    onNavigateToGemini: () -> Unit,
    onNavigateToKnowledgeBase: () -> Unit,
    onNavigateToSuggestions: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToHelp: () -> Unit,
    onNavigateToPrivacy: () -> Unit = {},
    onNavigateToTerms: () -> Unit = {},
    onCreateCustomCommand: () -> Unit = {},
    settingsViewModel: SettingsViewModel
) {
    val context = LocalContext.current
    val colors = MaxTheme.colors
    val s = rememberStudioTokens()
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusManager.clearFocus(force = true)
        keyboard?.hide()
    }
    val updateState by settingsViewModel.updateState.collectAsStateWithLifecycle()
    val rawUserName by settingsViewModel.preferenceManager.userName.collectAsStateWithLifecycle(initialValue = "MAX User")
    val userName = rawUserName.orEmpty().ifBlank { "MAX User" }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showCompatibilityDialog by rememberSaveable { mutableStateOf(false) }
    var showWipeConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var showReadinessSheet by rememberSaveable { mutableStateOf(false) }
    var noticeText by rememberSaveable { mutableStateOf<String?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) settingsViewModel.enableWakeWordAfterPermissionGrant()
        settingsViewModel.refreshStatus()
    }

    val normalizedQuery = searchQuery.trim().lowercase()
    fun matches(vararg terms: String): Boolean {
        if (normalizedQuery.isEmpty()) return true
        return terms.any { it.lowercase().contains(normalizedQuery) }
    }

    val coreCount = listOf(
        status.isServiceEnabled,
        status.hasMicrophonePermission,
        status.hasOverlayPermission,
        status.hasNotificationAccess,
        hasGeminiKey
    ).count { it }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_screen")
    ) {
        StudioAmbientBackdrop()

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("settings_list"),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 18.dp,
                bottom = 40.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Uncluttered Studio Brand Header
            item(key = "header") {
                StudioReveal(delayMillis = 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StudioBrandMarkTile(tileSize = 44.dp, cornerRadius = 14.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "MAX AI Settings",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = s.textPrimary,
                                modifier = Modifier.semantics { heading() }
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} · ${settingsViewModel.channelName.replaceFirstChar { it.uppercase() }}",
                                style = MaxTypographyExtras.TabularLabel,
                                color = s.textMuted
                            )
                        }
                        Surface(
                            onClick = onNavigateToProfile,
                            shape = CircleShape,
                            color = Color.Transparent,
                            modifier = Modifier.size(46.dp)
                        ) {
                            UserMonogramAvatar(displayName = userName, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }

            // Single Centerpiece Studio Glass Hero
            item(key = "hero") {
                StudioReveal(delayMillis = 50) {
                    StudioHeroCard(
                        readyCount = coreCount,
                        totalCount = 5,
                        hasGeminiKey = hasGeminiKey,
                        onOpenChat = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNavigateToChat()
                        },
                        onReviewReadiness = {
                            settingsViewModel.reopenReadinessChecklist()
                            showReadinessSheet = true
                        }
                    )
                }
            }

            // Whisper-quiet Search Well
            item(key = "search") {
                StudioSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Search settings, models, guides..."
                )
            }

            // Transient notice
            item(key = "notice") {
                AnimatedVisibility(visible = !noticeText.isNullOrBlank(), enter = fadeIn(), exit = fadeOut()) {
                    StudioGlassCard(
                        cornerRadius = 16.dp,
                        activeRim = true,
                        contentPadding = 14.dp,
                        modifier = Modifier.clickable { noticeText = null }
                    ) {
                        Text(
                            text = noticeText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = s.textPrimary
                        )
                    }
                }
            }

            if (status.showRestrictedSettingsHelp && normalizedQuery.isEmpty()) {
                item(key = "restricted") {
                    RestrictedSettingsGuideCard(
                        onOpenAppInfo = { RestrictedSettingsHelper.openAppDetailsSettings(context) }
                    )
                }
            }

            // Clean 2x2 Studio Status Grid (zero nested pill clutter)
            if (matches("system status", "accessibility", "microphone", "overlay", "notification")) {
                item(key = "status_header") {
                    StudioSectionLabel("System Status")
                }
                item(key = "bento_grid") {
                    StudioReveal(delayMillis = 90) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StudioStatusTile(
                                    title = "Accessibility Service",
                                    isActive = status.isServiceEnabled,
                                    statusLabel = if (status.isServiceEnabled) "Active" else "Off",
                                    icon = Icons.Rounded.AccessibilityNew,
                                    onClick = { safeStartActivity(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                                    modifier = Modifier.weight(1f)
                                )
                                StudioStatusTile(
                                    title = "Microphone",
                                    isActive = status.hasMicrophonePermission,
                                    statusLabel = if (status.hasMicrophonePermission) "Allowed" else "Off",
                                    icon = Icons.Rounded.Mic,
                                    onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StudioStatusTile(
                                    title = "Floating Overlay",
                                    isActive = status.hasOverlayPermission,
                                    statusLabel = if (status.hasOverlayPermission) "Active" else "Off",
                                    icon = Icons.Rounded.Layers,
                                    onClick = {
                                        safeStartActivity(
                                            context,
                                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri())
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                StudioStatusTile(
                                    title = "Notifications",
                                    isActive = status.hasNotificationAccess,
                                    statusLabel = if (status.hasNotificationAccess) "Active" else "Off",
                                    icon = Icons.Rounded.NotificationsActive,
                                    onClick = { safeStartActivity(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Intelligence & Memory
            if (matches("ai", "gemini", "model", "byok", "offline", "knowledge", "memory", "suggestion")) {
                item(key = "ai_hdr") { StudioSectionLabel("Intelligence & Memory") }
                item(key = "ai_group") {
                    StudioGlassCard {
                        GroupedSettingsNavRow(
                            title = "AI Providers & Models",
                            subtitle = if (hasGeminiKey) "Gemini active · failover & offline models" else "Add free Gemini key or local LLM",
                            icon = Icons.Rounded.Key,
                            iconBg = if (hasGeminiKey) colors.successContainer else s.wellFocused,
                            iconTint = if (hasGeminiKey) colors.success else s.accentEnd,
                            isSelected = selectedDetailKey == "gemini",
                            statusDotColor = if (hasGeminiKey) colors.success else colors.warning,
                            onClick = onNavigateToGemini
                        )
                        StudioDivider()
                        GroupedSettingsNavRow(
                            title = "Knowledge Base",
                            subtitle = "Encrypted local facts & memory",
                            icon = Icons.Rounded.Psychology,
                            iconBg = s.wellFocused,
                            iconTint = s.accentStart,
                            isSelected = selectedDetailKey == "knowledge",
                            onClick = onNavigateToKnowledgeBase
                        )
                        StudioDivider()
                        GroupedSettingsNavRow(
                            title = "Smart Suggestions",
                            subtitle = "AI-screened feedback & ideas",
                            icon = Icons.Rounded.AutoAwesome,
                            iconBg = s.wellFocused,
                            iconTint = s.accentEnd,
                            isSelected = selectedDetailKey == "suggestions",
                            onClick = onNavigateToSuggestions
                        )
                    }
                }
            }

            // Voice & Automation
            if (matches("voice", "wake word", "hey max", "command library", "workflow", "macro")) {
                item(key = "auto_hdr") { StudioSectionLabel("Voice & Automation") }
                item(key = "auto_group") {
                    StudioGlassCard {
                        GroupedSettingsToggleRow(
                            title = "\"Hey Max\" Wake Word",
                            description = if (status.isWakeWordEnabled) "Offline Vosk listener active" else "Hands-free trigger",
                            icon = Icons.Rounded.RecordVoiceOver,
                            isGranted = status.isWakeWordEnabled,
                            onClick = {
                                settingsViewModel.toggleWakeWord(
                                    onMissingMicPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                                )
                            }
                        )
                        StudioDivider()
                        GroupedSettingsNavRow(
                            title = "Command Library",
                            subtitle = "Built-in actions & custom workflows",
                            icon = Icons.AutoMirrored.Rounded.LibraryBooks,
                            iconBg = s.wellFocused,
                            iconTint = s.textPrimary,
                            isSelected = selectedDetailKey == "library",
                            onClick = onNavigateToLibrary
                        )
                        StudioDivider()
                        GroupedSettingsNavRow(
                            title = "Teach Custom Workflow",
                            subtitle = "Record taps once, replay by voice",
                            icon = Icons.Rounded.GraphicEq,
                            iconBg = s.wellFocused,
                            iconTint = s.accentStart,
                            onClick = onCreateCustomCommand
                        )
                        StudioDivider()
                        GroupedSettingsNavRow(
                            title = "Voice Input Settings",
                            subtitle = "System digital assistant",
                            icon = Icons.Rounded.Tune,
                            iconBg = s.wellFocused,
                            iconTint = s.textSecondary,
                            isExternal = true,
                            onClick = { safeStartActivity(context, Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }
                        )
                    }
                }
            }

            // Appearance
            if (matches("appearance", "theme", "oled", "dark", "light", "dynamic color", "material you")) {
                item(key = "theme_hdr") { StudioSectionLabel("Appearance") }
                item(key = "theme_picker") {
                    ThemeSwatchPicker(
                        selectedMode = status.themeMode,
                        onSelectMode = settingsViewModel::setThemeMode
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    item(key = "dyn_color") {
                        StudioGlassCard {
                            GroupedSettingsToggleRow(
                                title = "Material You Accent",
                                description = "Match system wallpaper palette",
                                icon = Icons.Rounded.Palette,
                                isGranted = status.isDynamicColorEnabled,
                                onClick = settingsViewModel::toggleDynamicColor
                            )
                        }
                    }
                }
            }

            // Device & Reliability
            if (matches("battery", "oem", "compatibility", "write settings", "system")) {
                item(key = "dev_hdr") { StudioSectionLabel("Device & Reliability") }
                item(key = "dev_group") {
                    StudioGlassCard {
                        GroupedSettingsNavRow(
                            title = "Battery Optimization",
                            subtitle = if (status.isIgnoringBatteryOptimizations) "Unrestricted background mode" else "Keep alive on ${OEMManager.getDeviceBrand()}",
                            icon = Icons.Rounded.BatteryChargingFull,
                            iconBg = if (status.isIgnoringBatteryOptimizations) colors.successContainer else s.wellFocused,
                            iconTint = if (status.isIgnoringBatteryOptimizations) colors.success else s.textSecondary,
                            isExternal = true,
                            onClick = {
                                if (!OEMManager.openAutostartSettings(context)) {
                                    safeStartActivity(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                }
                            }
                        )
                        StudioDivider()
                        GroupedSettingsNavRow(
                            title = "Write System Settings",
                            subtitle = if (status.hasWriteSettings) "Granted for brightness" else "Optional for brightness control",
                            icon = Icons.Rounded.Tune,
                            iconBg = s.wellFocused,
                            iconTint = s.textSecondary,
                            statusDotColor = if (status.hasWriteSettings) colors.success else null,
                            isExternal = true,
                            onClick = {
                                safeStartActivity(
                                    context,
                                    Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:${context.packageName}".toUri())
                                )
                            }
                        )
                        StudioDivider()
                        GroupedSettingsNavRow(
                            title = "Compatibility Report",
                            subtitle = "Hardware tier & local LLM check",
                            icon = Icons.Rounded.Speed,
                            iconBg = s.wellFocused,
                            iconTint = s.textSecondary,
                            onClick = { showCompatibilityDialog = true }
                        )
                    }
                }
            }

            // Support & Privacy
            if (matches("profile", "update", "help and support", "privacy", "terms", "share", "portal", "wipe")) {
                item(key = "acc_hdr") { StudioSectionLabel("Support & Privacy") }
                item(key = "acc_group") {
                    StudioGlassCard {
                        GroupedSettingsNavRow(
                            title = "Profile & Activity",
                            subtitle = userName,
                            icon = Icons.Rounded.Person,
                            iconBg = s.wellFocused,
                            iconTint = s.accentEnd,
                            isSelected = selectedDetailKey == "profile",
                            onClick = onNavigateToProfile
                        )
                        if (settingsViewModel.canSelfUpdate) {
                            StudioDivider()
                            val updateSub = when (val st = updateState) {
                                SettingsUpdateState.Checking -> "Checking GitHub Releases..."
                                is SettingsUpdateState.Available -> "Update available: ${st.release.tagName}"
                                is SettingsUpdateState.UpToDate -> "Up to date (${st.currentVersion})"
                                is SettingsUpdateState.Error -> st.message
                                SettingsUpdateState.Idle -> "Signed OTA updates"
                            }
                            GroupedSettingsNavRow(
                                title = "Check for Updates",
                                subtitle = updateSub,
                                icon = Icons.Rounded.SystemUpdateAlt,
                                iconBg = s.wellFocused,
                                iconTint = s.accentStart,
                                onClick = { settingsViewModel.checkForUpdatesManually() }
                            )
                        }
                        StudioDivider()
                        GroupedSettingsNavRow(
                            title = "Help and support",
                            subtitle = "Setup guide & diagnostic reports",
                            icon = Icons.AutoMirrored.Rounded.HelpOutline,
                            iconBg = s.wellFocused,
                            iconTint = s.textSecondary,
                            isSelected = selectedDetailKey == "help",
                            onClick = onNavigateToHelp
                        )
                        StudioDivider()
                        GroupedSettingsNavRow(
                            title = "Setup Guides Portal",
                            subtitle = "Open online docs",
                            icon = Icons.Rounded.Info,
                            iconBg = s.wellFocused,
                            iconTint = s.textSecondary,
                            isExternal = true,
                            onClick = {
                                safeStartActivity(context, Intent(Intent.ACTION_VIEW, "${settingsViewModel.portalBaseUrl}/guides".toUri()))
                            }
                        )
                        StudioDivider()
                        GroupedSettingsNavRow(
                            title = "Share MAX AI",
                            subtitle = "Send download link",
                            icon = Icons.Rounded.Share,
                            iconBg = s.wellFocused,
                            iconTint = s.textSecondary,
                            isExternal = true,
                            onClick = {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "Check out MAX AI / JARVIS: ${settingsViewModel.portalBaseUrl}")
                                }
                                safeStartActivity(context, Intent.createChooser(share, "Share MAX AI"))
                            }
                        )
                        StudioDivider()
                        GroupedSettingsNavRow(
                            title = "Privacy Policy",
                            subtitle = "Local storage & PII masking",
                            icon = Icons.Rounded.Policy,
                            iconBg = s.wellFocused,
                            iconTint = s.textSecondary,
                            isSelected = selectedDetailKey == "privacy",
                            onClick = onNavigateToPrivacy
                        )
                        StudioDivider()
                        GroupedSettingsNavRow(
                            title = "Terms of Service",
                            subtitle = "BYOK terms",
                            icon = Icons.Rounded.Description,
                            iconBg = s.wellFocused,
                            iconTint = s.textSecondary,
                            isSelected = selectedDetailKey == "terms",
                            onClick = onNavigateToTerms
                        )
                    }
                }
                item(key = "wipe_section") {
                    Column(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showWipeConfirmDialog = true
                            },
                            shape = RoundedCornerShape(s.ctaRadius),
                            color = colors.dangerContainer.copy(alpha = 0.42f),
                            border = BorderStroke(0.75.dp, colors.dangerText.copy(alpha = 0.28f)),
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.DeleteForever, null, tint = colors.dangerText, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = "Erase Local Memory",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.dangerText
                                )
                            }
                        }
                        Text(
                            text = "Clears encrypted chats and knowledge while keeping offline models.",
                            style = MaterialTheme.typography.bodySmall,
                            color = s.textMuted
                        )
                    }
                }
            }
        }
    }

    if (showReadinessSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showReadinessSheet = false },
            sheetState = sheetState,
            containerColor = s.sheetSurface,
            scrimColor = colors.scrim,
            shape = RoundedCornerShape(topStart = s.cardRadius, topEnd = s.cardRadius)
        ) {
            SettingsReadinessSheetContent(
                hasGeminiKey = hasGeminiKey,
                hasMicrophonePermission = status.hasMicrophonePermission,
                hasOverlayPermission = status.hasOverlayPermission,
                isAccessibilityEnabled = status.isServiceEnabled,
                isIgnoringBatteryOptimizations = status.isIgnoringBatteryOptimizations,
                showRestrictedSettingsHelp = status.showRestrictedSettingsHelp,
                onOpenGeminiSetup = { showReadinessSheet = false; onNavigateToGemini() },
                onRequestMicrophone = { showReadinessSheet = false; micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                onOpenOverlaySettings = {
                    safeStartActivity(
                        context,
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri())
                    )
                },
                onOpenAccessibilitySettings = {
                    safeStartActivity(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                onOpenAutostartSettings = { OEMManager.openAutostartSettings(context) },
                onOpenAppInfo = { RestrictedSettingsHelper.openAppDetailsSettings(context) }
            )
        }
    }

    if (showCompatibilityDialog) {
        CompatibilityDetailsDialog(onDismiss = { showCompatibilityDialog = false })
    }

    if (showWipeConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showWipeConfirmDialog = false },
            containerColor = s.sheetSurface,
            titleContentColor = colors.dangerText,
            textContentColor = s.textSecondary,
            shape = RoundedCornerShape(s.cardRadius),
            title = { Text("Erase all local memory?") },
            text = { Text("This wipes encrypted conversations, custom knowledge, and saved session state. Downloaded offline models remain untouched.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showWipeConfirmDialog = false
                        settingsViewModel.wipeAllLocalMemory {
                            noticeText = "Local memory cleared."
                        }
                    }
                ) {
                    Text("Erase", color = colors.dangerText, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showWipeConfirmDialog = false }) {
                    Text("Cancel", color = s.textSecondary)
                }
            }
        )
    }

    val manualAvailable = updateState as? SettingsUpdateState.Available
    val repo = settingsViewModel.updateRepository
    if (manualAvailable != null && repo != null && settingsViewModel.canSelfUpdate) {
        AppUpdateDialog(
            release = manualAvailable.release,
            updateRepository = repo,
            onDismiss = settingsViewModel::dismissManualUpdateDialog,
            onSkipVersion = settingsViewModel::skipUpdateTag
        )
    }
}

@Composable
private fun StudioHeroCard(
    readyCount: Int,
    totalCount: Int,
    hasGeminiKey: Boolean,
    onOpenChat: () -> Unit,
    onReviewReadiness: () -> Unit
) {
    val s = rememberStudioTokens()
    val progress by animateFloatAsState(
        targetValue = (readyCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f),
        animationSpec = MotionSpecs.settleSpring(MaxTheme.reducedMotion),
        label = "studio_health_ring"
    )
    val track = s.wellFocused
    val start = s.accentStart
    val end = s.accentEnd

    StudioGlassCard(activeRim = true, contentPadding = 20.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(modifier = Modifier.size(62.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 5.5.dp.toPx()
                        drawCircle(color = track, style = Stroke(width = stroke))
                        drawArc(
                            brush = Brush.sweepGradient(listOf(start, end, start)),
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                    Text(
                        text = "$readyCount/$totalCount",
                        style = MaxTypographyExtras.TabularMetric,
                        color = s.textPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (readyCount == totalCount) "ALL SYSTEMS READY" else "SETUP IN PROGRESS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = s.accentEnd
                    )
                    Text(
                        text = if (hasGeminiKey) "MAX AI workspace is live" else "Connect a free key or local model",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = s.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioGradientButton(
                    text = "Open MAX AI Chat",
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    onClick = onOpenChat,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onReviewReadiness,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = "Checklist",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = s.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioStatusTile(
    title: String,
    isActive: Boolean,
    statusLabel: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = rememberStudioTokens()
    val colors = MaxTheme.colors
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val statusColor = if (isActive) colors.success else s.textMuted

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 104.dp)
            .iosPressScale(source)
            .studioGlassSurface(
                tokens = s,
                cornerRadius = 20.dp,
                activeRim = isActive
            )
            .clickable(
                interactionSource = source,
                indication = androidx.compose.material3.ripple(),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isActive) s.accentEnd else s.textSecondary,
                modifier = Modifier.size(21.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = statusLabel,
                    style = MaxTypographyExtras.TabularLabel,
                    color = statusColor
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            color = s.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun CommandLibraryCard(onClick: () -> Unit = {}) {
    StudioGlassCard {
        GroupedSettingsNavRow(
            title = "Command Library",
            subtitle = "Browse built-in actions & custom macros",
            icon = Icons.AutoMirrored.Rounded.LibraryBooks,
            onClick = onClick
        )
    }
}

@Composable
fun CompatibilityReportCard(onClick: () -> Unit) {
    StudioGlassCard {
        GroupedSettingsNavRow(
            title = "Compatibility Report",
            subtitle = "Inspect device tier & local LLM support",
            icon = Icons.Rounded.Speed,
            onClick = onClick
        )
    }
}

@Composable
fun OEMOptimizationCard(isIgnoringBattery: Boolean) {
    val context = LocalContext.current
    StudioGlassCard {
        GroupedSettingsNavRow(
            title = "OEM Background Optimization",
            subtitle = if (isIgnoringBattery) "Battery unrestricted" else OEMManager.getOptimizationGuidance(),
            icon = Icons.Rounded.BatteryChargingFull,
            isExternal = true,
            onClick = { OEMManager.openAutostartSettings(context) }
        )
    }
}

@Composable
fun CompatibilityDetailsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = MaxTheme.colors
    val s = rememberStudioTokens()
    val tier = remember(context) { CompatibilityManager.getPerformanceTier(context).name }
    val llmOk = remember(context) { CompatibilityManager.isLlmSupported(context) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = s.sheetSurface,
        titleContentColor = s.textPrimary,
        textContentColor = s.textSecondary,
        shape = RoundedCornerShape(s.cardRadius),
        title = { Text("Device Compatibility Report") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Device: ${Build.MANUFACTURER} ${Build.MODEL}", style = MaterialTheme.typography.bodyMedium)
                Text("Android API: ${Build.VERSION.SDK_INT}", style = MaxTypographyExtras.TabularLabel, color = s.textSecondary)
                Text("Performance Tier: $tier", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "On-Device LLM Eligible: ${if (llmOk) "Yes (LiteRT / MediaPipe)" else "Limited RAM/API"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (llmOk) colors.success else colors.warningText
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = s.accentEnd, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
fun StatusCard(title: String, status: String, icon: ImageVector, isActive: Boolean, onClick: () -> Unit) {
    StudioStatusTile(title = title, isActive = isActive, statusLabel = status, icon = icon, onClick = onClick)
}

@Composable
fun PermissionToggle(title: String, description: String, icon: ImageVector, isGranted: Boolean, onClick: () -> Unit) {
    GroupedSettingsToggleRow(title = title, description = description, icon = icon, isGranted = isGranted, onClick = onClick)
}

@Composable
fun WelcomeDetailPane(
    onNavigateToChat: () -> Unit = {},
    onNavigateToGemini: () -> Unit = {}
) {
    val s = rememberStudioTokens()
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        StudioAmbientBackdrop(subtle = true)
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .padding(MaxSpacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StudioBrandMarkTile(tileSize = 72.dp, cornerRadius = 22.dp)
            Text(
                text = "MAX AI Command Center",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                color = s.textPrimary
            )
            Text(
                text = "Select any section on the left or open an encrypted conversation.",
                style = MaterialTheme.typography.bodyMedium,
                color = s.textSecondary
            )
            Spacer(Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioGradientButton(text = "Open Chat", onClick = onNavigateToChat)
                TextButton(
                    onClick = onNavigateToGemini,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(s.ctaRadius))
                        .border(0.75.dp, s.borderSubtle, RoundedCornerShape(s.ctaRadius))
                ) {
                    Text("AI Setup", color = s.textPrimary, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

private fun safeStartActivity(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent) }
        .onFailure { Timber.w(it, "Unable to launch settings intent: ${intent.action}") }
}
