package com.maxai.jarvis.ui.components

import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import com.maxai.jarvis.ui.theme.MaxColors
import com.maxai.jarvis.ui.theme.MaxTheme

/**
 * Shared OutlinedTextField styling across authentication, setup, chat, and settings flows.
 */
object MaxAiFieldDefaults {
    @Composable
    fun outlinedColors(colors: MaxColors = MaxTheme.colors): TextFieldColors {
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
            focusedContainerColor = if (colors.isDark) colors.surface else colors.background,
            unfocusedContainerColor = if (colors.isDark) colors.surface else colors.background
        )
    }
}
