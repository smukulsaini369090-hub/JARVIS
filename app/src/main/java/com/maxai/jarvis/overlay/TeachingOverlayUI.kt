package com.maxai.jarvis.overlay

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.components.MaxAiFieldDefaults
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.VisualVibe.floatingChromeGlass

@Composable
private fun TeachingCardContainer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val cardShape = RoundedCornerShape(MaxRadii.card)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(MaxSpacing.lg),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .floatingChromeGlass(shape = cardShape),
            shape = cardShape,
            color = Color.Transparent,
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(MaxSpacing.xl)
            ) {
                content()
            }
        }
    }
}

@Composable
fun FailurePromptOverlay(
    onTeachClick: () -> Unit,
    onCancelClick: () -> Unit
) {
    val colors = MaxTheme.colors
    TeachingCardContainer {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = colors.dangerText,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = "Command failed",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
        }
        Spacer(modifier = Modifier.height(MaxSpacing.sm))
        Text(
            text = "Would you like to teach MAX AI how to perform this step?",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(MaxSpacing.lg))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md, Alignment.End)
        ) {
            TextButton(
                onClick = onCancelClick,
                modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
            ) {
                Text("Cancel", color = colors.textSecondary)
            }
            Button(
                onClick = onTeachClick,
                modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                shape = RoundedCornerShape(MaxRadii.control),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                )
            ) {
                Text("Teach MAX AI", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun TeachingOptionsOverlay(
    onRecordClick: () -> Unit,
    onTextClick: () -> Unit,
    onCancelClick: () -> Unit
) {
    val colors = MaxTheme.colors
    TeachingCardContainer {
        Text(
            text = "Teach new workflow",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(MaxSpacing.xs))
        Text(
            text = "Choose how to demonstrate this command to MAX AI.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(MaxSpacing.xs))
        Text(
            text = "Macros stay matched to this device's screen layout and automatically pause inside banking and payment apps.",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textMuted
        )
        Spacer(modifier = Modifier.height(MaxSpacing.lg))
        Button(
            onClick = onRecordClick,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
            shape = RoundedCornerShape(MaxRadii.control),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent
            )
        ) {
            Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(MaxSpacing.sm))
            Text("Point and click (record taps)", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(modifier = Modifier.height(MaxSpacing.sm))
        OutlinedButton(
            onClick = onTextClick,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
            shape = RoundedCornerShape(MaxRadii.control),
            border = BorderStroke(1.dp, colors.borderStrong),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary)
        ) {
            Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(MaxSpacing.sm))
            Text("Explain steps in text", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(modifier = Modifier.height(MaxSpacing.md))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(
                onClick = onCancelClick,
                modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
            ) {
                Text("Cancel", color = colors.textSecondary)
            }
        }
    }
}

@Composable
fun RecordingBubbleOverlay(
    stepCount: Int,
    onStopClick: () -> Unit
) {
    val colors = MaxTheme.colors
    val reducedMotion = MaxTheme.reducedMotion
    val haptic = LocalHapticFeedback.current
    val stepLabel = if (stepCount == 1) "1 step" else "$stepCount steps"
    val pulseScale = if (reducedMotion) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "recBubblePulse")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "recPulseScale"
        )
        value
    }

    Surface(
        modifier = Modifier
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
            }
            .defaultMinSize(minWidth = 64.dp, minHeight = 64.dp)
            .clickable(role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onStopClick()
            }
            .semantics {
                contentDescription = "Stop recording workflow, $stepLabel recorded"
            },
        shape = CircleShape,
        color = colors.danger,
        contentColor = colors.onDanger,
        border = BorderStroke(1.5.dp, colors.borderStrong),
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier.padding(MaxSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Stop,
                contentDescription = null,
                tint = colors.onDanger,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stepLabel,
                style = MaxTypographyExtras.TabularMetric,
                fontWeight = FontWeight.SemiBold,
                color = colors.onDanger
            )
        }
    }
}

@Composable
fun CommandNameOverlay(
    onSaveClick: (String) -> Unit,
    onCancelClick: () -> Unit
) {
    val colors = MaxTheme.colors
    var text by remember { mutableStateOf("") }
    TeachingCardContainer {
        Text(
            text = "New custom command",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(MaxSpacing.xs))
        Text(
            text = "What phrase should trigger this workflow?",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(MaxSpacing.lg))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("e.g. Turn on extra dim", color = colors.textMuted) },
            singleLine = true,
            shape = RoundedCornerShape(MaxRadii.control),
            colors = MaxAiFieldDefaults.outlinedColors()
        )
        Spacer(modifier = Modifier.height(MaxSpacing.lg))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md, Alignment.End)
        ) {
            TextButton(
                onClick = onCancelClick,
                modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
            ) {
                Text("Cancel", color = colors.textSecondary)
            }
            Button(
                onClick = { onSaveClick(text.trim()) },
                enabled = text.isNotBlank(),
                modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                shape = RoundedCornerShape(MaxRadii.control),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                )
            ) {
                Text("Next", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun TextInstructionOverlay(
    onSaveClick: (String) -> Unit,
    onCancelClick: () -> Unit
) {
    val colors = MaxTheme.colors
    var text by remember { mutableStateOf("") }
    TeachingCardContainer {
        Text(
            text = "Describe steps to MAX AI",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(MaxSpacing.lg))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("e.g. Open Settings then tap Sound", color = colors.textMuted) },
            minLines = 3,
            maxLines = 5,
            shape = RoundedCornerShape(MaxRadii.control),
            colors = MaxAiFieldDefaults.outlinedColors()
        )
        Spacer(modifier = Modifier.height(MaxSpacing.lg))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md, Alignment.End)
        ) {
            TextButton(
                onClick = onCancelClick,
                modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
            ) {
                Text("Cancel", color = colors.textSecondary)
            }
            Button(
                onClick = { onSaveClick(text.trim()) },
                enabled = text.isNotBlank(),
                modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                shape = RoundedCornerShape(MaxRadii.control),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                )
            ) {
                Text("Save instruction", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
