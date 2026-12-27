package com.maxai.jarvis.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.components.IconWell
import com.maxai.jarvis.ui.studio.rememberStudioTokens
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MotionSpecs

@Composable
fun GroupedSettingsNavRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconBg: Color = MaxTheme.colors.accentSubtle,
    iconTint: Color = MaxTheme.colors.accentText,
    isSelected: Boolean = false,
    isExternal: Boolean = false,
    statusDotColor: Color? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaxTheme.colors
    val s = rememberStudioTokens()
    val haptic = LocalHapticFeedback.current
    var lastClickAt by remember { mutableLongStateOf(0L) }
    val rowBg by animateColorAsState(
        targetValue = if (isSelected) s.pillActive else Color.Transparent,
        animationSpec = MotionSpecs.iosInteractiveSpring(MaxTheme.reducedMotion),
        label = "grouped_nav_row_bg"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .background(rowBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = androidx.compose.material3.ripple()
            ) {
                val now = System.currentTimeMillis()
                if (now - lastClickAt < 280L) return@clickable
                lastClickAt = now
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconWell(
            icon = icon,
            containerColor = iconBg,
            tint = iconTint,
            size = 36.dp,
            iconSize = 19.dp
        )
        Spacer(Modifier.width(MaxSpacing.md))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = s.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = s.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (statusDotColor != null) {
            Spacer(Modifier.width(MaxSpacing.sm))
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(statusDotColor)
            )
        }
        Spacer(Modifier.width(MaxSpacing.sm))
        Icon(
            imageVector = if (isExternal) Icons.AutoMirrored.Rounded.OpenInNew else Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = if (isSelected) s.accentEnd else s.textMuted,
            modifier = Modifier.size(if (isExternal) 16.dp else 18.dp)
        )
    }
}

@Composable
fun GroupedSettingsToggleRow(
    title: String,
    description: String,
    icon: ImageVector,
    isGranted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaxTheme.colors
    val s = rememberStudioTokens()
    val haptic = LocalHapticFeedback.current
    val iconBg = if (isGranted) colors.successContainer else s.wellFocused
    val iconTint = if (isGranted) colors.success else s.textMuted

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .toggleable(
                value = isGranted,
                role = Role.Switch,
                onValueChange = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconWell(
            icon = icon,
            containerColor = iconBg,
            tint = iconTint,
            size = 36.dp,
            iconSize = 19.dp
        )
        Spacer(Modifier.width(MaxSpacing.md))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        Spacer(Modifier.width(MaxSpacing.sm))
        Switch(
            checked = isGranted,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = s.ctaText,
                checkedTrackColor = s.accentStart,
                uncheckedThumbColor = s.textSecondary,
                uncheckedTrackColor = s.wellFocused,
                uncheckedBorderColor = s.borderSubtle
            )
        )
    }
}

@Composable
fun UserMonogramAvatar(
    displayName: String,
    modifier: Modifier = Modifier
) {
    val s = rememberStudioTokens()
    val initials = remember(displayName) {
        displayName.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar()?.toString() }
            .joinToString("")
            .ifEmpty { "M" }
    }
    Surface(
        modifier = modifier.border(1.dp, s.borderTopSpecular.copy(alpha = 0.7f), CircleShape),
        shape = CircleShape,
        color = Color.Transparent
    ) {
        Box(
            modifier = Modifier.background(
                Brush.linearGradient(listOf(s.accentStart.copy(alpha = 0.28f), s.accentEnd.copy(alpha = 0.22f)))
            ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = s.textPrimary
            )
        }
    }
}
