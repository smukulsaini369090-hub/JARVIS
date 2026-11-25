package com.maxai.jarvis.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Layer 1: Primitive palette values for MAX AI Assistant.
 * Uses a calm, slightly cool obsidian neutral ramp paired with one restrained cobalt accent
 * and moment-only aurora tones reserved strictly for active voice/aura visuals.
 */
object MaxPalette {
    // Obsidian dark ramp
    val Obsidian950 = Color(0xFF05070B)
    val Obsidian900 = Color(0xFF0C1017)
    val Obsidian850 = Color(0xFF131922)
    val Obsidian800 = Color(0xFF1B232F)
    val Obsidian750 = Color(0xFF242E3D)

    // Light neutrals (for explicit light mode)
    val Paper000 = Color(0xFFFFFFFF)
    val Paper050 = Color(0xFFF6F8FB)
    val Paper100 = Color(0xFFEDF1F6)
    val Paper200 = Color(0xFFE0E6EF)
    val Paper300 = Color(0xFFCBD4E1)

    // Ink text ramp (calibrated for >= 4.5:1 WCAG AA contrast)
    val Slate50 = Color(0xFFF4F6FA)
    val Slate300 = Color(0xFFA9B6C9)
    val Slate450 = Color(0xFF8493A8)
    val Ink900 = Color(0xFF111827)
    val Ink600 = Color(0xFF475569)
    val Ink700 = Color(0xFF334155)

    // Primary restrained interface accent (filled >= 5.1:1 w/ white; ink >= 6.3:1 on dark surfaces)
    val Cobalt800 = Color(0xFF1E40AF)
    val Cobalt700 = Color(0xFF1D4ED8)
    val Cobalt600 = Color(0xFF2563EB)
    val Cobalt400 = Color(0xFF60A5FA)
    val Cobalt900 = Color(0xFF132642)
    val Cobalt100 = Color(0xFFDBEAFE)

    // Semantic telemetry statuses
    val Emerald400 = Color(0xFF34D399)
    val Emerald700 = Color(0xFF047857)
    val Emerald900 = Color(0xFF0E2B23)
    val Emerald100 = Color(0xFFD1FAE5)

    val Amber400 = Color(0xFFFBBF24)
    val Amber700 = Color(0xFFB45309)
    val Amber900 = Color(0xFF33240C)
    val Amber100 = Color(0xFFFEF3C7)

    val Crimson400 = Color(0xFFF87171)
    val Crimson700 = Color(0xFFB91C1C)
    val Crimson900 = Color(0xFF351317)
    val Crimson100 = Color(0xFFFEE2E2)

    // Moment-only edge/orb palette (reserved for Step 2+ live voice/aura visuals)
    val AuroraCyan = Color(0xFF22D3EE)
    val AuroraBlue = Color(0xFF3B82F6)
    val AuroraIndigo = Color(0xFF6366F1)
    val AuroraCoral = Color(0xFFF43F5E)
}

/**
 * Layer 2: Semantic UI tokens exposed via MaxTheme.colors.
 */
@Immutable
data class MaxColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceElevated: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val accentText: Color,
    val accentSubtle: Color,
    val onAccentSubtle: Color,
    val borderHairline: Color,
    val borderStrong: Color,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerText: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val codeBackground: Color,
    val scrim: Color
)

val DarkMaxColors = MaxColors(
    isDark = true,
    background = MaxPalette.Obsidian950,
    surface = MaxPalette.Obsidian900,
    surfaceRaised = MaxPalette.Obsidian850,
    surfaceElevated = MaxPalette.Obsidian800,
    textPrimary = MaxPalette.Slate50,
    textSecondary = MaxPalette.Slate300,
    textMuted = MaxPalette.Slate450,
    accent = MaxPalette.Cobalt600,
    onAccent = MaxPalette.Paper000,
    accentText = MaxPalette.Cobalt400,
    accentSubtle = MaxPalette.Cobalt900,
    onAccentSubtle = MaxPalette.Cobalt100,
    borderHairline = MaxPalette.Slate50.copy(alpha = 0.08f),
    borderStrong = MaxPalette.Slate50.copy(alpha = 0.16f),
    success = MaxPalette.Emerald400,
    onSuccess = MaxPalette.Obsidian950,
    successContainer = MaxPalette.Emerald900,
    warning = MaxPalette.Amber400,
    warningContainer = MaxPalette.Amber900,
    danger = MaxPalette.Crimson700,
    dangerText = MaxPalette.Crimson400,
    dangerContainer = MaxPalette.Crimson900,
    onDangerContainer = MaxPalette.Crimson100,
    codeBackground = Color(0xFF090D13),
    scrim = Color(0xCC020408)
)

val LightMaxColors = MaxColors(
    isDark = false,
    background = MaxPalette.Paper000,
    surface = MaxPalette.Paper050,
    surfaceRaised = MaxPalette.Paper100,
    surfaceElevated = MaxPalette.Paper200,
    textPrimary = MaxPalette.Ink900,
    textSecondary = MaxPalette.Ink700,
    textMuted = MaxPalette.Ink600,
    accent = MaxPalette.Cobalt600,
    onAccent = MaxPalette.Paper000,
    accentText = MaxPalette.Cobalt700,
    accentSubtle = MaxPalette.Cobalt100,
    onAccentSubtle = MaxPalette.Cobalt800,
    borderHairline = MaxPalette.Ink900.copy(alpha = 0.08f),
    borderStrong = MaxPalette.Ink900.copy(alpha = 0.16f),
    success = MaxPalette.Emerald700,
    onSuccess = MaxPalette.Paper000,
    successContainer = MaxPalette.Emerald100,
    warning = MaxPalette.Amber700,
    warningContainer = MaxPalette.Amber100,
    danger = MaxPalette.Crimson700,
    dangerText = MaxPalette.Crimson700,
    dangerContainer = MaxPalette.Crimson100,
    onDangerContainer = MaxPalette.Crimson700,
    codeBackground = MaxPalette.Paper100,
    scrim = Color(0x990F172A)
)

/**
 * 4dp-grid spacing scale and layout proportions.
 */
object MaxSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
    val screenHorizontal = 16.dp
    val touchTargetMin = 48.dp
    val readingMaxWidth = 680.dp
}

/**
 * Nested corner radii matching container hierarchy.
 */
object MaxRadii {
    val inner = 6.dp
    val control = 10.dp
    val card = 16.dp
    val sheet = 24.dp
    val pill = 28.dp
}

val LocalMaxColors = staticCompositionLocalOf { DarkMaxColors }
