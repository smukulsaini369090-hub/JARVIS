package com.maxai.jarvis.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.maxai.jarvis.BuildConfig
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.adaptiveGlass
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

@OptIn(ExperimentalMaterial3Api::class)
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
        onDispose {
            voiceRecorder.dispose()
        }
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
    var categoryExpanded by remember { mutableStateOf(false) }

    val urgencyLevels = listOf("Low (Minor glitch)", "Medium (Disruptive)", "High (Blocking core workflow)")
    var selectedUrgency by rememberSaveable { mutableStateOf(urgencyLevels[1]) }

    var description by rememberSaveable { mutableStateOf("") }
    var includeLastActionContext by rememberSaveable { mutableStateOf(false) }

    val redactedContextPreview = remember(includeLastActionContext) {
        if (!includeLastActionContext) {
            ""
        } else {
            buildString {
                appendLine("--- Last Assistant Action (Redacted) ---")
                appendLine("Prompt: ${PiiMaskingEngine.sanitizeDiagnostics(LastActionRegistry.lastPrompt).ifBlank { "None recorded" }}")
                appendLine("App/Platform: ${PiiMaskingEngine.sanitizeDiagnostics(LastActionRegistry.lastPlatform).ifBlank { "None" }}")
                appendLine("Summary: ${PiiMaskingEngine.sanitizeDiagnostics(LastActionRegistry.lastResponse).ifBlank { "None" }}")
                appendLine()
                appendLine(InstitutionalLogger.getRecentHealthReportTail(1500))
            }.trimEnd()
        }
    }

    fun beginAudioRecording() {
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

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginAudioRecording()
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Microphone permission is required to record a voice note")
            }
        }
    }

    val cardShape = RoundedCornerShape(MaxRadii.card)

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
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            beginAudioRecording()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun dispatchIssueReport() {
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
                appendLine(redactedContextPreview)
            }
        }

        val audioFile = activeVoiceNoteFile()
        val sendIntent = if (audioFile != null) {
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
                data = Uri.parse("mailto:$SUPPORT_EMAIL_ADDRESS")
                putExtra(Intent.EXTRA_SUBJECT, "[MAX AI Bug] $selectedCategory")
                putExtra(Intent.EXTRA_TEXT, body)
            }
        }

        val launched = runCatching {
            context.startActivity(Intent.createChooser(sendIntent, "Send issue report"))
        }.isSuccess
        coroutineScope.launch {
            snackbarHostState.showSnackbar(
                if (launched) "Issue report ready in mail/share sheet" else "No mail or share app found on this device"
            )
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
                        text = "Report an Issue",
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
                Column(
                    modifier = Modifier
                        .widthIn(max = MaxSpacing.readingMaxWidth)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(MaxSpacing.lg)
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .adaptiveGlass(shape = cardShape),
                        shape = cardShape,
                        color = Color.Transparent
                    ) {
                        Column(
                            modifier = Modifier.padding(MaxSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.BugReport, contentDescription = null, tint = colors.dangerText)
                                Spacer(Modifier.width(MaxSpacing.sm))
                                Text(
                                    text = "Issue Classification",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary
                                )
                            }

                            ExposedDropdownMenuBox(
                                expanded = categoryExpanded,
                                onExpandedChange = { categoryExpanded = it }
                            ) {
                                OutlinedTextField(
                                    value = selectedCategory,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Category") },
                                    trailingIcon = {
                                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded)
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = colors.accent,
                                        unfocusedBorderColor = colors.borderStrong,
                                        focusedLabelColor = colors.accentText,
                                        unfocusedLabelColor = colors.textSecondary,
                                        focusedTextColor = colors.textPrimary,
                                        unfocusedTextColor = colors.textPrimary,
                                        cursorColor = colors.accentText
                                    ),
                                    modifier = Modifier
                                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                        .fillMaxWidth()
                                )
                                ExposedDropdownMenu(
                                    expanded = categoryExpanded,
                                    onDismissRequest = { categoryExpanded = false }
                                ) {
                                    categories.forEach { category ->
                                        DropdownMenuItem(
                                            text = { Text(category) },
                                            onClick = {
                                                selectedCategory = category
                                                categoryExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Urgency",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textPrimary
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)) {
                                urgencyLevels.forEach { urgency ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                                            .selectable(
                                                selected = selectedUrgency == urgency,
                                                onClick = { selectedUrgency = urgency },
                                                role = Role.RadioButton
                                            )
                                            .padding(horizontal = MaxSpacing.xs),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = selectedUrgency == urgency,
                                            onClick = null,
                                            colors = RadioButtonDefaults.colors(
                                                selectedColor = colors.accent,
                                                unselectedColor = colors.textSecondary
                                            )
                                        )
                                        Spacer(Modifier.width(MaxSpacing.sm))
                                        Text(
                                            text = urgency,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .adaptiveGlass(shape = cardShape),
                        shape = cardShape,
                        color = Color.Transparent
                    ) {
                        Column(
                            modifier = Modifier.padding(MaxSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                        ) {
                            OutlinedTextField(
                                value = description,
                                onValueChange = { description = it },
                                label = { Text("What happened & steps to reproduce") },
                                placeholder = { Text("Example: Asked MAX AI to open Spotify, and the overlay closed before scrolling...") },
                                minLines = 4,
                                maxLines = 8,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.accent,
                                    unfocusedBorderColor = colors.borderStrong,
                                    focusedLabelColor = colors.accentText,
                                    unfocusedLabelColor = colors.textSecondary,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary,
                                    cursorColor = colors.accentText
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedButton(
                                onClick = { toggleRecording() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                shape = RoundedCornerShape(MaxRadii.control),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isRecording) colors.danger else colors.borderStrong
                                )
                            ) {
                                Icon(
                                    imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                    contentDescription = null,
                                    tint = if (isRecording) colors.dangerText else colors.accentText
                                )
                                Spacer(Modifier.width(MaxSpacing.sm))
                                Text(
                                    text = when {
                                        isRecording -> "Stop Voice Note"
                                        activeVoiceNoteFile() != null -> "Re-record Voice Note (Attached)"
                                        else -> "Attach Optional Voice Note"
                                    },
                                    color = if (isRecording) colors.dangerText else colors.textPrimary
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = includeLastActionContext,
                                    onCheckedChange = { includeLastActionContext = it },
                                    colors = CheckboxDefaults.colors(checkedColor = colors.accent)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Include redacted command summary & diagnostics",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Off by default. Includes last prompt, app name, summary, and newest diagnostic lines (keys, cards, emails & paths redacted). You can review everything before sending in your email app.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            if (includeLastActionContext) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(MaxRadii.control),
                                    color = colors.surfaceElevated,
                                    border = BorderStroke(1.dp, colors.borderHairline)
                                ) {
                                    Text(
                                        text = redactedContextPreview,
                                        modifier = Modifier.padding(MaxSpacing.sm),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { dispatchIssueReport() },
                        enabled = description.isNotBlank() && !isRecording,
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
                        Text("Prepare Email / Share Report", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
