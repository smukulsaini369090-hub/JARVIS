package com.maxai.jarvis.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.viewmodel.JarvisReadiness
import com.maxai.jarvis.util.OEMManager

/**
 * Dismissible first-run readiness checklist banner shown in ChatScreen until core setup
 * is complete or dismissed. Users can reopen it anytime from ChatTopBar or Settings.
 */
@Composable
fun ReadinessChecklistBanner(
    readiness: JarvisReadiness,
    showRestrictedSettingsHint: Boolean,
    onOpenChecklist: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaxTheme.colors
    val pendingSteps = buildList {
        if (!readiness.hasGeminiKey) add("Cloud key")
        if (!readiness.hasMicrophonePermission) add("Mic")
        if (!readiness.isAccessibilityEnabled) add("Optional automation")
    }
    if (pendingSteps.isEmpty() && !showRestrictedSettingsHint) return

    Surface(
        modifier = modifier
            .widthIn(max = MaxSpacing.readingMaxWidth)
            .fillMaxWidth()
            .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.xs),
        shape = RoundedCornerShape(MaxRadii.card),
        color = colors.surfaceRaised,
        border = BorderStroke(1.dp, colors.borderHairline)
    ) {
        Column(
            modifier = Modifier.padding(MaxSpacing.md),
            verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = colors.accentText,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Setup Readiness Checklist",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(
                        minWidth = MaxSpacing.touchTargetMin,
                        minHeight = MaxSpacing.touchTargetMin
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss readiness checklist",
                        tint = colors.textSecondary
                    )
                }
            }
            Text(
                text = if (!readiness.isAccessibilityEnabled) {
                    "Chat works immediately without Accessibility. Optional steps remaining: ${pendingSteps.joinToString(", ")}."
                } else {
                    "Remaining steps: ${pendingSteps.joinToString(", ")}."
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            if (showRestrictedSettingsHint) {
                Text(
                    text = "Android 13+ sideload tip: App Info → ⋮ (top right) → Allow restricted settings.",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.warningText
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onOpenChecklist,
                    modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                    shape = RoundedCornerShape(MaxRadii.control),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text("Open checklist")
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                ) {
                    Text("Hide for now", color = colors.textSecondary)
                }
            }
        }
    }
}

/**
 * Android 13-15+ (API 33+) sideloaded APK Restricted Settings recovery helper.
 * Shown only on the direct flavor when Accessibility or Notification access is still disabled.
 */
@Composable
fun RestrictedSettingsGuideCard(
    onOpenAppInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaxTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(MaxRadii.card),
        color = colors.warningContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(MaxSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = colors.warningText,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Android 13+ Restricted Settings Guide",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            }
            Text(
                text = "If Android grays out Accessibility or Notification Access on a sideloaded APK:\n" +
                    "1. Tap Open App Info below\n" +
                    "2. Tap the 3-dots menu (⋮) in the top-right corner\n" +
                    "3. Tap Allow restricted settings and confirm\n" +
                    "4. Return and enable Accessibility",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            OutlinedButton(
                onClick = onOpenAppInfo,
                modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                shape = RoundedCornerShape(MaxRadii.control),
                border = BorderStroke(1.dp, colors.borderStrong),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(MaxSpacing.xs))
                Text("Open App Info")
            }
        }
    }
}

/**
 * Shared OEM Autostart + Battery optimization action row + optional-Accessibility explainer
 * appended cleanly below core readiness controls in bottom sheets.
 */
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
                    imageVector = Icons.Rounded.BatteryChargingFull,
                    contentDescription = null,
                    tint = if (isIgnoringBatteryOptimizations) colors.success else colors.warningText,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$brand Autostart & Battery",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (isIgnoringBatteryOptimizations) {
                            "Unrestricted battery active — tap to review"
                        } else {
                            "Prevent background wake-word stops"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isIgnoringBatteryOptimizations) colors.success else colors.warningText
                    )
                }
                Text(
                    text = "Open",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.accentText
                )
            }
        }

        if (showRestrictedSettingsHelp) {
            RestrictedSettingsGuideCard(onOpenAppInfo = onOpenAppInfo)
        }

        Row(
            modifier = Modifier.padding(top = MaxSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Accessibility is optional. AI Chat, Gemini cloud Q&A, Knowledge Base, and standard voice answers work without it.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}

/**
 * Full Readiness Checklist modal content reusable directly from Settings.
 */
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
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.md),
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Assistant Readiness Checklist",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "$readyCount / 4 ready",
                style = com.maxai.jarvis.ui.theme.MaxTypographyExtras.TabularLabel,
                color = if (readyCount >= 2) colors.success else colors.textSecondary
            )
        }
        androidx.compose.material3.LinearProgressIndicator(
            progress = { readyCount / 4f },
            modifier = Modifier.fillMaxWidth().height(5.dp),
            color = colors.accent,
            trackColor = colors.surfaceElevated
        )
        Text(
            text = "Core Chat and Voice Q&A work immediately. Grant optional controls below only for hands-free automation.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Spacer(Modifier.height(MaxSpacing.xs))

        SettingsChecklistRow(
            icon = Icons.Rounded.Key,
            title = "Cloud AI Key (Gemini)",
            subtitle = if (hasGeminiKey) "Configured locally (BYOK)" else "Needed for cloud Gemini answers",
            actionLabel = if (hasGeminiKey) "Manage" else "Configure",
            isReady = hasGeminiKey,
            isOptional = false,
            onClick = onOpenGeminiSetup
        )
        SettingsChecklistRow(
            icon = Icons.Rounded.Mic,
            title = "Microphone Permission",
            subtitle = if (hasMicrophonePermission) "Granted for speech input" else "Tap to grant voice input",
            actionLabel = if (hasMicrophonePermission) "Settings" else "Grant",
            isReady = hasMicrophonePermission,
            isOptional = false,
            onClick = onRequestMicrophone
        )
        SettingsChecklistRow(
            icon = Icons.Rounded.Layers,
            title = "Floating Overlay (Optional)",
            subtitle = if (hasOverlayPermission) "Active for aura & quick orb" else "Optional — enables screen orb",
            actionLabel = if (hasOverlayPermission) "Settings" else "Grant",
            isReady = hasOverlayPermission,
            isOptional = true,
            onClick = onOpenOverlaySettings
        )
        SettingsChecklistRow(
            icon = Icons.Rounded.AccessibilityNew,
            title = "Accessibility Service (Optional)",
            subtitle = if (isAccessibilityEnabled) "Active for UI automation" else "Optional — tap automation & screen scan",
            actionLabel = if (isAccessibilityEnabled) "Settings" else "Enable",
            isReady = isAccessibilityEnabled,
            isOptional = true,
            onClick = onOpenAccessibilitySettings
        )

        ReadinessExtrasSection(
            isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
            showRestrictedSettingsHelp = showRestrictedSettingsHelp,
            onOpenAutostartSettings = onOpenAutostartSettings,
            onOpenAppInfo = onOpenAppInfo
        )
        Spacer(Modifier.height(MaxSpacing.lg))
    }
}

@Composable
private fun SettingsChecklistRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    isReady: Boolean,
    isOptional: Boolean = false,
    onClick: () -> Unit
) {
    val colors = MaxTheme.colors
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(MaxRadii.card),
        color = colors.surfaceRaised,
        border = BorderStroke(0.75.dp, colors.borderHairline)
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
                    text = subtitle,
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
