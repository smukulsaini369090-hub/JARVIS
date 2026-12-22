package com.maxai.jarvis.ui.auth

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class JarvisAuthThemeTest {

    private fun relativeLuminance(color: Color): Double {
        fun channel(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    private fun composite(fg: Color, bg: Color): Color {
        val a = fg.alpha
        return Color(
            red = fg.red * a + bg.red * (1f - a),
            green = fg.green * a + bg.green * (1f - a),
            blue = fg.blue * a + bg.blue * (1f - a),
            alpha = 1f
        )
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val resolvedFg = if (fg.alpha < 1f) composite(fg, bg) else fg
        val l1 = relativeLuminance(resolvedFg)
        val l2 = relativeLuminance(bg)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private fun assertWcagAA(label: String, fg: Color, bg: Color) {
        val ratio = contrastRatio(fg, bg)
        assertTrue("$label contrast $ratio < 4.5:1", ratio >= 4.5)
    }

    @Test
    fun `obsidian oled auth palette passes WCAG AA across card, input well, and CTA`() {
        val c = ObsidianOledAuthColors
        assertTrue(c.isDark)
        val cardBg = composite(c.cardSurface, c.background)
        val inputBg = composite(c.inputWell, cardBg)

        assertWcagAA("dark textPrimary/card", c.textPrimary, cardBg)
        assertWcagAA("dark textSecondary/card", c.textSecondary, cardBg)
        assertWcagAA("dark textMuted/card", c.textMuted, cardBg)
        assertWcagAA("dark textMuted/inputWell", c.textMuted, inputBg)
        assertWcagAA("dark accentEnd/card", c.accentEnd, cardBg)
        assertWcagAA("dark ctaText/accentStart", c.ctaText, c.accentStart)
        assertWcagAA("dark ctaText/accentEnd", c.ctaText, c.accentEnd)
        assertWcagAA("dark danger/card", c.danger, cardBg)
        assertWcagAA("dark success/card", c.success, cardBg)
        assertWcagAA("dark warning/card", c.warning, cardBg)
        assertWcagAA("dark info/card", c.info, cardBg)
    }

    @Test
    fun `porcelain light auth palette passes WCAG AA across card, input well, and CTA`() {
        val c = PorcelainLightAuthColors
        assertFalse(c.isDark)
        val cardBg = composite(c.cardSurface, c.background)
        val inputBg = composite(c.inputWell, cardBg)

        assertWcagAA("light textPrimary/card", c.textPrimary, cardBg)
        assertWcagAA("light textSecondary/card", c.textSecondary, cardBg)
        assertWcagAA("light textMuted/card", c.textMuted, cardBg)
        assertWcagAA("light textMuted/inputWell", c.textMuted, inputBg)
        assertWcagAA("light accentEnd/card", c.accentEnd, cardBg)
        assertWcagAA("light ctaText/accentStart", c.ctaText, c.accentStart)
        assertWcagAA("light ctaText/accentEnd", c.ctaText, c.accentEnd)
        assertWcagAA("light danger/card", c.danger, cardBg)
        assertWcagAA("light success/card", c.success, cardBg)
        assertWcagAA("light warning/card", c.warning, cardBg)
        assertWcagAA("light info/card", c.info, cardBg)
    }

    @Test
    fun `computePasswordStrengthScore evaluates length, digit, symbol, and uppercase`() {
        assertEquals(0, computePasswordStrengthScore(""))
        assertEquals(1, computePasswordStrengthScore("abcdefgh"))
        assertEquals(2, computePasswordStrengthScore("abcdefg1"))
        assertEquals(3, computePasswordStrengthScore("abcdef1!"))
        assertEquals(4, computePasswordStrengthScore("StrongPass123!"))
    }
}
