package com.maxai.jarvis.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.adaptiveGlass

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
                        LegalSectionCard(
                            title = "1. Local-First Data Storage",
                            body = "MAX AI stores your chat messages, learned commands, profile details, and knowledge base inside an encrypted local SQLCipher Room database and Android KeyStore-backed EncryptedSharedPreferences. We do not operate proprietary cloud accounts or sell telemetry."
                        )
                        LegalSectionCard(
                            title = "2. Accessibility, Screen & Clipboard Usage",
                            body = "When you grant Android Accessibility access, MAX AI inspects visible UI hierarchies strictly during active user-initiated commands (or explicit automation chains) and pauses inside banking/payment apps. During an active voice session, copied text can surface masked quick-action pills (\"Text copied\") and provide sanitized context to your next command; Android 13+ skips clips marked sensitive, whereas Android 10–12 cannot auto-detect sensitive copies."
                        )
                        LegalSectionCard(
                            title = "3. Gemini API Transmission",
                            body = "When you configure a Gemini API key and issue an AI request, only the active prompt and requested context are sent directly over HTTPS to Google's Generative Language API using your key. You can inspect or change prompt instructions in AI Evaluation."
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
internal fun LegalSectionCard(title: String, body: String) {
    val colors = MaxTheme.colors
    val cardShape = RoundedCornerShape(MaxRadii.card)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .adaptiveGlass(shape = cardShape),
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
