package com.maxai.jarvis.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.maxai.jarvis.ui.design.MaxTopBar
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.spatialCard

@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    val colors = MaxTheme.colors
    Box(modifier = Modifier.fillMaxSize()) {
        VisualVibe.LiquidBackground()
        Column(modifier = Modifier.fillMaxSize()) {
            MaxTopBar(
                title = "Privacy Policy",
                subtitle = "Local-first architecture & BYOK disclosure",
                onBack = onBack
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(
                    modifier = Modifier
                        .widthIn(max = MaxSpacing.readingMaxWidth)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                ) {
                    LegalCardSection(
                        title = "1. Local-First Encrypted Storage",
                        body = "MAX AI / JARVIS stores conversations, custom workflows, knowledge entries, and account records exclusively on your device inside an AES-256 SQLCipher encrypted Room database. No MAX AI backend server collects, sells, or indexes your personal data."
                    )
                    LegalCardSection(
                        title = "2. API Keys & Bring-Your-Own-Key (BYOK)",
                        body = "Your Gemini API key and any optional secondary provider keys are stored locally using hardware-backed Android KeyStore encryption. Keys are sent only directly to the provider endpoint you select during inference or verification."
                    )
                    LegalCardSection(
                        title = "3. PII Masking & Cloud Requests",
                        body = "Accessibility screen context, Tier 3 secondary cloud fallback requests, and diagnostic bug reports are masked via PiiMaskingEngine (redacting emails, phone numbers, card patterns, UPI VPAs, OTPs, and secret tokens). Direct primary Gemini chat sends the active user prompt so the model can answer accurately."
                    )
                    LegalCardSection(
                        title = "4. Sensitive Apps & Clipboard Safety",
                        body = "Automation automatically halts inside recognized banking, payment, and sensitive packages. Android EXTRA_IS_SENSITIVE clipboard items are skipped and previews are masked."
                    )
                    LegalCardSection(
                        title = "5. Microphone & Offline Wake Word",
                        body = "Wake-word detection (\"Hey Max\") processes audio locally on-device using Vosk. No continuous audio stream is uploaded to external servers."
                    )
                    LegalCardSection(
                        title = "6. Your Control & Data Erasure",
                        body = "You can erase all local chat history, knowledge entries, and cached state anytime from Settings -> Erase Local Memory, or uninstall the app to remove all local app data."
                    )
                    Text(
                        text = "Questions? Contact support@maxaiassistant.com.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                        modifier = Modifier.padding(horizontal = MaxSpacing.xs)
                    )
                    Spacer(Modifier.height(MaxSpacing.lg))
                }
            }
        }
    }
}

@Composable
internal fun LegalCardSection(title: String, body: String) {
    val colors = MaxTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .spatialCard(shape = RoundedCornerShape(MaxRadii.card))
            .padding(MaxSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )
    }
}
