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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.components.iosPressScale
import com.maxai.jarvis.ui.components.shimmerEffect
import com.maxai.jarvis.ui.studio.StudioDivider
import com.maxai.jarvis.ui.studio.StudioGlassCard
import com.maxai.jarvis.ui.studio.StudioGradientButton
import com.maxai.jarvis.ui.studio.StudioSearchBar
import com.maxai.jarvis.ui.studio.StudioTopPillBar
import com.maxai.jarvis.ui.studio.rememberStudioTokens
import com.maxai.jarvis.ui.studio.studioGlassSurface
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.MotionSpecs

@Composable
fun MaxTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {}
) = StudioTopPillBar(
    title = title,
    subtitle = subtitle,
    onBack = onBack,
    modifier = modifier,
    trailing = trailing
)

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
    val s = rememberStudioTokens()
    val colors = MaxTheme.colors
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val statusColor = if (isActive) colors.success else s.textMuted

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 108.dp)
            .iosPressScale(interactionSource)
            .studioGlassSurface(tokens = s, cornerRadius = 20.dp, activeRim = isActive)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = if (isActive) s.accentEnd else s.textSecondary, modifier = Modifier.size(21.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(statusColor))
                Text(value, style = MaxTypographyExtras.TabularLabel, color = statusColor, maxLines = 1)
            }
        }
        Spacer(Modifier.height(MaxSpacing.md))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, color = s.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!caption.isNullOrBlank()) {
                Text(caption, style = MaterialTheme.typography.bodySmall, color = s.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun MaxSegmentedBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (options.isEmpty()) return
    val s = rememberStudioTokens()
    val haptic = LocalHapticFeedback.current
    val safeIndex = selectedIndex.coerceIn(0, options.lastIndex)
    val slideFraction by animateFloatAsState(
        targetValue = safeIndex.toFloat(),
        animationSpec = MotionSpecs.iosInteractiveSpring(MaxTheme.reducedMotion),
        label = "segmented_slide"
    )
    val outerShape = RoundedCornerShape(s.wellRadius + 2.dp)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(outerShape)
            .background(s.well, outerShape)
            .border(0.75.dp, s.borderSubtle, outerShape)
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / options.size
        Box(
            modifier = Modifier
                .width(segmentWidth)
                .fillMaxHeight()
                .graphicsLayer { translationX = size.width * slideFraction }
                .clip(RoundedCornerShape(s.wellRadius - 2.dp))
                .background(s.pillActive)
                .border(0.75.dp, s.borderTopSpecular.copy(alpha = 0.55f), RoundedCornerShape(s.wellRadius - 2.dp))
        )
        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { index, label ->
                val selected = index == safeIndex
                val textColor by animateColorAsState(
                    targetValue = if (selected) s.textPrimary else s.textMuted,
                    animationSpec = MotionSpecs.iosInteractiveSpring(MaxTheme.reducedMotion),
                    label = "seg_txt"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(s.wellRadius - 2.dp))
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
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun MaxSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) = StudioSearchBar(query = query, onQueryChange = onQueryChange, placeholder = placeholder, modifier = modifier)

@Composable
fun MaxPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    icon: ImageVector? = null
) {
    val s = rememberStudioTokens()
    if (isLoading) {
        val shape = RoundedCornerShape(s.ctaRadius)
        Box(
            modifier = modifier
                .defaultMinSize(minHeight = 52.dp)
                .clip(shape)
                .background(Brush.horizontalGradient(listOf(s.accentStart, s.accentEnd)), shape),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = s.ctaText)
        }
    } else {
        StudioGradientButton(text = text, onClick = onClick, modifier = modifier, enabled = enabled, icon = icon)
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
    val s = rememberStudioTokens()
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        interactionSource = source,
        shape = RoundedCornerShape(s.ctaRadius),
        border = BorderStroke(0.75.dp, s.borderSubtle),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = s.wellFocused,
            contentColor = s.textPrimary,
            disabledContentColor = s.textMuted
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .iosPressScale(source, enabled = enabled)
    ) {
        if (icon != null) {
            Icon(icon, null, tint = s.accentEnd, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    val s = rememberStudioTokens()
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
        shape = RoundedCornerShape(s.ctaRadius),
        border = BorderStroke(0.75.dp, colors.dangerText.copy(alpha = 0.28f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.dangerContainer.copy(alpha = 0.45f),
            contentColor = colors.dangerText
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .iosPressScale(source, enabled = enabled)
    ) {
        if (icon != null) {
            Icon(icon, null, tint = colors.dangerText, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun MaxEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val s = rememberStudioTokens()
    StudioGlassCard(modifier = modifier, contentPadding = 28.dp) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .studioGlassSurface(tokens = s, cornerRadius = 18.dp, containerColor = s.wellFocused),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = s.accentEnd, modifier = Modifier.size(25.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = s.textPrimary, textAlign = TextAlign.Center)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = s.textSecondary, textAlign = TextAlign.Center)
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(Modifier.height(4.dp))
                StudioGradientButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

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
            .clip(RoundedCornerShape(18.dp))
            .background(colors.dangerContainer)
            .border(0.75.dp, colors.dangerText.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
            .padding(MaxSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
    ) {
        Icon(Icons.Rounded.ErrorOutline, null, tint = colors.dangerText, modifier = Modifier.size(22.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.onDangerContainer, modifier = Modifier.weight(1f))
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Surface(
                shape = CircleShape,
                color = colors.dangerText.copy(alpha = 0.16f),
                modifier = Modifier.clip(CircleShape).clickable(onClick = onAction)
            ) {
                Text(
                    actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.dangerText,
                    modifier = Modifier.padding(horizontal = MaxSpacing.md, vertical = 6.dp)
                )
            }
        }
    }
}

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
    containerColor: Color = rememberStudioTokens().cardSurface,
    content: @Composable ColumnScope.() -> Unit
) {
    val s = rememberStudioTokens()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .studioGlassSurface(tokens = s, cornerRadius = s.cardRadius, containerColor = containerColor),
        content = content
    )
}

@Composable
fun MaxHairline(startInset: Dp = 0.dp, modifier: Modifier = Modifier) {
    StudioDivider(startInset = startInset, modifier = modifier)
}
