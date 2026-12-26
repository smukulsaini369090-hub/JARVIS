package com.maxai.jarvis.ui

import android.content.Intent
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxai.jarvis.ui.components.IconWell
import com.maxai.jarvis.ui.components.MaxAiFieldDefaults
import com.maxai.jarvis.ui.design.MaxErrorBanner
import com.maxai.jarvis.ui.design.MaxPrimaryButton
import com.maxai.jarvis.ui.design.MaxSecondaryButton
import com.maxai.jarvis.ui.design.MaxTopBar
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.spatialCard
import com.maxai.jarvis.ui.viewmodel.SuggestionUiState
import com.maxai.jarvis.ui.viewmodel.SuggestionViewModel
import kotlinx.coroutines.launch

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

    fun launchEmail(content: String) {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = "mailto:$SUPPORT_EMAIL_ADDRESS".toUri()
            putExtra(Intent.EXTRA_SUBJECT, "[MAX AI Feature Suggestion]")
            putExtra(Intent.EXTRA_TEXT, content.trim())
        }
        val ok = runCatching {
            context.startActivity(Intent.createChooser(intent, "Send suggestion via email"))
        }.isSuccess
        if (!ok) {
            coroutineScope.launch { snackbarHostState.showSnackbar("No email app installed to send suggestion") }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        VisualVibe.LiquidBackground()
        Column(modifier = Modifier.fillMaxSize()) {
            MaxTopBar(
                title = "Suggest Features",
                subtitle = "Safety-reviewed feedback before dispatch",
                onBack = onBack
            )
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
                    when (val state = uiState) {
                        is SuggestionUiState.Success -> {
                            ResultView(
                                title = "Suggestion Approved",
                                message = "Your idea passed safety screening. Open your email app to send it directly to the developer.",
                                isSuccess = true,
                                primaryLabel = "Send via Email",
                                onPrimary = { launchEmail(state.approvedSuggestion.ifBlank { text }) },
                                secondaryLabel = "Write Another",
                                onSecondary = { text = ""; viewModel.resetState() }
                            )
                        }
                        is SuggestionUiState.Blocked -> {
                            ResultView(
                                title = "Suggestion Blocked",
                                message = "This text triggered our safety screening. Please revise and try again.",
                                isSuccess = false,
                                primaryLabel = "Edit Suggestion",
                                onPrimary = viewModel::resetState
                            )
                        }
                        is SuggestionUiState.Error -> {
                            MaxErrorBanner(
                                message = state.message,
                                actionLabel = "Edit",
                                onAction = viewModel::resetState
                            )
                        }
                        else -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .spatialCard(shape = RoundedCornerShape(MaxRadii.group))
                                    .padding(MaxSpacing.lg),
                                verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                            ) {
                                IconWell(
                                    icon = Icons.Rounded.AutoAwesome,
                                    containerColor = colors.accentSubtle,
                                    tint = colors.accentText,
                                    size = 44.dp,
                                    iconSize = 22.dp
                                )
                                Text(
                                    text = "What should MAX AI learn next?",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "Describe a voice workflow, app integration, or quality-of-life improvement. Suggestions are PII-screened locally before email handoff.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                                OutlinedTextField(
                                    value = text,
                                    onValueChange = { text = it },
                                    label = { Text("Your suggestion") },
                                    minLines = 4,
                                    maxLines = 8,
                                    colors = MaxAiFieldDefaults.outlinedColors(colors),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                MaxPrimaryButton(
                                    text = "Check & Prepare",
                                    icon = Icons.AutoMirrored.Rounded.Send,
                                    isLoading = state is SuggestionUiState.Submitting,
                                    enabled = text.trim().length >= 5,
                                    onClick = { viewModel.submitSuggestion(text) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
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

@Composable
fun ResultView(
    title: String,
    message: String,
    isSuccess: Boolean,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null
) {
    val colors = MaxTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .spatialCard(shape = RoundedCornerShape(MaxRadii.bento))
            .padding(MaxSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
    ) {
        IconWell(
            icon = if (isSuccess) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            containerColor = if (isSuccess) colors.successContainer else colors.dangerContainer,
            tint = if (isSuccess) colors.success else colors.dangerText,
            size = 56.dp,
            iconSize = 28.dp
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )
        MaxPrimaryButton(text = primaryLabel, onClick = onPrimary, modifier = Modifier.fillMaxWidth())
        if (!secondaryLabel.isNullOrBlank() && onSecondary != null) {
            MaxSecondaryButton(text = secondaryLabel, onClick = onSecondary, modifier = Modifier.fillMaxWidth())
        }
    }
}
