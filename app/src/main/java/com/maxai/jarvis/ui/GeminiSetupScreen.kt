package com.maxai.jarvis.ui

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.maxai.jarvis.ui.components.GeminiSetupSecretViewModel
import com.maxai.jarvis.ui.components.MaxAiFieldDefaults
import com.maxai.jarvis.ui.components.rememberSecretViewModel
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.data.remote.GeminiInvalidApiKeyException
import com.maxai.jarvis.data.remote.GeminiModelUnavailableException
import com.maxai.jarvis.data.remote.GeminiQuotaExceededException
import com.maxai.jarvis.data.remote.GeminiRestClient
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.data.security.SecondaryProviderPreset
import com.maxai.jarvis.util.MessageParser
import com.maxai.jarvis.ui.components.GroupedInsetContainer
import com.maxai.jarvis.ui.components.GroupedInsetDivider
import com.maxai.jarvis.ui.components.LocalModelCatalogCard
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.groupedInsetCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

sealed interface GeminiPingResult {
    data class Verified(
        val modelName: String,
        val discoveredModels: List<String> = emptyList()
    ) : GeminiPingResult
    data class Failed(val message: String) : GeminiPingResult
}

internal fun validateGeminiApiKeyInput(rawKey: String): String? {
    val trimmed = rawKey.trim()
    return when {
        trimmed.isEmpty() -> "Enter a valid Gemini API key."
        trimmed.length < 20 -> "API key appears too short. Paste the full key from Google AI Studio."
        trimmed.any { it.isWhitespace() } -> "API key cannot contain spaces or line breaks."
        else -> null
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GeminiSetupScreen(
    keyManager: GeminiKeyManager,
    onBack: () -> Unit,
    onNavigateToEval: () -> Unit = {},
    verifyPipeline: suspend (String, List<String>) -> GeminiPingResult = ::pingGeminiPipeline
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val coroutineScope = rememberCoroutineScope()
    val colors = MaxTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }

    val secretState = rememberSecretViewModel { GeminiSetupSecretViewModel() }
    var isPasswordVisible by rememberSaveable { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var verifyJob by remember { mutableStateOf<Job?>(null) }
    var pingResult by remember { mutableStateOf<GeminiPingResult?>(null) }
    var hasCustomKey by rememberSaveable { mutableStateOf(false) }
    var activeModelName by rememberSaveable { mutableStateOf("") }
    var maskedKeySummary by rememberSaveable { mutableStateOf("") }
    var encryptionInfoText by rememberSaveable { mutableStateOf("AES-256 GCM (Hardware-backed Android KeyStore)") }
    var showSecurityInfoDialog by rememberSaveable { mutableStateOf(false) }

    var backupKeysMasked by remember { mutableStateOf<List<String>>(emptyList()) }
    var isVerifyingBackup by remember { mutableStateOf(false) }
    var backupStatusNotice by rememberSaveable { mutableStateOf<String?>(null) }

    var selectedPresetId by rememberSaveable { mutableStateOf(SecondaryProviderPreset.GROQ.id) }
    var fallbackBaseUrl by rememberSaveable { mutableStateOf(SecondaryProviderPreset.GROQ.defaultBaseUrl) }
    var fallbackModelInput by rememberSaveable { mutableStateOf(SecondaryProviderPreset.GROQ.defaultModel) }
    var isFallbackConfigured by rememberSaveable { mutableStateOf(false) }
    var fallbackSummaryText by rememberSaveable { mutableStateOf("") }
    var isFallbackCoolingDown by remember { mutableStateOf(false) }
    var coolingBackupCount by remember { mutableStateOf(0) }
    var hasReadyLocalModel by remember { mutableStateOf(false) }
    var backupSectionExpanded by rememberSaveable { mutableStateOf(false) }
    var fallbackSectionExpanded by rememberSaveable { mutableStateOf(false) }

    val cardShape = RoundedCornerShape(MaxRadii.group)
    val fieldColors = MaxAiFieldDefaults.outlinedColors(colors)

    suspend fun refreshKeyStatus() {
        val status = withContext(Dispatchers.IO) {
            val primaryOk = keyManager.isUserCustomKeySet()
            val workingModel = keyManager.getWorkingModel()
            val masked = keyManager.getMaskedApiKey()
            val encInfo = keyManager.getEncryptionInfo()
            val backupsRaw = runCatching { keyManager.getBackupApiKeys() }.getOrDefault(emptyList())
            val backups = runCatching { keyManager.getMaskedBackupApiKeys() }.getOrDefault(emptyList())
            val coolingBackups = backupsRaw.count { keyManager.isKeyCoolingDown(it) }
            val fallbackCfg = runCatching { keyManager.getFallbackProviderConfig() }.getOrNull()
            val fallbackCooling = fallbackCfg != null && runCatching {
                keyManager.isFallbackCoolingDown(fallbackCfg)
            }.getOrDefault(false)
            val fallbackMasked = if (fallbackCfg != null) {
                "${fallbackCfg.presetId} • ${fallbackCfg.modelName} • ${keyManager.getMaskedFallbackApiKey()}"
            } else {
                ""
            }
            val localReady = runCatching { MessageParser.hasReadyLocalModel(context) }.getOrDefault(false)
            listOf(primaryOk, workingModel, masked, encInfo, backups, fallbackCfg, fallbackMasked, fallbackCooling, coolingBackups, localReady)
        }
        hasCustomKey = status[0] as Boolean
        activeModelName = status[1] as String
        maskedKeySummary = status[2] as String
        encryptionInfoText = status[3] as String
        @Suppress("UNCHECKED_CAST")
        backupKeysMasked = status[4] as List<String>
        val fallbackCfg = status[5] as? com.maxai.jarvis.data.security.FallbackProviderConfig
        isFallbackConfigured = fallbackCfg != null
        fallbackSummaryText = status[6] as String
        isFallbackCoolingDown = status[7] as Boolean
        coolingBackupCount = status[8] as Int
        hasReadyLocalModel = status[9] as Boolean
        if (fallbackCfg != null && secretState.fallbackApiKeyInput.isBlank()) {
            selectedPresetId = fallbackCfg.presetId
            fallbackBaseUrl = fallbackCfg.baseUrl
            fallbackModelInput = fallbackCfg.modelName
        }
    }

    LaunchedEffect(keyManager) {
        refreshKeyStatus()
    }

    fun verifyAndSave() {
        val candidate = secretState.apiKeyInput.trim()
        val validationError = validateGeminiApiKeyInput(candidate)
        if (validationError != null) {
            pingResult = GeminiPingResult.Failed(validationError)
            return
        }
        keyboard?.hide()
        verifyJob?.cancel()
        isVerifying = true
        pingResult = null

        verifyJob = coroutineScope.launch {
            try {
                val pipeline = withContext(Dispatchers.IO) { keyManager.getOrderedModelPipeline() }
                val result = verifyPipeline(candidate, pipeline)
                isVerifying = false
                pingResult = result
                if (result is GeminiPingResult.Verified) {
                    withContext(Dispatchers.IO) {
                        keyManager.saveApiKey(candidate)
                        if (result.discoveredModels.isNotEmpty()) {
                            keyManager.cacheDiscoveredModels(result.discoveredModels)
                        }
                        keyManager.saveWorkingModel(result.modelName)
                    }
                    secretState.apiKeyInput = ""
                    refreshKeyStatus()
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    snackbarHostState.showSnackbar("Verified & encrypted (${result.modelName})")
                }
            } catch (e: CancellationException) {
                isVerifying = false
                throw e
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("gemini_setup_screen"),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "AI Model & API Setup",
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
                    // Visual Failover Routing Pipeline
                    GroupedInsetContainer {
                        Column(
                            modifier = Modifier.padding(MaxSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                        ) {
                            Text(
                                text = "FAILOVER ROUTING PIPELINE",
                                style = MaxTypographyExtras.SectionEyebrow,
                                color = colors.textMuted
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                            ) {
                                PipelineStepChip(label = "1. Primary", active = hasCustomKey)
                                PipelineStepChip(label = "2. Backup (${backupKeysMasked.size})", active = backupKeysMasked.isNotEmpty())
                                PipelineStepChip(label = "3. Fallback", active = isFallbackConfigured && !isFallbackCoolingDown)
                                PipelineStepChip(label = "4. Local Model", active = hasReadyLocalModel)
                            }
                        }
                    }

                    // Header status card (Bring Your Own Key)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .groupedInsetCard(shape = cardShape),
                        shape = cardShape,
                        color = Color.Transparent
                    ) {
                        Column(
                            modifier = Modifier.padding(MaxSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    modifier = Modifier.size(44.dp),
                                    shape = RoundedCornerShape(MaxRadii.control),
                                    color = if (hasCustomKey) colors.successContainer else colors.accentSubtle
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = if (hasCustomKey) colors.success else colors.onAccentSubtle
                                        )
                                    }
                                }
                                Spacer(Modifier.width(MaxSpacing.md))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (hasCustomKey) "Personal API Key Active" else "Bring Your Own Gemini Key",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (hasCustomKey) {
                                            "Key: $maskedKeySummary • Model: $activeModelName"
                                        } else {
                                            "Add your personal Google AI Studio key for higher quota and direct control."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }

                            if (hasCustomKey) {
                                TextButton(
                                    onClick = {
                                        coroutineScope.launch {
                                            withContext(Dispatchers.IO) { keyManager.clearApiKey() }
                                            refreshKeyStatus()
                                            pingResult = null
                                            snackbarHostState.showSnackbar("Custom API key removed")
                                        }
                                    },
                                    modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = colors.dangerText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(MaxSpacing.xs))
                                    Text("Remove Personal Key", color = colors.dangerText)
                                }
                            }
                        }
                    }

                    // Key Input & Verification
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .groupedInsetCard(shape = cardShape),
                        shape = cardShape,
                        color = Color.Transparent
                    ) {
                        Column(
                            modifier = Modifier.padding(MaxSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                        ) {
                            Text(
                                text = "Configure Gemini API Key",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary
                            )

                            OutlinedTextField(
                                value = secretState.apiKeyInput,
                                onValueChange = {
                                    secretState.apiKeyInput = it
                                    if (pingResult != null) pingResult = null
                                },
                                label = { Text("Paste Gemini API Key") },
                                placeholder = { Text("AIza...") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                visualTransformation = if (isPasswordVisible) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { if (!isVerifying) verifyAndSave() }
                                ),
                                leadingIcon = {
                                    Icon(Icons.Rounded.Key, contentDescription = null, tint = colors.accentText)
                                },
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                                    as? android.content.ClipboardManager
                                                val pasted = clipboard?.primaryClip?.getItemAt(0)
                                                    ?.coerceToText(context)?.toString()?.trim()
                                                if (!pasted.isNullOrEmpty()) {
                                                    secretState.apiKeyInput = pasted
                                                    pingResult = null
                                                }
                                            },
                                            modifier = Modifier.size(MaxSpacing.touchTargetMin)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentPaste,
                                                contentDescription = "Paste API key",
                                                tint = colors.accentText
                                            )
                                        }
                                        IconButton(
                                            onClick = { isPasswordVisible = !isPasswordVisible },
                                            modifier = Modifier.size(MaxSpacing.touchTargetMin)
                                        ) {
                                            Icon(
                                                imageVector = if (isPasswordVisible) {
                                                    Icons.Rounded.VisibilityOff
                                                } else {
                                                    Icons.Rounded.Visibility
                                                },
                                                contentDescription = if (isPasswordVisible) "Hide API key" else "Show API key",
                                                tint = colors.textSecondary
                                            )
                                        }
                                    }
                                },
                                colors = fieldColors
                            )

                            Button(
                                onClick = { verifyAndSave() },
                                enabled = !isVerifying && secretState.apiKeyInput.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp),
                                shape = RoundedCornerShape(MaxRadii.control),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent,
                                    disabledContainerColor = if (isVerifying) colors.accent.copy(alpha = 0.65f) else colors.surfaceElevated,
                                    disabledContentColor = if (isVerifying) colors.onAccent else colors.textMuted
                                )
                            ) {
                                if (isVerifying) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.onAccent
                                    )
                                    Spacer(Modifier.width(MaxSpacing.sm))
                                    Text("Testing model pipeline...")
                                } else {
                                    Text(
                                        text = "Verify & Save Key",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            if (isVerifying) {
                                OutlinedButton(
                                    onClick = {
                                        verifyJob?.cancel()
                                        verifyJob = null
                                        isVerifying = false
                                        pingResult = GeminiPingResult.Failed("Verification cancelled.")
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                    shape = RoundedCornerShape(MaxRadii.control),
                                    border = BorderStroke(1.dp, colors.borderStrong)
                                ) {
                                    Text("Cancel Verification", color = colors.textSecondary)
                                }
                            }

                            when (val currentResult = pingResult) {
                                is GeminiPingResult.Verified -> {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(MaxRadii.control),
                                        color = colors.successContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(MaxSpacing.md),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = colors.success,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(Modifier.width(MaxSpacing.sm))
                                            Text(
                                                text = "Connected with ${currentResult.modelName}. Encrypted on-device.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onSuccessContainer
                                            )
                                        }
                                    }
                                }
                                is GeminiPingResult.Failed -> {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(MaxRadii.control),
                                        color = colors.dangerContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(MaxSpacing.md),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Warning,
                                                contentDescription = null,
                                                tint = colors.dangerText,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(Modifier.width(MaxSpacing.sm))
                                            Text(
                                                text = currentResult.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onDangerContainer
                                            )
                                        }
                                    }
                                }
                                null -> Unit
                            }

                            OutlinedButton(
                                onClick = {
                                    val opened = runCatching {
                                        val intent = Intent(
                                            Intent.ACTION_VIEW,
                                            "https://aistudio.google.com/app/apikey".toUri()
                                        )
                                        context.startActivity(intent)
                                    }.isSuccess
                                    if (!opened) {
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar("No browser app found to open Google AI Studio")
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                shape = RoundedCornerShape(MaxRadii.control),
                                border = BorderStroke(1.dp, colors.borderStrong)
                            ) {
                                Text("Get Free Key at Google AI Studio", color = colors.textPrimary)
                                Spacer(Modifier.width(MaxSpacing.xs))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    tint = colors.accentText,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    // Backup Gemini Keys Pool (Collapsible Accordion — Automatic 429 Rotation)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize()
                            .groupedInsetCard(shape = cardShape),
                        shape = cardShape,
                        color = Color.Transparent
                    ) {
                        Column(
                            modifier = Modifier.padding(MaxSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                                    .clickable { backupSectionExpanded = !backupSectionExpanded },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Backup Gemini Keys (Auto Failover)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = when {
                                            backupKeysMasked.isEmpty() -> "Optional — tap to expand"
                                            coolingBackupCount > 0 -> "${backupKeysMasked.size} backup key(s) • $coolingBackupCount cooling down"
                                            else -> "${backupKeysMasked.size} backup key(s) active"
                                        },
                                        style = MaxTypographyExtras.TabularLabel,
                                        color = when {
                                            backupKeysMasked.isEmpty() -> colors.textMuted
                                            coolingBackupCount >= backupKeysMasked.size -> colors.warningText
                                            else -> colors.success
                                        }
                                    )
                                }
                                Icon(
                                    imageVector = if (backupSectionExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (backupSectionExpanded) "Collapse backup keys" else "Expand backup keys",
                                    tint = colors.textSecondary
                                )
                            }
                            if (backupSectionExpanded) {
                            Text(
                                text = "Optional extra Google AI Studio keys stored encrypted on-device. Chat, voice, and suggestions rotate automatically on quota or auth errors (invalid keys quarantine briefly).",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )

                            backupKeysMasked.forEachIndexed { idx, masked ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Backup #${idx + 1}: $masked",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            coroutineScope.launch {
                                                withContext(Dispatchers.IO) { keyManager.removeBackupApiKeyAt(idx) }
                                                refreshKeyStatus()
                                                snackbarHostState.showSnackbar("Backup key removed")
                                            }
                                        },
                                        modifier = Modifier.size(MaxSpacing.touchTargetMin)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove backup key ${idx + 1}",
                                            tint = colors.dangerText
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = secretState.backupKeyInput,
                                onValueChange = {
                                    secretState.backupKeyInput = it
                                    backupStatusNotice = null
                                },
                                label = { Text("Add Backup Gemini Key") },
                                placeholder = { Text("AIza...") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = {
                                    val candidate = secretState.backupKeyInput.trim()
                                    val err = validateGeminiApiKeyInput(candidate)
                                    if (err != null) {
                                        backupStatusNotice = err
                                        return@Button
                                    }
                                    keyboard?.hide()
                                    isVerifyingBackup = true
                                    backupStatusNotice = null
                                    coroutineScope.launch {
                                        val pipeline = withContext(Dispatchers.IO) { keyManager.getOrderedModelPipeline() }
                                        val res = verifyPipeline(candidate, pipeline)
                                        isVerifyingBackup = false
                                        when (res) {
                                            is GeminiPingResult.Verified -> {
                                                val added = withContext(Dispatchers.IO) { keyManager.addBackupApiKey(candidate) }
                                                if (added) {
                                                    secretState.backupKeyInput = ""
                                                    refreshKeyStatus()
                                                    snackbarHostState.showSnackbar("Backup Gemini key added (${res.modelName})")
                                                } else {
                                                    backupStatusNotice = "Key is already saved as primary or backup."
                                                }
                                            }
                                            is GeminiPingResult.Failed -> {
                                                backupStatusNotice = res.message
                                            }
                                        }
                                    }
                                },
                                enabled = !isVerifyingBackup && secretState.backupKeyInput.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                shape = RoundedCornerShape(MaxRadii.control)
                            ) {
                                Text(if (isVerifyingBackup) "Verifying backup key..." else "Verify & Add Backup Key")
                            }

                            backupStatusNotice?.let { notice ->
                                Text(
                                    text = notice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.dangerText
                                )
                            }
                            }
                        }
                    }

                    // Secondary Free-Tier Provider Fallback (Collapsible Accordion — Groq / Cerebras / OpenRouter)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize()
                            .groupedInsetCard(shape = cardShape),
                        shape = cardShape,
                        color = Color.Transparent
                    ) {
                        Column(
                            modifier = Modifier.padding(MaxSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                                    .clickable { fallbackSectionExpanded = !fallbackSectionExpanded },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Secondary Free-Tier Cloud Fallback",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = when {
                                            !isFallbackConfigured -> "Optional (Groq, Cerebras, OpenRouter) — tap to expand"
                                            isFallbackCoolingDown -> "Cooling down: $fallbackSummaryText"
                                            else -> "Active: $fallbackSummaryText"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when {
                                            !isFallbackConfigured -> colors.textMuted
                                            isFallbackCoolingDown -> colors.warningText
                                            else -> colors.success
                                        }
                                    )
                                }
                                Icon(
                                    imageVector = if (fallbackSectionExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (fallbackSectionExpanded) "Collapse fallback provider" else "Expand fallback provider",
                                    tint = colors.textSecondary
                                )
                            }
                            if (fallbackSectionExpanded) {
                            Text(
                                text = "Optional backup when all Gemini keys fail or hit quota. Outbound prompts are PII-redacted via PiiMaskingEngine (SSE & plain JSON supported, circuit-breaker protected).",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm),
                                verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                            ) {
                                SecondaryProviderPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = selectedPresetId == preset.id,
                                        onClick = {
                                            selectedPresetId = preset.id
                                            if (preset != SecondaryProviderPreset.CUSTOM) {
                                                fallbackBaseUrl = preset.defaultBaseUrl
                                                fallbackModelInput = preset.defaultModel
                                            }
                                        },
                                        label = { Text(preset.id.uppercase()) },
                                        modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = fallbackBaseUrl,
                                onValueChange = { fallbackBaseUrl = it },
                                label = { Text("HTTPS Base URL (/v1)") },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = fallbackModelInput,
                                onValueChange = { fallbackModelInput = it },
                                label = { Text("Model ID") },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = secretState.fallbackApiKeyInput,
                                onValueChange = { secretState.fallbackApiKeyInput = it },
                                label = { Text("Backup Provider API Key") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                            ) {
                                Button(
                                    onClick = {
                                        val url = fallbackBaseUrl.trim()
                                        val model = fallbackModelInput.trim()
                                        val key = secretState.fallbackApiKeyInput.trim()
                                        if (!url.startsWith("https://", ignoreCase = true) || model.isEmpty() || key.length < 10) {
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar("Enter valid HTTPS URL, model ID, and API key.")
                                            }
                                            return@Button
                                        }
                                        keyboard?.hide()
                                        coroutineScope.launch {
                                            withContext(Dispatchers.IO) {
                                                keyManager.saveFallbackProvider(selectedPresetId, url, key, model)
                                            }
                                            secretState.fallbackApiKeyInput = ""
                                            refreshKeyStatus()
                                            snackbarHostState.showSnackbar("Backup provider saved & encrypted")
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                    shape = RoundedCornerShape(MaxRadii.control)
                                ) {
                                    Text("Save Backup Provider")
                                }
                                if (isFallbackConfigured) {
                                    OutlinedButton(
                                        onClick = {
                                            coroutineScope.launch {
                                                withContext(Dispatchers.IO) { keyManager.clearFallbackProvider() }
                                                refreshKeyStatus()
                                                snackbarHostState.showSnackbar("Backup provider cleared")
                                            }
                                        },
                                        modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                        shape = RoundedCornerShape(MaxRadii.control)
                                    ) {
                                        Text("Clear", color = colors.dangerText)
                                    }
                                }
                            }
                            }
                        }
                    }

                    // On-Device Local Model Catalog (+0 MB APK Bloat, Wi-Fi-aware, SHA-256 verified)
                    LocalModelCatalogCard(
                        onStatusMessage = { msg ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                        },
                        onModelsChanged = {
                            coroutineScope.launch { refreshKeyStatus() }
                        }
                    )

                    // Eval Dashboard & Encryption Info
                    GroupedInsetContainer {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 56.dp)
                                .clickable { onNavigateToEval() }
                                .padding(MaxSpacing.lg),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.accentText)
                            Spacer(Modifier.width(MaxSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "AI Evaluation & Prompt A/B Testing",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "Switch Detailed vs. Shorter prompts and inspect latency.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textMuted)
                        }
                        GroupedInsetDivider(startInset = 56.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 56.dp)
                                .clickable { showSecurityInfoDialog = true }
                                .padding(MaxSpacing.lg),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = colors.success)
                            Spacer(Modifier.width(MaxSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Hardware-Backed Key Storage",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = encryptionInfoText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSecurityInfoDialog) {
        AlertDialog(
            onDismissRequest = { showSecurityInfoDialog = false },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Encrypted Key Vault", fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "Your primary Gemini key, backup Gemini keys, and secondary fallback provider key are encrypted with AES-256 GCM via Android KeyStore and EncryptedSharedPreferences. Secondary provider prompts pass through PiiMaskingEngine before HTTPS transmission.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { showSecurityInfoDialog = false }) {
                    Text("Got it", color = colors.accentText)
                }
            }
        )
    }
}

@Composable
private fun PipelineStepChip(
    label: String,
    active: Boolean
) {
    val colors = MaxTheme.colors
    Surface(
        shape = CircleShape,
        color = if (active) colors.successContainer else colors.surfaceElevated,
        border = BorderStroke(
            width = 0.75.dp,
            color = if (active) colors.success.copy(alpha = 0.35f) else colors.borderHairline
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = MaxSpacing.sm, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(if (active) colors.success else colors.textMuted, CircleShape)
            )
            Text(
                text = label,
                style = MaxTypographyExtras.TabularLabel,
                color = if (active) colors.onSuccessContainer else colors.textSecondary
            )
        }
    }
}

private suspend fun pingGeminiPipeline(
    apiKey: String,
    modelsToTry: List<String>
): GeminiPingResult = withContext(Dispatchers.IO) {
    try {
        val verified = withTimeout(25_000L) {
            GeminiRestClient.shared.verifyAndDiscoverModel(
                apiKey = apiKey,
                preferredCandidates = modelsToTry
            )
        }
        GeminiPingResult.Verified(
            modelName = verified.modelName,
            discoveredModels = verified.discoveredModels
        )
    } catch (_: TimeoutCancellationException) {
        GeminiPingResult.Failed("Timed out connecting to Gemini. Check your internet connection.")
    } catch (c: CancellationException) {
        throw c
    } catch (_: GeminiInvalidApiKeyException) {
        GeminiPingResult.Failed(
            "API key was rejected as invalid. Check the pasted key in Google AI Studio."
        )
    } catch (_: GeminiQuotaExceededException) {
        GeminiPingResult.Failed(
            "Gemini quota limit reached right now. Wait a moment and try verifying again."
        )
    } catch (e: GeminiModelUnavailableException) {
        GeminiPingResult.Failed(
            "No active Gemini model was available for this key (${e.message ?: "unavailable"})."
        )
    } catch (_: java.io.IOException) {
        GeminiPingResult.Failed(
            "Could not reach Gemini API. Check your internet connection and retry."
        )
    } catch (e: Exception) {
        GeminiPingResult.Failed(
            e.message?.takeIf { it.isNotBlank() }?.let { "Could not verify key against Gemini models: $it" }
                ?: "Could not verify key. Check your internet connection and key permissions."
        )
    }
}
