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
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.rounded.VerifiedUser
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.maxai.jarvis.ui.components.GroupedInsetContainer
import com.maxai.jarvis.ui.components.GroupedInsetDivider
import com.maxai.jarvis.ui.components.GroupedSectionFooter
import com.maxai.jarvis.ui.components.GroupedSectionHeader
import com.maxai.jarvis.ui.components.IconWell
import com.maxai.jarvis.ui.components.RestrictedSettingsGuideCard
import com.maxai.jarvis.ui.components.SettingsReadinessSheetContent
import com.maxai.jarvis.ui.components.StatusPillBadge
import com.maxai.jarvis.ui.components.ThemeSwatchPicker
import com.maxai.jarvis.ui.components.iosPressScale
import com.maxai.jarvis.ui.design.MaxBentoTile
import com.maxai.jarvis.ui.design.MaxDestructiveButton
import com.maxai.jarvis.ui.design.MaxPrimaryButton
import com.maxai.jarvis.ui.design.MaxSearchField
import com.maxai.jarvis.ui.design.MaxSecondaryButton
import com.maxai.jarvis.ui.settings.GroupedSettingsNavRow
import com.maxai.jarvis.ui.settings.GroupedSettingsToggleRow
import com.maxai.jarvis.ui.settings.UserMonogramAvatar
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.MotionSpecs
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.spatialCard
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
 * Spatial v2.0 MAX AI Command Hub & Settings Control Center.
 * Features an atmospheric readiness hero ring, 2x2 live Bento status grid, 4-mode theme swatch
 * picker (System / True OLED / Obsidian / Daylight), and adaptive dual-pane tablet support.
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
    val haptic = LocalHapticFeedback.current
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
        VisualVibe.LiquidBackground()

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("settings_list"),
            contentPadding = PaddingValues(
                start = MaxSpacing.screenHorizontal,
                end = MaxSpacing.screenHorizontal,
                top = MaxSpacing.md,
                bottom = MaxSpacing.xxxl
            ),
            verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
        ) {
            // Top Brand Header
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = MaxSpacing.xs, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "MAX AI Settings",
                            style = MaxTypographyExtras.HeroGreeting,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} · ${settingsViewModel.channelName.replaceFirstChar { it.uppercase() }}",
                            style = MaxTypographyExtras.TabularLabel,
                            color = colors.textMuted
                        )
                    }
                    Surface(
                        onClick = onNavigateToProfile,
                        shape = CircleShape,
                        color = colors.surface.copy(alpha = 0f),
                        modifier = Modifier.size(48.dp)
                    ) {
                        UserMonogramAvatar(displayName = userName, modifier = Modifier.fillMaxSize())
                    }
                }
            }

            // Atmospheric Hero Launch & Readiness Card
            item(key = "hero") {
                SettingsHeroCard(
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

            // Search bar
            item(key = "search") {
                MaxSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Search settings, models, guides..."
                )
            }

            // Notice banner
            item(key = "notice") {
                AnimatedVisibility(visible = !noticeText.isNullOrBlank(), enter = fadeIn(), exit = fadeOut()) {
                    Surface(
                        onClick = { noticeText = null },
                        shape = RoundedCornerShape(MaxRadii.card),
                        color = colors.accentSubtle,
                        border = BorderStroke(0.75.dp, colors.accent.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = noticeText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onAccentSubtle,
                            modifier = Modifier.padding(MaxSpacing.md)
                        )
                    }
                }
            }

            // Restricted settings guide (shown only when relevant)
            if (status.showRestrictedSettingsHelp && normalizedQuery.isEmpty()) {
                item(key = "restricted") {
                    RestrictedSettingsGuideCard(
                        onOpenAppInfo = { RestrictedSettingsHelper.openAppDetailsSettings(context) }
                    )
                }
            }

            // 2x2 Spatial Bento System Status Grid
            if (matches("system status", "accessibility", "microphone", "overlay", "notification")) {
                item(key = "status_header") {
                    GroupedSectionHeader("System Status")
                }
                item(key = "bento_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                        ) {
                            MaxBentoTile(
                                title = "Accessibility Service",
                                value = if (status.isServiceEnabled) "Active" else "Off",
                                caption = if (status.isServiceEnabled) "Automation ready" else "Tap to enable",
                                icon = Icons.Rounded.AccessibilityNew,
                                isActive = status.isServiceEnabled,
                                onClick = { safeStartActivity(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                                modifier = Modifier.weight(1f)
                            )
                            MaxBentoTile(
                                title = "Microphone",
                                value = if (status.hasMicrophonePermission) "Allowed" else "Off",
                                caption = if (status.hasMicrophonePermission) "Voice ready" else "Tap to grant",
                                icon = Icons.Rounded.Mic,
                                isActive = status.hasMicrophonePermission,
                                onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                        ) {
                            MaxBentoTile(
                                title = "Floating Overlay",
                                value = if (status.hasOverlayPermission) "Active" else "Off",
                                caption = if (status.hasOverlayPermission) "Bubble enabled" else "Optional pill",
                                icon = Icons.Rounded.Layers,
                                isActive = status.hasOverlayPermission,
                                onClick = {
                                    safeStartActivity(
                                        context,
                                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri())
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                            MaxBentoTile(
                                title = "Notifications",
                                value = if (status.hasNotificationAccess) "Active" else "Off",
                                caption = if (status.hasNotificationAccess) "Read & reply" else "Optional access",
                                icon = Icons.Rounded.NotificationsActive,
                                isActive = status.hasNotificationAccess,
                                onClick = { safeStartActivity(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Intelligence & AI Models
            if (matches("ai", "gemini", "model", "byok", "offline", "knowledge", "memory", "suggestion")) {
                item(key = "ai_hdr") { GroupedSectionHeader("Intelligence & Memory") }
                item(key = "ai_group") {
                    GroupedInsetContainer {
                        GroupedSettingsNavRow(
                            title = "AI Providers & Models",
                            subtitle = if (hasGeminiKey) "Gemini active · multi-tier failover & offline models" else "Add free Gemini key or local LLM",
                            icon = Icons.Rounded.Key,
                            iconBg = if (hasGeminiKey) colors.successContainer else colors.accentSubtle,
                            iconTint = if (hasGeminiKey) colors.success else colors.accentText,
                            isSelected = selectedDetailKey == "gemini",
                            statusDotColor = if (hasGeminiKey) colors.success else colors.warning,
                            onClick = onNavigateToGemini
                        )
                        GroupedInsetDivider()
                        GroupedSettingsNavRow(
                            title = "Knowledge Base",
                            subtitle = "Personal facts and local encrypted context",
                            icon = Icons.Rounded.Psychology,
                            isSelected = selectedDetailKey == "knowledge",
                            onClick = onNavigateToKnowledgeBase
                        )
                        GroupedInsetDivider()
                        GroupedSettingsNavRow(
                            title = "Smart Suggestions",
                            subtitle = "Share ideas with safety-checked AI review",
                            icon = Icons.Rounded.AutoAwesome,
                            isSelected = selectedDetailKey == "suggestions",
                            onClick = onNavigateToSuggestions
                        )
                    }
                }
            }

            // Voice & Automation
            if (matches("voice", "wake word", "hey max", "command library", "workflow", "macro", "battery", "oem")) {
                item(key = "auto_hdr") { GroupedSectionHeader("Voice & Automation") }
                item(key = "auto_group") {
                    GroupedInsetContainer {
                        GroupedSettingsToggleRow(
                            title = "\"Hey Max\" Wake Word",
                            description = if (status.isWakeWordEnabled) "Offline Vosk listener active" else "Hands-free trigger (offline)",
                            icon = Icons.Rounded.RecordVoiceOver,
                            isGranted = status.isWakeWordEnabled,
                            onClick = {
                                settingsViewModel.toggleWakeWord(
                                    onMissingMicPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                                )
                            }
                        )
                        GroupedInsetDivider()
                        GroupedSettingsNavRow(
                            title = "Command Library",
                            subtitle = "Built-in actions & custom taught workflows",
                            icon = Icons.AutoMirrored.Rounded.LibraryBooks,
                            isSelected = selectedDetailKey == "library",
                            onClick = onNavigateToLibrary
                        )
                        GroupedInsetDivider()
                        GroupedSettingsNavRow(
                            title = "Teach Custom Workflow",
                            subtitle = "Record taps once and replay anytime by voice",
                            icon = Icons.Rounded.GraphicEq,
                            onClick = onCreateCustomCommand
                        )
                        GroupedInsetDivider()
                        GroupedSettingsNavRow(
                            title = "Voice Input Settings",
                            subtitle = "Select default system digital assistant",
                            icon = Icons.Rounded.Tune,
                            isExternal = true,
                            onClick = { safeStartActivity(context, Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }
                        )
                    }
                }
            }

            // Appearance (4-mode Swatch Picker)
            if (matches("appearance", "theme", "oled", "dark", "light", "dynamic color", "material you")) {
                item(key = "theme_hdr") { GroupedSectionHeader("Appearance") }
                item(key = "theme_picker") {
                    ThemeSwatchPicker(
                        selectedMode = status.themeMode,
                        onSelectMode = settingsViewModel::setThemeMode
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    item(key = "dyn_color") {
                        GroupedInsetContainer {
                            GroupedSettingsToggleRow(
                                title = "Material You Accent",
                                description = "Match accent color to your wallpaper palette",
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
                item(key = "dev_hdr") { GroupedSectionHeader("Device & Reliability") }
                item(key = "dev_group") {
                    GroupedInsetContainer {
                        GroupedSettingsNavRow(
                            title = "Battery Optimization",
                            subtitle = if (status.isIgnoringBatteryOptimizations) "Unrestricted background mode" else "Tap to keep wake-word alive on ${OEMManager.getDeviceBrand()}",
                            icon = Icons.Rounded.BatteryChargingFull,
                            iconBg = if (status.isIgnoringBatteryOptimizations) colors.successContainer else colors.surfaceElevated,
                            iconTint = if (status.isIgnoringBatteryOptimizations) colors.success else colors.textSecondary,
                            isExternal = true,
                            onClick = {
                                if (!OEMManager.openAutostartSettings(context)) {
                                    safeStartActivity(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                }
                            }
                        )
                        GroupedInsetDivider()
                        GroupedSettingsNavRow(
                            title = "Write System Settings",
                            subtitle = if (status.hasWriteSettings) "Granted for brightness & screen timeout" else "Optional for brightness commands",
                            icon = Icons.Rounded.Tune,
                            statusDotColor = if (status.hasWriteSettings) colors.success else null,
                            isExternal = true,
                            onClick = {
                                safeStartActivity(
                                    context,
                                    Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:${context.packageName}".toUri())
                                )
                            }
                        )
                        GroupedInsetDivider()
                        GroupedSettingsNavRow(
                            title = "Compatibility Report",
                            subtitle = "Hardware tier, ABI & local LLM eligibility",
                            icon = Icons.Rounded.Speed,
                            onClick = { showCompatibilityDialog = true }
                        )
                    }
                }
            }

            // Account, Support & Legal
            if (matches("profile", "update", "help and support", "privacy", "terms", "share", "portal", "wipe")) {
                item(key = "acc_hdr") { GroupedSectionHeader("Support & Privacy") }
                item(key = "acc_group") {
                    GroupedInsetContainer {
                        GroupedSettingsNavRow(
                            title = "Profile & Activity",
                            subtitle = userName,
                            icon = Icons.Rounded.Person,
                            isSelected = selectedDetailKey == "profile",
                            onClick = onNavigateToProfile
                        )
                        if (settingsViewModel.canSelfUpdate) {
                            GroupedInsetDivider()
                            val updateSub = when (val st = updateState) {
                                SettingsUpdateState.Checking -> "Checking GitHub Releases..."
                                is SettingsUpdateState.Available -> "Update available: ${st.release.tagName}"
                                is SettingsUpdateState.UpToDate -> "Up to date (${st.currentVersion})"
                                is SettingsUpdateState.Error -> st.message
                                SettingsUpdateState.Idle -> "Signed OTA updates from GitHub Releases"
                            }
                            GroupedSettingsNavRow(
                                title = "Check for Updates",
                                subtitle = updateSub,
                                icon = Icons.Rounded.SystemUpdateAlt,
                                onClick = { settingsViewModel.checkForUpdatesManually() }
                            )
                        }
                        GroupedInsetDivider()
                        GroupedSettingsNavRow(
                            title = "Help and support",
                            subtitle = "Setup guide, OEM tips & diagnostic reports",
                            icon = Icons.AutoMirrored.Rounded.HelpOutline,
                            isSelected = selectedDetailKey == "help",
                            onClick = onNavigateToHelp
                        )
                        GroupedInsetDivider()
                        GroupedSettingsNavRow(
                            title = "Setup Guides Portal",
                            subtitle = "Open online documentation",
                            icon = Icons.Rounded.Info,
                            isExternal = true,
                            onClick = {
                                safeStartActivity(context, Intent(Intent.ACTION_VIEW, "${settingsViewModel.portalBaseUrl}/guides".toUri()))
                            }
                        )
                        GroupedInsetDivider()
                        GroupedSettingsNavRow(
                            title = "Share MAX AI",
                            subtitle = "Send download portal link",
                            icon = Icons.Rounded.Share,
                            isExternal = true,
                            onClick = {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "Check out MAX AI / JARVIS: ${settingsViewModel.portalBaseUrl}")
                                }
                                safeStartActivity(context, Intent.createChooser(share, "Share MAX AI"))
                            }
                        )
                        GroupedInsetDivider()
                        GroupedSettingsNavRow(
                            title = "Privacy Policy",
                            subtitle = "Local-first storage & PII masking disclosure",
                            icon = Icons.Rounded.Policy,
                            isSelected = selectedDetailKey == "privacy",
                            onClick = onNavigateToPrivacy
                        )
                        GroupedInsetDivider()
                        GroupedSettingsNavRow(
                            title = "Terms of Service",
                            subtitle = "BYOK usage terms & user responsibilities",
                            icon = Icons.Rounded.Description,
                            isSelected = selectedDetailKey == "terms",
                            onClick = onNavigateToTerms
                        )
                    }
                }
                item(key = "wipe_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)) {
                        MaxDestructiveButton(
                            text = "Erase Local Memory",
                            icon = Icons.Rounded.DeleteForever,
                            onClick = { showWipeConfirmDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        )
                        GroupedSectionFooter(
                            "Clears encrypted chat history, knowledge entries, and cached state while keeping downloaded offline models."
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
            containerColor = colors.surface,
            scrimColor = colors.scrim,
            shape = RoundedCornerShape(topStart = MaxRadii.sheet, topEnd = MaxRadii.sheet)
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
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.dangerText,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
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
                    Text("Cancel", color = colors.textSecondary)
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
private fun SettingsHeroCard(
    readyCount: Int,
    totalCount: Int,
    hasGeminiKey: Boolean,
    onOpenChat: () -> Unit,
    onReviewReadiness: () -> Unit
) {
    val colors = MaxTheme.colors
    val progress by animateFloatAsState(
        targetValue = (readyCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f),
        animationSpec = MotionSpecs.settleSpring(MaxTheme.reducedMotion),
        label = "health_ring"
    )
    val accent = colors.accent
    val accent2 = colors.accentSecondary
    val track = colors.surfaceElevated

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .spatialCard(
                shape = RoundedCornerShape(MaxRadii.bento + 2.dp),
                containerColor = colors.surface,
                highlightBorder = colors.accent.copy(alpha = 0.24f)
            )
            .padding(MaxSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
        ) {
            Box(modifier = Modifier.size(62.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 6.dp.toPx()
                    drawCircle(color = track, style = Stroke(width = stroke))
                    drawArc(
                        brush = Brush.sweepGradient(listOf(accent, accent2, accent)),
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                Text(
                    text = "$readyCount/$totalCount",
                    style = MaxTypographyExtras.TabularMetric,
                    color = colors.textPrimary
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                StatusPillBadge(
                    label = if (readyCount == totalCount) "All Systems Ready" else "Setup In Progress",
                    containerColor = if (readyCount == totalCount) colors.successContainer else colors.accentSubtle,
                    contentColor = if (readyCount == totalCount) colors.onSuccessContainer else colors.onAccentSubtle,
                    icon = Icons.Rounded.VerifiedUser
                )
                Text(
                    text = if (hasGeminiKey) "MAX AI workspace is ready" else "Connect a free AI key or local model",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
        ) {
            MaxPrimaryButton(
                text = "Open MAX AI Chat",
                icon = Icons.AutoMirrored.Rounded.Chat,
                onClick = onOpenChat,
                modifier = Modifier.weight(1f)
            )
            MaxSecondaryButton(
                text = "Checklist",
                onClick = onReviewReadiness
            )
        }
    }
}

@Composable
fun CommandLibraryCard(onClick: () -> Unit = {}) {
    GroupedInsetContainer {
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
    GroupedInsetContainer {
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
    GroupedInsetContainer {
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
    val tier = remember(context) { CompatibilityManager.getPerformanceTier(context).name }
    val llmOk = remember(context) { CompatibilityManager.isLlmSupported(context) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(MaxRadii.card),
        title = { Text("Device Compatibility Report") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Device: ${Build.MANUFACTURER} ${Build.MODEL}", style = MaterialTheme.typography.bodyMedium)
                Text("Android API: ${Build.VERSION.SDK_INT}", style = MaxTypographyExtras.TabularLabel, color = colors.textSecondary)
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
                Text("Close", color = colors.accentText, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
fun StatusCard(title: String, status: String, icon: ImageVector, isActive: Boolean, onClick: () -> Unit) {
    MaxBentoTile(title = title, value = status, icon = icon, isActive = isActive, onClick = onClick)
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
    val colors = MaxTheme.colors
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        VisualVibe.LiquidBackground()
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .padding(MaxSpacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
        ) {
            IconWell(
                icon = Icons.Rounded.AutoAwesome,
                containerColor = colors.accentSubtle,
                tint = colors.accentText,
                size = 64.dp,
                iconSize = 30.dp
            )
            Text(
                text = "MAX AI Command Center",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Text(
                text = "Select any section on the left or launch a new encrypted conversation.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(MaxSpacing.xs))
            Row(horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)) {
                MaxPrimaryButton(text = "Open Chat", onClick = onNavigateToChat)
                MaxSecondaryButton(text = "AI Setup", onClick = onNavigateToGemini)
            }
        }
    }
}

private fun safeStartActivity(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent) }
        .onFailure { Timber.w(it, "Unable to launch settings intent: ${intent.action}") }
}
