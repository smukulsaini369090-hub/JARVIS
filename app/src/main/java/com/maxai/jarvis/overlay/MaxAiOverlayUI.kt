package com.maxai.jarvis.overlay

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.ViewQuilt
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPasteOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sos
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.MainActivity
import com.maxai.jarvis.ui.components.iosPressScale
import com.maxai.jarvis.ui.graphics.AudioReactiveOrb
import com.maxai.jarvis.ui.graphics.VoiceWaveform
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.MotionSpecs
import com.maxai.jarvis.ui.theme.VisualVibe.floatingChromeGlass
import com.maxai.jarvis.util.ServiceUtils

/**
 * Assistant state represented across floating overlays, peripheral edge glow, and accessibility actions.
 */
sealed class MaxAiStatus(val message: String) {
    object Idle : MaxAiStatus("")
    data class Listening(val rms: Float = 0f) : MaxAiStatus("Listening")
    data class Processing(val rms: Float = 0f) : MaxAiStatus("Processing")
    data class Dictating(val rms: Float = 0f) : MaxAiStatus("Dictating")
    data class Executing(val action: String) : MaxAiStatus(action)
    data class Error(val error: String) : MaxAiStatus(error)
    data class Proactive(val suggestion: String, val actionCommand: String? = null) : MaxAiStatus(suggestion)
    data class Clipboard(val snippet: String, val actions: List<ClipboardChip>) : MaxAiStatus("Copied: $snippet")
    data class ActionHub(val currentApp: String) : MaxAiStatus("Action hub")
}

data class ContextSuggestion(val label: String, val command: String)
data class ClipboardChip(val label: String, val command: String)

internal const val MAX_OVERLAY_TRANSCRIPT_CHARS = 96
private val WHITESPACE_RUN_REGEX = Regex("\\s+")

/**
 * Normalizes whitespace and preserves the trailing spoken words so live captions
 * inside the compact overlay pill or chat caption keep the newest speech visible.
 */
internal fun formatOverlayTranscriptPreview(
    rawTranscript: String?,
    maxChars: Int = MAX_OVERLAY_TRANSCRIPT_CHARS
): String? {
    if (rawTranscript.isNullOrBlank()) return null
    val normalized = rawTranscript.replace(WHITESPACE_RUN_REGEX, " ").trim()
    if (normalized.isEmpty()) return null
    val limit = maxChars.coerceAtLeast(16)
    if (normalized.length <= limit) return normalized
    val tailWindow = normalized.takeLast(limit - 1)
    val spaceIdx = tailWindow.indexOf(' ')
    val cleanStart = if (spaceIdx in 0..(tailWindow.length / 2)) {
        tailWindow.substring(spaceIdx + 1)
    } else {
        tailWindow
    }.trimStart()
    return "\u2026$cleanStart"
}

internal fun shouldShowOverlayTranscript(status: MaxAiStatus, preview: String?): Boolean =
    !preview.isNullOrBlank() && (status is MaxAiStatus.Listening || status is MaxAiStatus.Dictating)

fun getContextSuggestions(packageName: String): List<ContextSuggestion> {
    val lowerPkg = packageName.lowercase()
    return when {
        lowerPkg.contains("youtube") -> listOf(
            ContextSuggestion("Summarize", "summarize video"),
            ContextSuggestion("Search lyrics", "search lyrics for this")
        )
        lowerPkg.contains("whatsapp") -> listOf(
            ContextSuggestion("Summarize chat", "summarize chat"),
            ContextSuggestion("Reply busy", "reply that i am busy")
        )
        lowerPkg.contains("amazon") || lowerPkg.contains("flipkart") -> listOf(
            ContextSuggestion("Price history", "check price history"),
            ContextSuggestion("Similar items", "find similar products")
        )
        else -> emptyList()
    }
}

private fun openChatInMainActivity(context: Context) {
    val intent = Intent(context, MainActivity::class.java).apply {
        action = MainActivity.ACTION_OPEN_CHAT
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_SINGLE_TOP or
            Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    context.startActivity(intent)
}

/**
 * Floating assistant pill overlay using calm OLED glass surfaces, [AudioReactiveOrb], and [VoiceWaveform].
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun MaxAiOverlayContent(
    status: MaxAiStatus,
    partialTranscript: String? = null,
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onProactiveAction: (String) -> Unit = {},
    onCloseHub: () -> Unit = {}
) {
    val reducedMotion = MaxTheme.reducedMotion
    val haptic = LocalHapticFeedback.current
    AnimatedContent(
        targetState = status is MaxAiStatus.ActionHub,
        transitionSpec = {
            if (reducedMotion) {
                fadeIn(MotionSpecs.standardTween(0, reducedMotion = true)) togetherWith
                    fadeOut(MotionSpecs.standardTween(0, reducedMotion = true))
            } else {
                (fadeIn(MotionSpecs.iosFloatSpring(reducedMotion = false)) +
                    scaleIn(initialScale = 0.94f, animationSpec = MotionSpecs.iosFloatSpring(reducedMotion = false))) togetherWith
                    (fadeOut(MotionSpecs.standardTween(MotionSpecs.FeedbackDurationMs, reducedMotion = false)) +
                        scaleOut(targetScale = 0.96f, animationSpec = MotionSpecs.standardTween(MotionSpecs.FeedbackDurationMs, reducedMotion = false)))
            }
        },
        label = "overlayMode"
    ) { showHub ->
        if (showHub) {
            ActionHubContent(
                status = status,
                onClose = onCloseHub,
                onAction = onProactiveAction
            )
        } else {
            val colors = MaxTheme.colors
            val isActive = status != MaxAiStatus.Idle
            val pillShape = RoundedCornerShape(MaxRadii.pill)
            val isTranscriptState =
                status is MaxAiStatus.Listening || status is MaxAiStatus.Dictating
            val liveTranscript = remember(isTranscriptState, partialTranscript) {
                if (isTranscriptState) {
                    formatOverlayTranscriptPreview(partialTranscript)
                } else {
                    null
                }
            }
            val statusMessage = status.message
            val a11yDescription = remember(isActive, statusMessage, liveTranscript) {
                if (isActive) {
                    buildString {
                        append("MAX AI status: ").append(statusMessage)
                        if (liveTranscript != null) {
                            append(". Hearing: ").append(liveTranscript)
                        }
                        append(". Tap to control, long press for hub.")
                    }
                } else {
                    "MAX AI idle pill. Tap to listen, long press for quick actions hub."
                }
            }
            val hasExternalActionChips = status is MaxAiStatus.Clipboard ||
                (status is MaxAiStatus.Proactive && status.actionCommand != null)

            Surface(
                modifier = Modifier.padding(MaxSpacing.lg),
                color = Color.Transparent,
                contentColor = colors.textPrimary,
                shadowElevation = 0.dp,
                shape = pillShape
            ) {
                Column(
                    modifier = Modifier.floatingChromeGlass(shape = pillShape)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(pillShape)
                            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                            .combinedClickable(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onClick()
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onLongClick()
                                }
                            )
                            .semantics { contentDescription = a11yDescription }
                            .padding(
                                horizontal = if (isActive) MaxSpacing.lg else MaxSpacing.md,
                                vertical = MaxSpacing.sm
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                    ) {
                        AudioReactiveOrb(
                            status = status,
                            orbSize = if (isActive) 36.dp else 32.dp
                        )

                        if (isActive) {
                            Column(verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)) {
                                Text(
                                    text = status.message,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clearAndSetSemantics {}
                                )

                                when (status) {
                                    is MaxAiStatus.Listening, is MaxAiStatus.Dictating -> {
                                        VoiceWaveform(
                                            status = status,
                                            barCount = 14,
                                            maxHeight = 14.dp
                                        )
                                        AnimatedVisibility(
                                            visible = liveTranscript != null,
                                            enter = fadeIn(
                                                MotionSpecs.standardTween(
                                                    MotionSpecs.FeedbackDurationMs,
                                                    reducedMotion
                                                )
                                            ) + expandVertically(
                                                MotionSpecs.standardTween(
                                                    MotionSpecs.FeedbackDurationMs,
                                                    reducedMotion
                                                )
                                            ),
                                            exit = fadeOut(
                                                MotionSpecs.standardTween(
                                                    MotionSpecs.FeedbackDurationMs,
                                                    reducedMotion
                                                )
                                            ) + shrinkVertically(
                                                MotionSpecs.standardTween(
                                                    MotionSpecs.FeedbackDurationMs,
                                                    reducedMotion
                                                )
                                            )
                                        ) {
                                            Text(
                                                text = liveTranscript.orEmpty(),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .widthIn(max = 260.dp)
                                                    .clearAndSetSemantics {}
                                            )
                                        }
                                    }
                                    is MaxAiStatus.Proactive -> {
                                        if (status.actionCommand == null) {
                                            Text(
                                                text = "Long press for hub",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textMuted,
                                                modifier = Modifier.clearAndSetSemantics {}
                                            )
                                        }
                                    }
                                    is MaxAiStatus.Processing, is MaxAiStatus.Executing -> {
                                        Text(
                                            text = "Tap to stop",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted,
                                            modifier = Modifier.clearAndSetSemantics {}
                                        )
                                    }
                                    is MaxAiStatus.Error -> {
                                        Text(
                                            text = "Tap to retry",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.dangerText,
                                            modifier = Modifier.clearAndSetSemantics {}
                                        )
                                    }
                                    is MaxAiStatus.Clipboard,
                                    MaxAiStatus.Idle,
                                    is MaxAiStatus.ActionHub -> Unit
                                }
                            }
                        } else {
                            Text(
                                text = "MAX AI",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = colors.textSecondary,
                                modifier = Modifier.clearAndSetSemantics {}
                            )
                        }
                    }

                    if (hasExternalActionChips) {
                        Box(
                            modifier = Modifier.padding(
                                start = MaxSpacing.lg,
                                end = MaxSpacing.lg,
                                bottom = MaxSpacing.sm
                            )
                        ) {
                            when (status) {
                                is MaxAiStatus.Clipboard -> {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                                    ) {
                                        status.actions.take(4).forEach { chip ->
                                            SuggestionChip(
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onProactiveAction(chip.command)
                                                },
                                                label = {
                                                    Text(
                                                        text = chip.label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        maxLines = 1
                                                    )
                                                },
                                                modifier = Modifier.defaultMinSize(
                                                    minWidth = MaxSpacing.touchTargetMin,
                                                    minHeight = MaxSpacing.touchTargetMin
                                                ),
                                                colors = SuggestionChipDefaults.suggestionChipColors(
                                                    containerColor = colors.accentSubtle,
                                                    labelColor = colors.onAccentSubtle
                                                ),
                                                border = BorderStroke(1.dp, colors.borderHairline)
                                            )
                                        }
                                    }
                                }
                                is MaxAiStatus.Proactive -> {
                                    status.actionCommand?.let { command ->
                                        SuggestionChip(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onProactiveAction(command)
                                            },
                                            label = {
                                                Text(
                                                    text = "Run action",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            modifier = Modifier.defaultMinSize(
                                                minWidth = MaxSpacing.touchTargetMin,
                                                minHeight = MaxSpacing.touchTargetMin
                                            ),
                                            colors = SuggestionChipDefaults.suggestionChipColors(
                                                containerColor = colors.accentSubtle,
                                                labelColor = colors.onAccentSubtle
                                            ),
                                            border = BorderStroke(1.dp, colors.borderHairline)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Quick-actions overlay hub triggered by long-pressing the floating pill.
 * Includes a direct "Chat" entry routing to [MainActivity] -> [Route.Chat].
 */
@Composable
fun ActionHubContent(
    status: MaxAiStatus,
    onClose: () -> Unit,
    onAction: (String) -> Unit
) {
    val colors = MaxTheme.colors
    val hubShape = RoundedCornerShape(MaxRadii.sheet)
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val accessibilityReady = remember(context) { ServiceUtils.isAccessibilityServiceEnabled(context) }
    val overlayReady = remember(context) { Settings.canDrawOverlays(context) }
    val statusDotColor = when {
        accessibilityReady -> colors.success
        overlayReady -> colors.warning
        else -> colors.textMuted
    }
    val statusLabel = when {
        accessibilityReady -> "Accessibility ready"
        overlayReady -> "Standard assistant mode"
        else -> "Overlay off (optional)"
    }

    Surface(
        modifier = Modifier
            .padding(MaxSpacing.lg)
            .widthIn(min = 280.dp, max = 340.dp),
        color = Color.Transparent,
        contentColor = colors.textPrimary,
        shadowElevation = 4.dp,
        shape = hubShape
    ) {
        Column(
            modifier = Modifier
                .floatingChromeGlass(shape = hubShape)
                .verticalScroll(rememberScrollState())
                .padding(MaxSpacing.xl)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = colors.accentText,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "MAX AI",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClose()
                    },
                    modifier = Modifier.defaultMinSize(
                        minWidth = MaxSpacing.touchTargetMin,
                        minHeight = MaxSpacing.touchTargetMin
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close action hub",
                        modifier = Modifier.size(20.dp),
                        tint = colors.textSecondary
                    )
                }
            }

            Spacer(Modifier.height(MaxSpacing.lg))

            Text(
                text = "Quick actions",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(MaxSpacing.sm))

            Column(verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                ) {
                    HubActionCard(Icons.Rounded.Home, "Home", Modifier.weight(1f)) { onAction("home") }
                    HubActionCard(Icons.Rounded.Search, "Search", Modifier.weight(1f)) { onAction("search") }
                    HubActionCard(Icons.Rounded.Mic, "Listen", Modifier.weight(1f)) { onAction("listen") }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                ) {
                    HubActionCard(Icons.Rounded.FlashlightOn, "Torch", Modifier.weight(1f)) { onAction("flashlight") }
                    HubActionCard(Icons.Rounded.ContentPasteOff, "Clear", Modifier.weight(1f)) { onAction("clear clipboard") }
                    HubActionCard(Icons.Rounded.Screenshot, "Capture", Modifier.weight(1f)) { onAction("take screenshot") }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                ) {
                    HubActionCard(Icons.AutoMirrored.Rounded.ViewQuilt, "Recents", Modifier.weight(1f)) { onAction("open recents") }
                    HubActionCard(Icons.Rounded.RecordVoiceOver, "Voice", Modifier.weight(1f)) { onAction("toggle jarvis voice") }
                    HubActionCard(
                        icon = Icons.AutoMirrored.Rounded.Chat,
                        label = "Chat",
                        modifier = Modifier.weight(1f)
                    ) {
                        openChatInMainActivity(context)
                        onClose()
                    }
                }
                var confirmingSos by remember { mutableStateOf(false) }
                val sosProgress = remember { Animatable(1f) }
                val reducedMotion = MaxTheme.reducedMotion
                LaunchedEffect(confirmingSos, reducedMotion) {
                    if (confirmingSos) {
                        sosProgress.snapTo(1f)
                        if (reducedMotion) {
                            kotlinx.coroutines.delay(4000L)
                        } else {
                            sosProgress.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(durationMillis = 4000, easing = LinearEasing)
                            )
                        }
                        confirmingSos = false
                    } else {
                        sosProgress.snapTo(1f)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)) {
                    HubActionCard(
                        icon = Icons.Rounded.Sos,
                        label = if (confirmingSos) "Tap Again to Confirm SOS" else "Emergency SOS",
                        modifier = Modifier.fillMaxWidth(),
                        isUrgent = true
                    ) {
                        if (confirmingSos) {
                            confirmingSos = false
                            onAction("emergency sos")
                        } else {
                            confirmingSos = true
                        }
                    }
                    if (confirmingSos) {
                        LinearProgressIndicator(
                            progress = { sosProgress.value },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(MaxRadii.pill)),
                            color = colors.danger,
                            trackColor = colors.dangerContainer
                        )
                    }
                }
            }

            Spacer(Modifier.height(MaxSpacing.xl))

            val currentApp = (status as? MaxAiStatus.ActionHub)?.currentApp ?: "System"
            val suggestions = remember(currentApp) { getContextSuggestions(currentApp) }
            if (suggestions.isNotEmpty()) {
                Text(
                    text = "Suggested for $currentApp",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(MaxSpacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                ) {
                    suggestions.forEach { suggestion ->
                        SuggestionChip(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onAction(suggestion.command)
                            },
                            label = { Text(suggestion.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.defaultMinSize(
                                minWidth = MaxSpacing.touchTargetMin,
                                minHeight = MaxSpacing.touchTargetMin
                            ),
                            colors = SuggestionChipDefaults.suggestionChipColors(
                                containerColor = colors.accentSubtle,
                                labelColor = colors.onAccentSubtle
                            ),
                            border = BorderStroke(1.dp, colors.borderHairline)
                        )
                    }
                }
                Spacer(Modifier.height(MaxSpacing.xl))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Canvas(modifier = Modifier.size(6.dp)) {
                    drawCircle(color = statusDotColor)
                }
                Spacer(Modifier.width(MaxSpacing.sm))
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary
                )
            }
        }
    }
}

/**
 * Individual action tile inside [ActionHubContent] meeting Android touch-target minimums.
 */
@Composable
fun HubActionCard(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    isUrgent: Boolean = false,
    onClick: () -> Unit
) {
    val colors = MaxTheme.colors
    val cardShape = RoundedCornerShape(MaxRadii.card)
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        onClick = {
            haptic.performHapticFeedback(
                if (isUrgent) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
            )
            onClick()
        },
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .iosPressScale(interactionSource)
            .defaultMinSize(minWidth = MaxSpacing.touchTargetMin, minHeight = 64.dp)
            .heightIn(min = 64.dp),
        shape = cardShape,
        color = if (isUrgent) colors.dangerContainer else colors.surfaceRaised,
        contentColor = if (isUrgent) colors.onDangerContainer else colors.textPrimary,
        border = BorderStroke(
            width = 1.dp,
            color = if (isUrgent) colors.danger.copy(alpha = 0.4f) else colors.borderHairline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = MaxSpacing.sm, horizontal = MaxSpacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (isUrgent) colors.dangerText else colors.accentText
            )
            Spacer(Modifier.height(MaxSpacing.xs))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Full-screen accessibility numbered grid overlay used by voice screen-navigation commands.
 */
@Composable
fun GridOverlayContent() {
    val colors = MaxTheme.colors
    val lineColor = colors.accentText.copy(alpha = 0.32f)

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rows = 10
            val cols = 10
            val cellWidth = size.width / cols
            val cellHeight = size.height / rows

            for (i in 1 until cols) {
                drawLine(
                    color = lineColor,
                    start = Offset(i * cellWidth, 0f),
                    end = Offset(i * cellWidth, size.height),
                    strokeWidth = 1.dp.toPx()
                )
            }
            for (i in 1 until rows) {
                drawLine(
                    color = lineColor,
                    start = Offset(0f, i * cellHeight),
                    end = Offset(size.width, i * cellHeight),
                    strokeWidth = 1.dp.toPx()
                )
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            for (r in 0 until 10) {
                Row(modifier = Modifier.weight(1f)) {
                    for (c in 0 until 10) {
                        val number = r * 10 + c + 1
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(MaxRadii.inner),
                                color = colors.scrim,
                                border = BorderStroke(0.5.dp, colors.borderStrong)
                            ) {
                                Text(
                                    text = number.toString(),
                                    color = com.maxai.jarvis.ui.theme.MaxPalette.Paper000,
                                    style = MaxTypographyExtras.TabularMetric,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
