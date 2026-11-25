package com.maxai.jarvis.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.adaptiveGlass
import com.maxai.jarvis.ui.viewmodel.SettingsViewModel
import com.maxai.jarvis.util.*
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalMaterial3AdaptiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AdaptiveSettingsScreen(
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
            WelcomeDetailPane()
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsListPane(
    status: SettingsViewModel.SystemStatus,
    settingsViewModel: SettingsViewModel,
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
    var showDeleteDialog by remember { mutableStateOf(value = false) }
    var showCompatibilityDetails by remember { mutableStateOf(value = false) }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.fillMaxSize().testTag("settings_screen"),
        containerColor = Color.Transparent,
        topBar = {
            val scrolled = scrollBehavior.state.collapsedFraction > 0.01f
            
            Surface(
                modifier = if (scrolled) {
                    Modifier.fillMaxWidth().adaptiveGlass(shape = RoundedCornerShape(0.dp))
                } else {
                    Modifier.fillMaxWidth()
                },
                color = if (scrolled) {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                } else {
                    Color.Transparent
                },
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                LargeTopAppBar(
                    title = { 
                        Text(
                            "MAX AI Settings", 
                            fontWeight = FontWeight.Black,
                            style = MaterialTheme.typography.headlineMedium
                        ) 
                    },
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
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
            
            val userName = remember(userNameState, userEmail) {
                if (!userNameState.isNullOrBlank()) {
                    userNameState
                } else if (!userEmail.isNullOrBlank()) {
                    // Extract name from email: mukul.saini@gmail.com -> Mukul Saini
                    val namePart = userEmail!!.substringBefore("@")
                    namePart.split(".", "_", "-")
                        .joinToString(" ") { part ->
                            part.replaceFirstChar { if (it.isLowerCase()) it.uppercase() else it.toString() }
                        }
                } else {
                    "Sir"
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .padding(horizontal = 16.dp),
                contentPadding = innerPadding,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "user_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp, bottom = 16.dp)
                            .clickable { onNavigateToProfile() },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(56.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (!userImageUri.isNullOrBlank()) {
                                    AsyncImage(
                                        model = userImageUri,
                                        contentDescription = "Profile Picture",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.Person, 
                                        null, 
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(
                                text = "Welcome back, $userName",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Status: Online & Ready",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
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
                        status = if (status.isServiceEnabled) "Active & Powerful" else "Disabled (Limited Mode)",
                        icon = Icons.Rounded.AccessibilityNew,
                        isActive = status.isServiceEnabled,
                        onClick = {
                            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            context.startActivity(intent)
                        }
                    )
                }

                item(key = "permissions_header", contentType = "header") {
                    Text("System Permissions", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 8.dp))
                }

                item(key = "notification_access", contentType = "permission") {
                    PermissionToggle(
                        title = "Notification Access",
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
                        title = "Display Over Other Apps",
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
                        title = "Modify System Settings",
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
                        title = "Ignore Battery Optimization",
                        description = "Required to keep MAX AI active in background.",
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
                        title = "Voice Wake-up (Hey Max)",
                        description = "Activate MAX AI with your voice.",
                        icon = Icons.Rounded.Mic,
                        isGranted = status.isWakeWordEnabled,
                        onClick = {
                            settingsViewModel.toggleWakeWord()
                        }
                    )
                }

                item(key = "default_assistant", contentType = "feature") {
                    CommandLibraryCard(
                        title = "Set as Default Assistant",
                        subtitle = "Enable system-level 'Hey Max' like 'Hey Google'",
                        icon = Icons.Rounded.ManageAccounts,
                        onClick = {
                            val intent = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
                            context.startActivity(intent)
                        }
                    )
                }

                item(key = "features_header", contentType = "header") {
                    Text("Features", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 8.dp))
                }

                item(key = "gemini_setup_card", contentType = "feature") {
                    CommandLibraryCard(
                        title = "MAX AI Cloud Assistant",
                        subtitle = "Configure your MAX AI Cloud Key",
                        icon = Icons.Rounded.AutoAwesome,
                        onClick = onNavigateToGemini
                    )
                }

                item(key = "knowledge_base_card", contentType = "feature") {
                    CommandLibraryCard(
                        title = "Personal Knowledge Base",
                        subtitle = "Train MAX AI with your own facts",
                        icon = Icons.Rounded.Storage,
                        onClick = onNavigateToKnowledgeBase
                    )
                }

                item(key = "suggestions_card", contentType = "feature") {
                    CommandLibraryCard(
                        title = "Suggest Features",
                        subtitle = "Tell us what MAX AI should do next",
                        icon = Icons.Rounded.Lightbulb,
                        onClick = onNavigateToSuggestions
                    )
                }

                item(key = "command_library_card", contentType = "feature") {
                    CommandLibraryCard(
                        title = "Command Library",
                        subtitle = "Explore everything MAX AI can do",
                        icon = Icons.Rounded.Explore,
                        onClick = onNavigateToLibrary
                    )
                }

                item(key = "help_card", contentType = "feature") {
                    CommandLibraryCard(
                        title = "Help & Support",
                        subtitle = "Guide and Report Issue",
                        icon = Icons.Rounded.Help,
                        onClick = onNavigateToHelp
                    )
                }

                item(key = "privacy_policy_card", contentType = "feature") {
                    CommandLibraryCard(
                        title = "Privacy Policy",
                        subtitle = "Read how MAX AI protects your data",
                        icon = Icons.Rounded.Shield,
                        onClick = onNavigateToPrivacy
                    )
                }

                item(key = "terms_card", contentType = "feature") {
                    CommandLibraryCard(
                        title = "Terms of Service",
                        subtitle = "Usage rules and guidelines",
                        icon = Icons.Rounded.Gavel,
                        onClick = onNavigateToTerms
                    )
                }

                item(key = "share_app_card", contentType = "feature") {
                    CommandLibraryCard(
                        title = "Share MAX AI",
                        subtitle = "Share with friends & colleagues",
                        icon = Icons.Rounded.Share,
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "MAX AI Assistant")
                                putExtra(Intent.EXTRA_TEXT, "Check out MAX AI Assistant - Institutional Grade AI Automation for Android!")
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share MAX AI"))
                        }
                    )
                }

                item(key = "app_version_card", contentType = "info") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "MAX AI v1.0.0 (Build 1) • Production Ready",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    }
                }

                item(key = "actions", contentType = "action") {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { 
                            if (!android.app.ActivityManager.isUserAMonkey()) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val activity = context as? androidx.fragment.app.FragmentActivity
                                if (activity != null) {
                                    BiometricAuthManager.showBiometricPrompt(
                                        activity = activity,
                                        title = "Authorize Wipe",
                                        subtitle = "Confirm biometric to delete all data",
                                        onSuccess = { showDeleteDialog = true },
                                        onError = { /* Log or show toast */ }
                                    )
                                } else {
                                    showDeleteDialog = true 
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp).graphicsLayer(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f), contentColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Wipe All Local Memory", fontWeight = FontWeight.Bold)
                    }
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
            title = { Text("Wipe All Data?") },
            text = { Text("This will permanently delete your local account and all saved personal memory.") }
        )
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
    val delayMs = remember { OEMManager.getInteractionDelayMs() }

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
        modifier = Modifier.fillMaxWidth().adaptiveGlass(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun CompatibilityReportCard(onClick: () -> Unit) {
    val context = LocalContext.current
    val report = remember { CompatibilityManager.getCompatibilityReport(context) }
    
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().adaptiveGlass(),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = report,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Tap to view feature status",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun OEMOptimizationCard(isIgnoringBattery: Boolean) {
    val context = LocalContext.current
    val brand = remember { OEMManager.getDeviceBrand() }
    val haptic = LocalHapticFeedback.current
    
    Card(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            OEMManager.openAutostartSettings(context)
        },
        modifier = Modifier.fillMaxWidth().adaptiveGlass(
            shape = RoundedCornerShape(20.dp)
        ),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isIgnoringBattery) Icons.Rounded.AutoFixHigh else Icons.Rounded.Warning, 
                    null, 
                    tint = if (isIgnoringBattery) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    if (isIgnoringBattery) "Optimization for $brand" else "CRITICAL: Fix Background Issues", 
                    style = MaterialTheme.typography.titleMedium, 
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isIgnoringBattery) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                if (isIgnoringBattery) OEMManager.getOptimizationGuidance() else "MIUI/Android might kill MAX AI. Enable Autostart and No Restrictions now.",
                style = MaterialTheme.typography.bodySmall,
                color = if (isIgnoringBattery) 
                    MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f)
                else
                    MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Fix Background Killing", 
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isIgnoringBattery) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp), tint = if (isIgnoringBattery) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
fun CompatibilityDetailsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val matrix = remember { CompatibilityManager.getFeatureMatrix(context) }
    
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        title = { Text("Feature Status & Reasons", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                matrix.forEach { feature ->
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = if (feature.isEnabled) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                            contentDescription = null,
                            tint = if (feature.isEnabled) Color(0xFF10B981) else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp).padding(top = 2.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(feature.featureName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(feature.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    )
}

@Composable
fun StatusCard(title: String, status: String, icon: ImageVector, isActive: Boolean, onClick: () -> Unit) {
    val containerColor by animateColorAsState(
        targetValue = if (isActive) Color.Transparent else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.1f),
        label = "color"
    )
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().adaptiveGlass(RoundedCornerShape(20.dp)),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = CircleShape,
                color = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else MaterialTheme.colorScheme.error.copy(alpha = 0.1f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(status, style = MaterialTheme.typography.bodySmall, color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun PermissionToggle(title: String, description: String, icon: ImageVector, isGranted: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().adaptiveGlass(),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = if (isGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
                checked = isGranted,
                onCheckedChange = { onClick() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.primary,
                    checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    }
}

@Composable fun WelcomeDetailPane() { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Ready to assist you, Sir.") } }
