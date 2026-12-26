package com.maxai.jarvis.ui.components

import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import com.maxai.jarvis.ui.theme.MaxColors
import com.maxai.jarvis.ui.theme.MaxTheme

/**
 * Unified OutlinedTextField styling for Spatial v2.0 across setup, chat, and settings forms.
 */
object MaxAiFieldDefaults {
    @Composable
    fun outlinedColors(colors: MaxColors = MaxTheme.colors): TextFieldColors {
        val container = if (colors.isDark) colors.surface else colors.surface
        return OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.borderStrong,
            errorBorderColor = colors.dangerText,
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary,
            focusedLabelColor = colors.accentText,
            unfocusedLabelColor = colors.textSecondary,
            errorLabelColor = colors.dangerText,
            focusedPlaceholderColor = colors.textMuted,
            unfocusedPlaceholderColor = colors.textMuted,
            focusedLeadingIconColor = colors.accentText,
            unfocusedLeadingIconColor = colors.textMuted,
            focusedTrailingIconColor = colors.textSecondary,
            unfocusedTrailingIconColor = colors.textMuted,
            cursorColor = colors.accentText,
            errorCursorColor = colors.dangerText,
            focusedContainerColor = container,
            unfocusedContainerColor = container
        )
    }
}
