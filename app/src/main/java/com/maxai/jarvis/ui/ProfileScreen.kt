package com.maxai.jarvis.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.maxai.jarvis.data.model.ActionType
import com.maxai.jarvis.data.model.CustomAction
import com.maxai.jarvis.service.MaxWakeWordService
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.adaptiveGlass
import com.maxai.jarvis.ui.viewmodel.ProfileViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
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
    var isWiping by remember { mutableStateOf(false) }
    var showLogoutConfirm by rememberSaveable { mutableStateOf(false) }
    var imageLoadFailed by remember(profile.imageUri) { mutableStateOf(false) }

    val cardShape = RoundedCornerShape(MaxRadii.card)

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.updateProfileImage(uri.toString())
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Profile photo updated")
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Your Profile",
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

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    start = MaxSpacing.screenHorizontal,
                    end = MaxSpacing.screenHorizontal,
                    top = MaxSpacing.lg,
                    bottom = MaxSpacing.xxl
                ),
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item(key = "profile_identity") {
                    Column(
                        modifier = Modifier
                            .widthIn(max = MaxSpacing.readingMaxWidth)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .semantics { contentDescription = "Change profile photo" }
                                .clickable(role = Role.Button) {
                                    imagePickerLauncher.launch(arrayOf("image/*"))
                                },
                            contentAlignment = Alignment.BottomEnd
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape),
                                shape = CircleShape,
                                color = colors.accentSubtle,
                                border = BorderStroke(1.5.dp, colors.accent.copy(alpha = 0.5f))
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (!profile.imageUri.isNullOrBlank() && !imageLoadFailed) {
                                        AsyncImage(
                                            model = profile.imageUri,
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                            onError = { imageLoadFailed = true }
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = colors.accentText,
                                            modifier = Modifier.size(44.dp)
                                        )
                                    }
                                }
                            }
                            Surface(
                                modifier = Modifier.size(28.dp),
                                shape = CircleShape,
                                color = colors.accent,
                                border = BorderStroke(1.dp, colors.surfaceElevated)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.CameraAlt,
                                        contentDescription = null,
                                        tint = colors.onAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }

                        if (!profile.imageUri.isNullOrBlank()) {
                            TextButton(
                                onClick = {
                                    viewModel.updateProfileImage(null)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Profile photo removed")
                                    }
                                },
                                modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                            ) {
                                Text("Remove photo", color = colors.textSecondary)
                            }
                        }

                        Text(
                            text = profile.name.ifBlank { "Sir" },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )

                        if (profile.email.isNotBlank()) {
                            Text(
                                text = profile.email,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(MaxRadii.pill),
                            color = colors.accentSubtle,
                            border = BorderStroke(1.dp, colors.borderHairline)
                        ) {
                            Text(
                                text = profile.systemTier,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onAccentSubtle,
                                modifier = Modifier.padding(horizontal = MaxSpacing.md, vertical = MaxSpacing.xs)
                            )
                        }
                    }
                }

                item(key = "profile_personal_details") {
                    Surface(
                        onClick = onNavigateToPersonalDetails,
                        modifier = Modifier
                            .widthIn(max = MaxSpacing.readingMaxWidth)
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                            .adaptiveGlass(shape = cardShape),
                        shape = cardShape,
                        color = Color.Transparent
                    ) {
                        Row(
                            modifier = Modifier.padding(MaxSpacing.lg),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.accentText)
                            Spacer(Modifier.width(MaxSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Personal Details & Address",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (profile.address.isNotBlank() && profile.address != "Not set") {
                                        profile.address
                                    } else {
                                        "Add name, email, and address context"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textMuted)
                        }
                    }
                }

                item(key = "profile_recent_actions") {
                    Column(
                        modifier = Modifier
                            .widthIn(max = MaxSpacing.readingMaxWidth)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                    ) {
                        Text(
                            text = "Recent Learned Actions",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.accentText,
                            fontWeight = FontWeight.SemiBold
                        )

                        if (profile.recentActions.isEmpty()) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .adaptiveGlass(shape = cardShape),
                                shape = cardShape,
                                color = Color.Transparent
                            ) {
                                Row(
                                    modifier = Modifier.padding(MaxSpacing.lg),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = colors.accentText
                                    )
                                    Spacer(Modifier.width(MaxSpacing.md))
                                    Text(
                                        text = "No learned macros yet. Use Command Library -> + to teach MAX AI custom shortcuts.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)) {
                                items(
                                    items = profile.recentActions,
                                    key = { "profile_act_${it.id}" }
                                ) { action ->
                                    ActionWorkCard(action)
                                }
                            }
                        }
                    }
                }

                item(key = "profile_account_actions") {
                    Column(
                        modifier = Modifier
                            .widthIn(max = MaxSpacing.readingMaxWidth)
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                    ) {
                        Text(
                            text = "Account & Local Security",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.accentText,
                            fontWeight = FontWeight.SemiBold
                        )

                        OutlinedButton(
                            onClick = { showLogoutConfirm = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                            shape = RoundedCornerShape(MaxRadii.control),
                            border = BorderStroke(1.dp, colors.borderStrong)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(MaxSpacing.sm))
                            Text("Log Out", color = colors.textPrimary)
                        }

                        Button(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                            shape = RoundedCornerShape(MaxRadii.control),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.dangerContainer,
                                contentColor = colors.onDangerContainer
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteForever,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(MaxSpacing.sm))
                            Text("Wipe local data", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Log out of MAX AI?", fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "Your encrypted local history and saved facts will remain safely on this device, and background wake-word listening will stop.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutConfirm = false
                        runCatching {
                            context.stopService(Intent(context, MaxWakeWordService::class.java))
                        }
                        viewModel.logout()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text("Log Out")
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
            onDismissRequest = { if (!isWiping) showDeleteConfirm = false },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.dangerText,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Wipe local data?", fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "This permanently erases your local account, chat history, knowledge base, notes, custom commands, diagnostic logs, saved preferences, and API keys. Offline downloaded models are kept on this device.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    enabled = !isWiping,
                    onClick = {
                        isWiping = true
                        viewModel.deleteAccount {
                            isWiping = false
                            showDeleteConfirm = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.danger,
                        contentColor = colors.onDanger
                    )
                ) {
                    Text(if (isWiping) "Clearing..." else "Wipe local data")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isWiping,
                    onClick = { showDeleteConfirm = false }
                ) {
                    Text("Cancel", color = colors.accentText)
                }
            }
        )
    }
}

@Composable
fun ActionWorkCard(action: CustomAction) {
    val colors = MaxTheme.colors
    val cardShape = RoundedCornerShape(MaxRadii.card)
    Surface(
        modifier = Modifier
            .width(168.dp)
            .adaptiveGlass(shape = cardShape),
        shape = cardShape,
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier.padding(MaxSpacing.md),
            verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
        ) {
            Text(
                text = if (action.type == ActionType.RECORDED) "MACRO" else "RULE",
                style = MaterialTheme.typography.labelSmall,
                color = colors.accentText
            )
            Text(
                text = action.command,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
