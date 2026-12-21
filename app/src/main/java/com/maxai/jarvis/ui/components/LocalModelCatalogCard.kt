package com.maxai.jarvis.ui.components

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import com.maxai.jarvis.util.CompatibilityManager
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.VisualVibe.groupedInsetCard
import com.maxai.jarvis.util.LocalModelCatalog
import com.maxai.jarvis.util.LocalModelEntry
import com.maxai.jarvis.util.MessageParser
import com.maxai.jarvis.util.ModelDownloadService
import com.maxai.jarvis.util.ModelDownloadState
import com.maxai.jarvis.util.ModelDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Self-contained Wi-Fi-aware catalog card for optional on-demand local LLMs.
 * Keeps base APKs compact while exposing Download / Pause / Resume / Cancel / Delete controls
 * with strict HTTPS allowlisting and fail-closed SHA-256 verification metadata.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalModelCatalogCard(
    onStatusMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    onModelsChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val colors = MaxTheme.colors
    val scope = rememberCoroutineScope()

    val downloadState by ModelDownloader.downloadState.collectAsStateWithLifecycle()
    val catalog = remember { ModelDownloader.getCatalog() }
    val llmSupported = remember(context) { CompatibilityManager.isLlmSupported(context) }

    val memorySnapshot = remember(context) {
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            Pair(info.totalMem / (1024L * 1024L), info.availMem / (1024L * 1024L))
        }.getOrDefault(0L to 0L)
    }
    val totalRamMb = memorySnapshot.first
    val availRamMb = memorySnapshot.second

    var wifiOnly by rememberSaveable { mutableStateOf(true) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var downloadedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var partialBytesById by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var activeModelId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(downloadState, refreshTick) {
        val snapshot = withContext(Dispatchers.IO) {
            val ready = catalog.filter { ModelDownloader.isModelDownloaded(context, it) }.map { it.id }.toSet()
            val partials = catalog.associate { it.id to ModelDownloader.getPartialDownloadBytes(context, it) }
            val active = ModelDownloader.getActiveModelId(context)
            Triple(ready, partials, active)
        }
        downloadedIds = snapshot.first
        partialBytesById = snapshot.second
        activeModelId = snapshot.third
        onModelsChanged()
    }

    val isWifiConnected = remember(context, downloadState, wifiOnly, refreshTick) {
        ModelDownloader.isUnmeteredOrWifiConnected(context)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .groupedInsetCard(shape = RoundedCornerShape(MaxRadii.group))
            .testTag("local_model_catalog_card"),
        shape = RoundedCornerShape(MaxRadii.group),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier.padding(MaxSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
        ) {
            Text(
                text = "On-Device Local Models",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Text(
                text = if (llmSupported) {
                    "Android ${Build.VERSION.RELEASE} • $availRamMb MB free / $totalRamMb MB RAM. Optional downloads verify SHA-256 before activation."
                } else {
                    "Requires Android 11+ (API 30) and ≥ 400 MB free RAM. Deterministic offline commands still run with zero model download."
                },
                style = MaxTypographyExtras.TabularLabel,
                color = colors.textSecondary
            )
            if (totalRamMb > 0L) {
                LinearProgressIndicator(
                    progress = { (availRamMb.toFloat() / totalRamMb.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(MaxRadii.pill)),
                    color = if (availRamMb >= 400L) colors.success else colors.warning,
                    trackColor = colors.surfaceElevated
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Wifi,
                    contentDescription = null,
                    tint = if (isWifiConnected) colors.success else colors.textMuted,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(MaxSpacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Wi-Fi Only Downloads",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (isWifiConnected) "Unmetered Wi-Fi detected" else "Metered / offline network",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isWifiConnected) colors.success else colors.textMuted
                    )
                }
                Switch(
                    checked = wifiOnly,
                    onCheckedChange = { wifiOnly = it }
                )
            }

            if (downloadState is ModelDownloadState.WaitingForWifi) {
                Text(
                    text = (downloadState as ModelDownloadState.WaitingForWifi).message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.warningText
                )
            } else if (downloadState is ModelDownloadState.Failed) {
                Text(
                    text = "Download failed: ${(downloadState as ModelDownloadState.Failed).reason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.dangerText
                )
            }

            val anyActiveDownload = downloadState is ModelDownloadState.Downloading ||
                downloadState is ModelDownloadState.Verifying

            catalog.forEach { entry ->
                val isDownloaded = entry.id in downloadedIds
                val isActive = activeModelId == entry.id ||
                    (activeModelId == null && isDownloaded && downloadedIds.firstOrNull() == entry.id)
                val eligible = LocalModelCatalog.isDeviceEligible(
                    sdkInt = Build.VERSION.SDK_INT,
                    totalRamMb = totalRamMb,
                    availableRamMb = availRamMb,
                    entry = entry
                )
                val savedBytes = partialBytesById[entry.id] ?: 0L
                val itemDownloading = downloadState as? ModelDownloadState.Downloading
                val itemPaused = downloadState as? ModelDownloadState.Paused
                val isThisDownloading = itemDownloading?.modelId == entry.id
                val isThisVerifying = (downloadState as? ModelDownloadState.Verifying)?.modelId == entry.id
                val isThisPaused = (itemPaused?.modelId == entry.id) || (savedBytes > 0L && !isThisDownloading && !isDownloaded)

                ModelCatalogItemRow(
                    entry = entry,
                    isDownloaded = isDownloaded,
                    isActive = isActive,
                    eligible = eligible,
                    isThisDownloading = isThisDownloading,
                    isThisVerifying = isThisVerifying,
                    isThisPaused = isThisPaused,
                    otherDownloadActive = anyActiveDownload && !isThisDownloading && !isThisVerifying,
                    progress = when {
                        isThisDownloading -> itemDownloading.progress
                        itemPaused?.modelId == entry.id -> itemPaused.progress
                        entry.sizeBytes > 0L && savedBytes > 0L -> (savedBytes.toFloat() / entry.sizeBytes.toFloat()).coerceIn(0f, 1f)
                        else -> 0f
                    },
                    downloadedBytes = when {
                        isThisDownloading -> itemDownloading.downloadedBytes
                        itemPaused?.modelId == entry.id -> itemPaused.downloadedBytes
                        else -> savedBytes
                    },
                    onDownloadOrResume = {
                        val waitingForWifi = wifiOnly && !ModelDownloader.isUnmeteredOrWifiConnected(context)
                        val started = runCatching {
                            ModelDownloadService.start(
                                context = context,
                                modelId = entry.id,
                                allowMetered = !wifiOnly
                            )
                        }
                        if (started.isSuccess) {
                            onStatusMessage(
                                resolveModelDownloadStatusMessage(
                                    displayName = entry.displayName,
                                    isResuming = isThisPaused,
                                    waitingForWifi = waitingForWifi
                                )
                            )
                        } else {
                            onStatusMessage("Unable to start model download service.")
                        }
                    },
                    onPause = {
                        runCatching { ModelDownloadService.pause(context, entry.id) }
                        onStatusMessage("Paused ${entry.displayName}")
                    },
                    onCancel = {
                        runCatching { ModelDownloadService.cancel(context, entry.id) }
                        scope.launch {
                            withContext(Dispatchers.IO) { ModelDownloader.cancelDownload(context, entry.id) }
                            refreshTick++
                        }
                        onStatusMessage("Cancelled ${entry.displayName}")
                    },
                    onSetActive = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                ModelDownloader.setActiveModelId(context, entry.id)
                                MessageParser.forceUnload()
                            }
                            refreshTick++
                            onStatusMessage("Active local model: ${entry.displayName}")
                        }
                    },
                    onDelete = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                MessageParser.forceUnload()
                                ModelDownloader.deleteDownloadedModel(context, entry.id)
                            }
                            refreshTick++
                            onStatusMessage("Removed ${entry.displayName}")
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelCatalogItemRow(
    entry: LocalModelEntry,
    isDownloaded: Boolean,
    isActive: Boolean,
    eligible: Boolean,
    isThisDownloading: Boolean,
    isThisVerifying: Boolean,
    isThisPaused: Boolean,
    otherDownloadActive: Boolean,
    progress: Float,
    downloadedBytes: Long,
    onDownloadOrResume: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onSetActive: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaxTheme.colors
    val context = LocalContext.current
    val rowShape = RoundedCornerShape(MaxRadii.control)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = rowShape,
        color = colors.surfaceElevated.copy(alpha = 0.55f),
        border = BorderStroke(0.75.dp, if (isActive) colors.success else colors.borderHairline)
    ) {
        Column(
            modifier = Modifier.padding(MaxSpacing.md),
            verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (isDownloaded && isActive) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Active local model",
                        tint = colors.success,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = "${entry.sizeMiB} MiB • Min ${entry.minRamMb} MB RAM • ${entry.license}",
                style = MaxTypographyExtras.TabularLabel,
                color = colors.textSecondary
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
            ) {
                Text(
                    text = "SHA-256: ${entry.sha256Short} • ${entry.notes}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        copyPlainText(context, label = "${entry.displayName} SHA-256", text = entry.sha256Short)
                    },
                    modifier = Modifier.size(MaxSpacing.touchTargetMin)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy SHA-256 for ${entry.displayName}",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (isThisDownloading || isThisVerifying || (isThisPaused && progress > 0f)) {
                val pct = (progress * 100f).toInt().coerceIn(0, 100)
                val dlMb = downloadedBytes / (1024L * 1024L)
                LinearProgressIndicator(
                    progress = { if (isThisVerifying) 1f else progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = when {
                        isThisVerifying -> "Verifying SHA-256 checksum..."
                        isThisPaused -> "Paused at $pct% ($dlMb / ${entry.sizeMiB} MiB)"
                        else -> "Downloading $pct% ($dlMb / ${entry.sizeMiB} MiB)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
            ) {
                when {
                    isThisDownloading -> {
                        OutlinedButton(
                            onClick = onPause,
                            modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                            shape = rowShape
                        ) {
                            Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(MaxSpacing.xs))
                            Text("Pause")
                        }
                        TextButton(
                            onClick = onCancel,
                            modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                        ) {
                            Text("Cancel", color = colors.dangerText)
                        }
                    }
                    isThisVerifying -> {
                        Text(
                            text = "Checking integrity...",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accentText,
                            modifier = Modifier.padding(vertical = MaxSpacing.sm)
                        )
                    }
                    isDownloaded -> {
                        if (!isActive) {
                            Button(
                                onClick = onSetActive,
                                modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                shape = rowShape
                            ) {
                                Text("Use Model")
                            }
                        }
                        OutlinedButton(
                            onClick = onDelete,
                            modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                            shape = rowShape
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = colors.dangerText,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(MaxSpacing.xs))
                            Text("Delete", color = colors.dangerText)
                        }
                    }
                    isThisPaused -> {
                        Button(
                            onClick = onDownloadOrResume,
                            enabled = eligible && !otherDownloadActive,
                            modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                            shape = rowShape
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(MaxSpacing.xs))
                            Text("Resume")
                        }
                        TextButton(
                            onClick = onCancel,
                            modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                        ) {
                            Text("Cancel", color = colors.dangerText)
                        }
                    }
                    else -> {
                        Button(
                            onClick = onDownloadOrResume,
                            enabled = eligible && !otherDownloadActive,
                            modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                            shape = rowShape
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(MaxSpacing.xs))
                            Text(if (eligible) "Download" else "Low RAM / Old OS")
                        }
                    }
                }
            }
        }
    }
}

internal fun resolveModelDownloadStatusMessage(
    displayName: String,
    isResuming: Boolean,
    waitingForWifi: Boolean
): String = when {
    waitingForWifi -> "Waiting for Wi-Fi — connect to Wi-Fi or turn off Wi-Fi Only"
    isResuming -> "Resuming $displayName"
    else -> "Starting $displayName"
}
