package com.maxai.jarvis.ui.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.util.CompatibilityManager
import com.maxai.jarvis.util.PerformanceTier

/**
 * Adaptive dark OLED backdrop and quiet elevated glass containers tuned by device tier
 * with draw-phase brush caching, subtle iOS top specular hairline, and zero blur-over-text bugs.
 */
object VisualVibe {

    @Composable
    fun getTier(): PerformanceTier {
        val context = LocalContext.current
        return remember(context) { CompatibilityManager.getPerformanceTier(context) }
    }

    @Composable
    fun LiquidBackground(modifier: Modifier = Modifier) {
        val colors = MaxTheme.colors
        Spacer(
            modifier = modifier
                .fillMaxSize()
                .drawWithCache {
                    val backdropBrush = Brush.verticalGradient(
                        colors = listOf(
                            colors.background,
                            colors.surface,
                            colors.background
                        ),
                        startY = 0f,
                        endY = size.height.coerceAtLeast(1f)
                    )
                    onDrawBehind {
                        drawRect(brush = backdropBrush)
                    }
                }
        )
    }

    @Composable
    fun Modifier.adaptiveGlass(
        shape: RoundedCornerShape = RoundedCornerShape(MaxRadii.card),
        borderWidth: Dp = 1.dp
    ): Modifier {
        val tier = getTier()
        val colors = MaxTheme.colors
        val specularTop = remember(colors.isDark, colors.borderStrong) {
            if (colors.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.55f)
        }

        val fillModifier = Modifier.drawWithCache {
            val fillBrush = when (tier) {
                PerformanceTier.HIGH_END -> Brush.verticalGradient(
                    colors = listOf(
                        colors.surfaceElevated.copy(alpha = 0.80f),
                        colors.surfaceRaised.copy(alpha = 0.90f)
                    ),
                    startY = 0f,
                    endY = size.height.coerceAtLeast(1f)
                )
                PerformanceTier.MID_RANGE -> null
                PerformanceTier.LOW_END -> null
            }
            val midColor = colors.surfaceRaised.copy(alpha = 0.92f)
            val lowColor = colors.surface
            val strokePx = 1.dp.toPx()

            onDrawBehind {
                when (tier) {
                    PerformanceTier.HIGH_END -> {
                        if (fillBrush != null) {
                            drawRect(brush = fillBrush)
                            // Crisp top specular highlight matching layered Apple glass without blur cost
                            drawLine(
                                color = specularTop,
                                start = Offset(0f, strokePx * 0.5f),
                                end = Offset(size.width, strokePx * 0.5f),
                                strokeWidth = strokePx
                            )
                        }
                    }
                    PerformanceTier.MID_RANGE -> drawRect(color = midColor)
                    PerformanceTier.LOW_END -> drawRect(color = lowColor)
                }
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
