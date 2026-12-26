package com.maxai.jarvis.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.design.MaxPrimaryButton
import com.maxai.jarvis.ui.design.MaxSecondaryButton
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.VisualVibe.spatialCard
import com.maxai.jarvis.ui.viewmodel.JarvisReadiness
import com.maxai.jarvis.util.OEMManager

@Composable
fun ReadinessChecklistBanner(
    readiness: JarvisReadiness,
    showRestrictedSettingsHint: Boolean,
    onOpenChecklist: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaxTheme.colors
    val pending = buildList {
        if (!readiness.hasGeminiKey) add("Cloud key")
        if (!readiness.hasMicrophonePermission) add("Mic")
        if (!readiness.isAccessibilityEnabled) add("Automation")
    }
    if (pending.isEmpty() && !showRestrictedSettingsHint) return

    Surface(
        modifier = modifier
            .widthIn(max = MaxSpacing.readingMaxWidth)
            .fillMaxWidth()
            .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.xs),
        shape = RoundedCornerShape(MaxRadii.card),
        color = colors.surfaceRaised,
        border = BorderStroke(0.75.dp, colors.borderHairline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = MaxSpacing.md, end = 6.dp, top = MaxSpacing.sm, bottom = MaxSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
        ) {
            IconWell(
                icon = Icons.Rounded.Tune,
                containerColor = colors.accentSubtle,
                tint = colors.accentText,
                size = 34.dp,
                iconSize = 17.dp
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = "Setup Readiness",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = if (pending.isNotEmpty()) {
                        "Remaining: ${pending.joinToString(" · ")}"
                    } else {
                        "Allow Restricted Settings if Android blocks toggles."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Surface(
                onClick = onOpenChecklist,
                shape = CircleShape,
                color = colors.accentSubtle
            ) {
                Text(
                    text = "Review",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onAccentSubtle,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Close, "Dismiss checklist", tint = colors.textMuted, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun RestrictedSettingsGuideCard(
    onOpenAppInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaxTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .spatialCard(
                shape = RoundedCornerShape(MaxRadii.card),
                containerColor = colors.warningContainer,
                highlightBorder = colors.warningText.copy(alpha = 0.28f)
            )
            .padding(MaxSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
        ) {
            Icon(Icons.Rounded.Info, null, tint = colors.warningText, modifier = Modifier.size(19.dp))
            Text(
                text = "Sideloaded app? Unlock Restricted Settings",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.onWarningContainer
            )
        }
        Text(
            text = "On Android 13+, open App Info -> tap the top-right menu -> select \"Allow restricted settings\" before enabling Accessibility or Notification Access.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onWarningContainer.copy(alpha = 0.9f)
        )
        MaxSecondaryButton(
            text = "Open App Info",
            icon = Icons.AutoMirrored.Rounded.OpenInNew,
            onClick = onOpenAppInfo,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun ReadinessExtrasSection(
    isIgnoringBatteryOptimizations: Boolean,
    showRestrictedSettingsHelp: Boolean,
    onOpenAutostartSettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaxTheme.colors
    val brand = OEMManager.getDeviceBrand()
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
    ) {
        Surface(
            onClick = onOpenAutostartSettings,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(MaxRadii.card),
            color = colors.surfaceRaised,
            border = BorderStroke(0.75.dp, colors.borderHairline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .padding(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
            ) {
                IconWell(
                    icon = Icons.Rounded.BatteryChargingFull,
                    containerColor = if (isIgnoringBatteryOptimizations) colors.successContainer else colors.surfaceElevated,
                    tint = if (isIgnoringBatteryOptimizations) colors.success else colors.textSecondary
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = if (isIgnoringBatteryOptimizations) "Battery unrestricted" else "$brand background startup",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (isIgnoringBatteryOptimizations) {
                            "Wake-word service is allowed to stay responsive."
                        } else {
                            "Prevent OS battery killers from stopping Hey Max."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = colors.textMuted, modifier = Modifier.size(16.dp))
            }
        }

        if (showRestrictedSettingsHelp) {
            RestrictedSettingsGuideCard(onOpenAppInfo = onOpenAppInfo)
        }
    }
}

@Composable
fun SettingsReadinessSheetContent(
    hasGeminiKey: Boolean,
    hasMicrophonePermission: Boolean,
    hasOverlayPermission: Boolean,
    isAccessibilityEnabled: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    showRestrictedSettingsHelp: Boolean,
    onOpenGeminiSetup: () -> Unit,
    onRequestMicrophone: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAutostartSettings: () -> Unit,
    onOpenAppInfo: () -> Unit
) {
    val colors = MaxTheme.colors
    val readyCount = listOf(hasGeminiKey, hasMicrophonePermission, hasOverlayPermission, isAccessibilityEnabled).count { it }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.md),
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Setup Readiness",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = "Core features work right away; automation is optional.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            StatusPillBadge(
                label = "$readyCount / 4",
                containerColor = if (readyCount == 4) colors.successContainer else colors.accentSubtle,
                contentColor = if (readyCount == 4) colors.onSuccessContainer else colors.onAccentSubtle,
                icon = if (readyCount == 4) Icons.Rounded.CheckCircle else Icons.Rounded.Security
            )
        }

        ReadinessRowItem(
            icon = Icons.Rounded.Key,
            title = "AI Provider Key (BYOK)",
            subtitle = if (hasGeminiKey) "Gemini key saved securely on device." else "Add a free Gemini key or use an offline model.",
            isDone = hasGeminiKey,
            actionLabel = if (hasGeminiKey) "Manage" else "Add key",
            onAction = onOpenGeminiSetup
        )
        ReadinessRowItem(
            icon = Icons.Rounded.Mic,
            title = "Microphone Permission",
            subtitle = if (hasMicrophonePermission) "Ready for hands-free voice commands." else "Required for dictation and Hey Max.",
            isDone = hasMicrophonePermission,
            actionLabel = if (hasMicrophonePermission) "Granted" else "Grant",
            onAction = onRequestMicrophone
        )
        ReadinessRowItem(
            icon = Icons.Rounded.Layers,
            title = "Display Over Other Apps",
            subtitle = if (hasOverlayPermission) "Floating voice pill can appear anywhere." else "Optional overlay for instant assistant bubble.",
            isDone = hasOverlayPermission,
            actionLabel = if (hasOverlayPermission) "Active" else "Enable",
            onAction = onOpenOverlaySettings
        )
        ReadinessRowItem(
            icon = Icons.Rounded.AccessibilityNew,
            title = "Accessibility Service",
            subtitle = if (isAccessibilityEnabled) "On-screen automation active." else "Optional for tap, scroll, and custom macros.",
            isDone = isAccessibilityEnabled,
            actionLabel = if (isAccessibilityEnabled) "Active" else "Enable",
            onAction = onOpenAccessibilitySettings
        )

        ReadinessExtrasSection(
            isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
            showRestrictedSettingsHelp = showRestrictedSettingsHelp,
            onOpenAutostartSettings = onOpenAutostartSettings,
            onOpenAppInfo = onOpenAppInfo
        )
        Spacer(Modifier.height(MaxSpacing.sm))
    }
}

@Composable
private fun ReadinessRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isDone: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    val colors = MaxTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .spatialCard(shape = RoundedCornerShape(MaxRadii.card), containerColor = colors.surfaceRaised)
            .padding(MaxSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
    ) {
        IconWell(
            icon = icon,
            containerColor = if (isDone) colors.successContainer else colors.surfaceElevated,
            tint = if (isDone) colors.success else colors.textMuted
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        if (isDone) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.successContainer)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = actionLabel,
                    style = MaxTypographyExtras.TabularLabel,
                    color = colors.onSuccessContainer
                )
            }
        } else {
            MaxPrimaryButton(text = actionLabel, onClick = onAction)
        }
    }
}
