package com.maxai.jarvis.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.adaptiveGlass
import com.maxai.jarvis.ui.viewmodel.SuggestionUiState
import com.maxai.jarvis.ui.viewmodel.SuggestionViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuggestionScreen(
    onBack: () -> Unit,
    viewModel: SuggestionViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val colors = MaxTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }
    var text by rememberSaveable { mutableStateOf("") }

    val cardShape = RoundedCornerShape(MaxRadii.card)

    fun launchSuggestionEmail(content: String) {
        val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:$SUPPORT_EMAIL_ADDRESS")
            putExtra(Intent.EXTRA_SUBJECT, "[MAX AI Feature Suggestion]")
            putExtra(Intent.EXTRA_TEXT, content.trim())
        }
        val launched = runCatching {
            context.startActivity(Intent.createChooser(emailIntent, "Send suggestion via email"))
        }.isSuccess
        if (!launched) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("No email app installed to dispatch suggestion")
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Suggest Features",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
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
                Surface(
                    modifier = Modifier
                        .widthIn(max = MaxSpacing.readingMaxWidth)
                        .fillMaxWidth()
                        .adaptiveGlass(shape = cardShape),
                    shape = cardShape,
                    color = Color.Transparent
                ) {
                    Column(
                        modifier = Modifier.padding(MaxSpacing.lg),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lightbulb,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = colors.accentText
                        )

                        Text(
                            text = "What should MAX AI do next?",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )

                        Text(
                            text = "Describe ideas for new voice commands, integrations, or chat workflows. Safety checks run via Gemini before preparing your email draft.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )

                        OutlinedTextField(
                            value = text,
                            onValueChange = { if (uiState is SuggestionUiState.Idle) text = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 140.dp),
                            placeholder = {
                                Text("Example: Summarize long WhatsApp threads before asking whether to reply")
                            },
                            enabled = uiState is SuggestionUiState.Idle,
                            shape = RoundedCornerShape(MaxRadii.control),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.borderStrong,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                cursorColor = colors.accent
                            )
                        )

                        when (val current = uiState) {
                            is SuggestionUiState.Idle -> {
                                Button(
                                    onClick = { viewModel.submitSuggestion(text) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 52.dp),
                                    shape = RoundedCornerShape(MaxRadii.control),
                                    enabled = text.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accent,
                                        contentColor = colors.onAccent
                                    )
                                ) {
                                    Text("Validate & Prepare Suggestion", fontWeight = FontWeight.SemiBold)
                                }
                            }
                            is SuggestionUiState.Submitting -> {
                                CircularProgressIndicator(color = colors.accent)
                                Text(
                                    text = "Checking with Gemini safety filter...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            is SuggestionUiState.Success -> {
                                ResultView(
                                    icon = Icons.Rounded.CheckCircle,
                                    title = "Approved for Sending",
                                    message = "Your feedback passed validation. Tap below to open your email client and send it to support.",
                                    color = colors.success,
                                    onReset = {
                                        text = ""
                                        viewModel.resetState()
                                    }
                                )
                                Button(
                                    onClick = { launchSuggestionEmail(current.approvedSuggestion) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 52.dp),
                                    shape = RoundedCornerShape(MaxRadii.control),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accent,
                                        contentColor = colors.onAccent
                                    )
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(MaxSpacing.sm))
                                    Text("Send via Email App", fontWeight = FontWeight.SemiBold)
                                }
                            }
                            is SuggestionUiState.Blocked -> {
                                ResultView(
                                    icon = Icons.Rounded.Warning,
                                    title = "Content Filtered",
                                    message = "This suggestion triggered content safety guidelines and was not prepared for sending.",
                                    color = colors.dangerText,
                                    onReset = { viewModel.resetState() }
                                )
                            }
                            is SuggestionUiState.Error -> {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(MaxRadii.control),
                                    color = colors.dangerContainer
                                ) {
                                    Text(
                                        text = current.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onDangerContainer,
                                        modifier = Modifier.padding(MaxSpacing.md)
                                    )
                                }
                                if (text.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = { launchSuggestionEmail(text) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                        shape = RoundedCornerShape(MaxRadii.control),
                                        border = BorderStroke(1.dp, colors.borderStrong)
                                    ) {
                                        Text("Send Directly via Email Instead", color = colors.textPrimary)
                                    }
                                }
                                TextButton(
                                    onClick = { viewModel.resetState() },
                                    modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                                ) {
                                    Text("Edit & Retry", color = colors.accentText)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ResultView(
    icon: ImageVector,
    title: String,
    message: String,
    color: Color,
    onReset: () -> Unit
) {
    val colors = MaxTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(44.dp))
        Text(title, fontWeight = FontWeight.Bold, color = color, style = MaterialTheme.typography.titleLarge)
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        TextButton(
            onClick = onReset,
            modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
        ) {
            Text("Write Another", color = colors.accentText)
        }
    }
}
