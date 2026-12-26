package com.maxai.jarvis.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxai.jarvis.data.model.Knowledge
import com.maxai.jarvis.ui.components.GroupedSectionHeader
import com.maxai.jarvis.ui.components.IconWell
import com.maxai.jarvis.ui.components.MaxAiFieldDefaults
import com.maxai.jarvis.ui.components.StatusPillBadge
import com.maxai.jarvis.ui.design.MaxEmptyState
import com.maxai.jarvis.ui.design.MaxPrimaryButton
import com.maxai.jarvis.ui.design.MaxSearchField
import com.maxai.jarvis.ui.design.MaxTopBar
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.spatialCard
import com.maxai.jarvis.ui.viewmodel.KnowledgeBaseViewModel
import com.maxai.jarvis.util.ActivityUtils
import com.maxai.jarvis.util.BiometricAuthManager
import kotlinx.coroutines.launch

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
            item.category.contains(q, ignoreCase = true) || (contentAllowed && item.content.contains(q, ignoreCase = true))
        }
    }

    fun requestUnlockPrivate() {
        val activity = ActivityUtils.findActivity(context)
        if (activity == null) {
            coroutineScope.launch { snackbarHostState.showSnackbar("Unable to launch biometric prompt here.") }
            return
        }
        BiometricAuthManager.showBiometricPrompt(
            activity = activity,
            title = "Unlock Private Notes",
            subtitle = "Authenticate to view private encrypted facts.",
            onSuccess = { isPrivateUnlocked = true },
            onError = { msg ->
                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        VisualVibe.LiquidBackground()
        Column(modifier = Modifier.fillMaxSize()) {
            MaxTopBar(
                title = "Knowledge Base",
                subtitle = "${knowledgeList.size} encrypted local facts",
                onBack = onBack,
                trailing = {
                    IconButton(onClick = { if (isPrivateUnlocked) isPrivateUnlocked = false else requestUnlockPrivate() }) {
                        Icon(
                            imageVector = if (isPrivateUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            contentDescription = if (isPrivateUnlocked) "Lock private facts" else "Unlock private facts",
                            tint = if (isPrivateUnlocked) colors.success else colors.textSecondary
                        )
                    }
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Rounded.Add, "Add knowledge fact", tint = colors.accentText)
                    }
                }
            )

            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = MaxSpacing.readingMaxWidth)
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(
                        start = MaxSpacing.screenHorizontal,
                        end = MaxSpacing.screenHorizontal,
                        top = MaxSpacing.sm,
                        bottom = MaxSpacing.xxxl
                    ),
                    verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                ) {
                    item(key = "search") {
                        MaxSearchField(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            placeholder = "Search memory facts..."
                        )
                    }
                    item(key = "chips") {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                        ) {
                            filterCategories.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(cat) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.accentSubtle,
                                        selectedLabelColor = colors.onAccentSubtle
                                    )
                                )
                            }
                        }
                    }

                    if (frequentContacts.isNotEmpty() && selectedCategory in listOf("All", "Contacts")) {
                        item(key = "contacts_hdr") { GroupedSectionHeader("Frequent Contacts") }
                        item(key = "contacts_row") {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                            ) {
                                frequentContacts.take(8).forEach { contact ->
                                    StatusPillBadge(
                                        label = contact.name,
                                        containerColor = colors.surfaceRaised,
                                        contentColor = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }

                    if (filteredKnowledge.isEmpty()) {
                        item(key = "empty") {
                            Spacer(Modifier.height(MaxSpacing.sm))
                            MaxEmptyState(
                                icon = Icons.Rounded.Psychology,
                                title = if (knowledgeList.isEmpty()) "No local facts saved" else "No matching facts",
                                description = "Save preferences, notes, or private context encrypted in SQLCipher.",
                                actionLabel = "Add Fact",
                                onAction = { showAddDialog = true }
                            )
                        }
                    } else {
                        item(key = "facts_hdr") { GroupedSectionHeader("Saved Memory") }
                        items(filteredKnowledge, key = { it.id }) { item ->
                            val isLockedPrivate = item.category.equals("Private", ignoreCase = true) && !isPrivateUnlocked
                            KnowledgeCard(
                                item = item,
                                isMasked = isLockedPrivate,
                                onUnlock = ::requestUnlockPrivate,
                                onDelete = { viewModel.deleteKnowledge(item) }
                            )
                        }
                    }

                    item(key = "add_btn") {
                        Spacer(Modifier.height(MaxSpacing.sm))
                        MaxPrimaryButton(
                            text = "Add Memory Fact",
                            icon = Icons.Rounded.Add,
                            onClick = { showAddDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(MaxSpacing.lg)
        )
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Add Local Memory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("General", "Preferences", "Contacts", "Private").forEach { cat ->
                            FilterChip(
                                selected = newFactCategory == cat,
                                onClick = { newFactCategory = cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = newFactContent,
                        onValueChange = { newFactContent = it },
                        label = { Text("Fact or preference") },
                        minLines = 2,
                        maxLines = 5,
                        colors = MaxAiFieldDefaults.outlinedColors(colors),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newFactContent.isNotBlank()) {
                            viewModel.addKnowledge(newFactCategory, newFactContent)
                            newFactContent = ""
                            showAddDialog = false
                        }
                    }
                ) {
                    Text("Save", color = colors.accentText, fontWeight = FontWeight.SemiBold)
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
private fun KnowledgeCard(
    item: Knowledge,
    isMasked: Boolean,
    onUnlock: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaxTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .spatialCard(shape = RoundedCornerShape(MaxRadii.card))
            .padding(MaxSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
    ) {
        IconWell(
            icon = if (item.category.equals("Private", ignoreCase = true)) Icons.Rounded.Lock else Icons.Rounded.Psychology,
            containerColor = if (isMasked) colors.warningContainer else colors.accentSubtle,
            tint = if (isMasked) colors.warningText else colors.accentText
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            StatusPillBadge(
                label = item.category,
                containerColor = colors.surfaceElevated,
                contentColor = colors.textMuted
            )
            Text(
                text = if (isMasked) "Locked — authenticate with biometrics to reveal" else item.content,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isMasked) colors.textMuted else colors.textPrimary
            )
        }
        if (isMasked) {
            TextButton(onClick = onUnlock) {
                Text("Unlock", color = colors.accentText, fontWeight = FontWeight.SemiBold)
            }
        } else {
            IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.DeleteOutline, "Delete fact", tint = colors.dangerText, modifier = Modifier.size(18.dp))
            }
        }
    }
}
