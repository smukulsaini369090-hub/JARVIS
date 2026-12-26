package com.maxai.jarvis.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.util.CompatibilityManager
import com.maxai.jarvis.util.PerformanceTier

/**
 * Spatial v2.0 material physics:
 * - Translucent `floatingChromeGlass` strictly for floating chrome (top bars, composer, pills, overlays).
 * - Opaque anti-smear `spatialCard` / `groupedInsetCard` strictly for prose, forms, and bento tiles.
 * - Tier-gated gracefully across HIGH_END, MID_RANGE, and LOW_END devices.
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
        val tier = getTier()
        Spacer(
            modifier = modifier
                .fillMaxSize()
                .drawWithCache {
                    val height = size.height.coerceAtLeast(1f)
                    val width = size.width.coerceAtLeast(1f)
                    val baseBrush = if (colors.isOled) {
                        Brush.verticalGradient(listOf(colors.background, colors.background))
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(colors.background, colors.surface, colors.background),
                            startY = 0f,
                            endY = height
                        )
                    }
                    val primaryOrb = if (tier != PerformanceTier.LOW_END) {
                        Brush.radialGradient(
                            colors = listOf(
                                colors.accent.copy(alpha = if (colors.isDark) (if (colors.isOled) 0.06f else 0.09f) else 0.045f),
                                Color.Transparent
                            ),
                            center = Offset(width * 0.14f, height * 0.02f),
                            radius = width * 0.92f
                        )
                    } else null
                    val secondaryOrb = if (tier == PerformanceTier.HIGH_END && !colors.isOled) {
                        Brush.radialGradient(
                            colors = listOf(
                                colors.accentSecondary.copy(alpha = if (colors.isDark) 0.045f else 0.03f),
                                Color.Transparent
                            ),
                            center = Offset(width * 0.92f, height * 0.18f),
                            radius = width * 0.72f
                        )
                    } else null

                    onDrawBehind {
                        drawRect(brush = baseBrush)
                        if (primaryOrb != null) drawRect(brush = primaryOrb)
                        if (secondaryOrb != null) drawRect(brush = secondaryOrb)
                    }
                }
        )
    }

    @Composable
    fun Modifier.floatingChromeGlass(
        shape: Shape = RoundedCornerShape(MaxRadii.pill),
        borderWidth: Dp = 0.75.dp
    ): Modifier {
        val tier = getTier()
        val colors = MaxTheme.colors
        val specularRim = remember(colors.glassRimTop, colors.glassRimBottom, colors.borderHairline) {
            Brush.verticalGradient(
                colors = listOf(colors.glassRimTop, colors.borderHairline, colors.glassRimBottom)
            )
        }

        val fillModifier = Modifier.drawWithCache {
            val fillBrush = if (tier == PerformanceTier.HIGH_END) {
                Brush.verticalGradient(
                    colors = listOf(colors.glassFillTop, colors.glassFillBottom),
                    startY = 0f,
                    endY = size.height.coerceAtLeast(1f)
                )
            } else null
            val sheenBrush = if (tier == PerformanceTier.HIGH_END) {
                Brush.verticalGradient(
                    colors = listOf(
                        colors.glassRimTop.copy(alpha = if (colors.isDark) 0.10f else 0.42f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = (size.height * 0.36f).coerceAtLeast(1f)
                )
            } else null
            val midColor = colors.surfaceRaised.copy(alpha = 0.95f)
            val lowColor = colors.surfaceRaised

            onDrawBehind {
                when (tier) {
                    PerformanceTier.HIGH_END -> {
                        if (fillBrush != null) drawRect(brush = fillBrush)
                        if (sheenBrush != null) drawRect(brush = sheenBrush)
                    }
                    PerformanceTier.MID_RANGE -> drawRect(color = midColor)
                    PerformanceTier.LOW_END -> drawRect(color = lowColor)
                }
            }
        }

        val borderStroke = if (tier == PerformanceTier.HIGH_END) {
            BorderStroke(width = borderWidth, brush = specularRim)
        } else {
            BorderStroke(width = borderWidth, color = colors.borderHairline)
        }

        return this
            .clip(shape)
            .then(fillModifier)
            .border(border = borderStroke, shape = shape)
    }

    @Composable
    fun Modifier.groupedInsetCard(
        shape: Shape = RoundedCornerShape(MaxRadii.group),
        borderWidth: Dp = 0.75.dp,
        containerColor: Color = if (MaxTheme.colors.isDark) {
            MaxTheme.colors.surfaceRaised
        } else {
            MaxTheme.colors.surface
        }
    ): Modifier {
        val colors = MaxTheme.colors
        return this
            .clip(shape)
            .background(color = containerColor, shape = shape)
            .border(width = borderWidth, color = colors.borderHairline, shape = shape)
    }

    @Composable
    fun Modifier.spatialCard(
        shape: Shape = RoundedCornerShape(MaxRadii.bento),
        borderWidth: Dp = 0.75.dp,
        containerColor: Color = if (MaxTheme.colors.isDark) {
            MaxTheme.colors.surface
        } else {
            MaxTheme.colors.surface
        },
        highlightBorder: Color? = null
    ): Modifier {
        val colors = MaxTheme.colors
        val rim = highlightBorder ?: colors.borderHairline
        return this
            .clip(shape)
            .background(color = containerColor, shape = shape)
            .border(width = borderWidth, color = rim, shape = shape)
    }

    @Composable
    fun Modifier.adaptiveGlass(
        shape: RoundedCornerShape = RoundedCornerShape(MaxRadii.card),
        borderWidth: Dp = 0.75.dp
    ): Modifier = floatingChromeGlass(shape = shape, borderWidth = borderWidth)
}
