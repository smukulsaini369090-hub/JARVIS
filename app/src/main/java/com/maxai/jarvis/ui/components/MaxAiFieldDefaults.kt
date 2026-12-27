package com.maxai.jarvis.ui.components

import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import com.maxai.jarvis.ui.studio.rememberStudioTokens
import com.maxai.jarvis.ui.theme.MaxColors
import com.maxai.jarvis.ui.theme.MaxTheme

/**
 * Unified Studio DNA OutlinedTextField styling across every screen and form.
 */
object MaxAiFieldDefaults {
    @Composable
    fun outlinedColors(colors: MaxColors = MaxTheme.colors): TextFieldColors {
        val s = rememberStudioTokens()
        return OutlinedTextFieldDefaults.colors(
            focusedBorderColor = s.accentEnd,
            unfocusedBorderColor = s.borderSubtle,
            errorBorderColor = colors.dangerText,
            focusedTextColor = s.textPrimary,
            unfocusedTextColor = s.textPrimary,
            focusedLabelColor = s.accentEnd,
            unfocusedLabelColor = s.textSecondary,
            errorLabelColor = colors.dangerText,
            focusedPlaceholderColor = s.textMuted,
            unfocusedPlaceholderColor = s.textMuted,
            focusedLeadingIconColor = s.accentEnd,
            unfocusedLeadingIconColor = s.textMuted,
            focusedTrailingIconColor = s.textSecondary,
            unfocusedTrailingIconColor = s.textMuted,
            cursorColor = s.accentEnd,
            errorCursorColor = colors.dangerText,
            focusedContainerColor = s.wellFocused,
            unfocusedContainerColor = s.well
        )
    }
}
