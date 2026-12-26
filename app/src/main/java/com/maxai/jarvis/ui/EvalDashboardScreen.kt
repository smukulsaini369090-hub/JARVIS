package com.maxai.jarvis.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxai.jarvis.ui.components.GroupedSectionHeader
import com.maxai.jarvis.ui.components.IconWell
import com.maxai.jarvis.ui.design.MaxSecondaryButton
import com.maxai.jarvis.ui.design.MaxSegmentedBar
import com.maxai.jarvis.ui.design.MaxTopBar
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.spatialCard
import com.maxai.jarvis.util.PromptVersion
import com.maxai.jarvis.util.SystemPromptRegistry
import kotlinx.coroutines.launch

@Composable
fun EvalDashboardScreen(
    promptRegistry: SystemPromptRegistry,
    onBack: () -> Unit
) {
    val activeVersion by promptRegistry.activeVersion.collectAsStateWithLifecycle()
    val metrics by promptRegistry.latestMetrics.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val colors = MaxTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }
    var showPromptPreview by rememberSaveable { mutableStateOf(false) }

    val previewPrompt = remember(activeVersion) {
        promptRegistry.buildPrompt(
            personaPrompt = "You are MAX AI, a concise Android assistant.",
            memory = "Prefers Spotify for music playback.",
            history = "User asked about Bluetooth.",
            entityContext = "{\"accessibilityEnabled\": true}",
            command = "Turn on Bluetooth and play Acoustic Focus on Spotify"
        )
    }

    val versions = PromptVersion.entries
    val labels = versions.map {
        when (it) {
            PromptVersion.VERSION_A_VERBOSE -> "Detailed"
            PromptVersion.VERSION_B_CONCISE -> "Concise"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("eval_dashboard_screen")
    ) {
        VisualVibe.LiquidBackground()
        Column(modifier = Modifier.fillMaxSize()) {
            MaxTopBar(
                title = "AI Eval & Prompt A/B",
                subtitle = "Latency & token telemetry",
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
                    GroupedSectionHeader("Active Prompt Strategy")
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .spatialCard(shape = RoundedCornerShape(MaxRadii.group))
                            .padding(MaxSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                    ) {
                        MaxSegmentedBar(
                            options = labels,
                            selectedIndex = versions.indexOf(activeVersion).coerceAtLeast(0),
                            onSelect = { idx -> promptRegistry.setVersion(versions[idx]) }
                        )
                        Text(
                            text = when (activeVersion) {
                                PromptVersion.VERSION_A_VERBOSE -> "Gives the AI step-by-step guidance for tricky multi-step screen tasks."
                                PromptVersion.VERSION_B_CONCISE -> "Shorter system instructions for faster replies and lower token usage."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                    ) {
                        EvalMetricCard(
                            icon = Icons.Rounded.Speed,
                            label = "Last Latency",
                            value = if (metrics.lastLatencyMs > 0L) "${metrics.lastLatencyMs} ms" else "Pending",
                            subtitle = if (metrics.lastLatencyMs > 0L) "LLM roundtrip" else "Send a command first",
                            modifier = Modifier.weight(1f)
                        )
                        EvalMetricCard(
                            icon = Icons.Rounded.Memory,
                            label = "Prompt Size",
                            value = if (metrics.estimatedTokens > 0) "${metrics.estimatedTokens} tok" else "~${previewPrompt.length / 4} tok",
                            subtitle = if (metrics.estimatedTokens > 0) "Measured turn" else "Template estimate",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    GroupedSectionHeader("Compiled Prompt Preview")
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .spatialCard(shape = RoundedCornerShape(MaxRadii.group))
                            .padding(MaxSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                    ) {
                        Text(
                            text = "${activeVersion.title} · ${previewPrompt.length} chars",
                            style = MaxTypographyExtras.TabularLabel,
                            color = colors.textMuted
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm), modifier = Modifier.fillMaxWidth()) {
                            MaxSecondaryButton(
                                text = if (showPromptPreview) "Hide Preview" else "Inspect Prompt",
                                onClick = { showPromptPreview = !showPromptPreview },
                                modifier = Modifier.weight(1f)
                            )
                            MaxSecondaryButton(
                                text = "Copy",
                                icon = Icons.Rounded.ContentCopy,
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clip = ClipData.newPlainText("Sample Prompt Preview", previewPrompt)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        clip.description.extras = PersistableBundle().apply {
                                            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                                        }
                                    }
                                    cm?.setPrimaryClip(clip)
                                    coroutineScope.launch { snackbarHostState.showSnackbar("Sample prompt copied") }
                                }
                            )
                        }
                        if (showPromptPreview) {
                            Text(
                                text = previewPrompt,
                                style = MaxTypographyExtras.CodeBlock,
                                color = colors.textPrimary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .spatialCard(shape = RoundedCornerShape(MaxRadii.control), containerColor = colors.codeBackground)
                                    .padding(MaxSpacing.md)
                            )
                        }
                    }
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

@Composable
private fun EvalMetricCard(
    icon: ImageVector,
    label: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val colors = MaxTheme.colors
    Column(
        modifier = modifier
            .spatialCard(shape = RoundedCornerShape(MaxRadii.bento))
            .padding(MaxSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
    ) {
        IconWell(icon, colors.accentSubtle, colors.accentText, size = 34.dp, iconSize = 18.dp)
        Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
        }
    }
}
