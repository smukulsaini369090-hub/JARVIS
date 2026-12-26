package com.maxai.jarvis.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxai.jarvis.BuildConfig
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.ui.components.GroupedSectionHeader
import com.maxai.jarvis.ui.components.MaxAiFieldDefaults
import com.maxai.jarvis.ui.design.MaxPrimaryButton
import com.maxai.jarvis.ui.design.MaxSecondaryButton
import com.maxai.jarvis.ui.design.MaxTopBar
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.spatialCard
import com.maxai.jarvis.util.InstitutionalLogger
import com.maxai.jarvis.util.LastActionRegistry
import com.maxai.jarvis.util.PiiMaskingEngine
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.VoiceRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal const val SUPPORT_EMAIL_ADDRESS = "support@maxaiassistant.com"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportIssueScreen(
    onBack: () -> Unit,
    preferenceManager: PreferenceManager,
    keyManager: GeminiKeyManager? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val colors = MaxTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }

    val userEmail by preferenceManager.userEmail.collectAsStateWithLifecycle(initialValue = "")
    val voiceRecorder = remember { VoiceRecorder(context) }

    DisposableEffect(voiceRecorder) {
        voiceRecorder.resetActiveState()
        onDispose { voiceRecorder.dispose() }
    }

    var isRecording by remember { mutableStateOf(false) }
    var isStartingRecording by remember { mutableStateOf(false) }
    var recordedFilePath by rememberSaveable { mutableStateOf<String?>(null) }

    fun activeVoiceNoteFile(): File? =
        recordedFilePath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }

    val categories = listOf(
        "Accessibility / Automation Error",
        "Voice Recognition / TTS",
        "App Crash / Freeze",
        "UI / Visual Issue",
        "Other"
    )
    var selectedCategory by rememberSaveable { mutableStateOf(categories.first()) }
    val urgencyLevels = listOf("Low", "Medium", "High")
    var selectedUrgency by rememberSaveable { mutableStateOf(urgencyLevels[1]) }
    var description by rememberSaveable { mutableStateOf("") }
    var includeLastActionContext by rememberSaveable { mutableStateOf(false) }

    val redactedPreview = remember(includeLastActionContext) {
        if (!includeLastActionContext) ""
        else buildString {
            appendLine("--- Last Assistant Action (Redacted) ---")
            appendLine("Prompt: ${PiiMaskingEngine.sanitizeDiagnostics(LastActionRegistry.lastPrompt).ifBlank { "None recorded" }}")
            appendLine("App/Platform: ${PiiMaskingEngine.sanitizeDiagnostics(LastActionRegistry.lastPlatform).ifBlank { "None" }}")
            appendLine("Summary: ${PiiMaskingEngine.sanitizeDiagnostics(LastActionRegistry.lastResponse).ifBlank { "None" }}")
            appendLine()
            appendLine(InstitutionalLogger.getRecentHealthReportTail(1500))
        }.trimEnd()
    }

    fun startVoiceNote() {
        if (isStartingRecording || isRecording) return
        isStartingRecording = true
        coroutineScope.launch {
            val file = withContext(Dispatchers.IO) { voiceRecorder.startRecording() }
            isStartingRecording = false
            if (file != null) {
                recordedFilePath = file.absolutePath
                isRecording = true
            } else {
                snackbarHostState.showSnackbar("Unable to start audio recording")
            }
        }
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startVoiceNote()
        else coroutineScope.launch { snackbarHostState.showSnackbar("Microphone permission required for voice notes") }
    }

    fun toggleRecording() {
        if (isStartingRecording) return
        if (isRecording) {
            isRecording = false
            coroutineScope.launch {
                withContext(Dispatchers.IO) { voiceRecorder.stopRecording() }
                if (activeVoiceNoteFile() == null) {
                    recordedFilePath = null
                    snackbarHostState.showSnackbar("Recorded voice note was empty")
                }
            }
            return
        }
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (hasMic) startVoiceNote() else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun dispatchReport() {
        val activeModel = keyManager?.getWorkingModel() ?: "Unconfigured"
        val body = buildString {
            appendLine("=== MAX AI Issue Report ===")
            appendLine("Category: $selectedCategory")
            appendLine("Urgency: $selectedUrgency")
            appendLine("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Active Model: $activeModel")
            appendLine("User Email: ${userEmail?.ifBlank { "Not provided" } ?: "Not provided"}")
            appendLine()
            appendLine("Description:")
            appendLine(description.trim())
            if (includeLastActionContext) {
                appendLine()
                appendLine(redactedPreview)
            }
        }

        val audioFile = activeVoiceNoteFile()
        val intent = if (audioFile != null) {
            val uri = runCatching {
                FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", audioFile)
            }.getOrNull()
            Intent(Intent.ACTION_SEND).apply {
                type = "message/rfc822"
                putExtra(Intent.EXTRA_EMAIL, arrayOf(SUPPORT_EMAIL_ADDRESS))
                putExtra(Intent.EXTRA_SUBJECT, "[MAX AI Bug] $selectedCategory")
                putExtra(Intent.EXTRA_TEXT, body)
                if (uri != null) {
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        } else {
            Intent(Intent.ACTION_SENDTO).apply {
                data = "mailto:$SUPPORT_EMAIL_ADDRESS".toUri()
                putExtra(Intent.EXTRA_SUBJECT, "[MAX AI Bug] $selectedCategory")
                putExtra(Intent.EXTRA_TEXT, body)
            }
        }
        val launched = runCatching { context.startActivity(Intent.createChooser(intent, "Send issue report")) }.isSuccess
        coroutineScope.launch {
            snackbarHostState.showSnackbar(
                if (launched) "Issue report ready in mail/share sheet" else "No mail app found on this device"
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        VisualVibe.LiquidBackground()
        Column(modifier = Modifier.fillMaxSize()) {
            MaxTopBar(title = "Report an Issue", subtitle = "Diagnostics are PII-masked automatically", onBack = onBack)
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
                    GroupedSectionHeader("Category")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.accentSubtle,
                                    selectedLabelColor = colors.onAccentSubtle
                                )
                            )
                        }
                    }

                    GroupedSectionHeader("Severity & Details")
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .spatialCard(shape = RoundedCornerShape(MaxRadii.group))
                            .padding(MaxSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)) {
                            urgencyLevels.forEach { lvl ->
                                FilterChip(
                                    selected = selectedUrgency == lvl,
                                    onClick = { selectedUrgency = lvl },
                                    label = { Text(lvl) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("What happened?") },
                            minLines = 3,
                            maxLines = 7,
                            colors = MaxAiFieldDefaults.outlinedColors(colors),
                            modifier = Modifier.fillMaxWidth()
                        )

                        MaxSecondaryButton(
                            text = when {
                                isRecording -> "Stop Voice Note"
                                activeVoiceNoteFile() != null -> "Re-record Voice Note"
                                else -> "Attach Voice Note"
                            },
                            icon = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            onClick = ::toggleRecording,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Include redacted diagnostic logs", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                                Text("Sensitive tokens, phones, OTPs & VPAs are masked.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                            Switch(checked = includeLastActionContext, onCheckedChange = { includeLastActionContext = it })
                        }

                        if (includeLastActionContext && redactedPreview.isNotBlank()) {
                            Text(
                                text = redactedPreview,
                                style = MaxTypographyExtras.CodeBlock,
                                color = colors.textSecondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .spatialCard(shape = RoundedCornerShape(MaxRadii.control), containerColor = colors.codeBackground)
                                    .padding(MaxSpacing.md)
                            )
                        }
                    }

                    MaxPrimaryButton(
                        text = "Prepare Email / Share Report",
                        icon = Icons.AutoMirrored.Rounded.Send,
                        onClick = ::dispatchReport,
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
