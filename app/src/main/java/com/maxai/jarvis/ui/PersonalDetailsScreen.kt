package com.maxai.jarvis.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.components.GroupedInsetContainer
import com.maxai.jarvis.ui.components.MaxAiFieldDefaults
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.util.PreferenceManager
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

internal fun validatePersonalDetails(name: String, email: String): Pair<String?, String?> {
    val nameErr = if (name.isBlank()) "Enter your name so MAX AI knows how to address you." else null
    val emailTrimmed = email.trim()
    val emailErr = if (emailTrimmed.isNotEmpty() && !EMAIL_REGEX.matches(emailTrimmed)) {
        "Enter a valid email address or leave blank."
    } else null
    return nameErr to emailErr
}

@OptIn(ExperimentalMaterial3Api::class)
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
        ) { n, e, a ->
            Triple(n.orEmpty(), e.orEmpty(), a.orEmpty())
        }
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

    fun submitPersonalDetails() {
        val (nErr, eErr) = validatePersonalDetails(name, email)
        nameError = nErr
        emailError = eErr
        if (nErr == null && eErr == null) {
            keyboard?.hide()
            coroutineScope.launch {
                preferenceManager.updatePersonalDetails(
                    name = name.trim(),
                    email = email.trim(),
                    address = address.trim()
                )
                snackbarHostState.showSnackbar("Personal details saved")
            }
        }
    }

    var showDiscardDialog by remember { mutableStateOf(false) }
    val hasUnsavedChanges = initialized && loadedProfile != null && (
        name != loadedProfile!!.first ||
            email != loadedProfile!!.second ||
            address != loadedProfile!!.third
        )

    fun attemptBack() {
        if (hasUnsavedChanges) showDiscardDialog = true else onBack()
    }

    BackHandler(enabled = hasUnsavedChanges) {
        showDiscardDialog = true
    }

    val fieldColors = MaxAiFieldDefaults.outlinedColors()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Personal Details",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = { attemptBack() },
                        modifier = Modifier.size(MaxSpacing.touchTargetMin)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Navigate back",
                            tint = colors.textPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = colors.textPrimary
                )
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            VisualVibe.LiquidBackground()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                GroupedInsetContainer(
                    modifier = Modifier
                        .widthIn(max = MaxSpacing.readingMaxWidth)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(MaxSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                    ) {
                        Text(
                            text = "Assistant Profile Context",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Stored encrypted on-device so MAX AI can personalize greetings, navigation home shortcuts, and email drafts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )

                        OutlinedTextField(
                            value = name,
                            onValueChange = {
                                name = it
                                nameError = null
                            },
                            label = { Text("Full Name") },
                            singleLine = true,
                            isError = nameError != null,
                            supportingText = nameError?.let { { Text(it, color = colors.dangerText) } },
                            leadingIcon = {
                                Icon(Icons.Rounded.Person, contentDescription = null, tint = colors.accentText)
                            },
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next
                            ),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = email,
                            onValueChange = {
                                email = it
                                emailError = null
                            },
                            label = { Text("Email Address") },
                            singleLine = true,
                            isError = emailError != null,
                            supportingText = emailError?.let { { Text(it, color = colors.dangerText) } },
                            leadingIcon = {
                                Icon(Icons.Rounded.Email, contentDescription = null, tint = colors.accentText)
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text("Home or Office Address") },
                            minLines = 2,
                            maxLines = 4,
                            leadingIcon = {
                                Icon(Icons.Rounded.Home, contentDescription = null, tint = colors.accentText)
                            },
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { submitPersonalDetails() }
                            ),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(Modifier.height(MaxSpacing.xs))

                        Button(
                            onClick = { submitPersonalDetails() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp),
                            shape = RoundedCornerShape(MaxRadii.control),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            )
                        ) {
                            Text(
                                text = "Save Changes",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Discard unsaved changes?", fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "Your edited personal details haven't been saved yet.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardDialog = false
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.danger,
                        contentColor = colors.onDanger
                    )
                ) {
                    Text("Discard")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Keep editing", color = colors.accentText)
                }
            }
        )
    }
}
