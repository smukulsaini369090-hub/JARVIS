package com.maxai.jarvis.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.adaptiveGlass
import com.maxai.jarvis.util.PromptVersion
import com.maxai.jarvis.util.SystemPromptRegistry
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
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

    val cardShape = RoundedCornerShape(MaxRadii.card)
    val previewPrompt = remember(activeVersion) {
        promptRegistry.buildPrompt(
            personaPrompt = "You are MAX AI, a concise Android assistant.",
            memory = "Prefers Spotify for music playback.",
            history = "User asked about Bluetooth.",
            entityContext = "{\"accessibilityEnabled\": true}",
            command = "Turn on Bluetooth and play Acoustic Focus on Spotify"
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("eval_dashboard_screen"),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "AI Eval & Prompt A/B",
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
                    // Strategy Toggle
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
                                Icon(Icons.Rounded.Psychology, contentDescription = null, tint = colors.accentText)
                                Spacer(Modifier.width(MaxSpacing.sm))
                                Text(
                                    text = "System Prompt Strategy",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                    modifier = Modifier.semantics { heading() }
                                )
                            }

                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                val versions = PromptVersion.entries
                                versions.forEachIndexed { index, version ->
                                    val label = when (version) {
                                        PromptVersion.VERSION_A_VERBOSE -> "Detailed"
                                        PromptVersion.VERSION_B_CONCISE -> "Shorter & faster"
                                    }
                                    SegmentedButton(
                                        selected = activeVersion == version,
                                        onClick = { promptRegistry.setVersion(version) },
                                        shape = SegmentedButtonDefaults.itemShape(index = index, count = versions.size),
                                        colors = SegmentedButtonDefaults.colors(
                                            activeContainerColor = colors.accentSubtle,
                                            activeContentColor = colors.onAccentSubtle,
                                            inactiveContainerColor = colors.surfaceRaised,
                                            inactiveContentColor = colors.textSecondary
                                        ),
                                        modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                                    ) {
                                        Text(
                                            text = label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Text(
                                text = when (activeVersion) {
                                    PromptVersion.VERSION_A_VERBOSE ->
                                        "Gives the AI more step-by-step guidance for tricky multi-step screen tasks."
                                    PromptVersion.VERSION_B_CONCISE ->
                                        "Shorter system instructions for faster replies and lower API token usage."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }

                    // Telemetry Cards
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                    ) {
                        EvalMetricTile(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Rounded.Speed,
                            label = "Last Latency",
                            value = if (metrics.lastLatencyMs > 0L) "${metrics.lastLatencyMs} ms" else "Pending",
                            subtitle = if (metrics.lastLatencyMs > 0L) "Last LLM roundtrip" else "Send a command first"
                        )
                        EvalMetricTile(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Rounded.Memory,
                            label = "Prompt Size",
                            value = if (metrics.estimatedTokens > 0) "${metrics.estimatedTokens} tok" else "~${previewPrompt.length / 4} tok",
                            subtitle = if (metrics.estimatedTokens > 0) "Measured turn" else "Estimated template"
                        )
                    }

                    // Prompt Template Inspector
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .adaptiveGlass(shape = cardShape),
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
                                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = colors.accentText)
                                Spacer(Modifier.width(MaxSpacing.sm))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Example preview (sample data, not your history)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "${activeVersion.title} • ${previewPrompt.length} chars",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        val clip = ClipData.newPlainText("Sample Prompt Preview", previewPrompt)
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            clip.description.extras = PersistableBundle().apply {
                                                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                                            }
                                        }
                                        clipboard?.setPrimaryClip(clip)
                                        coroutineScope.launch {
                                            val msg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                "Sample template copied (hidden in clipboard preview)"
                                            } else {
                                                "Sample template copied"
                                            }
                                            snackbarHostState.showSnackbar(msg)
                                        }
                                    },
                                    modifier = Modifier.size(MaxSpacing.touchTargetMin)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy active prompt template",
                                        tint = colors.accentText
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { showPromptPreview = !showPromptPreview },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                shape = RoundedCornerShape(MaxRadii.control),
                                border = BorderStroke(1.dp, colors.borderStrong)
                            ) {
                                Text(
                                    text = if (showPromptPreview) "Hide Compiled Prompt" else "Inspect Compiled Prompt",
                                    color = colors.textPrimary
                                )
                            }

                            if (showPromptPreview) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(MaxRadii.control),
                                    color = colors.codeBackground,
                                    border = BorderStroke(1.dp, colors.borderHairline)
                                ) {
                                    SelectionContainer {
                                        Text(
                                            text = previewPrompt,
                                            style = MaxTypographyExtras.CodeBlock,
                                            color = colors.textSecondary,
                                            modifier = Modifier.padding(MaxSpacing.md)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EvalMetricTile(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    subtitle: String
) {
    val colors = MaxTheme.colors
    val cardShape = RoundedCornerShape(MaxRadii.card)
    Surface(
        modifier = modifier
            .adaptiveGlass(shape = cardShape)
            .semantics(mergeDescendants = true) {},
        shape = cardShape,
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier.padding(MaxSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
        ) {
            Icon(icon, contentDescription = null, tint = colors.accentText, modifier = Modifier.size(20.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
            Text(
                text = value,
                style = MaxTypographyExtras.TabularMetric,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
        }
    }
}
