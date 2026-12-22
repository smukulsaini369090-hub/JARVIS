package com.maxai.jarvis.ui.auth

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.Shapes
import com.maxai.jarvis.ui.theme.Typography

/**
 * Dual-Theme Design Token System for MAX AI / J.A.R.V.I.S. Authentication:
 * - Dark Theme  -> Obsidian OLED Luxury (True #000000 AMOLED + Electric Violet / Champagne Rim)
 * - Light Theme -> Porcelain Light Mode (Warm Alabaster #F8F7F4 + Electric Indigo / Deep Sky Cyan)
 *
 * Defaults to [MaxTheme.colors.isDark] so the in-app theme switcher
 * (Match system / OLED dark / Daylight) controls Auth seamlessly.
 */
@Immutable
data class JarvisAuthColors(
    val isDark: Boolean,
    val background: Color,
    val orbPrimary: Color,
    val orbSecondary: Color,
    val cardSurface: Color,
    val inputWell: Color,
    val inputWellFocused: Color,
    val pillSurface: Color,
    val pillActive: Color,
    val borderSubtle: Color,
    val borderTopSpecular: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentStart: Color,
    val accentEnd: Color,
    val accentSolid: Color,
    val ctaText: Color,
    val sheetBackground: Color,
    val danger: Color,
    val success: Color,
    val warning: Color,
    val info: Color,
    val cardShadow: Color,
    val toastBackground: Color,
    val toastText: Color,
    val onAccentMark: Color,
    val cardRadius: Dp,
    val inputRadius: Dp,
    val ctaRadius: Dp
)

val ObsidianOledAuthColors = JarvisAuthColors(
    isDark = true,
    background = Color(0xFF000000),              // True Pitch-Black AMOLED
    orbPrimary = Color(0x388B5CF6),              // Subtle Electric Violet Glow
    orbSecondary = Color(0x24E5C07B),            // Subtle Champagne Glow
    cardSurface = Color(0xEB0C0C0F),             // Obsidian Elevated Surface
    inputWell = Color(0x0AFFFFFF),               // Ultra-subtle input well
    inputWellFocused = Color(0x12FFFFFF),
    pillSurface = Color(0x0DFFFFFF),
    pillActive = Color(0x29C4B5FD),
    borderSubtle = Color(0x14FFFFFF),            // 8% Hairline Border
    borderTopSpecular = Color(0x42E5C07B),       // Champagne Top Rim Specular
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xB8FFFFFF),           // Calm high-contrast secondary (~10:1)
    textMuted = Color(0x8CFFFFFF),               // WCAG AA even inside input wells (~5.8:1+)
    accentStart = Color(0xFFA78BFA),             // Electric Violet
    accentEnd = Color(0xFFE5C07B),               // Champagne Gold
    accentSolid = Color(0xFFC4B5FD),
    ctaText = Color(0xFF060609),
    sheetBackground = Color(0xF509090C),
    danger = Color(0xFFFB7185),
    success = Color(0xFF34D399),
    warning = Color(0xFFF59E0B),
    info = Color(0xFF38BDF8),
    cardShadow = Color.Transparent,
    toastBackground = Color(0xF0121218),
    toastText = Color(0xFFFFFFFF),
    onAccentMark = Color(0xFFFFFFFF),
    cardRadius = 24.dp,
    inputRadius = 14.dp,
    ctaRadius = 16.dp
)

val PorcelainLightAuthColors = JarvisAuthColors(
    isDark = false,
    background = Color(0xFFF8F7F4),              // Warm Alabaster
    orbPrimary = Color(0x296366F1),              // Soft Indigo Aurora
    orbSecondary = Color(0x2938BDF8),            // Soft Sky Aurora
    cardSurface = Color(0xE8FFFFFF),             // Frosted Porcelain Card
    inputWell = Color(0x0B0F172A),
    inputWellFocused = Color(0xFFFDFDFF),
    pillSurface = Color(0x0E0F172A),
    pillActive = Color(0xFFFFFFFF),
    borderSubtle = Color(0x170F172A),
    borderTopSpecular = Color(0xF2FFFFFF),       // Crisp White Top Reflection
    textPrimary = Color(0xFF0F172A),             // High-Legibility Deep Ink
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF526075),               // WCAG AA on both card & input well
    accentStart = Color(0xFF4F46E5),             // Electric Indigo
    accentEnd = Color(0xFF0369A1),               // Deep Sky Cyan (WCAG AA w/ white ink)
    accentSolid = Color(0xFF4F46E5),
    ctaText = Color(0xFFFFFFFF),
    sheetBackground = Color(0xF7FFFFFF),
    danger = Color(0xFFDC2626),
    success = Color(0xFF047857),                 // Emerald 700 (WCAG AA on light card)
    warning = Color(0xFFB45309),                 // Amber 700 (WCAG AA on light card)
    info = Color(0xFF0369A1),                    // Sky 700 (WCAG AA on light card)
    cardShadow = Color(0x1F0F172A),
    toastBackground = Color(0xEB0F172A),
    toastText = Color(0xFFFFFFFF),
    onAccentMark = Color(0xFFFFFFFF),
    cardRadius = 28.dp,
    inputRadius = 16.dp,
    ctaRadius = 18.dp
)

val LocalJarvisAuthColors = staticCompositionLocalOf { ObsidianOledAuthColors }

object JarvisAuthTheme {
    val colors: JarvisAuthColors
        @Composable
        get() = LocalJarvisAuthColors.current
}

/**
 * Applies Obsidian OLED in dark mode and Porcelain Light in light mode while
 * honoring the app's [MaxTheme] mode selector and shared typography/shape scales.
 */
@Composable
fun JarvisAuthTheme(
    darkTheme: Boolean = MaxTheme.colors.isDark,
    content: @Composable () -> Unit
) {
    val authColors = if (darkTheme) ObsidianOledAuthColors else PorcelainLightAuthColors

    val materialScheme = if (darkTheme) {
        darkColorScheme(
            primary = authColors.accentSolid,
            secondary = authColors.accentEnd,
            background = authColors.background,
            surface = authColors.cardSurface,
            onPrimary = authColors.ctaText,
            onBackground = authColors.textPrimary,
            onSurface = authColors.textPrimary,
            error = authColors.danger
        )
    } else {
        lightColorScheme(
            primary = authColors.accentSolid,
            secondary = authColors.accentEnd,
            background = authColors.background,
            surface = authColors.cardSurface,
            onPrimary = authColors.ctaText,
            onBackground = authColors.textPrimary,
            onSurface = authColors.textPrimary,
            error = authColors.danger
        )
    }

    CompositionLocalProvider(LocalJarvisAuthColors provides authColors) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = Typography,
            shapes = Shapes,
            content = content
        )
    }
}
