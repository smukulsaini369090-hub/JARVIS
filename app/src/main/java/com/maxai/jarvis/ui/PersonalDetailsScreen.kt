package com.maxai.jarvis.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxai.jarvis.ui.components.MaxAiFieldDefaults
import com.maxai.jarvis.ui.design.MaxPrimaryButton
import com.maxai.jarvis.ui.design.MaxTopBar
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.spatialCard
import com.maxai.jarvis.util.PreferenceManager
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private val SIMPLE_EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

internal fun validatePersonalDetails(name: String, email: String): Pair<String?, String?> {
    val nameErr = if (name.trim().isEmpty()) "Name is required." else null
    val e = email.trim()
    val emailErr = if (e.isNotEmpty() && !SIMPLE_EMAIL_REGEX.matches(e)) {
        "Enter a valid email address."
    } else {
        null
    }
    return nameErr to emailErr
}

@Composable
fun PersonalDetailsScreen(
    onBack: () -> Unit,
    preferenceManager: PreferenceManager
) {
    val coroutineScope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val colors = MaxTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }

    val loadedProfileFlow = remember(preferenceManager) {
        combine(
            preferenceManager.userName,
            preferenceManager.userEmail,
            preferenceManager.userAddress
        ) { n, e, a -> Triple(n.orEmpty(), e.orEmpty(), a.orEmpty()) }
    }
    val loadedProfile by loadedProfileFlow.collectAsStateWithLifecycle(initialValue = null)

    var initialized by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var emailError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(loadedProfile) {
        val loaded = loadedProfile
        if (!initialized && loaded != null) {
            name = loaded.first
            email = loaded.second
            address = loaded.third
            initialized = true
        }
    }

    fun submit() {
        val (nErr, eErr) = validatePersonalDetails(name, email)
        nameError = nErr
        emailError = eErr
        if (nErr == null && eErr == null) {
            keyboard?.hide()
            coroutineScope.launch {
                preferenceManager.updatePersonalDetails(name.trim(), email.trim(), address.trim())
                snackbarHostState.showSnackbar("Personal details saved")
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        VisualVibe.LiquidBackground()
        Column(modifier = Modifier.fillMaxSize()) {
            MaxTopBar(title = "Personal Details", subtitle = "Stored locally on device", onBack = onBack)
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(
                    modifier = Modifier
                        .widthIn(max = MaxSpacing.readingMaxWidth)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .spatialCard(shape = RoundedCornerShape(MaxRadii.group))
                            .padding(MaxSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                    ) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it; nameError = null },
                            label = { Text("Full Name") },
                            leadingIcon = { Icon(Icons.Rounded.Person, null) },
                            isError = nameError != null,
                            supportingText = nameError?.let { { Text(it) } },
                            singleLine = true,
                            colors = MaxAiFieldDefaults.outlinedColors(colors),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it; emailError = null },
                            label = { Text("Email Address") },
                            leadingIcon = { Icon(Icons.Rounded.Email, null) },
                            isError = emailError != null,
                            supportingText = emailError?.let { { Text(it) } },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            colors = MaxAiFieldDefaults.outlinedColors(colors),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text("Location / Home Address (Optional)") },
                            leadingIcon = { Icon(Icons.Rounded.Home, null) },
                            minLines = 2,
                            maxLines = 4,
                            colors = MaxAiFieldDefaults.outlinedColors(colors),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Text(
                        text = "Used purely for personalized local prompts and navigation commands.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                        modifier = Modifier.padding(horizontal = MaxSpacing.xs)
                    )

                    MaxPrimaryButton(
                        text = "Save Changes",
                        icon = Icons.Rounded.Save,
                        onClick = ::submit,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(MaxSpacing.lg))
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(MaxSpacing.lg)
        )
    }
}
