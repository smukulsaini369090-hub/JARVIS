package com.maxai.jarvis.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Tier 1: Primitive palette for MAX AI Spatial v2.0.
 * Harmonizes with SplashScreen (Indigo #6366F1 -> Sky #38BDF8) and JarvisAuthTheme
 * across True OLED, Obsidian Dark, and Porcelain Daylight surfaces.
 */
object MaxPalette {
    // True OLED ramp (anti-smear stepped neutrals on pure black canvas)
    val Oled000 = Color(0xFF000000)
    val Oled100 = Color(0xFF0B0F17)
    val Oled200 = Color(0xFF121822)
    val Oled300 = Color(0xFF1A2230)
    val Oled400 = Color(0xFF242E40)

    // Obsidian Dark ramp
    val Obsidian950 = Color(0xFF07090E)
    val Obsidian900 = Color(0xFF0F141D)
    val Obsidian850 = Color(0xFF161C27)
    val Obsidian800 = Color(0xFF1F2836)
    val Obsidian750 = Color(0xFF2A3548)
    val ObsidianCode = Color(0xFF0A0E16)

    // Porcelain Daylight ramp
    val Paper000 = Color(0xFFFFFFFF)
    val Paper050 = Color(0xFFF8F9FC)
    val Paper100 = Color(0xFFEEF2F7)
    val Paper200 = Color(0xFFE3E9F2)
    val Paper300 = Color(0xFFCBD5E1)
    val PaperCode = Color(0xFFF4F6FA)

    // Ink ramps (WCAG AA/AAA calibrated)
    val Slate50 = Color(0xFFF2F5FA)
    val Slate300 = Color(0xFFA8B3C5)
    val Slate450 = Color(0xFF8E9BB0)
    val Ink900 = Color(0xFF0D1117)
    val Ink700 = Color(0xFF334155)
    val Ink600 = Color(0xFF4B5568)

    // Unified Spatial Indigo Accent (filled CTA >= 5.8:1 with white; dark ink >= 5.7:1)
    val Indigo900 = Color(0xFF1A1C3A)
    val Indigo800 = Color(0xFF312E81)
    val Indigo700 = Color(0xFF4338CA)
    val Indigo600 = Color(0xFF4F46E5)
    val Indigo500 = Color(0xFF6366F1)
    val Indigo400 = Color(0xFF818CF8)
    val Indigo100 = Color(0xFFE0E7FF)

    // Legacy alias compatibility (referenced by preserved SplashScreen.kt)
    val Cobalt800 = Indigo800
    val Cobalt700 = Indigo700
    val Cobalt600 = Indigo600
    val Cobalt400 = Color(0xFF60A5FA)
    val Cobalt900 = Indigo900
    val Cobalt100 = Indigo100

    // Semantic telemetry statuses (zero red alarmism for optional/OFF states)
    val Emerald400 = Color(0xFF34D399)
    val Emerald700 = Color(0xFF047857)
    val Emerald800 = Color(0xFF065F46)
    val Emerald900 = Color(0xFF0D2821)
    val Emerald100 = Color(0xFFD1FAE5)

    val Amber400 = Color(0xFFFBBF24)
    val Amber700 = Color(0xFFB45309)
    val Amber800 = Color(0xFF92400E)
    val Amber900 = Color(0xFF2E210A)
    val Amber100 = Color(0xFFFEF3C7)

    val Crimson400 = Color(0xFFF87171)
    val Crimson700 = Color(0xFFB91C1C)
    val Crimson900 = Color(0xFF321218)
    val Crimson100 = Color(0xFFFEE2E2)

    // Code syntax highlighting primitives
    val SyntaxDarkKeyword = Color(0xFFA5B4FC)
    val SyntaxDarkString = Color(0xFF6EE7B7)
    val SyntaxDarkNumber = Color(0xFFFCD34D)
    val SyntaxDarkType = Color(0xFF7DD3FC)
    val SyntaxLightType = Color(0xFF0369A1)

    // Moment-only aurora palette (voice orb, perimeter edge glow, waveform)
    val AuroraCyan = Color(0xFF22D3EE)
    val AuroraSky = Color(0xFF38BDF8)
    val AuroraBlue = Color(0xFF3B82F6)
    val AuroraIndigo = Color(0xFF6366F1)
    val AuroraCoral = Color(0xFFF43F5E)

    // Scrims
    val ScrimDark = Color(0xCC020408)
    val ScrimLight = Color(0x8C0D1117)
}

/**
 * Tier 2: Semantic UI tokens exposed via MaxTheme.colors.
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
    val onSuccessContainer: Color,
    val warning: Color,
    val warningText: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerText: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val codeBackground: Color,
    val codeKeyword: Color,
    val codeString: Color,
    val codeComment: Color,
    val codeNumber: Color,
    val codeType: Color,
    val scrim: Color,
    val surfaceHighest: Color = MaxPalette.Obsidian750,
    val glassFillTop: Color = Color.Transparent,
    val glassFillBottom: Color = Color.Transparent,
    val glassRimTop: Color = borderStrong,
    val glassRimBottom: Color = borderHairline,
    val dividerInset: Color = borderHairline,
    val isOled: Boolean = false,
    val accentSecondary: Color = MaxPalette.AuroraSky
)

val DarkMaxColors = MaxColors(
    isDark = true,
    isOled = false,
    background = MaxPalette.Obsidian950,
    surface = MaxPalette.Obsidian900,
    surfaceRaised = MaxPalette.Obsidian850,
    surfaceElevated = MaxPalette.Obsidian800,
    surfaceHighest = MaxPalette.Obsidian750,
    textPrimary = MaxPalette.Slate50,
    textSecondary = MaxPalette.Slate300,
    textMuted = MaxPalette.Slate450,
    accent = MaxPalette.Indigo600,
    onAccent = MaxPalette.Paper000,
    accentText = MaxPalette.Indigo400,
    accentSubtle = MaxPalette.Indigo900,
    onAccentSubtle = MaxPalette.Indigo100,
    accentSecondary = MaxPalette.AuroraSky,
    borderHairline = MaxPalette.Slate50.copy(alpha = 0.08f),
    borderStrong = MaxPalette.Slate50.copy(alpha = 0.16f),
    success = MaxPalette.Emerald400,
    onSuccess = MaxPalette.Obsidian950,
    successContainer = MaxPalette.Emerald900,
    onSuccessContainer = MaxPalette.Emerald100,
    warning = MaxPalette.Amber400,
    warningText = MaxPalette.Amber400,
    warningContainer = MaxPalette.Amber900,
    onWarningContainer = MaxPalette.Amber100,
    danger = MaxPalette.Crimson700,
    onDanger = MaxPalette.Paper000,
    dangerText = MaxPalette.Crimson400,
    dangerContainer = MaxPalette.Crimson900,
    onDangerContainer = MaxPalette.Crimson100,
    codeBackground = MaxPalette.ObsidianCode,
    codeKeyword = MaxPalette.SyntaxDarkKeyword,
    codeString = MaxPalette.SyntaxDarkString,
    codeComment = MaxPalette.Slate450,
    codeNumber = MaxPalette.SyntaxDarkNumber,
    codeType = MaxPalette.SyntaxDarkType,
    scrim = MaxPalette.ScrimDark,
    glassFillTop = MaxPalette.Obsidian800.copy(alpha = 0.84f),
    glassFillBottom = MaxPalette.Obsidian900.copy(alpha = 0.92f),
    glassRimTop = MaxPalette.Slate50.copy(alpha = 0.22f),
    glassRimBottom = MaxPalette.Slate50.copy(alpha = 0.05f),
    dividerInset = MaxPalette.Slate50.copy(alpha = 0.07f)
)

val OledMaxColors = DarkMaxColors.copy(
    isOled = true,
    background = MaxPalette.Oled000,
    surface = MaxPalette.Oled100,
    surfaceRaised = MaxPalette.Oled200,
    surfaceElevated = MaxPalette.Oled300,
    surfaceHighest = MaxPalette.Oled400,
    codeBackground = MaxPalette.Oled100,
    borderHairline = MaxPalette.Slate50.copy(alpha = 0.10f),
    borderStrong = MaxPalette.Slate50.copy(alpha = 0.19f),
    glassFillTop = MaxPalette.Oled200.copy(alpha = 0.86f),
    glassFillBottom = MaxPalette.Oled100.copy(alpha = 0.94f),
    glassRimTop = MaxPalette.Slate50.copy(alpha = 0.24f),
    glassRimBottom = MaxPalette.Slate50.copy(alpha = 0.06f),
    dividerInset = MaxPalette.Slate50.copy(alpha = 0.09f)
)

val LightMaxColors = MaxColors(
    isDark = false,
    isOled = false,
    background = MaxPalette.Paper050,
    surface = MaxPalette.Paper000,
    surfaceRaised = MaxPalette.Paper000,
    surfaceElevated = MaxPalette.Paper100,
    surfaceHighest = MaxPalette.Paper200,
    textPrimary = MaxPalette.Ink900,
    textSecondary = MaxPalette.Ink700,
    textMuted = MaxPalette.Ink600,
    accent = MaxPalette.Indigo600,
    onAccent = MaxPalette.Paper000,
    accentText = MaxPalette.Indigo700,
    accentSubtle = MaxPalette.Indigo100,
    onAccentSubtle = MaxPalette.Indigo800,
    accentSecondary = MaxPalette.Indigo500,
    borderHairline = MaxPalette.Ink900.copy(alpha = 0.08f),
    borderStrong = MaxPalette.Ink900.copy(alpha = 0.16f),
    success = MaxPalette.Emerald700,
    onSuccess = MaxPalette.Paper000,
    successContainer = MaxPalette.Emerald100,
    onSuccessContainer = MaxPalette.Emerald800,
    warning = MaxPalette.Amber700,
    warningText = MaxPalette.Amber800,
    warningContainer = MaxPalette.Amber100,
    onWarningContainer = MaxPalette.Amber800,
    danger = MaxPalette.Crimson700,
    onDanger = MaxPalette.Paper000,
    dangerText = MaxPalette.Crimson700,
    dangerContainer = MaxPalette.Crimson100,
    onDangerContainer = MaxPalette.Crimson700,
    codeBackground = MaxPalette.PaperCode,
    codeKeyword = MaxPalette.Indigo700,
    codeString = MaxPalette.Emerald700,
    codeComment = MaxPalette.Ink600,
    codeNumber = MaxPalette.Amber800,
    codeType = MaxPalette.SyntaxLightType,
    scrim = MaxPalette.ScrimLight,
    glassFillTop = MaxPalette.Paper000.copy(alpha = 0.88f),
    glassFillBottom = MaxPalette.Paper050.copy(alpha = 0.94f),
    glassRimTop = MaxPalette.Paper000.copy(alpha = 0.96f),
    glassRimBottom = MaxPalette.Ink900.copy(alpha = 0.10f),
    dividerInset = MaxPalette.Ink900.copy(alpha = 0.07f)
)

/**
 * 4dp-grid spacing tokens and spatial layout proportions.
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
 * Concentric corner radii ladder (`R_outer = R_inner + P_pad + B_outer`).
 */
object MaxRadii {
    val micro = 4.dp
    val inner = 6.dp
    val iconWell = 10.dp
    val control = 12.dp
    val card = 18.dp
    val group = 20.dp
    val bento = 22.dp
    val sheet = 26.dp
    val composer = 26.dp
    val pill = 28.dp

    fun concentricInner(outer: Dp, padding: Dp, border: Dp = 0.dp): Dp {
        return maxOf(inner, outer - padding - border)
    }
}

val LocalMaxColors = staticCompositionLocalOf { DarkMaxColors }
