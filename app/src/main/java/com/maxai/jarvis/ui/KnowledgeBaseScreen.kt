package com.maxai.jarvis.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import com.maxai.jarvis.data.model.Knowledge
import com.maxai.jarvis.ui.components.GroupedInsetContainer
import com.maxai.jarvis.ui.components.GroupedSectionHeader
import com.maxai.jarvis.ui.components.MaxAiFieldDefaults
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.groupedInsetCard
import com.maxai.jarvis.ui.viewmodel.KnowledgeBaseViewModel
import com.maxai.jarvis.util.ActivityUtils
import com.maxai.jarvis.util.BiometricAuthManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KnowledgeBaseScreen(
    onBack: () -> Unit,
    viewModel: KnowledgeBaseViewModel = hiltViewModel()
) {
    val knowledgeList by viewModel.knowledgeList.collectAsStateWithLifecycle()
    val frequentContacts by viewModel.frequentContacts.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val colors = MaxTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }

    var isPrivateUnlocked by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var newFactCategory by rememberSaveable { mutableStateOf("General") }
    var newFactContent by rememberSaveable { mutableStateOf("") }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && isPrivateUnlocked) {
                isPrivateUnlocked = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val filterCategories = remember { listOf("All", "General", "Preferences", "Contacts", "Private") }
    val filteredKnowledge = remember(knowledgeList, searchQuery, selectedCategory, isPrivateUnlocked) {
        val q = searchQuery.trim()
        knowledgeList.filter { item ->
            val catOk = selectedCategory == "All" || item.category.equals(selectedCategory, ignoreCase = true)
            if (!catOk) return@filter false
            if (q.isEmpty()) return@filter true
            val isPrivate = item.category.equals("Private", ignoreCase = true)
            val contentAllowed = !isPrivate || isPrivateUnlocked
            item.category.contains(q, ignoreCase = true) ||
                (contentAllowed && item.content.contains(q, ignoreCase = true))
        }
    }

    fun unlockPrivateVault() {
        val fragmentActivity = ActivityUtils.findActivity(context)
        if (fragmentActivity == null) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Biometric authentication is unavailable in this host window")
            }
            return
        }
        BiometricAuthManager.showBiometricPrompt(
            activity = fragmentActivity,
            title = "Unlock Personal Vault",
            subtitle = "Authenticate to view private memories",
            onSuccess = { isPrivateUnlocked = true },
            onError = { err: String ->
                coroutineScope.launch { snackbarHostState.showSnackbar(err) }
            }
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Personal Knowledge Base",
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
                actions = {
                    IconButton(
                        onClick = {
                            if (isPrivateUnlocked) {
                                isPrivateUnlocked = false
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Private vault locked")
                                }
                            } else {
                                unlockPrivateVault()
                            }
                        },
                        modifier = Modifier.size(MaxSpacing.touchTargetMin)
                    ) {
                        Icon(
                            imageVector = if (isPrivateUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            contentDescription = if (isPrivateUnlocked) "Lock private vault" else "Unlock private vault",
                            tint = if (isPrivateUnlocked) colors.success else colors.accentText
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = colors.textPrimary
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.navigationBarsPadding(),
                containerColor = colors.accent,
                contentColor = colors.onAccent
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add memory fact")
            }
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
                    top = MaxSpacing.md,
                    bottom = MaxSpacing.xxxl * 2
                ),
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.md),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (frequentContacts.isNotEmpty()) {
                    item(key = "kb_contacts_header") {
                        Text(
                            text = "Quick Contacts",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.accentText,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .widthIn(max = MaxSpacing.readingMaxWidth)
                                .fillMaxWidth()
                        )
                    }
                    item(key = "kb_contacts_strip") {
                        Row(
                            modifier = Modifier
                                .widthIn(max = MaxSpacing.readingMaxWidth)
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                        ) {
                            frequentContacts.take(8).forEach { contact ->
                                Surface(
                                    shape = RoundedCornerShape(MaxRadii.pill),
                                    color = colors.surfaceRaised,
                                    border = BorderStroke(1.dp, colors.borderHairline)
                                ) {
                                    Text(
                                        text = "${contact.name} (${contact.typeLabel})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.textPrimary,
                                        modifier = Modifier.padding(horizontal = MaxSpacing.md, vertical = MaxSpacing.sm)
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "kb_search_filters") {
                    Column(
                        modifier = Modifier
                            .widthIn(max = MaxSpacing.readingMaxWidth)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search saved facts...") },
                            singleLine = true,
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textSecondary)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(MaxSpacing.touchTargetMin)
                                    ) {
                                        Icon(Icons.Rounded.Clear, contentDescription = "Clear search", tint = colors.textSecondary)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(MaxRadii.control),
                            colors = MaxAiFieldDefaults.outlinedColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                        ) {
                            filterCategories.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(cat) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.accentSubtle,
                                        selectedLabelColor = colors.onAccentSubtle,
                                        containerColor = colors.surfaceRaised,
                                        labelColor = colors.textSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selectedCategory == cat,
                                        borderColor = colors.borderHairline,
                                        selectedBorderColor = colors.accent
                                    )
                                )
                            }
                        }
                    }
                }

                item(key = "kb_memories_header") {
                    GroupedSectionHeader(
                        title = "Stored Facts & Preferences",
                        modifier = Modifier
                            .widthIn(max = MaxSpacing.readingMaxWidth)
                            .fillMaxWidth()
                    )
                }

                if (filteredKnowledge.isEmpty()) {
                    item(key = "kb_empty") {
                        GroupedInsetContainer(
                            modifier = Modifier
                                .widthIn(max = MaxSpacing.readingMaxWidth)
                                .fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(MaxSpacing.xxl),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Psychology,
                                    contentDescription = null,
                                    tint = colors.accentText,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = if (knowledgeList.isEmpty()) "No saved facts yet" else "No facts match your filter",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (knowledgeList.isEmpty()) {
                                        "Add facts you want MAX AI to remember across chats, or mark sensitive notes as Private to lock them behind biometrics."
                                    } else {
                                        "Clear your search query or pick a different category."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                                OutlinedButton(
                                    onClick = { showAddDialog = true },
                                    modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                    shape = RoundedCornerShape(MaxRadii.control),
                                    border = BorderStroke(1.dp, colors.borderStrong)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.accentText)
                                    Spacer(Modifier.width(MaxSpacing.xs))
                                    Text("Add First Fact", color = colors.accentText)
                                }
                            }
                        }
                    }
                } else {
                    items(
                        items = filteredKnowledge,
                        key = { item -> item.id },
                        contentType = { "knowledge_item" }
                    ) { item ->
                        Box(
                            modifier = Modifier
                                .widthIn(max = MaxSpacing.readingMaxWidth)
                                .fillMaxWidth()
                        ) {
                            KnowledgeFactCard(
                                item = item,
                                isPrivateUnlocked = isPrivateUnlocked,
                                onUnlockRequest = { unlockPrivateVault() },
                                onDelete = { viewModel.deleteKnowledge(item) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        val categories = listOf("General", "Preferences", "Contacts", "Private")
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Add Knowledge Fact", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                    ) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = newFactCategory == cat,
                                onClick = { newFactCategory = cat },
                                label = { Text(cat) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.accentSubtle,
                                    selectedLabelColor = colors.onAccentSubtle
                                )
                            )
                        }
                    }
                    OutlinedTextField(
                        value = newFactContent,
                        onValueChange = { newFactContent = it },
                        label = { Text("Fact or preference") },
                        placeholder = { Text("e.g., My favorite playlist is Acoustic Focus") },
                        minLines = 2,
                        maxLines = 4,
                        colors = MaxAiFieldDefaults.outlinedColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addKnowledge(newFactCategory, newFactContent)
                        newFactContent = ""
                        showAddDialog = false
                    },
                    enabled = newFactContent.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text("Save Fact")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun KnowledgeFactCard(
    item: Knowledge,
    isPrivateUnlocked: Boolean,
    onUnlockRequest: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaxTheme.colors
    val cardShape = RoundedCornerShape(MaxRadii.group)
    val isPrivate = item.category.equals("Private", ignoreCase = true)
    val isMasked = isPrivate && !isPrivateUnlocked

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .groupedInsetCard(shape = cardShape),
        shape = cardShape,
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(MaxSpacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)) {
                Surface(
                    shape = RoundedCornerShape(MaxRadii.inner),
                    color = if (isPrivate) colors.warningContainer else colors.accentSubtle
                ) {
                    Text(
                        text = item.category.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPrivate) colors.onWarningContainer else colors.onAccentSubtle,
                        modifier = Modifier.padding(horizontal = MaxSpacing.sm, vertical = 2.dp)
                    )
                }

                if (isMasked) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = null,
                            tint = colors.warningText,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(MaxSpacing.xs))
                        Text(
                            text = "Private memory locked • Tap lock to view",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.warningText
                        )
                    }
                    TextButton(
                        onClick = onUnlockRequest,
                        modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                    ) {
                        Text("Unlock with Biometrics", color = colors.accentText)
                    }
                } else {
                    Text(
                        text = item.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary
                    )
                }
            }

            Spacer(Modifier.width(MaxSpacing.sm))

            IconButton(
                onClick = { if (isMasked) onUnlockRequest() else onDelete() },
                modifier = Modifier.size(MaxSpacing.touchTargetMin)
            ) {
                Icon(
                    imageVector = if (isMasked) Icons.Rounded.Lock else Icons.Rounded.Delete,
                    contentDescription = if (isMasked) {
                        "Unlock private vault to manage Private memory"
                    } else {
                        "Delete ${item.category} memory"
                    },
                    tint = if (isMasked) colors.warningText else colors.dangerText
                )
            }
        }
    }
}
