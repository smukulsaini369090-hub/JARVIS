package com.maxai.jarvis.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxai.jarvis.data.model.CustomAction
import com.maxai.jarvis.ui.components.GroupedInsetContainer
import com.maxai.jarvis.ui.components.GroupedInsetDivider
import com.maxai.jarvis.ui.components.GroupedSectionHeader
import com.maxai.jarvis.ui.components.IconWell
import com.maxai.jarvis.ui.components.StatusPillBadge
import com.maxai.jarvis.ui.design.MaxDestructiveButton
import com.maxai.jarvis.ui.design.MaxEmptyState
import com.maxai.jarvis.ui.design.MaxSecondaryButton
import com.maxai.jarvis.ui.design.MaxTopBar
import com.maxai.jarvis.ui.settings.GroupedSettingsNavRow
import com.maxai.jarvis.ui.settings.UserMonogramAvatar
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.spatialCard
import com.maxai.jarvis.ui.viewmodel.ProfileViewModel
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onNavigateToPersonalDetails: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel()
) {
    val profile by viewModel.profileState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val colors = MaxTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var showLogoutConfirm by rememberSaveable { mutableStateOf(false) }
    var isWiping by remember { mutableStateOf(false) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.updateProfileImage(uri.toString())
            coroutineScope.launch { snackbarHostState.showSnackbar("Profile photo updated") }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        VisualVibe.LiquidBackground()
        Column(modifier = Modifier.fillMaxSize()) {
            MaxTopBar(title = "Profile", subtitle = profile.systemTier, onBack = onBack)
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
                    // Profile Hero Card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .spatialCard(shape = RoundedCornerShape(MaxRadii.bento))
                            .padding(MaxSpacing.xl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                    ) {
                        UserMonogramAvatar(displayName = profile.name, modifier = Modifier.size(72.dp))
                        Text(
                            text = profile.name,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        if (profile.email.isNotBlank()) {
                            Text(profile.email, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                        StatusPillBadge(
                            label = profile.systemTier,
                            containerColor = colors.accentSubtle,
                            contentColor = colors.onAccentSubtle
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm), modifier = Modifier.padding(top = MaxSpacing.xs)) {
                            MaxSecondaryButton(
                                text = "Edit Details",
                                icon = Icons.Rounded.Edit,
                                onClick = onNavigateToPersonalDetails
                            )
                            MaxSecondaryButton(
                                text = "Photo",
                                icon = Icons.Rounded.PhotoCamera,
                                onClick = { imagePickerLauncher.launch(arrayOf("image/*")) }
                            )
                        }
                    }

                    // Account Controls
                    GroupedSectionHeader("Account")
                    GroupedInsetContainer {
                        GroupedSettingsNavRow(
                            title = "Personal Details",
                            subtitle = profile.address.ifBlank { "Update name, email & location" },
                            icon = Icons.Rounded.Person,
                            onClick = onNavigateToPersonalDetails
                        )
                        GroupedInsetDivider()
                        GroupedSettingsNavRow(
                            title = "Sign Out",
                            subtitle = "Return to Login screen while keeping local data",
                            icon = Icons.AutoMirrored.Rounded.Logout,
                            onClick = { showLogoutConfirm = true }
                        )
                    }

                    // Recent Automated Actions
                    GroupedSectionHeader("Recent Custom Actions (${profile.recentActions.size})")
                    if (profile.recentActions.isEmpty()) {
                        MaxEmptyState(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "No taught workflows yet",
                            description = "Custom macros recorded with MAX AI appear here."
                        )
                    } else {
                        profile.recentActions.take(6).forEach { action ->
                            ActionWorkCard(action = action)
                        }
                    }

                    MaxDestructiveButton(
                        text = if (isWiping) "Deleting..." else "Delete Local Account",
                        icon = Icons.Rounded.DeleteForever,
                        enabled = !isWiping,
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(MaxSpacing.lg))
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(MaxSpacing.lg)
        )
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Sign out?") },
            text = { Text("Your encrypted local history and keys remain safely stored on this device.") },
            confirmButton = {
                TextButton(onClick = { showLogoutConfirm = false; viewModel.logout() }) {
                    Text("Sign Out", color = colors.accentText, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.dangerText,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Delete local account?") },
            text = { Text("This permanently deletes your profile, local sessions, and memory from this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        isWiping = true
                        viewModel.deleteAccount { isWiping = false }
                    }
                ) {
                    Text("Delete", color = colors.dangerText, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
fun ActionWorkCard(action: CustomAction) {
    val colors = MaxTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .spatialCard(shape = RoundedCornerShape(MaxRadii.card))
            .padding(MaxSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
    ) {
        IconWell(Icons.Rounded.AutoAwesome, colors.accentSubtle, colors.accentText)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(action.command, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            Text(
                "${action.steps?.size ?: 0} steps · ${action.type.name.lowercase()}",
                style = MaxTypographyExtras.TabularLabel,
                color = colors.textMuted
            )
        }
    }
}
