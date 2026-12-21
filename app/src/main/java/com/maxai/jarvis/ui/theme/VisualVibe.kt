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
 * Apple-calibrated OLED / Daylight backdrop and Liquid Glass material primitives.
 * Separates translucent floating chrome (`floatingChromeGlass`) from opaque grouped
 * content surfaces (`groupedInsetCard`) while respecting device performance tier.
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
                    val baseBrush = Brush.verticalGradient(
                        colors = listOf(
                            colors.background,
                            colors.surface,
                            colors.background
                        ),
                        startY = 0f,
                        endY = height
                    )
                    val ambientGlow = if (tier != PerformanceTier.LOW_END) {
                        Brush.radialGradient(
                            colors = listOf(
                                colors.accent.copy(alpha = if (colors.isDark) 0.08f else 0.045f),
                                Color.Transparent
                            ),
                            center = Offset(width * 0.22f, height * 0.04f),
                            radius = width * 0.95f
                        )
                    } else {
                        null
                    }
                    onDrawBehind {
                        drawRect(brush = baseBrush)
                        if (ambientGlow != null) {
                            drawRect(brush = ambientGlow)
                        }
                    }
                }
        )
    }

    /**
     * Floating Liquid Glass chrome for navigation bars, bottom composer capsules,
     * Dynamic-Island voice pills, and sheet overlays — never behind dense prose.
     */
    @Composable
    fun Modifier.floatingChromeGlass(
        shape: Shape = RoundedCornerShape(MaxRadii.pill),
        borderWidth: Dp = 0.75.dp
    ): Modifier {
        val tier = getTier()
        val colors = MaxTheme.colors
        val specularRim = remember(colors.glassRimTop, colors.glassRimBottom, colors.borderHairline) {
            Brush.verticalGradient(
                colors = listOf(
                    colors.glassRimTop,
                    colors.borderHairline,
                    colors.glassRimBottom
                )
            )
        }

        val fillModifier = Modifier.drawWithCache {
            val fillBrush = if (tier == PerformanceTier.HIGH_END) {
                Brush.verticalGradient(
                    colors = listOf(colors.glassFillTop, colors.glassFillBottom),
                    startY = 0f,
                    endY = size.height.coerceAtLeast(1f)
                )
            } else {
                null
            }
            val sheenBrush = if (tier == PerformanceTier.HIGH_END) {
                Brush.verticalGradient(
                    colors = listOf(
                        colors.glassRimTop.copy(alpha = if (colors.isDark) 0.12f else 0.45f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = (size.height * 0.35f).coerceAtLeast(1f)
                )
            } else {
                null
            }
            val midColor = colors.surfaceRaised.copy(alpha = 0.94f)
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

    /**
     * Calm opaque iOS-style grouped inset container for readable cards, forms, and settings rows.
     */
    @Composable
    fun Modifier.groupedInsetCard(
        shape: Shape = RoundedCornerShape(MaxRadii.group),
        borderWidth: Dp = 0.75.dp,
        containerColor: Color = if (MaxTheme.colors.isDark) {
            MaxTheme.colors.surfaceRaised
        } else {
            MaxTheme.colors.background
        }
    ): Modifier {
        val colors = MaxTheme.colors
        return this
            .clip(shape)
            .background(color = containerColor, shape = shape)
            .border(width = borderWidth, color = colors.borderHairline, shape = shape)
    }

    /**
     * Backward-compatible adaptive glass surface with curved specular rim and tier gating.
     */
    @Composable
    fun Modifier.adaptiveGlass(
        shape: RoundedCornerShape = RoundedCornerShape(MaxRadii.card),
        borderWidth: Dp = 1.dp
    ): Modifier {
        val tier = getTier()
        val colors = MaxTheme.colors
        val specularRim = remember(colors.glassRimTop, colors.glassRimBottom, colors.borderHairline) {
            Brush.verticalGradient(
                colors = listOf(
                    colors.glassRimTop,
                    colors.borderHairline,
                    colors.glassRimBottom
                )
            )
        }

        val fillModifier = Modifier.drawWithCache {
            val fillBrush = when (tier) {
                PerformanceTier.HIGH_END -> Brush.verticalGradient(
                    colors = listOf(colors.glassFillTop, colors.glassFillBottom),
                    startY = 0f,
                    endY = size.height.coerceAtLeast(1f)
                )
                PerformanceTier.MID_RANGE -> null
                PerformanceTier.LOW_END -> null
            }
            val midColor = colors.surfaceRaised.copy(alpha = 0.94f)
            val lowColor = colors.surface

            onDrawBehind {
                when (tier) {
                    PerformanceTier.HIGH_END -> {
                        if (fillBrush != null) {
                            drawRect(brush = fillBrush)
                        }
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
}
