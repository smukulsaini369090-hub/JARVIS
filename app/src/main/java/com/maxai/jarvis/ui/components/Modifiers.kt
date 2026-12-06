package com.maxai.jarvis.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MotionSpecs

/**
 * Draw-phase skeleton shimmer using neutral OLED surface ramp tokens with zero per-frame allocations.
 */
@Composable
fun Modifier.shimmerEffect(): Modifier {
    val colors = MaxTheme.colors
    if (MaxTheme.reducedMotion) {
        return this.background(colors.surfaceRaised)
    }

    val transition = rememberInfiniteTransition(label = "shimmer")
    val progressState = transition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerProgress"
    )

    return this.drawWithCache {
        val baseColor = colors.surfaceRaised
        val highlightWidth = size.width.coerceAtLeast(1f)
        val highlightBrush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                colors.surfaceElevated,
                Color.Transparent
            ),
            startX = 0f,
            endX = highlightWidth
        )
        onDrawBehind {
            drawRect(color = baseColor)
            val translateX = progressState.value * highlightWidth
            drawContext.transform.translate(left = translateX, top = 0f)
            drawRect(brush = highlightBrush)
            drawContext.transform.translate(left = -translateX, top = 0f)
        }
    }
}

/**
 * Tactile iOS-inspired GPU RenderNode press compression (`graphicsLayer`) without layout shift.
 */
@Composable
fun Modifier.iosPressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.975f
): Modifier {
    val reducedMotion = MaxTheme.reducedMotion
    val isPressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (enabled && !reducedMotion && isPressed) pressedScale else 1f,
        animationSpec = MotionSpecs.iosInteractiveSpring(reducedMotion),
        label = "iosPressScale"
    )
    return this.graphicsLayer {
        val scale = scaleState.value
        scaleX = scale
        scaleY = scale
    }
}
