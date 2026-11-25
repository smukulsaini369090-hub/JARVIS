package com.maxai.jarvis.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe

/**
 * Step 1 starter shell for Route.Chat so every navigation entry from Settings is live and
 * functional prior to wiring streaming ChatViewModel and MarkdownRenderer in Step 3.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    onBack: () -> Unit,
    onOpenCommandLibrary: () -> Unit,
    onOpenGeminiSetup: () -> Unit
) {
    val colors = MaxTheme.colors

    Box(modifier = Modifier.fillMaxSize()) {
        VisualVibe.LiquidBackground()

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "MAX AI Chat",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.size(7.dp),
                                    shape = CircleShape,
                                    color = colors.accentText
                                ) {}
                                Text(
                                    text = "Workspace ready",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.size(MaxSpacing.touchTargetMin)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to settings",
                                tint = colors.textPrimary
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.surface.copy(alpha = 0.92f),
                        titleContentColor = colors.textPrimary
                    )
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .padding(horizontal = MaxSpacing.screenHorizontal)
                        .widthIn(max = MaxSpacing.readingMaxWidth)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(MaxRadii.card),
                    color = colors.surfaceRaised,
                    border = BorderStroke(1.dp, colors.borderHairline)
                ) {
                    Column(
                        modifier = Modifier.padding(MaxSpacing.xxl),
                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                    ) {
                        Text(
                            text = "Conversational workspace initialized",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "This OLED Obsidian workspace is connected to your Navigation 3 flow. Streaming Gemini chat, code-block markdown, and Room v6 conversation storage arrive in Step 3.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(MaxSpacing.xs))
                        Button(
                            onClick = onOpenGeminiSetup,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                            shape = RoundedCornerShape(MaxRadii.control),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            )
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(MaxSpacing.sm))
                            Text("Check Cloud Key setup")
                        }
                        OutlinedButton(
                            onClick = onOpenCommandLibrary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                            shape = RoundedCornerShape(MaxRadii.control),
                            border = BorderStroke(1.dp, colors.borderStrong),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary)
                        ) {
                            Icon(Icons.Rounded.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(MaxSpacing.sm))
                            Text("Browse Command Library")
                        }
                    }
                }
            }
        }
    }
}
