package com.maxai.jarvis.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.util.CompatibilityManager
import com.maxai.jarvis.util.PerformanceTier

/**
 * Adaptive dark OLED backdrop and quiet elevated glass containers tuned by device tier
 * without blur-over-text bugs or animated background noise.
 */
object VisualVibe {

    @Composable
    fun getTier(): PerformanceTier {
        val context = LocalContext.current
        return remember { CompatibilityManager.getPerformanceTier(context) }
    }

    @Composable
    fun LiquidBackground(modifier: Modifier = Modifier) {
        val colors = MaxTheme.colors
        val backdropBrush = remember(colors.background, colors.surface) {
            Brush.verticalGradient(
                colors = listOf(
                    colors.background,
                    colors.surface,
                    colors.background
                )
            )
        }
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(backdropBrush)
        )
    }

    @Composable
    fun Modifier.adaptiveGlass(
        shape: RoundedCornerShape = RoundedCornerShape(MaxRadii.card),
        borderWidth: Dp = 1.dp
    ): Modifier {
        val tier = getTier()
        val colors = MaxTheme.colors

        val fillModifier = when (tier) {
            PerformanceTier.HIGH_END -> {
                val glassBrush = remember(colors.surfaceElevated, colors.surfaceRaised) {
                    Brush.verticalGradient(
                        colors = listOf(
                            colors.surfaceElevated.copy(alpha = 0.78f),
                            colors.surfaceRaised.copy(alpha = 0.88f)
                        )
                    )
                }
                Modifier.background(brush = glassBrush)
            }
            PerformanceTier.MID_RANGE -> {
                Modifier.background(colors.surfaceRaised.copy(alpha = 0.92f))
            }
            PerformanceTier.LOW_END -> {
                Modifier.background(colors.surface)
            }
        }

        return this
            .clip(shape)
            .then(fillModifier)
            .border(
                width = borderWidth,
                color = colors.borderHairline,
                shape = shape
            )
    }
}
