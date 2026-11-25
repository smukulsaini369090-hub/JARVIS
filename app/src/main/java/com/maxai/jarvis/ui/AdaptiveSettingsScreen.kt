package com.maxai.jarvis.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Warning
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.MotionSpecs
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.adaptiveGlass
import com.maxai.jarvis.ui.viewmodel.SettingsViewModel
import com.maxai.jarvis.util.BiometricAuthManager
import com.maxai.jarvis.util.CompatibilityManager
import com.maxai.jarvis.util.MemoryManager
import com.maxai.jarvis.util.OEMManager
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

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
    viewModel: SettingsViewModel = viewModel(),
) {
    val navigator = rememberListDetailPaneScaffoldNavigator<String>()
    val status by viewModel.status.collectAsState()

    ListDetailPaneScaffold(
        directive = navigator.scaffoldDirective,
        value = navigator.scaffoldValue,
        listPane = {
            SettingsListPane(
                status = status,
                settingsViewModel = viewModel,
                onNavigateToChat = onNavigateToChat,
                onNavigateToLibrary = onNavigateToLibrary,
                onNavigateToGemini = onNavigateToGemini,
                onNavigateToKnowledgeBase = onNavigateToKnowledgeBase,
                onNavigateToSuggestions = onNavigateToSuggestions,
                onNavigateToProfile = onNavigateToProfile,
                onNavigateToHelp = onNavigateToHelp,
                onNavigateToPrivacy = onNavigateToPrivacy,
                onNavigateToTerms = onNavigateToTerms
            )
        },
        detailPane = {
            WelcomeDetailPane(
                status = status,
                onOpenChat = onNavigateToChat
            )
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsListPane(
    status: SettingsViewModel.SystemStatus,
    settingsViewModel: SettingsViewModel,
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
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showCompatibilityDetails by remember { mutableStateOf(false) }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.fillMaxSize().testTag("settings_screen"),
        containerColor = Color.Transparent,
        topBar = {
            val scrolled = scrollBehavior.state.collapsedFraction > 0.01f

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = if (scrolled) colors.surface.copy(alpha = 0.94f) else Color.Transparent,
                contentColor = colors.textPrimary,
                border = if (scrolled) BorderStroke(1.dp, colors.borderHairline) else null
            ) {
                LargeTopAppBar(
                    title = {
                        Text(
                            text = "MAX AI Settings",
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

            val userEmail by settingsViewModel.preferenceManager.userEmail.collectAsState(initial = "")
            val userNameState by settingsViewModel.preferenceManager.userName.collectAsState(initial = null)
            val userImageUri by settingsViewModel.preferenceManager.userImageUri.collectAsState(initial = null)

            val displayGreeting = remember(userNameState, userEmail) {
                val resolvedName = if (!userNameState.isNullOrBlank()) {
                    userNameState
                } else if (!userEmail.isNullOrBlank()) {
                    userEmail!!.substringBefore("@")
                        .split(".", "_", "-")
                        .filter { it.isNotBlank() }
                        .joinToString(" ") { part ->
                            part.replaceFirstChar { if (it.isLowerCase()) it.uppercase() else it.toString() }
                        }
                } else {
                    null
                }
                if (!resolvedName.isNullOrBlank()) "Welcome back, $resolvedName" else "Assistant workspace"
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .padding(horizontal = MaxSpacing.screenHorizontal),
                contentPadding = innerPadding,
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
            ) {
                item(key = "user_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                            .clickable { onNavigateToProfile() }
                            .padding(vertical = MaxSpacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(52.dp),
                            shape = CircleShape,
                            color = colors.accentSubtle,
                            border = BorderStroke(1.dp, colors.borderHairline)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (!userImageUri.isNullOrBlank()) {
                                    AsyncImage(
                                        model = userImageUri,
                                        contentDescription = "Profile picture",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = colors.accentText,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(MaxSpacing.lg))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = displayGreeting,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.size(8.dp),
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
                    }
                }

                item(key = "open_chat_card", contentType = "chat_entry") {
                    ChatEntryCard(onClick = onNavigateToChat)
                }

                item(key = "status_card", contentType = "status") {
                    CompatibilityReportCard(onClick = { showCompatibilityDetails = true })
                }

                item(key = "optimization_card", contentType = "status") {
                    OEMOptimizationCard(status.isIgnoringBatteryOptimizations)
                }

                item(key = "accessibility_status", contentType = "status") {
                    StatusCard(
                        title = "Accessibility Service",
                        status = if (status.isServiceEnabled) "Active and ready" else "Disabled (limited mode)",
                        icon = Icons.Rounded.AccessibilityNew,
                        isActive = status.isServiceEnabled,
                        onClick = {
                            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            context.startActivity(intent)
                        }
                    )
                }

                item(key = "appearance_header", contentType = "header") {
                    SectionHeader("Appearance")
                }

                item(key = "dynamic_color_toggle", contentType = "appearance") {
                    PermissionToggle(
                        title = "Wallpaper dynamic color",
                        description = "Off preserves calibrated OLED Obsidian contrast.",
                        icon = Icons.Rounded.Palette,
                        isGranted = status.isDynamicColorEnabled,
                        onClick = { settingsViewModel.toggleDynamicColor() }
                    )
                }

                item(key = "permissions_header", contentType = "header") {
                    SectionHeader("System permissions")
                }

                item(key = "notification_access", contentType = "permission") {
                    PermissionToggle(
                        title = "Notification access",
                        description = "Required to read incoming messages.",
                        icon = Icons.Rounded.NotificationsActive,
                        isGranted = status.hasNotificationAccess,
                        onClick = {
                            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            context.startActivity(intent)
                        }
                    )
                }

                item(key = "overlay_permission", contentType = "permission") {
                    PermissionToggle(
                        title = "Display over other apps",
                        description = "Required for status overlay.",
                        icon = Icons.Rounded.Layers,
                        isGranted = status.hasOverlayPermission,
                        onClick = {
                            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                            intent.data = "package:${context.packageName}".toUri()
                            context.startActivity(intent)
                        }
                    )
                }

                item(key = "write_settings", contentType = "permission") {
                    PermissionToggle(
                        title = "Modify system settings",
                        description = "Required to adjust brightness.",
                        icon = Icons.Rounded.SettingsBrightness,
                        isGranted = status.hasWriteSettings,
                        onClick = {
                            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
                            intent.data = "package:${context.packageName}".toUri()
                            context.startActivity(intent)
                        }
                    )
                }

                item(key = "battery_optimization", contentType = "permission") {
                    PermissionToggle(
                        title = "Ignore battery optimization",
                        description = "Required to keep background monitoring active.",
                        icon = Icons.Rounded.BatteryChargingFull,
                        isGranted = status.isIgnoringBatteryOptimizations,
                        onClick = {
                            if (!status.isIgnoringBatteryOptimizations) {
                                OEMManager.requestIgnoreBatteryOptimizations(context)
                            }
                        }
                    )
                }

                item(key = "wake_word_toggle", contentType = "feature") {
                    PermissionToggle(
                        title = "Voice wake-up (Hey Max)",
                        description = "Activate voice listening hands-free.",
                        icon = Icons.Rounded.Mic,
                        isGranted = status.isWakeWordEnabled,
                        onClick = { settingsViewModel.toggleWakeWord() }
                    )
                }

                item(key = "default_assistant", contentType = "feature") {
                    CommandLibraryCard(
                        title = "Set as default assistant",
                        subtitle = "Enable system-level Hey Max trigger",
                        icon = Icons.Rounded.ManageAccounts,
                        onClick = {
                            val intent = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
                            context.startActivity(intent)
                        }
                    )
                }

                item(key = "features_header", contentType = "header") {
                    SectionHeader("Features")
                }

                item(key = "gemini_setup_card", contentType = "feature") {
                    CommandLibraryCard(
                        title = "MAX AI Cloud Assistant",
                        subtitle = "Configure your Gemini API key",
                        icon = Icons.Rounded.AutoAwesome,
                        onClick = onNavigateToGemini
                    )
                }

                item(key = "knowledge_base_card", contentType = "feature") {
                    CommandLibraryCard(
                        title = "Personal Knowledge Base",
                        subtitle = "Train the assistant with your own facts",
                        icon = Icons.Rounded.Storage,
                        onClick = onNavigateToKnowledgeBase
                    )
                }

                item(key = "suggestions_card", contentType = "feature") {
                    CommandLibraryCard(
                        title = "Suggest features",
                        subtitle = "Share ideas for upcoming capabilities",
                        icon = Icons.Rounded.Lightbulb,
                        onClick = onNavigateToSuggestions
                    )
                }

                item(key = "command_library_card", contentType = "feature") {
                    CommandLibraryCard(
                        title = "Command Library",
                        subtitle = "Explore voice and automation commands",
                        icon = Icons.Rounded.Explore,
                        onClick = onNavigateToLibrary
                    )
                }

                item(key = "help_card", contentType = "feature") {
                    CommandLibraryCard(
                        title = "Help and support",
                        subtitle = "Guide and issue reporting",
                        icon = Icons.AutoMirrored.Rounded.Help,
                        onClick = onNavigateToHelp
                    )
                }

                item(key = "privacy_policy_card", contentType = "feature") {
                    CommandLibraryCard(
                        title = "Privacy policy",
                        subtitle = "Read how local encryption protects your data",
                        icon = Icons.Rounded.Shield,
                        onClick = onNavigateToPrivacy
                    )
                }

                item(key = "terms_card", contentType = "feature") {
                    CommandLibraryCard(
                        title = "Terms of service",
                        subtitle = "Usage rules and guidelines",
                        icon = Icons.Rounded.Gavel,
                        onClick = onNavigateToTerms
                    )
                }

                item(key = "share_app_card", contentType = "feature") {
                    CommandLibraryCard(
                        title = "Share MAX AI",
                        subtitle = "Share with friends and colleagues",
                        icon = Icons.Rounded.Share,
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "MAX AI Assistant")
                                putExtra(Intent.EXTRA_TEXT, "Check out MAX AI Assistant for Android.")
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share MAX AI"))
                        }
                    )
                }

                item(key = "app_version_card", contentType = "info") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = MaxSpacing.sm),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "MAX AI Assistant v1.0.0 (Build 1)",
                            style = MaxTypographyExtras.TabularMetric,
                            color = colors.textMuted
                        )
                    }
                }

                item(key = "actions", contentType = "action") {
                    Spacer(modifier = Modifier.height(MaxSpacing.xs))
                    Button(
                        onClick = {
                            if (!android.app.ActivityManager.isUserAMonkey()) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val activity = context as? FragmentActivity
                                if (activity != null) {
                                    BiometricAuthManager.showBiometricPrompt(
                                        activity = activity,
                                        title = "Authorize wipe",
                                        subtitle = "Confirm biometric to delete all data",
                                        onSuccess = { showDeleteDialog = true },
                                        onError = {}
                                    )
                                } else {
                                    showDeleteDialog = true
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                            .graphicsLayer(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.dangerContainer,
                            contentColor = colors.onDangerContainer
                        ),
                        border = BorderStroke(1.dp, colors.dangerText.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(MaxRadii.control)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(MaxSpacing.sm))
                        Text("Wipe all local memory", style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(modifier = Modifier.height(MaxSpacing.lg))
                }
            }
        }
    }

    if (showCompatibilityDetails) {
        CompatibilityDetailsDialog(onDismiss = { showCompatibilityDetails = false })
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    coroutineScope.launch {
                        preferenceManager.clearAllData()
                        MemoryManager.saveUserName(context, "")
                        showDeleteDialog = false
                    }
                }) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
            },
            title = { Text("Wipe all data?") },
            text = { Text("This will permanently delete your local account and all saved personal memory.") }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaxTheme.colors.accentText,
        modifier = Modifier.padding(top = MaxSpacing.sm, bottom = MaxSpacing.xs)
    )
}

@Composable
private fun ChatEntryCard(onClick: () -> Unit) {
    val colors = MaxTheme.colors
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
        shape = RoundedCornerShape(MaxRadii.card),
        color = colors.accentSubtle,
        border = BorderStroke(1.dp, colors.accentText.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(MaxSpacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(MaxRadii.control),
                color = colors.accent
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Chat,
                        contentDescription = null,
                        tint = colors.onAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.width(MaxSpacing.lg))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Open MAX AI Chat",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onAccentSubtle
                )
                Text(
                    text = "Ask questions, run commands, and test responses",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onAccentSubtle.copy(alpha = 0.85f)
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.onAccentSubtle
            )
        }
    }
}

@Composable
fun CommandLibraryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val colors = MaxTheme.colors
    val delayMs = remember { OEMManager.getInteractionDelayMs() }
    val cardShape = RoundedCornerShape(MaxRadii.card)

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (delayMs > 0) {
                scope.launch {
                    kotlinx.coroutines.delay(delayMs.milliseconds)
                    onClick()
                }
            } else {
                onClick()
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
            .adaptiveGlass(shape = cardShape),
        shape = cardShape,
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(MaxSpacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = colors.accentText, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(MaxSpacing.lg))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(18.dp)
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
    val haptic = LocalHapticFeedback.current
    val colors = MaxTheme.colors

    val accentTint = if (isIgnoringBattery) colors.success else colors.dangerText
    val surfaceColor = if (isIgnoringBattery) colors.surfaceRaised else colors.dangerContainer
    val headingColor = if (isIgnoringBattery) colors.textPrimary else colors.onDangerContainer
    val bodyColor = if (isIgnoringBattery) colors.textSecondary else colors.onDangerContainer.copy(alpha = 0.88f)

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
                    imageVector = if (isIgnoringBattery) Icons.Rounded.AutoFixHigh else Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = accentTint,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(MaxSpacing.md))
                Text(
                    text = if (isIgnoringBattery) "Background optimization for $brand" else "Fix background restrictions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = headingColor
                )
            }
            Spacer(Modifier.height(MaxSpacing.sm))
            Text(
                text = if (isIgnoringBattery) {
                    OEMManager.getOptimizationGuidance()
                } else {
                    "System battery rules may stop background voice detection. Enable unrestricted battery access."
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
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        title = { Text("Feature status and reasons", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)) {
                matrix.forEach { feature ->
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = if (feature.isEnabled) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                            contentDescription = null,
                            tint = if (feature.isEnabled) colors.success else colors.dangerText,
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
    val cardShape = RoundedCornerShape(MaxRadii.card)
    val containerColor by animateColorAsState(
        targetValue = if (isActive) Color.Transparent else colors.dangerContainer.copy(alpha = 0.65f),
        animationSpec = MotionSpecs.standardTween(reducedMotion = MaxTheme.reducedMotion),
        label = "statusCardContainer"
    )
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
            .adaptiveGlass(cardShape),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Row(
            modifier = Modifier.padding(MaxSpacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = CircleShape,
                color = if (isActive) colors.accentSubtle else colors.dangerContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = if (isActive) colors.accentText else colors.dangerText
                    )
                }
            }
            Spacer(Modifier.width(MaxSpacing.lg))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isActive) colors.accentText else colors.dangerText
                )
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textMuted)
        }
    }
}

@Composable
fun PermissionToggle(title: String, description: String, icon: ImageVector, isGranted: Boolean, onClick: () -> Unit) {
    val colors = MaxTheme.colors
    val cardShape = RoundedCornerShape(MaxRadii.card)
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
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
                tint = if (isGranted) colors.accentText else colors.dangerText,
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
                onCheckedChange = { onClick() },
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
