package com.maxai.jarvis.ui

import androidx.compose.runtime.Composable
import com.maxai.jarvis.ui.auth.AuthStep
import com.maxai.jarvis.ui.auth.JarvisAuthScreen

@Composable
fun LoginScreen(
    isLoading: Boolean = false,
    errorMessage: String? = null,
    initialEmail: String = "",
    onLoginSuccess: (String, String) -> Unit,
    onNavigateToSignup: () -> Unit
) {
    JarvisAuthScreen(
        initialStep = AuthStep.SIGN_IN,
        isLoading = isLoading,
        errorMessage = errorMessage,
        initialEmail = initialEmail,
        onSignInSubmit = onLoginSuccess,
        onBiometricSuccess = { onLoginSuccess("BIOMETRIC_AUTH", "SUCCESS") },
        onStepChanged = { next ->
            if (next == AuthStep.SIGN_UP) {
                onNavigateToSignup()
            }
        }
    )
}
