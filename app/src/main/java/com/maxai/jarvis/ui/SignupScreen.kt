package com.maxai.jarvis.ui

import androidx.compose.runtime.Composable
import com.maxai.jarvis.ui.auth.AuthStep
import com.maxai.jarvis.ui.auth.JarvisAuthScreen

internal fun validatePasswordStrength(password: String): String? = when {
    password.length < 8 -> "Password must be at least 8 characters"
    !password.any { it.isDigit() } -> "Must contain at least one digit"
    !password.any { !it.isLetterOrDigit() } -> "Must contain at least one special character"
    else -> null
}

@Composable
fun SignupScreen(
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onSignupSuccess: (String, String, String) -> Unit,
    onNavigateToLogin: () -> Unit
) {
    JarvisAuthScreen(
        initialStep = AuthStep.SIGN_UP,
        isLoading = isLoading,
        errorMessage = errorMessage,
        onSignUpSubmit = onSignupSuccess,
        onStepChanged = { next ->
            if (next == AuthStep.SIGN_IN) {
                onNavigateToLogin()
            }
        }
    )
}
