package com.maxai.jarvis.ui.theme

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.ui.graphics.Color
import com.maxai.jarvis.util.GpuProfiler
import com.maxai.jarvis.util.OEMManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class DesignSystemTest {

    private fun relativeLuminance(color: Color): Double {
        fun channel(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private fun assertWcagAA(label: String, fg: Color, bg: Color) {
        val ratio = contrastRatio(fg, bg)
        assertTrue("$label contrast $ratio < 4.5:1", ratio >= 4.5)
    }

    @Test
    fun `dark oled color tokens meet WCAG AA contrast across all interactive pairs`() {
        assertTrue(DarkMaxColors.isDark)
        assertWcagAA("dark textPrimary/background", DarkMaxColors.textPrimary, DarkMaxColors.background)
        assertWcagAA("dark textSecondary/surfaceRaised", DarkMaxColors.textSecondary, DarkMaxColors.surfaceRaised)
        assertWcagAA("dark textMuted/surfaceRaised", DarkMaxColors.textMuted, DarkMaxColors.surfaceRaised)
        assertWcagAA("dark onAccent/accent", DarkMaxColors.onAccent, DarkMaxColors.accent)
        assertWcagAA("dark accentText/surfaceElevated", DarkMaxColors.accentText, DarkMaxColors.surfaceElevated)
        assertWcagAA("dark onAccentSubtle/accentSubtle", DarkMaxColors.onAccentSubtle, DarkMaxColors.accentSubtle)
        assertWcagAA("dark dangerText/dangerContainer", DarkMaxColors.dangerText, DarkMaxColors.dangerContainer)
        assertWcagAA("dark onDanger/danger", DarkMaxColors.onDanger, DarkMaxColors.danger)
        assertWcagAA("dark onDangerContainer/dangerContainer", DarkMaxColors.onDangerContainer, DarkMaxColors.dangerContainer)
        assertWcagAA("dark dangerText/surfaceElevated", DarkMaxColors.dangerText, DarkMaxColors.surfaceElevated)
        assertWcagAA("dark onSuccessContainer/successContainer", DarkMaxColors.onSuccessContainer, DarkMaxColors.successContainer)
        assertWcagAA("dark warningText/surfaceRaised", DarkMaxColors.warningText, DarkMaxColors.surfaceRaised)
        assertWcagAA("dark onWarningContainer/warningContainer", DarkMaxColors.onWarningContainer, DarkMaxColors.warningContainer)
        assertWcagAA("dark codeKeyword/codeBackground", DarkMaxColors.codeKeyword, DarkMaxColors.codeBackground)
        assertWcagAA("dark codeString/codeBackground", DarkMaxColors.codeString, DarkMaxColors.codeBackground)
        assertWcagAA("dark codeComment/codeBackground", DarkMaxColors.codeComment, DarkMaxColors.codeBackground)
        assertWcagAA("dark codeNumber/codeBackground", DarkMaxColors.codeNumber, DarkMaxColors.codeBackground)
        assertWcagAA("dark codeType/codeBackground", DarkMaxColors.codeType, DarkMaxColors.codeBackground)
    }

    @Test
    fun `light color tokens meet WCAG AA contrast across all interactive pairs`() {
        assertFalse(LightMaxColors.isDark)
        assertWcagAA("light textPrimary/background", LightMaxColors.textPrimary, LightMaxColors.background)
        assertWcagAA("light textSecondary/surfaceRaised", LightMaxColors.textSecondary, LightMaxColors.surfaceRaised)
        assertWcagAA("light textMuted/surfaceRaised", LightMaxColors.textMuted, LightMaxColors.surfaceRaised)
        assertWcagAA("light onAccent/accent", LightMaxColors.onAccent, LightMaxColors.accent)
        assertWcagAA("light accentText/surfaceRaised", LightMaxColors.accentText, LightMaxColors.surfaceRaised)
        assertWcagAA("light onAccentSubtle/accentSubtle", LightMaxColors.onAccentSubtle, LightMaxColors.accentSubtle)
        assertWcagAA("light dangerText/dangerContainer", LightMaxColors.dangerText, LightMaxColors.dangerContainer)
        assertWcagAA("light onDanger/danger", LightMaxColors.onDanger, LightMaxColors.danger)
        assertWcagAA("light onSuccessContainer/successContainer", LightMaxColors.onSuccessContainer, LightMaxColors.successContainer)
        assertWcagAA("light warningText/surfaceRaised", LightMaxColors.warningText, LightMaxColors.surfaceRaised)
        assertWcagAA("light onWarningContainer/warningContainer", LightMaxColors.onWarningContainer, LightMaxColors.warningContainer)
        assertWcagAA("light codeKeyword/codeBackground", LightMaxColors.codeKeyword, LightMaxColors.codeBackground)
        assertWcagAA("light codeString/codeBackground", LightMaxColors.codeString, LightMaxColors.codeBackground)
        assertWcagAA("light codeComment/codeBackground", LightMaxColors.codeComment, LightMaxColors.codeBackground)
        assertWcagAA("light codeNumber/codeBackground", LightMaxColors.codeNumber, LightMaxColors.codeBackground)
        assertWcagAA("light codeType/codeBackground", LightMaxColors.codeType, LightMaxColors.codeBackground)
        assertFalse(LightMaxColors.codeBackground == LightMaxColors.surfaceRaised)
    }

    @Test
    fun `theme mode fromStorage parses system dark light safely`() {
        assertEquals(MaxThemeMode.SYSTEM, MaxThemeMode.fromStorage(null))
        assertEquals(MaxThemeMode.DARK, MaxThemeMode.fromStorage("dark"))
        assertEquals(MaxThemeMode.LIGHT, MaxThemeMode.fromStorage("LIGHT"))
        assertEquals(MaxThemeMode.SYSTEM, MaxThemeMode.fromStorage("invalid"))
    }

    @Test
    fun `motion duration collapses to zero when reduced motion is enabled`() {
        assertEquals(0, MotionSpecs.durationMs(MotionSpecs.FeedbackDurationMs, reducedMotion = true))
        assertEquals(0, MotionSpecs.durationMs(MotionSpecs.TransitionDurationMs, reducedMotion = true))
        assertEquals(0, MotionSpecs.durationMs(MotionSpecs.EmphasisDurationMs, reducedMotion = true))
        assertEquals(MotionSpecs.TransitionDurationMs, MotionSpecs.durationMs(MotionSpecs.TransitionDurationMs, reducedMotion = false))
    }

    @Test
    fun `all typography scale and extra code styles avoid heavy black weights`() {
        val styles = listOf(
            Typography.displayLarge,
            Typography.displayMedium,
            Typography.headlineLarge,
            Typography.headlineMedium,
            Typography.titleLarge,
            Typography.titleMedium,
            Typography.titleSmall,
            Typography.bodyLarge,
            Typography.bodyMedium,
            Typography.bodySmall,
            Typography.labelLarge,
            Typography.labelMedium,
            Typography.labelSmall,
            MaxTypographyExtras.CodeBlock,
            MaxTypographyExtras.CodeLanguageLabel,
            MaxTypographyExtras.TabularMetric
        )
        styles.forEach { style ->
            val weight = style.fontWeight?.weight ?: 400
            assertTrue("FontWeight $weight exceeds SemiBold (600)", weight in 400..600)
            assertTrue("FontSize ${style.fontSize.value}sp < 12sp", style.fontSize.value >= 12f)
        }
    }

    @Test
    fun `iOS spring physics collapse to snap under reduced motion and zero OEM click lag`() {
        assertTrue(MotionSpecs.iosPushSpring<Float>(reducedMotion = false) is SpringSpec<Float>)
        assertTrue(MotionSpecs.iosInteractiveSpring<Float>(reducedMotion = false) is SpringSpec<Float>)
        assertTrue(MotionSpecs.iosFloatSpring<Float>(reducedMotion = false) is SpringSpec<Float>)

        assertTrue(MotionSpecs.iosPushSpring<Float>(reducedMotion = true) is SnapSpec<Float>)
        assertTrue(MotionSpecs.iosInteractiveSpring<Float>(reducedMotion = true) is SnapSpec<Float>)
        assertTrue(MotionSpecs.iosFloatSpring<Float>(reducedMotion = true) is SnapSpec<Float>)

        assertEquals(0L, OEMManager.getInteractionDelayMs())
        if (!GpuProfiler.isInitialized()) {
            assertEquals(null, GpuProfiler.peekGpuTier())
        }
    }
}
