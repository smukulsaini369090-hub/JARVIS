package com.maxai.jarvis.ui.components

import android.content.Intent
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.maxai.jarvis.BuildConfig
import com.maxai.jarvis.data.remote.ApkDownloadState
import com.maxai.jarvis.data.remote.ApkInstallCompatibility
import com.maxai.jarvis.data.remote.AppReleaseInfo
import com.maxai.jarvis.data.remote.AppUpdateRepository
import com.maxai.jarvis.data.remote.InstallLaunchResult
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppUpdateDialog(
    release: AppReleaseInfo,
    updateRepository: AppUpdateRepository,
    onDismiss: () -> Unit,
    onSkipVersion: (String) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val colors = MaxTheme.colors
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val downloadState by updateRepository.downloadState.collectAsStateWithLifecycle()

    var pendingUnknownSourceIntent by remember { mutableStateOf<Intent?>(null) }
    var installError by remember { mutableStateOf<String?>(null) }
    var saveNotice by remember { mutableStateOf<String?>(null) }
    var isLaunchingInstaller by remember { mutableStateOf(false) }
    var canInstallNow by remember { mutableStateOf(updateRepository.canInstallPackages()) }

    val saveApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { destUri ->
        val readyState = downloadState as? ApkDownloadState.ReadyToInstall
        if (destUri != null && readyState != null) {
            scope.launch {
                val exported = updateRepository.exportApkToUri(readyState.apkFile, destUri)
                saveNotice = if (exported) {
                    "APK saved! Open it after uninstalling this test build once."
                } else {
                    "Could not export APK file. You can also download it from GitHub Releases."
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canInstallNow = updateRepository.canInstallPackages()
                if (canInstallNow) {
                    pendingUnknownSourceIntent = null
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isTransferBusy = downloadState is ApkDownloadState.Downloading || downloadState is ApkDownloadState.Verifying

    fun openReleaseInBrowser() {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, release.htmlUrl.toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun triggerInstall(apkFile: java.io.File) {
        if (isLaunchingInstaller) return
        installError = null
        isLaunchingInstaller = true
        scope.launch {
            try {
                when (val result = updateRepository.launchApkInstallerAsync(apkFile)) {
                    is InstallLaunchResult.Launched -> Unit
                    is InstallLaunchResult.NeedsUnknownSourcesPermission -> {
                        pendingUnknownSourceIntent = result.settingsIntent
                    }
                    is InstallLaunchResult.Failed -> {
                        installError = result.message
                    }
                }
            } finally {
                isLaunchingInstaller = false
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isTransferBusy) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isTransferBusy,
            dismissOnClickOutside = !isTransferBusy
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 460.dp)
                .testTag("app_update_dialog"),
            shape = RoundedCornerShape(MaxRadii.card),
            color = colors.surfaceElevated,
            border = BorderStroke(1.dp, colors.borderStrong)
        ) {
            Column(
                modifier = Modifier.padding(MaxSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = RoundedCornerShape(MaxRadii.control),
                        color = colors.accentSubtle,
                        border = BorderStroke(1.dp, colors.onAccentSubtle.copy(alpha = 0.35f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdateAlt,
                                contentDescription = null,
                                tint = colors.onAccentSubtle,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(MaxSpacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "New Update Available",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = release.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    IconButton(
                        onClick = { openReleaseInBrowser() },
                        modifier = Modifier.size(MaxSpacing.touchTargetMin)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open release on GitHub",
                            tint = colors.textSecondary
                        )
                    }
                }

                // Version & Verification Badges
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                ) {
                    Surface(
                        shape = RoundedCornerShape(MaxRadii.pill),
                        color = colors.accentSubtle
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} → ${release.tagName}",
                            style = MaxTypographyExtras.TabularMetric,
                            color = colors.onAccentSubtle,
                            modifier = Modifier.padding(horizontal = MaxSpacing.md, vertical = MaxSpacing.xs)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(MaxRadii.pill),
                        color = colors.surfaceRaised,
                        border = BorderStroke(1.dp, colors.borderHairline)
                    ) {
                        Text(
                            text = AppUpdateRepository.formatBytesMb(release.apkSizeBytes),
                            style = MaxTypographyExtras.TabularMetric,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = MaxSpacing.md, vertical = MaxSpacing.xs)
                        )
                    }
                    if (!release.expectedSha256.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(MaxRadii.pill),
                            color = colors.successContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = MaxSpacing.md, vertical = MaxSpacing.xs),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = colors.onSuccessContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "SHA-256 Verified",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSuccessContainer
                                )
                            }
                        }
                    }
                }

                // Release Notes / What's Fixed
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp, max = 250.dp),
                    shape = RoundedCornerShape(MaxRadii.control),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.borderHairline)
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(MaxSpacing.md)
                    ) {
                        MarkdownRenderer(markdown = release.releaseNotes)
                    }
                }

                // Progress / Permission / Verification Status
                when (val state = downloadState) {
                    is ApkDownloadState.Downloading -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                        ) {
                            LinearProgressIndicator(
                                progress = { state.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp),
                                color = colors.accent,
                                trackColor = colors.surfaceRaised
                            )
                            val pct = (state.progress * 100).toInt()
                            val downloadedStr = AppUpdateRepository.formatBytesMb(state.bytesRead)
                            val totalStr = AppUpdateRepository.formatBytesMb(state.totalBytes)
                            Text(
                                text = "Downloading package: $downloadedStr / $totalStr ($pct%)",
                                style = MaxTypographyExtras.TabularMetric,
                                color = colors.textSecondary
                            )
                        }
                    }
                    is ApkDownloadState.Verifying -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                        ) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp),
                                color = colors.success,
                                trackColor = colors.surfaceRaised
                            )
                            Text(
                                text = "Verifying SHA-256 checksum...",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.success
                            )
                        }
                    }
                    is ApkDownloadState.ReadyToInstall -> {
                        val compat = state.compatibility
                        val isSignatureMismatch = compat is ApkInstallCompatibility.SignatureMismatch
                        val isHardIncompatible = compat is ApkInstallCompatibility.PackageMismatch ||
                            compat is ApkInstallCompatibility.VersionDowngrade ||
                            compat is ApkInstallCompatibility.CorruptArchive
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(MaxRadii.control),
                            color = when {
                                isHardIncompatible -> colors.dangerContainer
                                isSignatureMismatch -> colors.warningContainer
                                else -> colors.successContainer
                            }
                        ) {
                            if (isSignatureMismatch) {
                                Column(
                                    modifier = Modifier.padding(MaxSpacing.md),
                                    verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Security,
                                            contentDescription = null,
                                            tint = colors.onWarningContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "One-time key switch required",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.onWarningContainer
                                        )
                                    }
                                    listOf(
                                        "Tap Save APK below to keep the verified installer.",
                                        "Tap App Info → Uninstall to clear the differently signed build.",
                                        "Open the saved APK in Files. Future updates install in 1 tap."
                                    ).forEachIndexed { idx, stepText ->
                                        Row(
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                                        ) {
                                            Surface(
                                                modifier = Modifier.size(20.dp),
                                                shape = RoundedCornerShape(MaxRadii.pill),
                                                color = colors.onWarningContainer.copy(alpha = 0.16f)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = "${idx + 1}",
                                                        style = MaxTypographyExtras.TabularLabel,
                                                        color = colors.onWarningContainer
                                                    )
                                                }
                                            }
                                            Text(
                                                text = stepText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onWarningContainer,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.padding(MaxSpacing.md),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                                ) {
                                    Icon(
                                        imageVector = if (isHardIncompatible) {
                                            Icons.Rounded.Security
                                        } else {
                                            Icons.Rounded.VerifiedUser
                                        },
                                        contentDescription = null,
                                        tint = if (isHardIncompatible) colors.onDangerContainer else colors.onSuccessContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = when (compat) {
                                            ApkInstallCompatibility.Compatible -> if (canInstallNow) {
                                                "Update verified and ready to install."
                                            } else {
                                                "Verified. Allow 'Install unknown apps' to apply this update."
                                            }
                                            ApkInstallCompatibility.SignatureMismatch -> ""
                                            is ApkInstallCompatibility.PackageMismatch ->
                                                "Variant mismatch (${compat.archivePackage} vs ${compat.installedPackage}). Download matching release/debug variant or reinstall cleanly."
                                            is ApkInstallCompatibility.VersionDowngrade ->
                                                "Already up to date — your installed build (${compat.installedVersionCode}) is newer than or equal to ${compat.archiveVersionCode}."
                                            ApkInstallCompatibility.CorruptArchive ->
                                                "Downloaded APK could not be parsed cleanly. Please retry."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isHardIncompatible) colors.onDangerContainer else colors.onSuccessContainer
                                    )
                                }
                            }
                        }
                    }
                    is ApkDownloadState.Error -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(MaxRadii.control),
                            color = colors.dangerContainer
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onDangerContainer,
                                modifier = Modifier.padding(MaxSpacing.md)
                            )
                        }
                    }
                    ApkDownloadState.Idle -> Unit
                }

                saveNotice?.let { noticeText ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(MaxRadii.control),
                        color = colors.accentSubtle
                    ) {
                        Text(
                            text = noticeText,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onAccentSubtle,
                            modifier = Modifier.padding(MaxSpacing.md)
                        )
                    }
                }

                installError?.let { errorText ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(MaxRadii.control),
                        color = colors.dangerContainer
                    ) {
                        Text(
                            text = errorText,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onDangerContainer,
                            modifier = Modifier.padding(MaxSpacing.md)
                        )
                    }
                }

                if (pendingUnknownSourceIntent != null && !canInstallNow) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(MaxRadii.control),
                        color = colors.warningContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(MaxSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = colors.onWarningContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Android requires enabling 'Allow from this source' once for direct updates.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onWarningContainer
                            )
                        }
                    }
                }

                // Primary & Secondary Buttons
                when (val state = downloadState) {
                    is ApkDownloadState.Downloading, is ApkDownloadState.Verifying -> {
                        OutlinedButton(
                            onClick = { updateRepository.cancelDownload() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                            shape = RoundedCornerShape(MaxRadii.control),
                            border = BorderStroke(1.dp, colors.borderStrong)
                        ) {
                            Text("Cancel Download", color = colors.textPrimary)
                        }
                    }
                    is ApkDownloadState.ReadyToInstall -> {
                        val compat = state.compatibility
                        Column(verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)) {
                            val needsPermIntent = pendingUnknownSourceIntent
                            if (compat is ApkInstallCompatibility.SignatureMismatch) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                                ) {
                                    Button(
                                        onClick = { saveApkLauncher.launch(release.apkAssetName) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                        shape = RoundedCornerShape(MaxRadii.control),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colors.accent,
                                            contentColor = colors.onAccent
                                        )
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(MaxSpacing.xs))
                                        Text("Save APK")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            runCatching { context.startActivity(updateRepository.createAppInfoIntent()) }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                        shape = RoundedCornerShape(MaxRadii.control),
                                        border = BorderStroke(1.dp, colors.borderStrong)
                                    ) {
                                        Text("App Info", color = colors.textPrimary)
                                    }
                                }
                            } else if (needsPermIntent != null && !canInstallNow) {
                                Button(
                                    onClick = {
                                        runCatching { context.startActivity(needsPermIntent) }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                    shape = RoundedCornerShape(MaxRadii.control),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accent,
                                        contentColor = colors.onAccent
                                    )
                                ) {
                                    Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(MaxSpacing.sm))
                                    Text("Allow Install Permission")
                                }
                            } else if (compat == ApkInstallCompatibility.Compatible) {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        triggerInstall(state.apkFile)
                                    },
                                    enabled = !isLaunchingInstaller,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                    shape = RoundedCornerShape(MaxRadii.control),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accent,
                                        contentColor = colors.onAccent
                                    )
                                ) {
                                    Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(MaxSpacing.sm))
                                    Text("Install Now")
                                }
                            }
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                            ) {
                                Text("Later", color = colors.textSecondary)
                            }
                        }
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)) {
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    scope.launch {
                                        val downloaded = updateRepository.downloadUpdate(release)
                                        if (downloaded is ApkDownloadState.ReadyToInstall &&
                                            AppUpdateRepository.shouldAutoLaunchInstaller(downloaded.compatibility)
                                        ) {
                                            triggerInstall(downloaded.apkFile)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                shape = RoundedCornerShape(MaxRadii.control),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent
                                )
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(MaxSpacing.sm))
                                Text(if (state is ApkDownloadState.Error) "Retry Download" else "Download & Install")
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(
                                    onClick = { onSkipVersion(release.tagName) },
                                    modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                                ) {
                                    Text("Skip ${release.tagName}", color = colors.textMuted)
                                }
                                TextButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                                ) {
                                    Text("Later", color = colors.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
