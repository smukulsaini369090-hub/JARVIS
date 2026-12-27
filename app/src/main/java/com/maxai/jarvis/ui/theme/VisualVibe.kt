package com.maxai.jarvis.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.studio.StudioAmbientBackdrop
import com.maxai.jarvis.ui.studio.rememberStudioTokens
import com.maxai.jarvis.ui.studio.studioGlassSurface
import com.maxai.jarvis.util.CompatibilityManager
import com.maxai.jarvis.util.PerformanceTier

/**
 * Unified Studio DNA material system across ALL screens and overlays:
 * Obsidian pitch-black AMOLED (#000000) + Violet/Champagne orbs in dark mode,
 * Warm Porcelain Alabaster (#F8F7F4) + Indigo/Sky orbs in light mode,
 * and 0.75dp subtle hairline + 1dp top vertical specular gradient rims.
 */
object VisualVibe {

    @Composable
    fun getTier(): PerformanceTier {
        val context = LocalContext.current
        return remember(context) { CompatibilityManager.getPerformanceTier(context) }
    }

    @Composable
    fun LiquidBackground(modifier: Modifier = Modifier) {
        StudioAmbientBackdrop(modifier = modifier, subtle = false)
    }

    private fun cornerRadiusForShape(shape: Shape, fallback: Dp): Dp = when (shape) {
        RoundedCornerShape(MaxRadii.control) -> MaxRadii.control
        RoundedCornerShape(MaxRadii.card) -> MaxRadii.card
        RoundedCornerShape(MaxRadii.group) -> MaxRadii.group
        RoundedCornerShape(MaxRadii.bento) -> MaxRadii.bento
        RoundedCornerShape(MaxRadii.sheet) -> MaxRadii.sheet
        RoundedCornerShape(MaxRadii.pill) -> MaxRadii.pill
        else -> fallback
    }

    @Composable
    fun Modifier.floatingChromeGlass(
        shape: Shape = RoundedCornerShape(MaxRadii.pill),
        borderWidth: Dp = 0.75.dp
    ): Modifier {
        val s = rememberStudioTokens()
        return this.studioGlassSurface(
            tokens = s,
            cornerRadius = cornerRadiusForShape(shape, s.cardRadius),
            containerColor = s.cardSurface,
            borderWidth = borderWidth
        )
    }

    @Composable
    fun Modifier.groupedInsetCard(
        shape: Shape = RoundedCornerShape(MaxRadii.group),
        borderWidth: Dp = 0.75.dp,
        containerColor: Color = rememberStudioTokens().cardSurface
    ): Modifier {
        val s = rememberStudioTokens()
        return this.studioGlassSurface(
            tokens = s,
            cornerRadius = cornerRadiusForShape(shape, s.cardRadius),
            containerColor = containerColor,
            borderWidth = borderWidth
        )
    }

    @Composable
    fun Modifier.spatialCard(
        shape: Shape = RoundedCornerShape(MaxRadii.bento),
        borderWidth: Dp = 0.75.dp,
        containerColor: Color = rememberStudioTokens().cardSurface,
        highlightBorder: Color? = null
    ): Modifier {
        val s = rememberStudioTokens()
        val isAccentHighlight = highlightBorder != null
        return this.studioGlassSurface(
            tokens = s,
            cornerRadius = cornerRadiusForShape(shape, 20.dp),
            containerColor = containerColor,
            activeRim = isAccentHighlight,
            borderWidth = borderWidth
        )
    }

    @Composable
    fun Modifier.adaptiveGlass(
        shape: RoundedCornerShape = RoundedCornerShape(MaxRadii.card),
        borderWidth: Dp = 0.75.dp
    ): Modifier = floatingChromeGlass(shape = shape, borderWidth = borderWidth)
}
