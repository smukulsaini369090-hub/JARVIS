package com.maxai.jarvis.ui

import android.util.Patterns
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.adaptiveGlass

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
    val colors = MaxTheme.colors
    val focusManager = LocalFocusManager.current

    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    var nameError by rememberSaveable { mutableStateOf<String?>(null) }
    var emailError by rememberSaveable { mutableStateOf<String?>(null) }
    var passwordError by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmPasswordError by rememberSaveable { mutableStateOf<String?>(null) }

    fun submitSignup() {
        val trimmedName = name.trim()
        val trimmedEmail = email.trim()

        nameError = if (trimmedName.isBlank()) "Enter your name" else null
        emailError = when {
            trimmedEmail.isBlank() -> "Enter an email address"
            !Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches() -> "Invalid email"
            else -> null
        }
        passwordError = validatePasswordStrength(password)
        confirmPasswordError = when {
            confirmPassword.isEmpty() -> "Confirm your password"
            confirmPassword != password -> "Passwords do not match"
            else -> null
        }

        if (nameError == null && emailError == null && passwordError == null && confirmPasswordError == null) {
            focusManager.clearFocus()
            onSignupSuccess(trimmedName, trimmedEmail, password)
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("signup_screen"),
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
                    .padding(horizontal = MaxSpacing.xxl, vertical = MaxSpacing.xxl),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .widthIn(max = MaxSpacing.readingMaxWidth)
                        .fillMaxWidth()
                        .adaptiveGlass(RoundedCornerShape(MaxRadii.card)),
                    shape = RoundedCornerShape(MaxRadii.card),
                    color = Color.Transparent
                ) {
                    Column(
                        modifier = Modifier.padding(MaxSpacing.xxl),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Create Account",
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(MaxSpacing.xs))
                        Text(
                            text = "Create your encrypted local MAX AI profile",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )

                        Spacer(modifier = Modifier.height(MaxSpacing.xxl))

                        val fieldColors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.borderStrong,
                            errorBorderColor = colors.dangerText,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedLabelColor = colors.accentText,
                            unfocusedLabelColor = colors.textSecondary,
                            cursorColor = colors.accentText
                        )

                        OutlinedTextField(
                            value = name,
                            onValueChange = {
                                name = it
                                nameError = null
                            },
                            label = { Text("Full Name") },
                            modifier = Modifier.fillMaxWidth(),
                            isError = nameError != null,
                            supportingText = nameError?.let { msg -> { Text(msg, color = colors.dangerText) } },
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            ),
                            singleLine = true,
                            shape = RoundedCornerShape(MaxRadii.control),
                            colors = fieldColors
                        )

                        Spacer(modifier = Modifier.height(MaxSpacing.md))

                        OutlinedTextField(
                            value = email,
                            onValueChange = {
                                email = it
                                emailError = if (it.isNotEmpty() && !Patterns.EMAIL_ADDRESS.matcher(it.trim()).matches()) {
                                    "Invalid email"
                                } else {
                                    null
                                }
                            },
                            label = { Text("Email Address") },
                            modifier = Modifier.fillMaxWidth(),
                            isError = emailError != null,
                            supportingText = emailError?.let { msg -> { Text(msg, color = colors.dangerText) } },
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

                        Spacer(modifier = Modifier.height(MaxSpacing.md))

                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                passwordError = if (it.isNotEmpty()) validatePasswordStrength(it) else null
                                if (confirmPassword.isNotEmpty()) {
                                    confirmPasswordError = if (confirmPassword != it) "Passwords do not match" else null
                                }
                            },
                            label = { Text("Password") },
                            modifier = Modifier.fillMaxWidth(),
                            isError = passwordError != null,
                            supportingText = passwordError?.let { msg -> { Text(msg, color = colors.dangerText) } },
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
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            ),
                            singleLine = true,
                            shape = RoundedCornerShape(MaxRadii.control),
                            colors = fieldColors
                        )

                        Spacer(modifier = Modifier.height(MaxSpacing.md))

                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = {
                                confirmPassword = it
                                confirmPasswordError = if (it.isNotEmpty() && it != password) {
                                    "Passwords do not match"
                                } else {
                                    null
                                }
                            },
                            label = { Text("Confirm Password") },
                            modifier = Modifier.fillMaxWidth(),
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            isError = confirmPasswordError != null,
                            supportingText = confirmPasswordError?.let { msg -> { Text(msg, color = colors.dangerText) } },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { submitSignup() }
                            ),
                            singleLine = true,
                            shape = RoundedCornerShape(MaxRadii.control),
                            colors = fieldColors
                        )

                        if (errorMessage != null) {
                            Spacer(modifier = Modifier.height(MaxSpacing.sm))
                            Text(
                                text = errorMessage,
                                color = colors.dangerText,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Spacer(modifier = Modifier.height(MaxSpacing.xxl))

                        Button(
                            onClick = { submitSignup() },
                            enabled = !isLoading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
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
                                Text("Sign Up", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        Spacer(modifier = Modifier.height(MaxSpacing.xl))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                        ) {
                            Text(
                                text = "Already have an account?",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                            FilledTonalButton(
                                onClick = onNavigateToLogin,
                                modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                shape = RoundedCornerShape(MaxRadii.control),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colors.accentSubtle,
                                    contentColor = colors.onAccentSubtle
                                )
                            ) {
                                Text("Log In", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}
