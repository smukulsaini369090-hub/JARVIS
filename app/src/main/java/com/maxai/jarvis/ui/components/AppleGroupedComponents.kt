package com.maxai.jarvis.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.theme.MaxPalette
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxThemeMode
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.VisualVibe.groupedInsetCard

/**
 * Quiet iOS-style eyebrow header placed above grouped inset containers.
 */
@Composable
fun GroupedSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title.uppercase(),
        style = MaxTypographyExtras.SectionEyebrow,
        color = MaxTheme.colors.textMuted,
        modifier = modifier
            .padding(
                start = MaxSpacing.sm,
                end = MaxSpacing.sm,
                top = MaxSpacing.md,
                bottom = MaxSpacing.xs
            )
            .semantics { heading() }
    )
}

/**
 * Quiet explanatory footer below an iOS grouped inset section.
 */
@Composable
fun GroupedSectionFooter(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaxTheme.colors.textMuted,
        modifier = modifier.padding(
            start = MaxSpacing.sm,
            end = MaxSpacing.sm,
            top = MaxSpacing.xs
        )
    )
}

/**
 * Opaque grouped inset rounded container (`18dp` radius) keeping dense rows razor-sharp
 * without blurry backgrounds behind body text.
 */
@Composable
fun GroupedInsetContainer(
    modifier: Modifier = Modifier,
    containerColor: Color = if (MaxTheme.colors.isDark) {
        MaxTheme.colors.surfaceRaised
    } else {
        MaxTheme.colors.background
    },
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .groupedInsetCard(
                shape = RoundedCornerShape(MaxRadii.group),
                containerColor = containerColor
            ),
        content = content
    )
}

/**
 * Inset hairline separator aligned neatly after a 32dp leading icon well.
 */
@Composable
fun GroupedInsetDivider(
    startInset: Dp = 60.dp,
    modifier: Modifier = Modifier
) {
    HorizontalDivider(
        modifier = modifier.padding(start = startInset),
        thickness = 0.75.dp,
        color = MaxTheme.colors.dividerInset
    )
}

/**
 * Soft concentric rounded icon well matching Apple Settings row rhythm.
 */
@Composable
fun IconWell(
    icon: ImageVector,
    containerColor: Color,
    tint: Color,
    size: Dp = 32.dp,
    iconSize: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(MaxRadii.iconWell))
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Visual 3-card Apple-style Theme Swatch Picker (`Match system`, `OLED dark`, `Daylight`).
 * Drawn with pure Compose shapes (zero raster bloat).
 */
@Composable
fun ThemeSwatchPicker(
    selectedMode: MaxThemeMode,
    onSelectMode: (MaxThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaxTheme.colors
    val haptic = LocalHapticFeedback.current

    GroupedInsetContainer(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(MaxSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
        ) {
            MaxThemeMode.entries.forEach { mode ->
                val isSelected = mode == selectedMode
                val interactionSource = remember { MutableInteractionSource() }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(MaxRadii.concentricInner(MaxRadii.group, MaxSpacing.md)))
                        .selectable(
                            selected = isSelected,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.RadioButton,
                            onClick = {
                                if (!isSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectMode(mode)
                                }
                            }
                        )
                        .iosPressScale(interactionSource)
                        .padding(vertical = MaxSpacing.xs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clip(RoundedCornerShape(MaxRadii.control))
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) colors.accent else colors.borderHairline,
                                shape = RoundedCornerShape(MaxRadii.control)
                            )
                    ) {
                        ThemeMiniPreview(mode = mode)
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Selected",
                                tint = colors.accentText,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) colors.accentText else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeMiniPreview(mode: MaxThemeMode) {
    when (mode) {
        MaxThemeMode.DARK -> MiniPhoneCanvas(
            bg = MaxPalette.Obsidian950,
            card = MaxPalette.Obsidian850,
            bar = MaxPalette.Cobalt600,
            ink = MaxPalette.Slate300
        )
        MaxThemeMode.LIGHT -> MiniPhoneCanvas(
            bg = MaxPalette.Paper050,
            card = MaxPalette.Paper000,
            bar = MaxPalette.Cobalt600,
            ink = MaxPalette.Ink600
        )
        MaxThemeMode.SYSTEM -> {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    MiniPhoneCanvas(
                        bg = MaxPalette.Obsidian950,
                        card = MaxPalette.Obsidian850,
                        bar = MaxPalette.Cobalt600,
                        ink = MaxPalette.Slate300
                    )
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    MiniPhoneCanvas(
                        bg = MaxPalette.Paper050,
                        card = MaxPalette.Paper000,
                        bar = MaxPalette.Cobalt600,
                        ink = MaxPalette.Ink600
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniPhoneCanvas(
    bg: Color,
    card: Color,
    bar: Color,
    ink: Color
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(6.dp)
                .clip(CircleShape)
                .background(ink.copy(alpha = 0.55f))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(card)
                .padding(horizontal = 5.dp, vertical = 4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(bar)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.65f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(ink.copy(alpha = 0.45f))
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .align(Alignment.End)
                .width(18.dp)
                .height(6.dp)
                .clip(CircleShape)
                .background(bar)
        )
    }
}

/**
 * Calm 3-dot Apple-style breathing indicator shown while streaming starts.
 * Collapses cleanly to static opacity under reduced-motion or thermal throttling.
 */
@Composable
fun ThinkingDotsIndicator(
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = MaxTheme.colors
    val reducedMotion = MaxTheme.reducedMotion
    Row(
        modifier = modifier.defaultMinSize(minHeight = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
    ) {
        if (reducedMotion) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(colors.accentText.copy(alpha = 0.7f))
                    )
                }
            }
        } else {
            val transition = rememberInfiniteTransition(label = "thinkingDots")
            val phase by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1050, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "thinkingPhase"
            )
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(3) { index ->
                    val dotColor = colors.accentText
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .graphicsLayer {
                                val offset = ((phase - index * 0.2f) + 1f) % 1f
                                val pulse = kotlin.math.sin(offset * Math.PI).toFloat().coerceIn(0f, 1f)
                                alpha = 0.28f + 0.72f * pulse
                                val scale = 0.85f + 0.25f * pulse
                                scaleX = scale
                                scaleY = scale
                            }
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textMuted
        )
    }
}

/**
 * Compact status badge using dual color + icon encoding (color-blind safe).
 */
@Composable
fun StatusPillBadge(
    label: String,
    containerColor: Color,
    contentColor: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(0.75.dp, contentColor.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = MaxSpacing.sm, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = label,
                style = MaxTypographyExtras.TabularLabel,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
