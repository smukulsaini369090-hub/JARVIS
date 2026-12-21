package com.maxai.jarvis.ui

import android.util.Patterns
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.components.GroupedInsetContainer
import com.maxai.jarvis.ui.components.MaxAiFieldDefaults
import com.maxai.jarvis.ui.components.SignupSecretViewModel
import com.maxai.jarvis.ui.components.rememberSecretViewModel
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MotionSpecs
import com.maxai.jarvis.ui.theme.VisualVibe

internal fun validatePasswordStrength(password: String): String? = when {
    password.length < 8 -> "Password must be at least 8 characters"
    !password.any { it.isDigit() } -> "Must contain at least one digit"
    !password.any { !it.isLetterOrDigit() } -> "Must contain at least one special character"
    else -> null
}

private fun passwordStrengthScore(password: String): Int {
    if (password.isEmpty()) return 0
    var score = 0
    if (password.length >= 8) score++
    if (password.any { it.isDigit() }) score++
    if (password.any { !it.isLetterOrDigit() }) score++
    if (password.length >= 12 && password.any { it.isUpperCase() }) score++
    return score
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
    val secretState = rememberSecretViewModel { SignupSecretViewModel() }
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
        passwordError = validatePasswordStrength(secretState.password)
        confirmPasswordError = when {
            secretState.confirmPassword.isEmpty() -> "Confirm your password"
            secretState.confirmPassword != secretState.password -> "Passwords do not match"
            else -> null
        }

        if (nameError == null && emailError == null && passwordError == null && confirmPasswordError == null) {
            focusManager.clearFocus()
            onSignupSuccess(trimmedName, trimmedEmail, secretState.password)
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
                        MaxPrecisionMark(modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(MaxSpacing.xs))
                        Text(
                            text = "Create Account",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = "Stored encrypted on this device only",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }

                    GroupedInsetContainer {
                        Column(
                            modifier = Modifier.padding(MaxSpacing.xl),
                            verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                        ) {
                            val fieldColors = MaxAiFieldDefaults.outlinedColors(colors)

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

                            OutlinedTextField(
                                value = secretState.password,
                                onValueChange = {
                                    secretState.password = it
                                    passwordError = if (it.isNotEmpty()) validatePasswordStrength(it) else null
                                    if (secretState.confirmPassword.isNotEmpty()) {
                                        confirmPasswordError = if (secretState.confirmPassword != it) "Passwords do not match" else null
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

                            if (secretState.password.isNotEmpty()) {
                                PasswordStrengthMeter(score = passwordStrengthScore(secretState.password))
                            }

                            OutlinedTextField(
                                value = secretState.confirmPassword,
                                onValueChange = {
                                    secretState.confirmPassword = it
                                    confirmPasswordError = if (it.isNotEmpty() && it != secretState.password) {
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
                                Text(
                                    text = errorMessage,
                                    color = colors.dangerText,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Spacer(Modifier.height(MaxSpacing.xs))

                            Button(
                                onClick = { submitSignup() },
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
                                    Text("Sign Up", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                    ) {
                        Text(
                            text = "Already have an account?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        TextButton(
                            onClick = onNavigateToLogin,
                            modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                        ) {
                            Text(
                                "Sign in",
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

@Composable
private fun PasswordStrengthMeter(score: Int) {
    val colors = MaxTheme.colors
    val reducedMotion = MaxTheme.reducedMotion
    val (label, tint) = when {
        score <= 1 -> "Weak — add length, a number, and a symbol" to colors.dangerText
        score == 2 -> "Fair — add a number or symbol" to colors.warningText
        score == 3 -> "Good — meets requirements" to colors.accentText
        else -> "Strong password" to colors.success
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(4) { idx ->
                val active = idx < score
                val barColor by animateColorAsState(
                    targetValue = if (active) tint else colors.borderHairline,
                    animationSpec = MotionSpecs.standardTween(reducedMotion = reducedMotion),
                    label = "pw_bar_$idx"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(barColor)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint
        )
    }
}
