package com.maxai.jarvis.ui.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.components.iosPressScale
import com.maxai.jarvis.ui.components.shimmerEffect
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.MotionSpecs
import com.maxai.jarvis.ui.theme.VisualVibe.floatingChromeGlass
import com.maxai.jarvis.ui.theme.VisualVibe.spatialCard

/**
 * Spatial floating top navigation bar with frosted chrome separation, 48dp circular back pill,
 * crisp title/subtitle, and optional trailing actions.
 */
@Composable
fun MaxTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val colors = MaxTheme.colors
    val haptic = LocalHapticFeedback.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.Transparent
    ) {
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
                    .padding(horizontal = MaxSpacing.sm, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
            ) {
                if (onBack != null) {
                    val backSource = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBack()
                        },
                        interactionSource = backSource,
                        modifier = Modifier
                            .size(44.dp)
                            .iosPressScale(backSource)
                            .clip(CircleShape)
                            .background(colors.surfaceElevated.copy(alpha = if (colors.isDark) 0.72f else 0.88f))
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.width(MaxSpacing.xs))
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    content = trailing
                )
            }
        }
    }
}

/**
 * Spatial Bento Tile for dashboard status metrics, quick actions, and live indicators.
 */
@Composable
fun MaxBentoTile(
    title: String,
    value: String,
    icon: ImageVector,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    caption: String? = null
) {
    val colors = MaxTheme.colors
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (isActive) {
            colors.accentSubtle.copy(alpha = if (colors.isDark) 0.50f else 0.45f)
        } else {
            colors.surface
        },
        animationSpec = MotionSpecs.iosInteractiveSpring(MaxTheme.reducedMotion),
        label = "bento_bg"
    )
    val rimColor = if (isActive) colors.accent.copy(alpha = 0.42f) else colors.borderHairline
    val iconBg = if (isActive) colors.accent else colors.surfaceElevated
    val iconTint = if (isActive) colors.onAccent else colors.textSecondary
    val pillColor = if (isActive) colors.successContainer else colors.surfaceElevated
    val pillText = if (isActive) colors.onSuccessContainer else colors.textMuted

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 112.dp)
            .spatialCard(
                shape = RoundedCornerShape(MaxRadii.bento),
                containerColor = bgColor,
                highlightBorder = rimColor
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .iosPressScale(interactionSource)
            .padding(MaxSpacing.lg),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(MaxRadii.iconWell))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(19.dp)
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(pillColor)
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = value,
                    style = MaxTypographyExtras.TabularLabel,
                    color = pillText,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(MaxSpacing.md))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!caption.isNullOrBlank()) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Branded spatial segmented control with GPU sliding pill indicator (zero SubcomposeLayout lag).
 */
@Composable
fun MaxSegmentedBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (options.isEmpty()) return
    val colors = MaxTheme.colors
    val haptic = LocalHapticFeedback.current
    val safeIndex = selectedIndex.coerceIn(0, options.lastIndex)
    val slideFraction by animateFloatAsState(
        targetValue = safeIndex.toFloat(),
        animationSpec = MotionSpecs.iosInteractiveSpring(MaxTheme.reducedMotion),
        label = "segmented_slide"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(MaxRadii.control + 4.dp))
            .background(colors.surfaceElevated)
            .border(0.75.dp, colors.borderHairline, RoundedCornerShape(MaxRadii.control + 4.dp))
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / options.size
        Box(
            modifier = Modifier
                .width(segmentWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    translationX = size.width * slideFraction
                }
                .clip(RoundedCornerShape(MaxRadii.control))
                .background(if (colors.isDark) colors.surfaceHighest else colors.surface)
                .border(0.75.dp, colors.borderHairline, RoundedCornerShape(MaxRadii.control))
        )
        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { index, label ->
                val selected = index == safeIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(MaxRadii.control))
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = {
                                if (!selected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(index)
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) colors.textPrimary else colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Spatial pill search input with clear affordance and >= 48dp touch height.
 */
@Composable
fun MaxSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val colors = MaxTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(MaxRadii.pill))
            .background(if (colors.isDark) colors.surfaceRaised else colors.surface)
            .border(0.75.dp, colors.borderStrong, RoundedCornerShape(MaxRadii.pill))
            .padding(horizontal = MaxSpacing.lg, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(19.dp)
        )
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.accentText),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            IconButton(
                onClick = { onQueryChange("") },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear search",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
fun MaxPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    icon: ImageVector? = null
) {
    val colors = MaxTheme.colors
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    Button(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled && !isLoading,
        interactionSource = source,
        shape = RoundedCornerShape(MaxRadii.control + 4.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.accent,
            contentColor = colors.onAccent,
            disabledContainerColor = colors.surfaceElevated,
            disabledContentColor = colors.textMuted
        ),
        contentPadding = PaddingValues(horizontal = MaxSpacing.xl, vertical = MaxSpacing.md),
        modifier = modifier
            .defaultMinSize(minHeight = 50.dp)
            .iosPressScale(source, enabled = enabled && !isLoading)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = colors.onAccent
            )
        } else {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(MaxSpacing.sm))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MaxSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val colors = MaxTheme.colors
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        interactionSource = source,
        shape = RoundedCornerShape(MaxRadii.control + 4.dp),
        border = BorderStroke(0.75.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (colors.isDark) colors.surfaceRaised else colors.surface,
            contentColor = colors.textPrimary,
            disabledContentColor = colors.textMuted
        ),
        contentPadding = PaddingValues(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .iosPressScale(source, enabled = enabled)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accentText,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(MaxSpacing.sm))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun MaxDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val colors = MaxTheme.colors
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        },
        enabled = enabled,
        interactionSource = source,
        shape = RoundedCornerShape(MaxRadii.control + 4.dp),
        border = BorderStroke(0.75.dp, colors.dangerText.copy(alpha = 0.35f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.dangerContainer.copy(alpha = 0.55f),
            contentColor = colors.dangerText
        ),
        contentPadding = PaddingValues(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .iosPressScale(source, enabled = enabled)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.dangerText,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(MaxSpacing.sm))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 5-State Empty View (`initial` vs `filtered`) with crisp icon well, headline, copy, and optional CTA.
 */
@Composable
fun MaxEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = MaxTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .spatialCard(shape = RoundedCornerShape(MaxRadii.bento))
            .padding(horizontal = MaxSpacing.xxl, vertical = MaxSpacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(MaxRadii.card))
                .background(
                    Brush.linearGradient(
                        listOf(
                            colors.accent.copy(alpha = if (colors.isDark) 0.24f else 0.14f),
                            colors.accentSecondary.copy(alpha = if (colors.isDark) 0.18f else 0.10f)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accentText,
                modifier = Modifier.size(26.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(Modifier.height(MaxSpacing.xs))
            MaxPrimaryButton(text = actionLabel, onClick = onAction)
        }
    }
}

/**
 * Structured error banner (`What + Why + Fix`) with optional Retry CTA.
 */
@Composable
fun MaxErrorBanner(
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = "Retry",
    onAction: (() -> Unit)? = null
) {
    val colors = MaxTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .spatialCard(
                shape = RoundedCornerShape(MaxRadii.card),
                containerColor = colors.dangerContainer,
                highlightBorder = colors.dangerText.copy(alpha = 0.28f)
            )
            .padding(MaxSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
    ) {
        Icon(
            imageVector = Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = colors.dangerText,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onDangerContainer,
            modifier = Modifier.weight(1f)
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Surface(
                shape = CircleShape,
                color = colors.dangerText.copy(alpha = 0.16f),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onAction)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.dangerText,
                    modifier = Modifier.padding(horizontal = MaxSpacing.md, vertical = 6.dp)
                )
            }
        }
    }
}

/**
 * Zero-CLS GPU shimmer skeleton block for loading states.
 */
@Composable
fun MaxLoadingSkeleton(
    height: Dp = 72.dp,
    cornerRadius: Dp = MaxRadii.card,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(cornerRadius))
            .shimmerEffect()
    )
}

@Composable
fun MaxCardSection(
    modifier: Modifier = Modifier,
    containerColor: Color = if (MaxTheme.colors.isDark) MaxTheme.colors.surfaceRaised else MaxTheme.colors.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .spatialCard(shape = RoundedCornerShape(MaxRadii.group), containerColor = containerColor),
        content = content
    )
}

@Composable
fun MaxHairline(startInset: Dp = 0.dp, modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(start = startInset),
        thickness = 0.75.dp,
        color = MaxTheme.colors.dividerInset
    )
}
