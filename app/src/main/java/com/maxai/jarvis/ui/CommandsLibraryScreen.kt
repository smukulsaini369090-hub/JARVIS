package com.maxai.jarvis.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.gson.JsonParser
import com.maxai.jarvis.data.model.CustomAction
import com.maxai.jarvis.ui.components.GroupedSectionHeader
import com.maxai.jarvis.ui.components.IconWell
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
import com.maxai.jarvis.ui.viewmodel.CustomCommandsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val BUILTIN_COMMAND_CATEGORIES: List<Pair<String, List<String>>> = listOf(
    "Messaging" to listOf(
        "Send a WhatsApp message to Rahul saying I'll be there in 10 minutes",
        "Read my recent unread notifications",
        "Open Telegram and message Mom",
        "Draft a quick email reply"
    ),
    "Media" to listOf(
        "Play Arijit Singh songs on Spotify",
        "Pause music playback",
        "Open YouTube and search for AI engineering podcasts",
        "Turn media volume up to 70%"
    ),
    "System" to listOf(
        "Turn on Flashlight",
        "Set brightness to 50%",
        "Enable Do Not Disturb mode",
        "Open Wi-Fi settings",
        "Check current battery level"
    ),
    "Navigation & Screen" to listOf(
        "Scroll down to read more",
        "Tap Send on the current screen",
        "Go back to home screen",
        "Summarize what's on my screen right now"
    )
)

internal data class CommandFilterChipOption(val categoryKey: String, val chipLabel: String)

internal val COMMAND_FILTER_OPTIONS = listOf(
    CommandFilterChipOption("All", "All"),
    CommandFilterChipOption("Learned", "Custom"),
    CommandFilterChipOption("Messaging", "Chats"),
    CommandFilterChipOption("Media", "Audio & Video"),
    CommandFilterChipOption("System", "Device Controls"),
    CommandFilterChipOption("Navigation & Screen", "Screen Actions")
)

internal fun parseCommandCategoriesJson(rawJson: String): List<Pair<String, List<String>>>? = runCatching {
    val root = JsonParser.parseString(rawJson).takeIf { it.isJsonObject }?.asJsonObject ?: return@runCatching null
    val categoriesArray = root.getAsJsonArray("commandCategories") ?: return@runCatching null
    val parsed = buildList {
        for (catEl in categoriesArray) {
            val categoryObj = catEl.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val categoryName = categoryObj.get("category")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
            val cmdsArray = categoryObj.getAsJsonArray("commands") ?: continue
            val prompts = buildList {
                for (entry in cmdsArray) {
                    val prompt = when {
                        entry.isJsonObject -> entry.asJsonObject.get("prompt")?.takeIf { it.isJsonPrimitive }?.asString
                        entry.isJsonPrimitive -> entry.asString
                        else -> null
                    }?.trim().orEmpty()
                    if (prompt.isNotEmpty()) add(prompt)
                }
            }
            if (categoryName.isNotEmpty() && prompts.isNotEmpty()) add(categoryName to prompts)
        }
    }
    parsed.takeIf { it.isNotEmpty() }
}.getOrNull()

internal fun loadBuiltinCommandCategories(context: Context): List<Pair<String, List<String>>> {
    val raw = runCatching {
        context.assets.open("command_catalog.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrNull()
    return raw?.let(::parseCommandCategoriesJson) ?: BUILTIN_COMMAND_CATEGORIES
}

internal fun parseCommandRequirementMap(rawJson: String): Map<String, String> = runCatching {
    val root = JsonParser.parseString(rawJson).takeIf { it.isJsonObject }?.asJsonObject ?: return@runCatching emptyMap()
    val categoriesArray = root.getAsJsonArray("commandCategories") ?: return@runCatching emptyMap()
    buildMap {
        for (catEl in categoriesArray) {
            val categoryObj = catEl.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val cmdsArray = categoryObj.getAsJsonArray("commands") ?: continue
            for (entry in cmdsArray) {
                val obj = entry.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val prompt = obj.get("prompt")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
                if (prompt.isEmpty()) continue
                val reqA11y = obj.get("requiresAccessibility")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
                val reqNotif = obj.get("requiresNotificationAccess")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
                put(
                    prompt,
                    when {
                        reqA11y -> "Optional Accessibility"
                        reqNotif -> "Notification Access"
                        else -> "Instant"
                    }
                )
            }
        }
    }
}.getOrDefault(emptyMap())

private fun normalizeSearchToken(value: String): String =
    value.lowercase().replace(Regex("[-_\\u2010-\\u2015]+"), "")

internal fun filterBuiltinCommands(
    query: String,
    selectedCategory: String,
    categories: List<Pair<String, List<String>>> = BUILTIN_COMMAND_CATEGORIES
): List<Pair<String, List<String>>> {
    val trimmedQuery = query.trim()
    val compactQuery = normalizeSearchToken(trimmedQuery)
    return categories.mapNotNull { (category, cmds) ->
        if (selectedCategory != "All" && category != selectedCategory) return@mapNotNull null
        val filtered = if (trimmedQuery.isEmpty()) {
            cmds
        } else {
            val matchesCat = category.contains(trimmedQuery, ignoreCase = true) ||
                (compactQuery.isNotEmpty() && normalizeSearchToken(category).contains(compactQuery))
            cmds.filter {
                matchesCat ||
                    it.contains(trimmedQuery, ignoreCase = true) ||
                    (compactQuery.isNotEmpty() && normalizeSearchToken(it).contains(compactQuery))
            }
        }
        if (filtered.isEmpty()) null else category to filtered
    }
}

@Composable
fun CommandsLibraryScreen(
    onBack: () -> Unit,
    onCommandSelected: (String) -> Unit,
    onCreateCustomCommand: () -> Unit,
    viewModel: CustomCommandsViewModel = hiltViewModel()
) {
    val customActions by viewModel.customActions.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val colors = MaxTheme.colors
    var builtinCategories by remember { mutableStateOf(BUILTIN_COMMAND_CATEGORIES) }
    var requirementLabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    LaunchedEffect(context) {
        val loaded = withContext(Dispatchers.IO) {
            val raw = runCatching {
                context.assets.open("command_catalog.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrNull()
            val cats = raw?.let(::parseCommandCategoriesJson) ?: BUILTIN_COMMAND_CATEGORIES
            val reqs = raw?.let(::parseCommandRequirementMap).orEmpty()
            cats to reqs
        }
        builtinCategories = loaded.first
        requirementLabels = loaded.second
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var actionToDelete by remember { mutableStateOf<CustomAction?>(null) }

    val filteredCustom = remember(customActions, searchQuery, selectedCategory) {
        if (selectedCategory != "All" && selectedCategory != "Learned") emptyList()
        else if (searchQuery.isBlank()) customActions
        else customActions.filter { it.command.contains(searchQuery.trim(), ignoreCase = true) }
    }
    val filteredBuiltins = remember(builtinCategories, searchQuery, selectedCategory) {
        if (selectedCategory == "Learned") emptyList()
        else filterBuiltinCommands(searchQuery, selectedCategory, builtinCategories)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        VisualVibe.LiquidBackground()
        Column(modifier = Modifier.fillMaxSize()) {
            MaxTopBar(
                title = "Command Library",
                subtitle = "${customActions.size} custom · tap any prompt to try",
                onBack = onBack,
                trailing = {
                    IconButton(onClick = onCreateCustomCommand) {
                        Icon(Icons.Rounded.Add, "Teach custom workflow", tint = colors.accentText)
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
                            placeholder = "Search voice commands..."
                        )
                    }

                    item(key = "chips") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                        ) {
                            COMMAND_FILTER_OPTIONS.forEach { opt ->
                                FilterChip(
                                    selected = selectedCategory == opt.categoryKey,
                                    onClick = { selectedCategory = opt.categoryKey },
                                    label = { Text(opt.chipLabel) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.accentSubtle,
                                        selectedLabelColor = colors.onAccentSubtle
                                    )
                                )
                            }
                        }
                    }

                    if (selectedCategory == "Learned" || filteredCustom.isNotEmpty()) {
                        item(key = "custom_hdr") { GroupedSectionHeader("Custom Taught Workflows") }
                        if (filteredCustom.isEmpty()) {
                            item(key = "custom_empty") {
                                MaxEmptyState(
                                    icon = Icons.Rounded.RecordVoiceOver,
                                    title = "No custom workflows yet",
                                    description = "Demonstrate any multi-step tap flow once and replay it hands-free by voice.",
                                    actionLabel = "Teach Workflow",
                                    onAction = onCreateCustomCommand
                                )
                            }
                        } else {
                            items(filteredCustom, key = { "custom_${it.id}" }) { action ->
                                CustomCommandItem(
                                    action = action,
                                    onRun = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onCommandSelected(action.command)
                                    },
                                    onDelete = { actionToDelete = action }
                                )
                            }
                        }
                    }

                    filteredBuiltins.forEach { (category, cmds) ->
                        item(key = "cat_$category") { GroupedSectionHeader(category) }
                        items(cmds, key = { "${category}_$it" }) { cmd ->
                            LibraryCommandItem(
                                command = cmd,
                                requirementLabel = requirementLabels[cmd],
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onCommandSelected(cmd)
                                }
                            )
                        }
                    }

                    if (filteredCustom.isEmpty() && filteredBuiltins.isEmpty()) {
                        item(key = "no_results") {
                            MaxEmptyState(
                                icon = Icons.Rounded.Bolt,
                                title = "No commands matched",
                                description = "Try another keyword or clear your category filter.",
                                actionLabel = "Clear Filters",
                                onAction = { searchQuery = ""; selectedCategory = "All" }
                            )
                        }
                    }

                    item(key = "teach_cta") {
                        Spacer(Modifier.height(MaxSpacing.sm))
                        MaxPrimaryButton(
                            text = "Teach Custom Workflow",
                            icon = Icons.Rounded.Add,
                            onClick = onCreateCustomCommand,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    val pendingDelete = actionToDelete
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { actionToDelete = null },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Delete workflow?") },
            text = { Text("Remove \"${pendingDelete.command}\" from your saved custom actions?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAction(pendingDelete)
                        actionToDelete = null
                    }
                ) {
                    Text("Delete", color = colors.dangerText, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { actionToDelete = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
fun CustomCommandItem(
    action: CustomAction,
    onRun: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaxTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .spatialCard(shape = RoundedCornerShape(MaxRadii.card))
            .clickable(onClick = onRun)
            .padding(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
    ) {
        IconWell(Icons.Rounded.AutoAwesome, colors.accentSubtle, colors.accentText)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(action.command, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            Text(
                "${action.steps?.size ?: 0} steps · ${action.type.name.lowercase()}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Rounded.DeleteOutline, "Delete workflow", tint = colors.dangerText, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun LibraryCommandItem(
    command: String,
    requirementLabel: String? = null,
    onClick: () -> Unit
) {
    val colors = MaxTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .spatialCard(shape = RoundedCornerShape(MaxRadii.card))
            .clickable(onClick = onClick)
            .padding(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
    ) {
        IconWell(Icons.Rounded.PlayArrow, colors.surfaceElevated, colors.accentText, size = 32.dp, iconSize = 18.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(command, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            if (!requirementLabel.isNullOrBlank()) {
                StatusPillBadge(
                    label = requirementLabel,
                    containerColor = colors.surfaceElevated,
                    contentColor = colors.textMuted
                )
            }
        }
    }
}
