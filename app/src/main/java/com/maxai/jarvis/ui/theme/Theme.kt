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
    primary = MaxPalette.Cobalt600,
    onPrimary = MaxPalette.Paper000,
    primaryContainer = MaxPalette.Cobalt900,
    onPrimaryContainer = MaxPalette.Cobalt100,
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

private val LightColorScheme = lightColorScheme(
    primary = MaxPalette.Cobalt600,
    onPrimary = MaxPalette.Paper000,
    primaryContainer = MaxPalette.Cobalt100,
    onPrimaryContainer = MaxPalette.Cobalt800,
    secondary = MaxPalette.Ink600,
    onSecondary = MaxPalette.Paper000,
    secondaryContainer = MaxPalette.Paper200,
    onSecondaryContainer = MaxPalette.Ink900,
    tertiary = MaxPalette.Emerald700,
    onTertiary = MaxPalette.Paper000,
    tertiaryContainer = MaxPalette.Emerald100,
    onTertiaryContainer = MaxPalette.Emerald700,
    background = MaxPalette.Paper000,
    onBackground = MaxPalette.Ink900,
    surface = MaxPalette.Paper050,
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
    SYSTEM("SYSTEM", "Match system"),
    DARK("DARK", "OLED dark"),
    LIGHT("LIGHT", "Daylight");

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
        MaxThemeMode.DARK -> true
        MaxThemeMode.LIGHT -> false
    },
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val baseMaxColors = if (darkTheme) DarkMaxColors else LightMaxColors

    val colorScheme = remember(context, dynamicColor, darkTheme) {
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            darkTheme -> DarkColorScheme
            else -> LightColorScheme
        }
    }

    val resolvedMaxColors = remember(colorScheme, baseMaxColors, dynamicColor) {
        if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            baseMaxColors.copy(
                background = colorScheme.background,
                surface = colorScheme.surface,
                surfaceRaised = colorScheme.surfaceContainer,
                surfaceElevated = colorScheme.surfaceContainerHigh,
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
