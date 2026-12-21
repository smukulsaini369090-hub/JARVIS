package com.maxai.jarvis.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.theme.MAXAITheme
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.adaptiveGlass
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpScreen(
    onBack: () -> Unit,
    onNavigateToReport: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val colors = MaxTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }
    val cardShape = RoundedCornerShape(MaxRadii.card)

    fun openSystemSettings(intent: Intent, unavailableMessage: String) {
        runCatching { context.startActivity(intent) }.onFailure {
            coroutineScope.launch { snackbarHostState.showSnackbar(unavailableMessage) }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Setup Guide & Help",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(MaxSpacing.touchTargetMin)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Navigate back",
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
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            VisualVibe.LiquidBackground()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = MaxSpacing.readingMaxWidth)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(MaxSpacing.lg)
                ) {
                    Text(
                        text = "Quick Activation Checklist",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.semantics { heading() }
                    )

                    SetupInstructionStep(
                        stepNumber = "1",
                        icon = Icons.Rounded.AccessibilityNew,
                        title = "Enable Accessibility Service (Optional)",
                        description = "Only needed for hands-free screen control, tapping buttons, and automating actions inside other apps. On Android 13+, if greyed out after a direct APK install: App Info -> 3-dot menu -> Allow restricted settings.",
                        actionLabel = "Open Accessibility Settings",
                        onAction = {
                            openSystemSettings(
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                                "Accessibility settings unavailable on this device"
                            )
                        }
                    )

                    SetupInstructionStep(
                        stepNumber = "2",
                        icon = Icons.Rounded.Layers,
                        title = "Allow Display Over Other Apps (Optional)",
                        description = "Enables the edge glow aura, floating quick trigger pill, and confirmation overlays above other apps.",
                        actionLabel = "Open Overlay Settings",
                        onAction = {
                            openSystemSettings(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                ),
                                "Overlay settings unavailable on this device"
                            )
                        }
                    )

                    SetupInstructionStep(
                        stepNumber = "3",
                        icon = Icons.Rounded.BatteryChargingFull,
                        title = "Disable Battery Restrictions",
                        description = "Prevents aggressive OEM background killers from stopping hands-free wake detection and accessibility control.",
                        actionLabel = "Open Battery Settings",
                        onAction = {
                            openSystemSettings(
                                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                                "Open system Battery settings manually to set MAX AI to Unrestricted"
                            )
                        }
                    )

                    // Tips card
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .adaptiveGlass(shape = cardShape),
                        shape = cardShape,
                        color = Color.Transparent
                    ) {
                        Column(
                            modifier = Modifier.padding(MaxSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = colors.accentText)
                                Spacer(Modifier.width(MaxSpacing.sm))
                                Text(
                                    text = "Voice & Chat Tips",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary
                                )
                            }
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp).padding(top = 2.dp)
                                )
                                Spacer(Modifier.width(MaxSpacing.sm))
                                Text(
                                    text = "Tap the glowing capsule on screen or say \"Hey Max\" (when Wake Word is enabled) to issue multi-app commands like \"Open Spotify and play Acoustic Focus\".",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }

                    // Support & Bug Reporting
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .adaptiveGlass(shape = cardShape),
                        shape = cardShape,
                        color = Color.Transparent
                    ) {
                        Column(
                            modifier = Modifier.padding(MaxSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                        ) {
                            Text(
                                text = "Still hitting an issue?",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Send device diagnostics and optional voice context to troubleshoot automation failures.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            Button(
                                onClick = onNavigateToReport,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                shape = RoundedCornerShape(MaxRadii.control),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.dangerContainer,
                                    contentColor = colors.onDangerContainer
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BugReport,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(MaxSpacing.sm))
                                Text("Report an Issue", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SetupInstructionStep(
    stepNumber: String,
    icon: ImageVector,
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = MaxTheme.colors
    val cardShape = RoundedCornerShape(MaxRadii.card)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .adaptiveGlass(shape = cardShape),
        shape = cardShape,
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier.padding(MaxSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    modifier = Modifier.size(32.dp),
                    shape = CircleShape,
                    color = colors.accentSubtle
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = stepNumber,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.accentText
                        )
                    }
                }
                Spacer(Modifier.width(MaxSpacing.md))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = colors.accentText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(MaxSpacing.xs))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                    }
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            if (actionLabel != null && onAction != null) {
                OutlinedButton(
                    onClick = onAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                    shape = RoundedCornerShape(MaxRadii.control),
                    border = BorderStroke(1.dp, colors.borderStrong)
                ) {
                    Text(actionLabel, color = colors.textPrimary)
                    Spacer(Modifier.width(MaxSpacing.xs))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = colors.accentText,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun HelpScreenPreview() {
    MAXAITheme {
        HelpScreen(onBack = {}, onNavigateToReport = {})
    }
}
