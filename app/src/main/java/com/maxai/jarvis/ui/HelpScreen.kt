package com.maxai.jarvis.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.maxai.jarvis.ui.components.GroupedInsetContainer
import com.maxai.jarvis.ui.components.GroupedInsetDivider
import com.maxai.jarvis.ui.components.GroupedSectionHeader
import com.maxai.jarvis.ui.design.MaxSecondaryButton
import com.maxai.jarvis.ui.design.MaxTopBar
import com.maxai.jarvis.ui.settings.GroupedSettingsNavRow
import com.maxai.jarvis.ui.theme.MAXAITheme
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.spatialCard
import com.maxai.jarvis.util.OEMManager
import com.maxai.jarvis.util.ServiceUtils

@Composable
fun HelpScreen(
    onBack: () -> Unit,
    onNavigateToReport: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaxTheme.colors
    val accessibilityOn = remember(context) { ServiceUtils.isAccessibilityServiceEnabled(context) }

    Box(modifier = Modifier.fillMaxSize()) {
        VisualVibe.LiquidBackground()
        Column(modifier = Modifier.fillMaxSize()) {
            MaxTopBar(
                title = "Setup Guide & Help",
                subtitle = "Step-by-step Android & OEM checklist",
                onBack = onBack
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(
                    modifier = Modifier
                        .widthIn(max = MaxSpacing.readingMaxWidth)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                ) {
                    GroupedSectionHeader("Quick Setup Steps")
                    SetupInstructionStep(
                        stepNumber = 1,
                        title = "Add Free AI Provider Key",
                        description = "Paste a free Gemini API key from Google AI Studio or download an offline model in AI Providers & Models.",
                        icon = Icons.Rounded.Key,
                        actionLabel = null,
                        onAction = null
                    )
                    SetupInstructionStep(
                        stepNumber = 2,
                        title = "Enable Microphone & Wake Word",
                        description = "Grant microphone access for offline Vosk \"Hey Max\" listening and quick dictation.",
                        icon = Icons.Rounded.Mic,
                        actionLabel = "App Permissions",
                        onAction = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
                            }
                        }
                    )
                    SetupInstructionStep(
                        stepNumber = 3,
                        title = "Optional Accessibility Automation",
                        description = if (accessibilityOn) {
                            "Accessibility Service is active. Screen navigation and custom workflows are ready."
                        } else {
                            "On Android 13+ sideloaded builds, tap App Info -> Allow restricted settings before toggling Accessibility."
                        },
                        icon = Icons.Rounded.AccessibilityNew,
                        actionLabel = if (accessibilityOn) null else "Open Settings",
                        onAction = if (accessibilityOn) null else ({
                            runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        })
                    )
                    SetupInstructionStep(
                        stepNumber = 4,
                        title = "Disable Aggressive Battery Kills",
                        description = "${OEMManager.getDeviceBrand()} devices may pause background listeners. Allow Unrestricted battery mode.",
                        icon = Icons.Rounded.BatteryChargingFull,
                        actionLabel = "Battery Settings",
                        onAction = {
                            if (!OEMManager.openAutostartSettings(context)) {
                                runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                            }
                        }
                    )

                    GroupedSectionHeader("Need Help?")
                    GroupedInsetContainer {
                        GroupedSettingsNavRow(
                            title = "Report an Issue",
                            subtitle = "Attach a PII-masked diagnostic summary or voice note",
                            icon = Icons.Rounded.BugReport,
                            iconBg = colors.surfaceElevated,
                            iconTint = colors.textPrimary,
                            onClick = onNavigateToReport
                        )
                        GroupedInsetDivider()
                        GroupedSettingsNavRow(
                            title = "OEM Background Tips",
                            subtitle = OEMManager.getOptimizationGuidance(),
                            icon = Icons.Rounded.BatteryChargingFull,
                            isExternal = true,
                            onClick = { OEMManager.openAutostartSettings(context) }
                        )
                    }
                    Spacer(Modifier.height(MaxSpacing.lg))
                }
            }
        }
    }
}

@Composable
fun SetupInstructionStep(
    stepNumber: Int,
    title: String,
    description: String,
    icon: ImageVector,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = MaxTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .spatialCard(shape = RoundedCornerShape(MaxRadii.card))
            .padding(MaxSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(colors.accentSubtle),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stepNumber.toString(),
                    style = MaxTypographyExtras.TabularMetric,
                    color = colors.onAccentSubtle
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            androidx.compose.material3.Icon(icon, null, tint = colors.accentText, modifier = Modifier.size(18.dp))
        }
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            MaxSecondaryButton(text = actionLabel, onClick = onAction, modifier = Modifier.fillMaxWidth())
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
