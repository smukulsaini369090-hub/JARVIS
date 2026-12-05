package com.maxai.jarvis.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TermsOfServiceScreen(onBack: () -> Unit) {
    val colors = MaxTheme.colors
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Terms of Service",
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
                            title = "1. Authorized Device Use",
                            body = "MAX AI is provided for personal automation and productivity on devices you own or administer. Do not use UI automation or messaging integrations for spam, unauthorized access, or policy violations."
                        )
                        LegalSectionCard(
                            title = "2. Human-in-the-Loop Responsibility",
                            body = "Sensitive actions (including external messages, calls, and payments) require explicit confirmation before dispatch. You remain responsible for reviewing automated actions and API outputs before approving them."
                        )
                        LegalSectionCard(
                            title = "3. Bring-Your-Own API Keys & Quotas",
                            body = "Usage of Google Gemini models relies on your configured API key and is governed by Google's Generative AI terms, rate limits, and billing policies."
                        )
                        LegalSectionCard(
                            title = "4. Software Provided As-Is",
                            body = "While MAX AI includes safety timeouts and confirmation checks, software behavior depends on device manufacturer permissions, Android updates, and third-party app layouts."
                        )
                    }
                }
            }
        }
    }
}
