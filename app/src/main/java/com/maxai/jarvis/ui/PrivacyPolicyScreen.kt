package com.maxai.jarvis.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.components.GroupedInsetContainer
import com.maxai.jarvis.ui.components.GroupedInsetDivider
import com.maxai.jarvis.ui.components.GroupedSectionHeader
import com.maxai.jarvis.ui.components.IconWell
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.groupedInsetCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    val colors = MaxTheme.colors
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Privacy Policy",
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

            SelectionContainer {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = MaxSpacing.readingMaxWidth)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                    ) {
                        GroupedSectionHeader(title = "TL;DR — 4 Privacy Guarantees")
                        GroupedInsetContainer {
                            PrivacyGuaranteeRow(Icons.Rounded.Lock, "Encrypted on-device SQLCipher & Android KeyStore storage")
                            GroupedInsetDivider()
                            PrivacyGuaranteeRow(Icons.Rounded.VisibilityOff, "Zero third-party telemetry, ads, or proprietary cloud accounts")
                            GroupedInsetDivider()
                            PrivacyGuaranteeRow(Icons.Rounded.Security, "Accessibility is optional and auto-pauses inside banking apps")
                            GroupedInsetDivider()
                            PrivacyGuaranteeRow(Icons.Rounded.DeleteSweep, "One-tap local wipe deletes chats, logs & keys (models stay)")
                        }
                        GroupedSectionHeader(title = "Full Policy")
                        LegalSectionCard(
                            title = "1. Local-First Data Storage",
                            body = "MAX AI stores your chat messages, learned commands, profile details, and knowledge base inside an encrypted local SQLCipher Room database and Android KeyStore-backed EncryptedSharedPreferences. We do not operate proprietary cloud accounts or sell telemetry."
                        )
                        LegalSectionCard(
                            title = "2. Accessibility, Screen & Clipboard Usage",
                            body = "When you grant Android Accessibility access, MAX AI inspects visible UI hierarchies strictly during active user-initiated commands (or explicit automation chains) and pauses inside banking/payment apps. During an active voice session, copied text can surface masked quick-action pills (\"Text copied\") and provide sanitized context to your next command; Android 13+ skips clips marked sensitive, whereas Android 10–12 cannot auto-detect sensitive copies."
                        )
                        LegalSectionCard(
                            title = "3. Cloud AI API Transmission (BYOK)",
                            body = "When you configure a Gemini API key (or optional backup Gemini keys) and issue an AI request, only the active prompt and budgeted context are sent directly over HTTPS to Google's Generative Language API using your key. If you also configure an optional secondary OpenAI-compatible backup provider (Groq, Cerebras, OpenRouter, or custom HTTPS endpoint), MAX AI automatically passes outbound prompts and history through PiiMaskingEngine before HTTPS transmission. When offline, MAX AI short-circuits cloud requests locally. You can inspect or change prompt instructions in AI Evaluation."
                        )
                        LegalSectionCard(
                            title = "4. Complete Local Wipe & User Control",
                            body = "Using \"Wipe local data\" in Settings or Profile deletes local chat transcripts, memory/knowledge tables, custom actions, cached profile credentials, diagnostic logs, transient clipboard text, and stored Gemini API keys immediately. Offline downloaded models are kept on this device."
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyGuaranteeRow(icon: ImageVector, label: String) {
    val colors = MaxTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconWell(
            icon = icon,
            containerColor = colors.successContainer,
            tint = colors.onSuccessContainer,
            size = 28.dp,
            iconSize = 16.dp
        )
        Spacer(Modifier.width(MaxSpacing.md))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary
        )
    }
}

@Composable
internal fun LegalSectionCard(title: String, body: String) {
    val colors = MaxTheme.colors
    val cardShape = RoundedCornerShape(MaxRadii.group)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .groupedInsetCard(shape = cardShape),
        shape = cardShape,
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier.padding(MaxSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.accentText,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }
    }
}
