package com.maxai.jarvis.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.components.iosPressScale
import com.maxai.jarvis.ui.studio.rememberStudioTokens
import com.maxai.jarvis.ui.studio.studioGlassSurface
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MotionSpecs

@Composable
internal fun SpatialChatComposer(
    text: String,
    isGenerating: Boolean,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onVoiceClick: () -> Unit,
    onOpenCommands: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaxTheme.colors
    val s = rememberStudioTokens()
    val haptic = LocalHapticFeedback.current
    val hasText = text.isNotBlank()
    val actionGrad = remember(s.accentStart, s.accentEnd) {
        Brush.linearGradient(listOf(s.accentStart, s.accentEnd))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = MaxSpacing.readingMaxWidth)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .studioGlassSurface(tokens = s, cornerRadius = 28.dp)
                    .padding(horizontal = 7.dp, vertical = 7.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenCommands()
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(s.well)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Open Command Library",
                        tint = s.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = "Ask MAX AI anything...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = s.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = onTextChange,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = s.textPrimary),
                        cursorBrush = SolidColor(s.accentEnd),
                        maxLines = 5,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (hasText && !isGenerating) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSend()
                                }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 128.dp)
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown &&
                                    event.key == Key.Enter &&
                                    !event.isShiftPressed &&
                                    hasText &&
                                    !isGenerating
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSend()
                                    true
                                } else {
                                    false
                                }
                            }
                    )
                }

                val actionMode = when {
                    isGenerating -> ComposerAction.STOP
                    hasText -> ComposerAction.SEND
                    else -> ComposerAction.VOICE
                }
                val actionSource = remember { MutableInteractionSource() }
                val actionTint = when (actionMode) {
                    ComposerAction.STOP -> colors.dangerText
                    ComposerAction.SEND -> s.ctaText
                    ComposerAction.VOICE -> s.accentEnd
                }

                val reducedMotion = MaxTheme.reducedMotion
                IconButton(
                    onClick = {
                        when (actionMode) {
                            ComposerAction.STOP -> {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onStop()
                            }
                            ComposerAction.SEND -> {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSend()
                            }
                            ComposerAction.VOICE -> {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onVoiceClick()
                            }
                        }
                    },
                    interactionSource = actionSource,
                    modifier = Modifier
                        .size(44.dp)
                        .iosPressScale(actionSource)
                        .clip(CircleShape)
                        .then(
                            when (actionMode) {
                                ComposerAction.SEND -> Modifier.background(actionGrad, CircleShape)
                                ComposerAction.STOP -> Modifier.background(colors.dangerContainer, CircleShape)
                                ComposerAction.VOICE -> Modifier.background(s.pillActive, CircleShape)
                            }
                        )
                ) {
                    AnimatedContent(
                        targetState = actionMode,
                        transitionSpec = {
                            fadeIn(MotionSpecs.standardTween(120, reducedMotion)) togetherWith
                                fadeOut(MotionSpecs.exitTween(90, reducedMotion))
                        },
                        label = "composer_action_icon"
                    ) { mode ->
                        Icon(
                            imageVector = when (mode) {
                                ComposerAction.STOP -> Icons.Rounded.Stop
                                ComposerAction.SEND -> Icons.AutoMirrored.Rounded.Send
                                ComposerAction.VOICE -> Icons.Rounded.Mic
                            },
                            contentDescription = when (mode) {
                                ComposerAction.STOP -> "Stop generation"
                                ComposerAction.SEND -> "Send message"
                                ComposerAction.VOICE -> "Start voice overlay"
                            },
                            tint = actionTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

private enum class ComposerAction { VOICE, SEND, STOP }
