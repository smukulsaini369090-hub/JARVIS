package com.maxai.jarvis.ui

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Help
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxai.jarvis.ui.components.iosPressScale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import coil.compose.AsyncImage
import com.maxai.jarvis.BuildConfig
import com.maxai.jarvis.ui.components.AppUpdateDialog
import com.maxai.jarvis.ui.components.GroupedInsetContainer
import com.maxai.jarvis.ui.components.GroupedInsetDivider
import com.maxai.jarvis.ui.components.GroupedSectionFooter
import com.maxai.jarvis.ui.components.GroupedSectionHeader
import com.maxai.jarvis.ui.components.IconWell
import com.maxai.jarvis.ui.components.MaxAiFieldDefaults
import com.maxai.jarvis.ui.components.RestrictedSettingsGuideCard
import com.maxai.jarvis.ui.components.SettingsReadinessSheetContent
import com.maxai.jarvis.ui.components.ThemeSwatchPicker
import com.maxai.jarvis.ui.settings.GroupedSettingsNavRow
import com.maxai.jarvis.ui.settings.GroupedSettingsToggleRow
import com.maxai.jarvis.ui.settings.UserMonogramAvatar
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MotionSpecs
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.adaptiveGlass
import com.maxai.jarvis.ui.theme.VisualVibe.floatingChromeGlass
import com.maxai.jarvis.ui.viewmodel.SettingsUpdateState
import com.maxai.jarvis.ui.viewmodel.SettingsViewModel
import com.maxai.jarvis.util.ActivityUtils
import com.maxai.jarvis.util.BiometricAuthManager
import com.maxai.jarvis.util.CompatibilityManager
import com.maxai.jarvis.util.OEMManager
import com.maxai.jarvis.util.RestrictedSettingsHelper
import kotlinx.coroutines.launch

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
    geminiKeyManager: com.maxai.jarvis.data.security.GeminiKeyManager? = null,
    promptRegistry: com.maxai.jarvis.util.SystemPromptRegistry? = null,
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
        geminiKeyManager?.hasValidKeyFlow ?: kotlinx.coroutines.flow.MutableStateFlow(false)
    ).collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        onDispose {
            paneViewModelStores.values.forEach { it.clear() }
            paneViewModelStores.clear()
        }
    }

    fun openDetailOrNavigate(detailKey: String, compactNavigate: () -> Unit) {
        if (isDualPane) {
            if (navigator.currentDestination?.contentKey == detailKey) {
                return
            }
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
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    NavigableListDetailPaneScaffold(
        navigator = navigator,
        defaultBackBehavior = BackNavigationBehavior.PopUntilContentChange,
        listPane = {
            AnimatedPane {
                SettingsListPane(
                    status = status,
                    settingsViewModel = viewModel,
                    hasGeminiKey = reactiveHasGeminiKey || (geminiKeyManager?.hasValidKey() == true),
                    selectedDetailKey = if (isDualPane) navigator.currentDestination?.contentKey else null,
                    onNavigateToChat = onNavigateToChat,
                    onNavigateToLibrary = { openDetailOrNavigate("library", onNavigateToLibrary) },
                    onNavigateToGemini = { openDetailOrNavigate("gemini", onNavigateToGemini) },
                    onNavigateToKnowledgeBase = { openDetailOrNavigate("knowledge", onNavigateToKnowledgeBase) },
                    onNavigateToSuggestions = { openDetailOrNavigate("suggestions", onNavigateToSuggestions) },
                    onNavigateToProfile = { openDetailOrNavigate("profile", onNavigateToProfile) },
                    onNavigateToHelp = { openDetailOrNavigate("help", onNavigateToHelp) },
                    onNavigateToPrivacy = { openDetailOrNavigate("privacy", onNavigateToPrivacy) },
                    onNavigateToTerms = { openDetailOrNavigate("terms", onNavigateToTerms) }
                )
            }
        },
        detailPane = {
            AnimatedPane {
                val activePaneKey = navigator.currentDestination?.contentKey ?: "welcome"
                val navigateBackToWelcome: () -> Unit = {
                    coroutineScope.launch {
                        navigator.navigateBack(BackNavigationBehavior.PopUntilContentChange)
                    }
                }
                val scopedOwner = remember(activePaneKey, parentViewModelStoreOwner) {
                    val store = paneViewModelStores.getOrPut(activePaneKey) { ViewModelStore() }
                    object : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
                        override val viewModelStore: ViewModelStore = store
                        override val defaultViewModelProviderFactory: ViewModelProvider.Factory
                            get() = (parentViewModelStoreOwner as? HasDefaultViewModelProviderFactory)
                                ?.defaultViewModelProviderFactory
                                ?: ViewModelProvider.NewInstanceFactory()
                        override val defaultViewModelCreationExtras: CreationExtras
                            get() = (parentViewModelStoreOwner as? HasDefaultViewModelProviderFactory)
                                ?.defaultViewModelCreationExtras
                                ?: CreationExtras.Empty
                    }
                }
                CompositionLocalProvider(LocalViewModelStoreOwner provides scopedOwner) {
                    saveableStateHolder.SaveableStateProvider(activePaneKey) {
                        when (activePaneKey) {
                            "library" -> CommandsLibraryScreen(
                                onBack = navigateBackToWelcome,
                                onCommandSelected = onSelectCommandForChat,
                                onCreateCustomCommand = onCreateCustomCommand
                            )
                            "gemini" -> if (geminiKeyManager != null) {
                                GeminiSetupScreen(
                                    keyManager = geminiKeyManager,
                                    onBack = navigateBackToWelcome,
                                    onNavigateToEval = {
                                        coroutineScope.launch {
                                            navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, "eval")
                                        }
                                    }
                                )
                            } else {
                                WelcomeDetailPane(status = status, onOpenChat = onNavigateToChat)
                            }
                            "eval" -> if (promptRegistry != null) {
                                EvalDashboardScreen(
                                    promptRegistry = promptRegistry,
                                    onBack = navigateBackToWelcome
                                )
                            } else {
                                WelcomeDetailPane(status = status, onOpenChat = onNavigateToChat)
                            }
                            "knowledge" -> KnowledgeBaseScreen(onBack = navigateBackToWelcome)
                            "suggestions" -> SuggestionScreen(onBack = navigateBackToWelcome)
                            "profile" -> ProfileScreen(
                                onBack = navigateBackToWelcome,
                                onNavigateToPersonalDetails = {
                                    coroutineScope.launch {
                                        navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, "personal_details")
                                    }
                                }
                            )
                            "personal_details" -> PersonalDetailsScreen(
                                onBack = navigateBackToWelcome,
                                preferenceManager = viewModel.preferenceManager
                            )
                            "help" -> HelpScreen(
                                onBack = navigateBackToWelcome,
                                onNavigateToReport = {
                                    coroutineScope.launch {
                                        navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, "report")
                                    }
                                }
                            )
                            "report" -> ReportIssueScreen(
                                onBack = navigateBackToWelcome,
                                preferenceManager = viewModel.preferenceManager,
                                keyManager = geminiKeyManager
                            )
                            "privacy" -> PrivacyPolicyScreen(onBack = navigateBackToWelcome)
                            "terms" -> TermsOfServiceScreen(onBack = navigateBackToWelcome)
                            else -> WelcomeDetailPane(
                                status = status,
                                onOpenChat = onNavigateToChat
                            )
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
    settingsViewModel: SettingsViewModel,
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
    onNavigateToTerms: () -> Unit = {}
) {
    val context = LocalContext.current
    val preferenceManager = settingsViewModel.preferenceManager
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = MaxTheme.colors
    val layoutDirection = LocalLayoutDirection.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var isWiping by remember { mutableStateOf(false) }
    var exitNotice by remember { mutableStateOf<com.maxai.jarvis.util.ProcessExitNotice?>(null) }
    var storageResetNotice by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        storageResetNotice = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.maxai.jarvis.di.StorageResetNoticeStore.readNotice(context)
        }
    }
    val lastSeenExitTs by preferenceManager.lastSeenExitTimestampMs.collectAsStateWithLifecycle(initialValue = 0L)

    androidx.compose.runtime.LaunchedEffect(lastSeenExitTs, status.isWakeWordEnabled) {
        val detected = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.maxai.jarvis.util.DiagnosticsEngine.readLatestProcessExitNotice(context, lastSeenExitTs)
        }
        exitNotice = if (detected != null && (detected.timestampMs > 0L || status.isWakeWordEnabled)) {
            detected
        } else {
            null
        }
    }
    var showCompatibilityDetails by remember { mutableStateOf(false) }
    var showReadinessSheet by remember { mutableStateOf(false) }
    var settingsQuery by remember { mutableStateOf("") }
    val normalizedQuery = settingsQuery.trim().lowercase()
    fun matches(vararg keywords: String): Boolean =
        normalizedQuery.isEmpty() || keywords.any { it.contains(normalizedQuery, ignoreCase = true) }
    val updateState by settingsViewModel.updateState.collectAsStateWithLifecycle()

    androidx.compose.runtime.LaunchedEffect(updateState) {
        when (val st = updateState) {
            is SettingsUpdateState.UpToDate -> {
                snackbarHostState.showSnackbar("You are on the latest version (v${st.currentVersion}).")
                settingsViewModel.acknowledgeUpdateNotice()
            }
            is SettingsUpdateState.Error -> {
                snackbarHostState.showSnackbar("Update check failed: ${st.message}")
                settingsViewModel.acknowledgeUpdateNotice()
            }
            else -> Unit
        }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            settingsViewModel.enableWakeWordAfterPermissionGrant()
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Microphone permission is required for Hey Max voice wake-up.")
            }
        }
    }

    fun launchSystemIntent(intent: Intent, unavailableMessage: String) {
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(unavailableMessage)
            }
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val reducedMotion = MaxTheme.reducedMotion
    val scrolled by remember(scrollBehavior) {
        derivedStateOf { scrollBehavior.state.collapsedFraction > 0.02f }
    }
    val topBarContainerColor by animateColorAsState(
        targetValue = if (scrolled) colors.surface else colors.surface.copy(alpha = 0f),
        animationSpec = MotionSpecs.standardTween(
            durationMs = MotionSpecs.FeedbackDurationMs,
            reducedMotion = reducedMotion
        ),
        label = "settings_topbar_bg"
    )

    Scaffold(
        modifier = Modifier.fillMaxSize().testTag("settings_screen"),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            val chromeModifier = if (scrolled) {
                Modifier
                    .fillMaxWidth()
                    .floatingChromeGlass(shape = RoundedCornerShape(0.dp), borderWidth = 0.75.dp)
            } else {
                Modifier.fillMaxWidth()
            }
            Surface(
                modifier = chromeModifier,
                color = if (scrolled) Color.Transparent else topBarContainerColor,
                contentColor = colors.textPrimary
            ) {
                LargeTopAppBar(
                    title = {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = onNavigateToChat,
                            modifier = Modifier.size(MaxSpacing.touchTargetMin)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Chat,
                                contentDescription = "Open chat",
                                tint = colors.accentText
                            )
                        }
                    },
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                        titleContentColor = colors.textPrimary
                    )
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            VisualVibe.LiquidBackground()

            val userEmail by settingsViewModel.preferenceManager.userEmail.collectAsStateWithLifecycle(initialValue = "")
            val userNameState by settingsViewModel.preferenceManager.userName.collectAsStateWithLifecycle(initialValue = null)
            val userImageUri by settingsViewModel.preferenceManager.userImageUri.collectAsStateWithLifecycle(initialValue = null)

            val displayGreeting = remember(userNameState, userEmail) {
                val cleanUserName = userNameState?.takeIf { it.isNotBlank() }
                val cleanEmail = userEmail?.takeIf { it.isNotBlank() }
                val resolvedName = cleanUserName ?: cleanEmail?.substringBefore("@")
                    ?.split(".", "_", "-")
                    ?.filter { it.isNotBlank() }
                    ?.joinToString(" ") { part ->
                        part.replaceFirstChar { if (it.isLowerCase()) it.uppercase() else it.toString() }
                    }
                if (!resolvedName.isNullOrBlank()) "Welcome back, $resolvedName" else "Assistant workspace"
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("settings_list")
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    start = innerPadding.calculateStartPadding(layoutDirection) + MaxSpacing.screenHorizontal,
                    top = innerPadding.calculateTopPadding(),
                    end = innerPadding.calculateEndPadding(layoutDirection) + MaxSpacing.screenHorizontal,
                    bottom = innerPadding.calculateBottomPadding() + MaxSpacing.lg
                ),
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
            ) {
                item(key = "settings_search") {
                    OutlinedTextField(
                        value = settingsQuery,
                        onValueChange = { settingsQuery = it },
                        placeholder = { Text("Search settings") },
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textMuted)
                        },
                        trailingIcon = {
                            if (settingsQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { settingsQuery = "" },
                                    modifier = Modifier.size(MaxSpacing.touchTargetMin)
                                ) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Clear search", tint = colors.textMuted)
                                }
                            }
                        },
                        shape = RoundedCornerShape(MaxRadii.pill),
                        colors = MaxAiFieldDefaults.outlinedColors(colors),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = MaxSpacing.xs)
                    )
                }

                if (normalizedQuery.isEmpty()) {
                    item(key = "user_header") {
                        GroupedInsetContainer {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 68.dp)
                                    .clickable { onNavigateToProfile() }
                                    .padding(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                var profileImageFailed by remember(userImageUri) { mutableStateOf(false) }
                                if (!userImageUri.isNullOrBlank() && !profileImageFailed) {
                                    Surface(
                                        modifier = Modifier.size(50.dp),
                                        shape = CircleShape,
                                        color = colors.accentSubtle
                                    ) {
                                        AsyncImage(
                                            model = userImageUri,
                                            contentDescription = "Profile picture",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                            onError = { profileImageFailed = true }
                                        )
                                    }
                                } else {
                                    UserMonogramAvatar(
                                        displayName = userNameState?.takeIf { it.isNotBlank() }
                                            ?: userEmail?.takeIf { it.isNotBlank() }
                                            ?: "MAX AI",
                                        modifier = Modifier.size(50.dp)
                                    )
                                }
                                Spacer(Modifier.width(MaxSpacing.md))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = displayGreeting,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            modifier = Modifier.size(7.dp),
                                            shape = CircleShape,
                                            color = if (status.isServiceEnabled) colors.success else colors.accentText
                                        ) {}
                                        Text(
                                            text = if (status.isServiceEnabled) "Accessibility ready" else "Standard assistant mode",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    item(key = "open_chat_card", contentType = "chat_entry") {
                        ChatEntryCard(onClick = onNavigateToChat)
                    }
                }

                if (matches("system", "status", "readiness", "checklist", "compatibility", "accessibility", "battery", "oem")) {
                    item(key = "system_status_group", contentType = "group") {
                        Column {
                            GroupedSectionHeader("System status")
                            GroupedInsetContainer {
                                GroupedSettingsNavRow(
                                    title = remember(context) { CompatibilityManager.getCompatibilityReport(context) },
                                    subtitle = "Inspect device tier, RAM, and API capabilities",
                                    icon = Icons.Rounded.Info,
                                    onClick = { showCompatibilityDetails = true }
                                )
                                GroupedInsetDivider()
                                GroupedSettingsNavRow(
                                    title = "Setup & Readiness Checklist",
                                    subtitle = "Cloud key, Mic, Accessibility & OEM tips",
                                    icon = Icons.Rounded.Tune,
                                    statusDotColor = if (hasGeminiKey && status.hasMicrophonePermission) colors.success else colors.warning,
                                    onClick = {
                                        settingsViewModel.reopenReadinessChecklist()
                                        showReadinessSheet = true
                                    }
                                )
                                GroupedInsetDivider()
                                GroupedSettingsNavRow(
                                    title = "Accessibility Service",
                                    subtitle = if (status.isServiceEnabled) "Active for screen control" else "Optional — tap to enable screen automation",
                                    icon = Icons.Rounded.AccessibilityNew,
                                    iconBg = if (status.isServiceEnabled) colors.successContainer else colors.surfaceElevated,
                                    iconTint = if (status.isServiceEnabled) colors.success else colors.textMuted,
                                    statusDotColor = if (status.isServiceEnabled) colors.success else null,
                                    onClick = {
                                        launchSystemIntent(
                                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                                            "Accessibility settings unavailable on this device"
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                if (status.showRestrictedSettingsHelp && normalizedQuery.isEmpty()) {
                    item(key = "restricted_settings_guide", contentType = "status") {
                        RestrictedSettingsGuideCard(
                            onOpenAppInfo = { RestrictedSettingsHelper.openAppDetailsSettings(context) }
                        )
                    }
                }

                if (normalizedQuery.isEmpty()) {
                    item(key = "optimization_card", contentType = "status") {
                        Column(verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)) {
                            val activeResetNotice = storageResetNotice
                            if (activeResetNotice != null) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(MaxRadii.group),
                                    color = colors.warningContainer.copy(alpha = 0.7f),
                                    border = BorderStroke(0.75.dp, colors.warningText.copy(alpha = 0.35f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(MaxSpacing.md),
                                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                                    ) {
                                        Text(
                                            text = activeResetNotice,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onWarningContainer
                                        )
                                        TextButton(
                                            onClick = {
                                                storageResetNotice = null
                                                coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                                    com.maxai.jarvis.di.StorageResetNoticeStore.clear(context)
                                                }
                                            }
                                        ) {
                                            Text("Dismiss", color = colors.onWarningContainer)
                                        }
                                    }
                                }
                            }
                            val activeExit = exitNotice
                            if (activeExit != null) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(MaxRadii.group),
                                    color = colors.warningContainer.copy(alpha = 0.65f),
                                    border = BorderStroke(0.75.dp, colors.warningText.copy(alpha = 0.3f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(MaxSpacing.md),
                                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                                    ) {
                                        Text(
                                            text = activeExit.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onWarningContainer
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)) {
                                            if (activeExit.isOemOrMemoryKill && OEMManager.isHeavySkin()) {
                                                TextButton(
                                                    onClick = { OEMManager.openAutostartSettings(context) }
                                                ) {
                                                    Text("Battery settings", color = colors.warningText)
                                                }
                                            }
                                            if (activeExit.timestampMs > 0L) {
                                                TextButton(
                                                    onClick = {
                                                        val ts = activeExit.timestampMs
                                                        exitNotice = null
                                                        coroutineScope.launch {
                                                            preferenceManager.setLastSeenExitTimestampMs(ts)
                                                        }
                                                    }
                                                ) {
                                                    Text("Dismiss", color = colors.onWarningContainer)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            OEMOptimizationCard(status.isIgnoringBatteryOptimizations)
                        }
                    }
                }

                if (matches("appearance", "theme", "dark", "light", "oled", "daylight", "color", "wallpaper", "dynamic")) {
                    item(key = "appearance_group", contentType = "group") {
                        Column {
                            GroupedSectionHeader("Appearance")
                            ThemeSwatchPicker(
                                selectedMode = status.themeMode,
                                onSelectMode = { mode -> settingsViewModel.setThemeMode(mode) }
                            )
                            Spacer(Modifier.height(MaxSpacing.sm))
                            GroupedInsetContainer {
                                GroupedSettingsToggleRow(
                                    title = "Wallpaper dynamic color",
                                    description = "Off keeps calibrated OLED Obsidian & Daylight contrast.",
                                    icon = Icons.Rounded.Palette,
                                    isGranted = status.isDynamicColorEnabled,
                                    onClick = { settingsViewModel.toggleDynamicColor() }
                                )
                            }
                        }
                    }
                }

                if (matches("permission", "notification", "overlay", "draw", "brightness", "write", "battery", "wake", "hey max", "assistant", "voice")) {
                    item(key = "permissions_group", contentType = "group") {
                        Column {
                            GroupedSectionHeader("Permissions & voice")
                            GroupedInsetContainer {
                                GroupedSettingsToggleRow(
                                    title = "Notification access",
                                    description = "Optional — lets MAX AI read incoming messages.",
                                    icon = Icons.Rounded.NotificationsActive,
                                    isGranted = status.hasNotificationAccess,
                                    onClick = {
                                        launchSystemIntent(
                                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                                            "Notification access settings unavailable"
                                        )
                                    }
                                )
                                GroupedInsetDivider()
                                GroupedSettingsToggleRow(
                                    title = "Display over other apps",
                                    description = "Optional — floating pill and edge glow overlay.",
                                    icon = Icons.Rounded.Layers,
                                    isGranted = status.hasOverlayPermission,
                                    onClick = {
                                        launchSystemIntent(
                                            Intent(
                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                "package:${context.packageName}".toUri()
                                            ),
                                            "Overlay settings unavailable on this device"
                                        )
                                    }
                                )
                                GroupedInsetDivider()
                                GroupedSettingsToggleRow(
                                    title = "Modify system settings",
                                    description = "Optional — brightness and quick toggle control.",
                                    icon = Icons.Rounded.SettingsBrightness,
                                    isGranted = status.hasWriteSettings,
                                    onClick = {
                                        launchSystemIntent(
                                            Intent(
                                                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                                "package:${context.packageName}".toUri()
                                            ),
                                            "System write-settings unavailable"
                                        )
                                    }
                                )
                                GroupedInsetDivider()
                                GroupedSettingsToggleRow(
                                    title = "Unrestricted battery",
                                    description = if (status.isIgnoringBatteryOptimizations) {
                                        "Active for uninterrupted wake-word listening."
                                    } else {
                                        "Optional — keeps background listening running."
                                    },
                                    icon = Icons.Rounded.BatteryChargingFull,
                                    isGranted = status.isIgnoringBatteryOptimizations,
                                    onClick = {
                                        if (!status.isIgnoringBatteryOptimizations) {
                                            runCatching { OEMManager.requestIgnoreBatteryOptimizations(context) }
                                                .onFailure {
                                                    launchSystemIntent(
                                                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                                                        "Battery optimization settings unavailable"
                                                    )
                                                }
                                        } else {
                                            launchSystemIntent(
                                                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                                                "Battery optimization already unrestricted"
                                            )
                                        }
                                    }
                                )
                                GroupedInsetDivider()
                                GroupedSettingsToggleRow(
                                    title = "Voice wake-up (Hey Max)",
                                    description = "Hands-free offline Vosk wake detection.",
                                    icon = Icons.Rounded.Mic,
                                    isGranted = status.isWakeWordEnabled,
                                    onClick = {
                                        settingsViewModel.toggleWakeWord(
                                            onMissingMicPermission = {
                                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        )
                                    }
                                )
                                GroupedInsetDivider()
                                GroupedSettingsNavRow(
                                    title = "Set as default assistant",
                                    subtitle = "Trigger MAX AI with the system assistant gesture",
                                    icon = Icons.Rounded.ManageAccounts,
                                    isExternal = true,
                                    onClick = {
                                        launchSystemIntent(
                                            Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
                                            "Voice assistant settings unavailable"
                                        )
                                    }
                                )
                            }
                            GroupedSectionFooter("Core AI Chat, BYOK Gemini answers, and Knowledge Base work even when every optional permission above stays off.")
                        }
                    }
                }

                if (matches("ai", "gemini", "cloud", "model", "key", "knowledge", "facts", "suggest", "command", "library", "macro")) {
                    item(key = "features_group", contentType = "group") {
                        Column {
                            GroupedSectionHeader("AI & tools")
                            GroupedInsetContainer {
                                GroupedSettingsNavRow(
                                    title = "AI Model & Cloud Keys",
                                    subtitle = if (hasGeminiKey) "Personal Gemini key configured (BYOK)" else "Add Gemini key or download local model",
                                    icon = Icons.Rounded.AutoAwesome,
                                    isSelected = selectedDetailKey == "gemini" || selectedDetailKey == "eval",
                                    statusDotColor = if (hasGeminiKey) colors.success else colors.warning,
                                    onClick = onNavigateToGemini
                                )
                                GroupedInsetDivider()
                                GroupedSettingsNavRow(
                                    title = "Personal Knowledge Base",
                                    subtitle = "Manage encrypted facts & biometric vault",
                                    icon = Icons.Rounded.Storage,
                                    isSelected = selectedDetailKey == "knowledge",
                                    onClick = onNavigateToKnowledgeBase
                                )
                                GroupedInsetDivider()
                                GroupedSettingsNavRow(
                                    title = "Command Library",
                                    subtitle = "Browse built-in commands & recorded macros",
                                    icon = Icons.Rounded.Explore,
                                    isSelected = selectedDetailKey == "library",
                                    onClick = onNavigateToLibrary
                                )
                                GroupedInsetDivider()
                                GroupedSettingsNavRow(
                                    title = "Suggest features",
                                    subtitle = "Share ideas for upcoming capabilities",
                                    icon = Icons.Rounded.Lightbulb,
                                    isSelected = selectedDetailKey == "suggestions",
                                    onClick = onNavigateToSuggestions
                                )
                            }
                        }
                    }
                }

                if (matches("help", "support", "guide", "oem", "privacy", "terms", "share", "update", "version", "about")) {
                    item(key = "support_group", contentType = "group") {
                        Column {
                            GroupedSectionHeader("Support & about")
                            GroupedInsetContainer {
                                GroupedSettingsNavRow(
                                    title = "Help and support",
                                    subtitle = "Setup guide and issue reporting",
                                    icon = Icons.AutoMirrored.Rounded.Help,
                                    isSelected = selectedDetailKey == "help" || selectedDetailKey == "report",
                                    onClick = onNavigateToHelp
                                )
                                GroupedInsetDivider()
                                GroupedSettingsNavRow(
                                    title = "Command Reference & OEM Guides",
                                    subtitle = "Open web portal troubleshooting docs",
                                    icon = Icons.Rounded.Explore,
                                    isExternal = true,
                                    onClick = {
                                        launchSystemIntent(
                                            Intent(Intent.ACTION_VIEW, "${settingsViewModel.portalBaseUrl}/guides".toUri()),
                                            "No browser available to open setup guides"
                                        )
                                    }
                                )
                                GroupedInsetDivider()
                                GroupedSettingsNavRow(
                                    title = "Privacy policy",
                                    subtitle = "How local encryption protects your data",
                                    icon = Icons.Rounded.Shield,
                                    isSelected = selectedDetailKey == "privacy",
                                    onClick = onNavigateToPrivacy
                                )
                                GroupedInsetDivider()
                                GroupedSettingsNavRow(
                                    title = "Terms of service",
                                    subtitle = "Usage rules and HITL responsibilities",
                                    icon = Icons.Rounded.Gavel,
                                    isSelected = selectedDetailKey == "terms",
                                    onClick = onNavigateToTerms
                                )
                                GroupedInsetDivider()
                                GroupedSettingsNavRow(
                                    title = "Share MAX AI",
                                    subtitle = "Send link to friends and colleagues",
                                    icon = Icons.Rounded.Share,
                                    isExternal = true,
                                    onClick = {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "MAX AI Assistant")
                                            putExtra(Intent.EXTRA_TEXT, "Check out MAX AI Assistant for Android.")
                                        }
                                        launchSystemIntent(
                                            Intent.createChooser(shareIntent, "Share MAX AI"),
                                            "No share targets available on this device"
                                        )
                                    }
                                )
                                GroupedInsetDivider()
                                if (settingsViewModel.canSelfUpdate) {
                                    val updateSubtitle = when (val st = updateState) {
                                        SettingsUpdateState.Checking -> "Checking GitHub releases…"
                                        is SettingsUpdateState.Available -> "Update ${st.release.tagName} available — tap to download"
                                        else -> "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • Check for updates"
                                    }
                                    GroupedSettingsNavRow(
                                        title = "App updates",
                                        subtitle = updateSubtitle,
                                        icon = Icons.Rounded.SystemUpdateAlt,
                                        isSelected = updateState is SettingsUpdateState.Available,
                                        statusDotColor = if (updateState is SettingsUpdateState.Available) colors.accent else null,
                                        onClick = { settingsViewModel.checkForUpdatesManually() }
                                    )
                                } else {
                                    GroupedSettingsNavRow(
                                        title = "App version (${settingsViewModel.channelName})",
                                        subtitle = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • Managed via Play Store",
                                        icon = Icons.Rounded.Info,
                                        onClick = {
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar("Play builds update automatically via Google Play.")
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (matches("wipe", "reset", "delete", "data", "clear")) {
                    item(key = "actions", contentType = "action") {
                        Column {
                            GroupedSectionHeader("Data & reset")
                            Button(
                                onClick = {
                                    if (!android.app.ActivityManager.isUserAMonkey()) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        val activity = ActivityUtils.findActivity(context)
                                        if (activity != null && BiometricAuthManager.isBiometricAvailable(activity)) {
                                            BiometricAuthManager.showBiometricPrompt(
                                                activity = activity,
                                                title = "Authorize wipe",
                                                subtitle = "Confirm biometric to delete all data",
                                                onSuccess = { showDeleteDialog = true },
                                                onError = { err ->
                                                    coroutineScope.launch {
                                                        snackbarHostState.showSnackbar(err)
                                                    }
                                                }
                                            )
                                        } else {
                                            showDeleteDialog = true
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 50.dp)
                                    .graphicsLayer(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.dangerContainer,
                                    contentColor = colors.onDangerContainer
                                ),
                                border = BorderStroke(0.75.dp, colors.dangerText.copy(alpha = 0.35f)),
                                shape = RoundedCornerShape(MaxRadii.group)
                            ) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(MaxSpacing.sm))
                                Text("Wipe local data", style = MaterialTheme.typography.labelLarge)
                            }
                            GroupedSectionFooter("Offline downloaded models stay on this device after wiping chats and keys.")
                            Spacer(modifier = Modifier.height(MaxSpacing.xl))
                        }
                    }
                }
            }
        }
    }

    if (showCompatibilityDetails) {
        CompatibilityDetailsDialog(onDismiss = { showCompatibilityDetails = false })
    }

    val manualUpdate = (updateState as? SettingsUpdateState.Available)?.release
    val updateRepo = settingsViewModel.updateRepository
    if (settingsViewModel.canSelfUpdate && manualUpdate != null && updateRepo != null) {
        AppUpdateDialog(
            release = manualUpdate,
            updateRepository = updateRepo,
            onDismiss = { settingsViewModel.dismissManualUpdateDialog() },
            onSkipVersion = { tag -> settingsViewModel.skipUpdateTag(tag) }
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
            SettingsReadinessSheetContent(
                hasGeminiKey = hasGeminiKey,
                hasMicrophonePermission = status.hasMicrophonePermission,
                hasOverlayPermission = status.hasOverlayPermission,
                isAccessibilityEnabled = status.isServiceEnabled,
                isIgnoringBatteryOptimizations = status.isIgnoringBatteryOptimizations,
                showRestrictedSettingsHelp = status.showRestrictedSettingsHelp,
                onOpenGeminiSetup = {
                    showReadinessSheet = false
                    onNavigateToGemini()
                },
                onRequestMicrophone = {
                    if (status.hasMicrophonePermission) {
                        RestrictedSettingsHelper.openAppDetailsSettings(context)
                    } else {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onOpenOverlaySettings = {
                    launchSystemIntent(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri()),
                        "Overlay settings unavailable on this device"
                    )
                },
                onOpenAccessibilitySettings = {
                    launchSystemIntent(
                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                        "Accessibility settings unavailable on this device"
                    )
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

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { if (!isWiping) showDeleteDialog = false },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            confirmButton = {
                TextButton(
                    enabled = !isWiping,
                    onClick = {
                        isWiping = true
                        settingsViewModel.wipeAllLocalMemory {
                            isWiping = false
                            showDeleteDialog = false
                        }
                    }
                ) { Text(if (isWiping) "Clearing…" else "Wipe local data", color = colors.dangerText) }
            },
            dismissButton = {
                TextButton(
                    enabled = !isWiping,
                    onClick = { showDeleteDialog = false }
                ) { Text("Cancel", color = colors.textSecondary) }
            },
            title = { Text("Wipe local data?") },
            text = {
                Text("This permanently erases your local account, chat history, knowledge base, notes, custom commands, diagnostic logs, saved preferences, and API keys. Offline downloaded models are kept on this device.")
            }
        )
    }
}

@Composable
private fun ChatEntryCard(onClick: () -> Unit) {
    val colors = MaxTheme.colors
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
            .iosPressScale(interactionSource),
        shape = RoundedCornerShape(MaxRadii.group),
        color = colors.accent,
        contentColor = colors.onAccent
    ) {
        Row(
            modifier = Modifier.padding(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconWell(
                icon = Icons.AutoMirrored.Rounded.Chat,
                containerColor = colors.onAccent.copy(alpha = 0.18f),
                tint = colors.onAccent,
                size = 38.dp,
                iconSize = 20.dp
            )
            Spacer(Modifier.width(MaxSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Open MAX AI Chat",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onAccent
                )
                Text(
                    text = "Ask questions, run commands, and speak in English or Hinglish",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onAccent.copy(alpha = 0.88f)
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.onAccent.copy(alpha = 0.9f)
            )
        }
    }
}

@Composable
fun CommandLibraryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isSelected: Boolean = false,
    isExternal: Boolean = false,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val colors = MaxTheme.colors
    val reducedMotion = MaxTheme.reducedMotion
    val interactionSource = remember { MutableInteractionSource() }
    val cardShape = RoundedCornerShape(MaxRadii.card)

    val containerTint by animateColorAsState(
        targetValue = if (isSelected) colors.accentSubtle else Color.Transparent,
        animationSpec = MotionSpecs.iosInteractiveSpring(reducedMotion),
        label = "settings_card_tint"
    )
    var lastClickAt by remember { mutableLongStateOf(0L) }
    Surface(
        onClick = {
            val now = System.currentTimeMillis()
            if (now - lastClickAt < 350L) return@Surface
            lastClickAt = now
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
            .iosPressScale(interactionSource)
            .adaptiveGlass(shape = cardShape),
        shape = cardShape,
        color = containerTint,
        border = if (isSelected) BorderStroke(1.5.dp, colors.accent) else null
    ) {
        Row(
            modifier = Modifier.padding(MaxSpacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = colors.accentText, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(MaxSpacing.lg))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isSelected) colors.onAccentSubtle else colors.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSelected) colors.onAccentSubtle.copy(alpha = 0.85f) else colors.textSecondary
                )
            }
            Icon(
                imageVector = if (isExternal) Icons.AutoMirrored.Rounded.OpenInNew else Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = if (isSelected) colors.accentText else colors.textMuted,
                modifier = Modifier.size(if (isExternal) 18.dp else 20.dp)
            )
        }
    }
}

@Composable
fun CompatibilityReportCard(onClick: () -> Unit) {
    val context = LocalContext.current
    val colors = MaxTheme.colors
    val report = remember { CompatibilityManager.getCompatibilityReport(context) }

    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
            .adaptiveGlass(),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Row(
            modifier = Modifier.padding(MaxSpacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = colors.accentText, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(MaxSpacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    text = report,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Tap to view device capability status",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accentText
                )
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textMuted)
        }
    }
}

@Composable
fun OEMOptimizationCard(isIgnoringBattery: Boolean) {
    val context = LocalContext.current
    val brand = remember { OEMManager.getDeviceBrand() }
    val isHeavyOem = remember { OEMManager.isHeavySkin() }
    val haptic = LocalHapticFeedback.current
    val colors = MaxTheme.colors

    // Keep OEM battery tips calm (amber/neutral, never alarmist red on Pixels)
    val accentTint = when {
        isIgnoringBattery -> colors.success
        isHeavyOem -> colors.warningText
        else -> colors.accentText
    }
    val surfaceColor = when {
        isIgnoringBattery -> colors.surfaceRaised
        isHeavyOem -> colors.warningContainer.copy(alpha = 0.72f)
        else -> colors.surfaceRaised
    }
    val headingColor = when {
        isIgnoringBattery -> colors.textPrimary
        isHeavyOem -> colors.onWarningContainer
        else -> colors.textPrimary
    }
    val bodyColor = when {
        isIgnoringBattery -> colors.textSecondary
        isHeavyOem -> colors.onWarningContainer.copy(alpha = 0.9f)
        else -> colors.textSecondary
    }

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            OEMManager.openAutostartSettings(context)
        },
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
        shape = RoundedCornerShape(MaxRadii.card),
        color = surfaceColor,
        border = BorderStroke(1.dp, accentTint.copy(alpha = 0.28f))
    ) {
        Column(Modifier.padding(MaxSpacing.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.AutoFixHigh,
                    contentDescription = null,
                    tint = accentTint,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(MaxSpacing.md))
                Text(
                    text = if (isIgnoringBattery) {
                        "Background settings for $brand"
                    } else if (isHeavyOem) {
                        "Optional battery tip ($brand)"
                    } else {
                        "Background battery settings"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = headingColor
                )
            }
            Spacer(Modifier.height(MaxSpacing.sm))
            Text(
                text = if (isIgnoringBattery) {
                    OEMManager.getOptimizationGuidance()
                } else if (isHeavyOem) {
                    "If 'Hey Max' stops listening after screen lock, allow background activity in $brand settings. ${OEMManager.getOptimizationGuidance()}"
                } else {
                    "Only needed if you use background 'Hey Max' wake-word listening and it pauses overnight."
                },
                style = MaterialTheme.typography.bodySmall,
                color = bodyColor
            )
            Spacer(Modifier.height(MaxSpacing.md))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Review battery settings",
                    style = MaterialTheme.typography.labelLarge,
                    color = accentTint
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = accentTint
                )
            }
        }
    }
}

@Composable
fun CompatibilityDetailsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = MaxTheme.colors
    val matrix = remember { CompatibilityManager.getFeatureMatrix(context) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(MaxRadii.card),
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = colors.accentText) }
        },
        title = { Text("Feature status and reasons", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
            ) {
                matrix.forEach { feature ->
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = if (feature.isEnabled) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                            contentDescription = null,
                            tint = if (feature.isEnabled) colors.success else colors.textMuted,
                            modifier = Modifier.size(20.dp).padding(top = 2.dp)
                        )
                        Spacer(Modifier.width(MaxSpacing.md))
                        Column {
                            Text(feature.featureName, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                            Text(feature.reason, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }
                }
            }
        }
    )
}

@Composable
fun StatusCard(title: String, status: String, icon: ImageVector, isActive: Boolean, onClick: () -> Unit) {
    val colors = MaxTheme.colors
    val cardShape = RoundedCornerShape(MaxRadii.group)
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
            .adaptiveGlass(cardShape),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Row(
            modifier = Modifier.padding(MaxSpacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconWell(
                icon = icon,
                containerColor = if (isActive) colors.successContainer else colors.surfaceElevated,
                tint = if (isActive) colors.success else colors.textMuted,
                size = 38.dp,
                iconSize = 20.dp
            )
            Spacer(Modifier.width(MaxSpacing.md))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isActive) colors.success else colors.textSecondary
                )
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textMuted)
        }
    }
}

@Composable
fun PermissionToggle(title: String, description: String, icon: ImageVector, isGranted: Boolean, onClick: () -> Unit) {
    val colors = MaxTheme.colors
    val cardShape = RoundedCornerShape(MaxRadii.group)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
            .toggleable(
                value = isGranted,
                role = Role.Switch,
                onValueChange = { onClick() }
            )
            .adaptiveGlass(shape = cardShape),
        shape = cardShape,
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(MaxSpacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (isGranted) colors.success else colors.textMuted,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(MaxSpacing.lg))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Text(description, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
            Spacer(Modifier.width(MaxSpacing.sm))
            Switch(
                checked = isGranted,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colors.onAccent,
                    checkedTrackColor = colors.accent
                )
            )
        }
    }
}

@Composable
fun WelcomeDetailPane(
    status: SettingsViewModel.SystemStatus = SettingsViewModel.SystemStatus(),
    onOpenChat: () -> Unit = {}
) {
    val colors = MaxTheme.colors
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        VisualVibe.LiquidBackground()
        Surface(
            modifier = Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(MaxSpacing.xxl)
                .widthIn(max = MaxSpacing.readingMaxWidth)
                .fillMaxWidth(),
            shape = RoundedCornerShape(MaxRadii.card),
            color = colors.surfaceRaised,
            border = BorderStroke(1.dp, colors.borderHairline)
        ) {
            Column(
                modifier = Modifier.padding(MaxSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                ) {
                    Surface(
                        modifier = Modifier.size(8.dp),
                        shape = CircleShape,
                        color = if (status.isServiceEnabled) colors.success else colors.accentText
                    ) {}
                    Text(
                        text = if (status.isServiceEnabled) "Accessibility active" else "Assistant standby",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textSecondary
                    )
                }
                Text(
                    text = "Assistant workspace",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "Manage permissions and engines from the left pane, or launch the conversational workspace below.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(MaxSpacing.xs))
                Button(
                    onClick = onOpenChat,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                    shape = RoundedCornerShape(MaxRadii.control),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(MaxSpacing.sm))
                    Text("Open MAX AI Chat", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
