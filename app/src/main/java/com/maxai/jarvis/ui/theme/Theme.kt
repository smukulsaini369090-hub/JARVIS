package com.maxai.jarvis.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = MaxPalette.Indigo600,
    onPrimary = MaxPalette.Paper000,
    primaryContainer = MaxPalette.Indigo900,
    onPrimaryContainer = MaxPalette.Indigo100,
    secondary = MaxPalette.Slate300,
    onSecondary = MaxPalette.Obsidian950,
    secondaryContainer = MaxPalette.Obsidian800,
    onSecondaryContainer = MaxPalette.Slate50,
    tertiary = MaxPalette.Emerald400,
    onTertiary = MaxPalette.Obsidian950,
    tertiaryContainer = MaxPalette.Emerald900,
    onTertiaryContainer = MaxPalette.Emerald100,
    background = MaxPalette.Obsidian950,
    onBackground = MaxPalette.Slate50,
    surface = MaxPalette.Obsidian900,
    onSurface = MaxPalette.Slate50,
    surfaceVariant = MaxPalette.Obsidian850,
    onSurfaceVariant = MaxPalette.Slate300,
    outline = MaxPalette.Slate50.copy(alpha = 0.18f),
    outlineVariant = MaxPalette.Slate50.copy(alpha = 0.08f),
    error = MaxPalette.Crimson400,
    onError = MaxPalette.Obsidian950,
    errorContainer = MaxPalette.Crimson900,
    onErrorContainer = MaxPalette.Crimson100,
    surfaceContainerLowest = MaxPalette.Obsidian950,
    surfaceContainerLow = MaxPalette.Obsidian900,
    surfaceContainer = MaxPalette.Obsidian850,
    surfaceContainerHigh = MaxPalette.Obsidian800,
    surfaceContainerHighest = MaxPalette.Obsidian750
)

private val OledColorScheme = DarkColorScheme.copy(
    background = MaxPalette.Oled000,
    surface = MaxPalette.Oled100,
    surfaceVariant = MaxPalette.Oled200,
    surfaceContainerLowest = MaxPalette.Oled000,
    surfaceContainerLow = MaxPalette.Oled100,
    surfaceContainer = MaxPalette.Oled200,
    surfaceContainerHigh = MaxPalette.Oled300,
    surfaceContainerHighest = MaxPalette.Oled400
)

private val LightColorScheme = lightColorScheme(
    primary = MaxPalette.Indigo600,
    onPrimary = MaxPalette.Paper000,
    primaryContainer = MaxPalette.Indigo100,
    onPrimaryContainer = MaxPalette.Indigo800,
    secondary = MaxPalette.Ink600,
    onSecondary = MaxPalette.Paper000,
    secondaryContainer = MaxPalette.Paper200,
    onSecondaryContainer = MaxPalette.Ink900,
    tertiary = MaxPalette.Emerald700,
    onTertiary = MaxPalette.Paper000,
    tertiaryContainer = MaxPalette.Emerald100,
    onTertiaryContainer = MaxPalette.Emerald800,
    background = MaxPalette.Paper050,
    onBackground = MaxPalette.Ink900,
    surface = MaxPalette.Paper000,
    onSurface = MaxPalette.Ink900,
    surfaceVariant = MaxPalette.Paper100,
    onSurfaceVariant = MaxPalette.Ink700,
    outline = MaxPalette.Ink900.copy(alpha = 0.18f),
    outlineVariant = MaxPalette.Ink900.copy(alpha = 0.08f),
    error = MaxPalette.Crimson700,
    onError = MaxPalette.Paper000,
    errorContainer = MaxPalette.Crimson100,
    onErrorContainer = MaxPalette.Crimson700,
    surfaceContainerLowest = MaxPalette.Paper000,
    surfaceContainerLow = MaxPalette.Paper050,
    surfaceContainer = MaxPalette.Paper100,
    surfaceContainerHigh = MaxPalette.Paper200,
    surfaceContainerHighest = MaxPalette.Paper300
)

object MaxTheme {
    val colors: MaxColors
        @Composable
        @ReadOnlyComposable
        get() = LocalMaxColors.current

    val reducedMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReducedMotion.current
}

enum class MaxThemeMode(val storageValue: String, val label: String) {
    SYSTEM("SYSTEM", "System"),
    DARK("DARK", "Obsidian"),
    LIGHT("LIGHT", "Daylight"),
    OLED("OLED", "True OLED");

    companion object {
        fun fromStorage(raw: String?): MaxThemeMode {
            return entries.firstOrNull { it.storageValue.equals(raw, ignoreCase = true) } ?: SYSTEM
        }
    }
}

@Composable
fun MAXAITheme(
    themeMode: MaxThemeMode = MaxThemeMode.SYSTEM,
    darkTheme: Boolean = when (themeMode) {
        MaxThemeMode.SYSTEM -> isSystemInDarkTheme()
        MaxThemeMode.OLED -> true
        MaxThemeMode.DARK -> true
        MaxThemeMode.LIGHT -> false
    },
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val isOled = themeMode == MaxThemeMode.OLED && darkTheme
    val baseMaxColors = when {
        isOled -> OledMaxColors
        darkTheme -> DarkMaxColors
        else -> LightMaxColors
    }

    val colorScheme = remember(context, dynamicColor, darkTheme, isOled) {
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val dynamic = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                if (isOled) dynamic.copy(background = MaxPalette.Oled000, surfaceContainerLowest = MaxPalette.Oled000) else dynamic
            }
            isOled -> OledColorScheme
            darkTheme -> DarkColorScheme
            else -> LightColorScheme
        }
    }

    val resolvedMaxColors = remember(colorScheme, baseMaxColors, dynamicColor, isOled) {
        if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            baseMaxColors.copy(
                background = if (isOled) MaxPalette.Oled000 else colorScheme.background,
                surface = colorScheme.surface,
                surfaceRaised = colorScheme.surfaceContainer,
                surfaceElevated = colorScheme.surfaceContainerHigh,
                surfaceHighest = colorScheme.surfaceContainerHighest,
                textPrimary = colorScheme.onSurface,
                textSecondary = colorScheme.onSurfaceVariant,
                accent = colorScheme.primary,
                onAccent = colorScheme.onPrimary,
                accentText = colorScheme.primary,
                accentSubtle = colorScheme.primaryContainer,
                onAccentSubtle = colorScheme.onPrimaryContainer,
                borderHairline = colorScheme.outlineVariant,
                borderStrong = colorScheme.outline
            )
        } else {
            baseMaxColors
        }
    }

    val reducedMotion = rememberReducedMotion()
    val view = LocalView.current
    if (!view.isInEditMode) {
        LaunchedEffect(view, darkTheme) {
            val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(
        LocalMaxColors provides resolvedMaxColors,
        LocalReducedMotion provides reducedMotion
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = Shapes,
            content = content
        )
    }
}
