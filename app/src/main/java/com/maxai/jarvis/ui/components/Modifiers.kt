package com.maxai.jarvis.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntSize
import com.maxai.jarvis.ui.theme.MaxTheme

/**
 * Reduced-motion-safe skeleton shimmer using neutral OLED surface ramp tokens.
 */
fun Modifier.shimmerEffect(): Modifier = composed {
    val colors = MaxTheme.colors
    if (MaxTheme.reducedMotion) {
        return@composed background(colors.surfaceRaised)
    }

    var size by remember { mutableStateOf(IntSize.Zero) }
    val transition = rememberInfiniteTransition(label = "shimmer")
    val width = size.width.toFloat().coerceAtLeast(1f)
    val startOffsetX by transition.animateFloat(
        initialValue = -width,
        targetValue = width * 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerOffset"
    )

    background(
        brush = Brush.linearGradient(
            colors = listOf(
                colors.surfaceRaised,
                colors.surfaceElevated,
                colors.surfaceRaised
            ),
            start = Offset(startOffsetX, 0f),
            end = Offset(startOffsetX + width, size.height.toFloat())
        )
    ).onGloballyPositioned {
        size = it.size
    }
}
