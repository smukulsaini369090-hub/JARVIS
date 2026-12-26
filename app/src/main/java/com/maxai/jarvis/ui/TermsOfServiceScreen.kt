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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.maxai.jarvis.ui.design.MaxTopBar
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.VisualVibe

@Composable
fun TermsOfServiceScreen(onBack: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        VisualVibe.LiquidBackground()
        Column(modifier = Modifier.fillMaxSize()) {
            MaxTopBar(
                title = "Terms of Service",
                subtitle = "Usage boundaries & BYOK terms",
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
                        title = "1. Acceptance of Terms",
                        body = "By using MAX AI / JARVIS, you agree to operate device automation and third-party AI APIs responsibly and in compliance with applicable laws and provider terms."
                    )
                    LegalCardSection(
                        title = "2. Bring-Your-Own-Key Responsibility",
                        body = "You supply and manage your own API keys (such as Google Gemini, Groq, Cerebras, or OpenRouter). Any usage quotas, rate limits, or billing decisions remain directly between you and your chosen provider."
                    )
                    LegalCardSection(
                        title = "3. Automation Safety",
                        body = "Voice and Accessibility actions are provided as-is. Always review critical confirmation prompts (messages, calls, settings edits) before approving."
                    )
                    LegalCardSection(
                        title = "4. Optional On-Device Models",
                        body = "Optional local LLMs downloaded from the in-app catalog remain subject to each model publisher's open-weight license and your device's hardware limits."
                    )
                    LegalCardSection(
                        title = "5. No Warranty",
                        body = "MAX AI / JARVIS is provided without warranty of uninterrupted availability, particularly when external cloud APIs or OEM battery savers restrict background execution."
                    )
                    Spacer(Modifier.height(MaxSpacing.lg))
                }
            }
        }
    }
}
