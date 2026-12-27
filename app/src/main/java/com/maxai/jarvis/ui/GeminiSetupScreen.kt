package com.maxai.jarvis.ui

import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.core.net.toUri
import com.maxai.jarvis.data.remote.GeminiInvalidApiKeyException
import com.maxai.jarvis.data.remote.GeminiModelUnavailableException
import com.maxai.jarvis.data.remote.GeminiQuotaExceededException
import com.maxai.jarvis.data.remote.GeminiRestClient
import com.maxai.jarvis.data.security.FallbackProviderConfig
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.data.security.SecondaryProviderPreset
import com.maxai.jarvis.ui.components.GeminiSetupSecretViewModel
import com.maxai.jarvis.ui.components.GroupedSectionHeader
import com.maxai.jarvis.ui.components.IconWell
import com.maxai.jarvis.ui.components.LocalModelCatalogCard
import com.maxai.jarvis.ui.components.MaxAiFieldDefaults
import com.maxai.jarvis.ui.components.StatusPillBadge
import com.maxai.jarvis.ui.components.rememberSecretViewModel
import com.maxai.jarvis.ui.design.MaxDestructiveButton
import com.maxai.jarvis.ui.design.MaxErrorBanner
import com.maxai.jarvis.ui.design.MaxPrimaryButton
import com.maxai.jarvis.ui.design.MaxSecondaryButton
import com.maxai.jarvis.ui.design.MaxSegmentedBar
import com.maxai.jarvis.ui.design.MaxTopBar
import com.maxai.jarvis.ui.studio.StudioDivider
import com.maxai.jarvis.ui.studio.StudioGlassCard
import com.maxai.jarvis.ui.studio.rememberStudioTokens
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.spatialCard
import com.maxai.jarvis.util.MessageParser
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

/**
 * Spatial v2.0 AI Providers & Failover Hub.
 * Tabbed control center separating Primary/Backup Gemini Keys, PII-Masked Secondary Fallback,
 * and On-Device Local Models while preserving in-memory-only secret state.
 */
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
    val s = rememberStudioTokens()
    val snackbarHostState = remember { SnackbarHostState() }

    val secretState = rememberSecretViewModel { GeminiSetupSecretViewModel() }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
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
    var coolingBackupCount by remember { mutableIntStateOf(0) }
    var hasReadyLocalModel by remember { mutableStateOf(false) }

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
                "${fallbackCfg.presetId} · ${fallbackCfg.modelName} · ${keyManager.getMaskedFallbackApiKey()}"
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
        val fallbackCfg = status[5] as? FallbackProviderConfig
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

    LaunchedEffect(keyManager) { refreshKeyStatus() }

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
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    refreshKeyStatus()
                    snackbarHostState.showSnackbar("Verified & saved (${result.modelName}).")
                }
            } finally {
                isVerifying = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("gemini_setup_screen")
    ) {
        VisualVibe.LiquidBackground()

        Column(modifier = Modifier.fillMaxSize()) {
            MaxTopBar(
                title = "AI Providers & Models",
                subtitle = if (hasCustomKey) activeModelName.ifBlank { "Gemini active" } else "Configure BYOK or offline LLM",
                onBack = onBack,
                trailing = {
                    IconButton(onClick = { showSecurityInfoDialog = true }) {
                        Icon(Icons.Rounded.Lock, "Encryption info", tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onNavigateToEval) {
                        Icon(Icons.Rounded.Analytics, "Evaluation dashboard", tint = colors.accentText, modifier = Modifier.size(20.dp))
                    }
                }
            )

            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = MaxSpacing.readingMaxWidth)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.sm)
                        .animateContentSize(),
                    verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                ) {
                    // 6-Tier Live Failover Visualizer
                    StudioGlassCard(activeRim = hasCustomKey, contentPadding = MaxSpacing.lg) {
                        Column(verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "6-Tier Failover Pipeline",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = s.textPrimary
                                )
                                StatusPillBadge(
                                    label = "₹0 BYOK",
                                    containerColor = s.pillActive,
                                    contentColor = s.accentEnd
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FailoverTierChip("T0 Local Cmd", active = true)
                                FailoverTierChip("T1 Primary Key", active = hasCustomKey)
                                FailoverTierChip(
                                    label = if (coolingBackupCount > 0) "T2 Backups (${backupKeysMasked.size}, $coolingBackupCount cool)" else "T2 Backups (${backupKeysMasked.size})",
                                    active = backupKeysMasked.isNotEmpty()
                                )
                                FailoverTierChip(
                                    label = if (isFallbackCoolingDown) "T3 Fallback (cool)" else "T3 Fallback",
                                    active = isFallbackConfigured
                                )
                                FailoverTierChip("T4 Offline LLM", active = hasReadyLocalModel)
                            }
                        }
                    }

                    // Clean 3-tab switcher
                    MaxSegmentedBar(
                        options = listOf("Cloud Keys", "Fallback", "Offline"),
                        selectedIndex = selectedTab,
                        onSelect = { selectedTab = it }
                    )

                    when (selectedTab) {
                        0 -> {
                            GroupedSectionHeader("Primary Gemini Key")
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .spatialCard(shape = RoundedCornerShape(MaxRadii.group))
                                    .padding(MaxSpacing.lg),
                                verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                                ) {
                                    IconWell(
                                        icon = Icons.Rounded.Key,
                                        containerColor = if (hasCustomKey) colors.successContainer else colors.accentSubtle,
                                        tint = if (hasCustomKey) colors.success else colors.accentText
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (hasCustomKey) maskedKeySummary else "No primary key configured",
                                            style = MaxTypographyExtras.TabularMetric,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = if (hasCustomKey) "Model: ${activeModelName.ifBlank { "Auto" }}" else "Keys stay encrypted locally in KeyStore.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = secretState.apiKeyInput,
                                    onValueChange = { secretState.apiKeyInput = it; pingResult = null },
                                    label = { Text("Paste Gemini API Key") },
                                    singleLine = true,
                                    visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { verifyAndSave() }),
                                    trailingIcon = {
                                        IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                            Icon(
                                                imageVector = if (isPasswordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = if (isPasswordVisible) "Hide API key" else "Show API key"
                                            )
                                        }
                                    },
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                when (val res = pingResult) {
                                    is GeminiPingResult.Verified -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(MaxRadii.control))
                                                .background(colors.successContainer)
                                                .padding(MaxSpacing.md),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                                        ) {
                                            Icon(Icons.Rounded.CheckCircle, null, tint = colors.success, modifier = Modifier.size(18.dp))
                                            Text(
                                                text = "Connected with ${res.modelName}. Encrypted on-device.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onSuccessContainer
                                            )
                                        }
                                    }
                                    is GeminiPingResult.Failed -> {
                                        MaxErrorBanner(message = res.message, actionLabel = null)
                                    }
                                    null -> Unit
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                                ) {
                                    MaxPrimaryButton(
                                        text = "Verify & Save Key",
                                        isLoading = isVerifying,
                                        onClick = ::verifyAndSave,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MaxSecondaryButton(
                                        text = "Get Free Key",
                                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                        onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, "https://aistudio.google.com/app/apikey".toUri()))
                                            }
                                        }
                                    )
                                }

                                if (hasCustomKey) {
                                    MaxDestructiveButton(
                                        text = "Remove Personal Key",
                                        icon = Icons.Rounded.DeleteOutline,
                                        onClick = {
                                            coroutineScope.launch {
                                                withContext(Dispatchers.IO) { keyManager.clearApiKey() }
                                                refreshKeyStatus()
                                                snackbarHostState.showSnackbar("Primary key removed.")
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            GroupedSectionHeader("Backup Key Pool (Auto-Rotation)")
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .spatialCard(shape = RoundedCornerShape(MaxRadii.group))
                                    .padding(MaxSpacing.lg),
                                verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                            ) {
                                if (backupKeysMasked.isEmpty()) {
                                    Text(
                                        text = "Add up to 5 extra Gemini keys. If Primary hits a 429 quota limit, MAX AI rotates automatically in milliseconds.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(s.wellRadius))
                                            .background(s.well)
                                            .border(0.75.dp, s.borderSubtle, RoundedCornerShape(s.wellRadius))
                                    ) {
                                        backupKeysMasked.forEachIndexed { idx, masked ->
                                            if (idx > 0) StudioDivider(startInset = MaxSpacing.lg)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = MaxSpacing.md, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "#${idx + 1} · $masked",
                                                    style = MaxTypographyExtras.TabularLabel,
                                                    color = s.textPrimary
                                                )
                                                IconButton(
                                                    onClick = {
                                                        coroutineScope.launch {
                                                            withContext(Dispatchers.IO) { keyManager.removeBackupApiKeyAt(idx) }
                                                            refreshKeyStatus()
                                                        }
                                                    },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(Icons.Rounded.DeleteOutline, "Remove backup key", tint = colors.dangerText, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = secretState.backupKeyInput,
                                    onValueChange = { secretState.backupKeyInput = it; backupStatusNotice = null },
                                    label = { Text("Add backup Gemini key") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (!backupStatusNotice.isNullOrBlank()) {
                                    Text(
                                        text = backupStatusNotice.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.accentText
                                    )
                                }

                                MaxSecondaryButton(
                                    text = if (isVerifyingBackup) "Verifying..." else "Verify & Add Backup Key",
                                    enabled = !isVerifyingBackup,
                                    onClick = {
                                        val candidate = secretState.backupKeyInput.trim()
                                        val err = validateGeminiApiKeyInput(candidate)
                                        if (err != null) {
                                            backupStatusNotice = err
                                            return@MaxSecondaryButton
                                        }
                                        keyboard?.hide()
                                        isVerifyingBackup = true
                                        coroutineScope.launch {
                                            try {
                                                val pipeline = withContext(Dispatchers.IO) { keyManager.getOrderedModelPipeline() }
                                                when (val res = verifyPipeline(candidate, pipeline)) {
                                                    is GeminiPingResult.Verified -> {
                                                        val added = withContext(Dispatchers.IO) { keyManager.addBackupApiKey(candidate) }
                                                        secretState.backupKeyInput = ""
                                                        refreshKeyStatus()
                                                        backupStatusNotice = if (added) "Backup key added (${res.modelName})." else "Key already saved or pool full."
                                                    }
                                                    is GeminiPingResult.Failed -> backupStatusNotice = res.message
                                                }
                                            } finally {
                                                isVerifyingBackup = false
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        1 -> {
                            GroupedSectionHeader("Secondary Free-Tier Cloud Fallback (PII-Masked)")
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .spatialCard(shape = RoundedCornerShape(MaxRadii.group))
                                    .padding(MaxSpacing.lg),
                                verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                            ) {
                                if (isFallbackConfigured) {
                                    Text(
                                        text = "Active: $fallbackSummaryText",
                                        style = MaxTypographyExtras.TabularLabel,
                                        color = colors.success
                                    )
                                }
                                Text(
                                    text = "Automatically activates if all Gemini keys are exhausted. Prompts are sanitized via PiiMaskingEngine before leaving device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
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
                                            label = { Text(preset.displayName) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = s.pillActive,
                                                selectedLabelColor = s.accentEnd
                                            )
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = fallbackBaseUrl,
                                    onValueChange = { fallbackBaseUrl = it },
                                    label = { Text("OpenAI-compatible Base URL") },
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
                                    label = { Text("Provider API key") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                MaxPrimaryButton(
                                    text = "Save Backup Provider",
                                    onClick = {
                                        val url = fallbackBaseUrl.trim()
                                        val model = fallbackModelInput.trim()
                                        val key = secretState.fallbackApiKeyInput.trim()
                                        if (url.isEmpty() || model.isEmpty() || key.length < 10) {
                                            coroutineScope.launch { snackbarHostState.showSnackbar("Enter valid URL, model ID, and API key.") }
                                            return@MaxPrimaryButton
                                        }
                                        coroutineScope.launch {
                                            withContext(Dispatchers.IO) {
                                                keyManager.saveFallbackProvider(selectedPresetId, url, key, model)
                                            }
                                            secretState.fallbackApiKeyInput = ""
                                            refreshKeyStatus()
                                            snackbarHostState.showSnackbar("Backup provider saved.")
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (isFallbackConfigured) {
                                    MaxDestructiveButton(
                                        text = "Clear Backup Provider",
                                        onClick = {
                                            coroutineScope.launch {
                                                withContext(Dispatchers.IO) { keyManager.clearFallbackProvider() }
                                                refreshKeyStatus()
                                                snackbarHostState.showSnackbar("Backup provider cleared.")
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        else -> {
                            GroupedSectionHeader("On-Device Offline Models")
                            LocalModelCatalogCard(
                                onStatusMessage = { msg ->
                                    coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                onModelsChanged = {
                                    coroutineScope.launch { refreshKeyStatus() }
                                }
                            )
                        }
                    }
                    Spacer(Modifier.size(MaxSpacing.lg))
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(MaxSpacing.lg)
        )
    }

    if (showSecurityInfoDialog) {
        AlertDialog(
            onDismissRequest = { showSecurityInfoDialog = false },
            containerColor = s.sheetSurface,
            titleContentColor = s.textPrimary,
            textContentColor = s.textSecondary,
            shape = RoundedCornerShape(s.cardRadius),
            title = { Text("Hardware Key Encryption") },
            text = { Text("Vault: $encryptionInfoText\n\nAPI keys are never sent to MAX AI servers and never stored in plain SavedState Bundles.") },
            confirmButton = {
                TextButton(onClick = { showSecurityInfoDialog = false }) {
                    Text("Got it", color = s.accentEnd, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun FailoverTierChip(label: String, active: Boolean) {
    val colors = MaxTheme.colors
    val s = rememberStudioTokens()
    Surface(
        shape = CircleShape,
        color = if (active) colors.successContainer else s.well,
        border = BorderStroke(0.75.dp, if (active) colors.success.copy(alpha = 0.34f) else s.borderSubtle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(if (active) colors.success else s.textMuted, CircleShape)
            )
            Text(
                text = label,
                style = MaxTypographyExtras.TabularLabel,
                color = if (active) colors.onSuccessContainer else s.textSecondary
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
        GeminiPingResult.Failed("API key was rejected as invalid. Check the pasted key in Google AI Studio.")
    } catch (_: GeminiQuotaExceededException) {
        GeminiPingResult.Failed("Gemini quota limit reached right now. Wait a moment and try verifying again.")
    } catch (e: GeminiModelUnavailableException) {
        GeminiPingResult.Failed("No active Gemini model was available for this key (${e.message ?: "unavailable"}).")
    } catch (_: java.io.IOException) {
        GeminiPingResult.Failed("Could not reach Gemini API. Check your internet connection and retry.")
    } catch (e: Exception) {
        GeminiPingResult.Failed(
            e.message?.takeIf { it.isNotBlank() }?.let { "Could not verify key against Gemini models: $it" }
                ?: "Could not verify key. Check your internet connection and key permissions."
        )
    }
}
