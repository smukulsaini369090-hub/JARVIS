package com.maxai.jarvis.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.components.GroupedInsetContainer
import com.maxai.jarvis.ui.components.LoginSecretViewModel
import com.maxai.jarvis.ui.components.MaxAiFieldDefaults
import com.maxai.jarvis.ui.components.rememberSecretViewModel
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.util.ActivityUtils
import com.maxai.jarvis.util.BiometricAuthManager

@Composable
fun LoginScreen(
    isLoading: Boolean = false,
    errorMessage: String? = null,
    initialEmail: String = "",
    onLoginSuccess: (String, String) -> Unit,
    onNavigateToSignup: () -> Unit
) {
    val colors = MaxTheme.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    var email by rememberSaveable { mutableStateOf(initialEmail) }
    val secretState = rememberSecretViewModel { LoginSecretViewModel() }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(initialEmail) {
        if (email.isBlank() && initialEmail.isNotBlank()) {
            email = initialEmail
        }
    }

    val displayError = errorMessage ?: errorText

    fun submitLogin() {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isNotBlank() && secretState.password.isNotBlank()) {
            focusManager.clearFocus()
            onLoginSuccess(trimmedEmail, secretState.password)
        } else {
            errorText = "Enter both your email and password."
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("login_screen"),
        containerColor = Color.Transparent
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            VisualVibe.LiquidBackground()

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .displayCutoutPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.xxl),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(MaxSpacing.lg)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                    ) {
                        MaxPrecisionMark(modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(MaxSpacing.xs))
                        Text(
                            text = "Welcome back",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = "Unlock your encrypted local MAX AI workspace",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }

                    GroupedInsetContainer {
                        Column(
                            modifier = Modifier.padding(MaxSpacing.xl),
                            verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val activity = ActivityUtils.findActivity(context)
                                    if (activity != null && BiometricAuthManager.isBiometricAvailable(activity)) {
                                        BiometricAuthManager.showBiometricPrompt(
                                            activity = activity,
                                            onSuccess = {
                                                onLoginSuccess("BIOMETRIC_AUTH", "SUCCESS")
                                            },
                                            onError = { errorText = it }
                                        )
                                    } else {
                                        errorText = "Biometric unlock isn't available on this device."
                                    }
                                },
                                enabled = !isLoading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 50.dp),
                                shape = RoundedCornerShape(MaxRadii.control),
                                border = BorderStroke(1.dp, colors.accentText.copy(alpha = 0.4f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = colors.accentSubtle.copy(alpha = 0.55f),
                                    contentColor = colors.onAccentSubtle
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Fingerprint,
                                    contentDescription = null,
                                    tint = colors.accentText
                                )
                                Spacer(Modifier.width(MaxSpacing.sm))
                                Text(
                                    "Unlock with Biometrics",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textPrimary
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                            ) {
                                HorizontalDivider(modifier = Modifier.weight(1f), color = colors.dividerInset)
                                Text(
                                    text = "or password",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                                HorizontalDivider(modifier = Modifier.weight(1f), color = colors.dividerInset)
                            }

                            val fieldColors = MaxAiFieldDefaults.outlinedColors(colors)

                            OutlinedTextField(
                                value = email,
                                onValueChange = {
                                    email = it
                                    errorText = null
                                },
                                label = { Text("Email address") },
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                ),
                                singleLine = true,
                                shape = RoundedCornerShape(MaxRadii.control),
                                colors = fieldColors
                            )

                            OutlinedTextField(
                                value = secretState.password,
                                onValueChange = {
                                    secretState.password = it
                                    errorText = null
                                },
                                label = { Text("Password") },
                                modifier = Modifier.fillMaxWidth(),
                                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(
                                        onClick = { passwordVisible = !passwordVisible },
                                        modifier = Modifier.defaultMinSize(
                                            minWidth = MaxSpacing.touchTargetMin,
                                            minHeight = MaxSpacing.touchTargetMin
                                        )
                                    ) {
                                        Icon(
                                            imageVector = if (passwordVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                            contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                            tint = colors.textSecondary
                                        )
                                    }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { submitLogin() }
                                ),
                                singleLine = true,
                                shape = RoundedCornerShape(MaxRadii.control),
                                colors = fieldColors
                            )

                            if (displayError != null) {
                                Text(
                                    text = displayError,
                                    color = colors.dangerText,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Spacer(Modifier.height(MaxSpacing.xs))

                            Button(
                                onClick = { submitLogin() },
                                enabled = !isLoading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 50.dp),
                                shape = RoundedCornerShape(MaxRadii.control),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent
                                )
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = colors.onAccent,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text("Sign in", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                    ) {
                        Text(
                            text = "New to MAX AI?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        TextButton(
                            onClick = onNavigateToSignup,
                            modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                        ) {
                            Text(
                                "Create local profile",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.accentText
                            )
                        }
                    }
                }
            }
        }
    }
}
