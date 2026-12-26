package com.maxai.jarvis.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.components.MarkdownRenderer
import com.maxai.jarvis.ui.components.ThinkingDotsIndicator
import com.maxai.jarvis.ui.components.formatMessageTime
import com.maxai.jarvis.ui.components.iosPressScale
import com.maxai.jarvis.ui.graphics.AudioReactiveOrb
import com.maxai.jarvis.ui.resolveChatTopBarDotColor
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.VisualVibe.floatingChromeGlass
import com.maxai.jarvis.ui.theme.VisualVibe.spatialCard
import com.maxai.jarvis.ui.viewmodel.AssistantStage
import com.maxai.jarvis.ui.viewmodel.ChatMessageItem
import com.maxai.jarvis.ui.viewmodel.ChatRole
import com.maxai.jarvis.ui.viewmodel.StarterPrompt

@Composable
internal fun SpatialChatTopBar(
    title: String,
    stage: AssistantStage,
    hasGeminiKey: Boolean = true,
    isPermanentDrawer: Boolean,
    activeModelLabel: String?,
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onNewChat: () -> Unit,
    onOpenGeminiSetup: () -> Unit,
    onOpenCommandLibrary: () -> Unit,
    onOpenReadiness: () -> Unit
) {
    val colors = MaxTheme.colors
    val haptic = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.sm)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .floatingChromeGlass(shape = RoundedCornerShape(MaxRadii.pill))
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onBack()
                },
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated.copy(alpha = if (colors.isDark) 0.7f else 0.85f))
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to Settings",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }

            if (!isPermanentDrawer) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenDrawer()
                    },
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = "Open conversations",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title.ifBlank { "MAX AI" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val dotColor = resolveChatTopBarDotColor(stage = stage, hasGeminiKey = hasGeminiKey, colors = colors)
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = if (!activeModelLabel.isNullOrBlank() && stage == AssistantStage.READY) {
                            activeModelLabel
                        } else {
                            stage.label
                        },
                        style = MaxTypographyExtras.TabularLabel,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onNewChat()
                },
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "New conversation",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(21.dp)
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Chat options",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = colors.surfaceElevated
                ) {
                    DropdownMenuItem(
                        text = { Text("AI Providers & Models", color = colors.textPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Key, null, tint = colors.accentText) },
                        onClick = { menuExpanded = false; onOpenGeminiSetup() }
                    )
                    DropdownMenuItem(
                        text = { Text("Command Library", color = colors.textPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Bolt, null, tint = colors.textSecondary) },
                        onClick = { menuExpanded = false; onOpenCommandLibrary() }
                    )
                    DropdownMenuItem(
                        text = { Text("Setup Readiness", color = colors.textPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Tune, null, tint = colors.textSecondary) },
                        onClick = { menuExpanded = false; onOpenReadiness() }
                    )
                }
            }
        }
    }
}

@Composable
internal fun SpatialWelcomeCanvas(
    starterPrompts: List<StarterPrompt>,
    hasApiKey: Boolean,
    voiceStatus: com.maxai.jarvis.overlay.MaxAiStatus,
    onSelectPrompt: (String) -> Unit,
    onOpenGeminiSetup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaxTheme.colors
    val icons = listOf(
        Icons.Rounded.AutoAwesome,
        Icons.Rounded.Code,
        Icons.Rounded.GraphicEq,
        Icons.Rounded.Bolt
    )

    Column(
        modifier = modifier
            .widthIn(max = MaxSpacing.readingMaxWidth)
            .fillMaxWidth()
            .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.lg)
    ) {
        Spacer(Modifier.height(MaxSpacing.sm))
        Box(contentAlignment = Alignment.Center) {
            AudioReactiveOrb(
                status = voiceStatus,
                orbSize = 86.dp
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "How can I help today?",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (hasApiKey) {
                    "Encrypted local chat with smart multi-tier cloud & offline failover."
                } else {
                    "Add a free Gemini key or download an on-device model to start chatting."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
        }

        if (!hasApiKey) {
            Surface(
                shape = CircleShape,
                color = colors.accentSubtle,
                border = BorderStroke(0.75.dp, colors.accent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onOpenGeminiSetup)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = MaxSpacing.lg, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                ) {
                    Icon(Icons.Rounded.Key, null, tint = colors.accentText, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Configure AI Provider",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onAccentSubtle
                    )
                }
            }
        }

        if (starterPrompts.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = MaxSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
            ) {
                starterPrompts.take(4).chunked(2).forEachIndexed { rowIdx, pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                    ) {
                        pair.forEachIndexed { colIdx, item ->
                            val icon = icons[(rowIdx * 2 + colIdx) % icons.size]
                            StarterPromptCard(
                                prompt = item,
                                icon = icon,
                                onClick = { onSelectPrompt(item.prompt) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun StarterPromptCard(
    prompt: StarterPrompt,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaxTheme.colors
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 96.dp)
            .spatialCard(shape = RoundedCornerShape(MaxRadii.card))
            .clickable(
                interactionSource = source,
                indication = androidx.compose.material3.ripple()
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .iosPressScale(source)
            .padding(MaxSpacing.md),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.accentText,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.height(MaxSpacing.sm))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = prompt.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = prompt.prompt,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun SpatialMessageRow(
    message: ChatMessageItem,
    isSpeakingThis: Boolean,
    onCopy: () -> Unit,
    onSpeakToggle: () -> Unit,
    onRetry: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaxTheme.colors
    val isUser = message.role == ChatRole.USER

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = MaxSpacing.screenHorizontal, vertical = 6.dp),
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.Center
    ) {
        if (isUser) {
            Column(
                modifier = Modifier.widthIn(max = 320.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(
                            RoundedCornerShape(
                                topStart = MaxRadii.card + 2.dp,
                                topEnd = MaxRadii.card + 2.dp,
                                bottomStart = MaxRadii.card + 2.dp,
                                bottomEnd = MaxRadii.inner
                            )
                        )
                        .background(
                            Brush.linearGradient(
                                listOf(colors.accent, colors.accent.copy(alpha = 0.88f))
                            )
                        )
                        .border(
                            0.75.dp,
                            colors.glassRimTop.copy(alpha = 0.25f),
                            RoundedCornerShape(
                                topStart = MaxRadii.card + 2.dp,
                                topEnd = MaxRadii.card + 2.dp,
                                bottomStart = MaxRadii.card + 2.dp,
                                bottomEnd = MaxRadii.inner
                            )
                        )
                        .padding(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md)
                ) {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onAccent
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = formatMessageTime(message.timestamp),
                        style = MaxTypographyExtras.TabularLabel,
                        color = colors.textMuted
                    )
                    MessageActionIcon(Icons.Rounded.ContentCopy, "Copy message", onCopy)
                    MessageActionIcon(Icons.Rounded.Edit, "Edit prompt", onEdit)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .widthIn(max = MaxSpacing.readingMaxWidth)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(
                                if (message.isError) colors.dangerContainer else colors.accentSubtle
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (message.isError) Icons.Rounded.ErrorOutline else Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = if (message.isError) colors.dangerText else colors.accentText,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = if (message.isError) "MAX AI · Needs attention" else "MAX AI",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (message.isError) colors.dangerText else colors.textPrimary
                    )
                    if (!message.modelUsed.isNullOrBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = colors.surfaceElevated
                        ) {
                            Text(
                                text = message.modelUsed,
                                style = MaxTypographyExtras.TabularLabel,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 2.dp)
                        .then(
                            if (message.isError) {
                                Modifier
                                    .spatialCard(
                                        shape = RoundedCornerShape(MaxRadii.card),
                                        containerColor = colors.dangerContainer,
                                        highlightBorder = colors.dangerText.copy(alpha = 0.28f)
                                    )
                                    .padding(MaxSpacing.md)
                            } else {
                                Modifier
                            }
                        )
                ) {
                    when {
                        message.isStreaming && message.content.isBlank() -> {
                            ThinkingDotsIndicator(label = "Thinking...")
                        }
                        message.isError -> {
                            Text(
                                text = message.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onDangerContainer
                            )
                        }
                        else -> {
                            MarkdownRenderer(
                                markdown = message.content,
                                isStreaming = message.isStreaming
                            )
                        }
                    }
                }

                if (!message.isStreaming) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = formatMessageTime(message.timestamp),
                            style = MaxTypographyExtras.TabularLabel,
                            color = colors.textMuted,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                        MessageActionIcon(Icons.Rounded.ContentCopy, "Copy reply", onCopy)
                        if (!message.isError) {
                            MessageActionIcon(
                                icon = if (isSpeakingThis) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = if (isSpeakingThis) "Stop speaking" else "Read aloud",
                                onClick = onSpeakToggle,
                                activeTint = if (isSpeakingThis) colors.accentText else null
                            )
                        }
                        MessageActionIcon(Icons.Rounded.Refresh, "Regenerate", onRetry)
                        MessageActionIcon(Icons.Rounded.DeleteOutline, "Delete message", onDelete)
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageActionIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    activeTint: Color? = null
) {
    val colors = MaxTheme.colors
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(34.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = activeTint ?: colors.textMuted,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
internal fun SpatialFollowUpRow(
    prompts: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (prompts.isEmpty()) return
    val colors = MaxTheme.colors
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = MaxSpacing.screenHorizontal, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
    ) {
        prompts.forEach { prompt ->
            Surface(
                shape = CircleShape,
                color = colors.surfaceRaised,
                border = BorderStroke(0.75.dp, colors.borderHairline),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(prompt)
                    }
            ) {
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = MaxSpacing.md, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
internal fun SpatialNoticePill(
    text: String,
    isWarning: Boolean = false,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaxTheme.colors
    Surface(
        modifier = modifier
            .widthIn(max = MaxSpacing.readingMaxWidth)
            .fillMaxWidth()
            .padding(horizontal = MaxSpacing.screenHorizontal, vertical = 4.dp),
        shape = RoundedCornerShape(MaxRadii.card),
        color = if (isWarning) colors.warningContainer else colors.accentSubtle,
        border = BorderStroke(
            0.75.dp,
            if (isWarning) colors.warningText.copy(alpha = 0.28f) else colors.accent.copy(alpha = 0.28f)
        )
    ) {
        Row(
            modifier = Modifier.padding(start = MaxSpacing.md, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
        ) {
            Icon(
                imageVector = if (isWarning) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = if (isWarning) colors.warningText else colors.accentText,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = if (isWarning) colors.onWarningContainer else colors.onAccentSubtle,
                modifier = Modifier.weight(1f)
            )
            if (onDismiss != null) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, "Dismiss", tint = colors.textSecondary, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}
