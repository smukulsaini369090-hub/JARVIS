package com.maxai.jarvis.ui

import android.content.Context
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.maxai.jarvis.data.model.ActionType
import com.maxai.jarvis.data.model.CustomAction
import com.maxai.jarvis.ui.components.GroupedInsetContainer
import com.maxai.jarvis.ui.components.GroupedSectionHeader
import com.maxai.jarvis.ui.components.MaxAiFieldDefaults
import com.maxai.jarvis.ui.components.StatusPillBadge
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.groupedInsetCard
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

internal data class CommandFilterChipOption(
    val categoryKey: String,
    val chipLabel: String
)

internal val COMMAND_FILTER_OPTIONS = listOf(
    CommandFilterChipOption("All", "All"),
    CommandFilterChipOption("Learned", "Custom"),
    CommandFilterChipOption("Messaging", "Chats"),
    CommandFilterChipOption("Media", "Audio & Video"),
    CommandFilterChipOption("System", "Device Controls"),
    CommandFilterChipOption("Navigation & Screen", "Screen Actions")
)

internal fun parseCommandCategoriesJson(rawJson: String): List<Pair<String, List<String>>>? {
    return runCatching {
        val root = com.google.gson.JsonParser.parseString(rawJson)
            .takeIf { it.isJsonObject }?.asJsonObject ?: return@runCatching null
        val categoriesArray = root.getAsJsonArray("commandCategories") ?: return@runCatching null
        val parsed = buildList {
            for (catEl in categoriesArray) {
                val categoryObj = catEl.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val categoryName = categoryObj.get("category")
                    ?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
                val cmdsArray = categoryObj.getAsJsonArray("commands") ?: continue
                val prompts = buildList {
                    for (entry in cmdsArray) {
                        val prompt = when {
                            entry.isJsonObject -> entry.asJsonObject.get("prompt")
                                ?.takeIf { it.isJsonPrimitive }?.asString
                            entry.isJsonPrimitive -> entry.asString
                            else -> null
                        }?.trim().orEmpty()
                        if (prompt.isNotEmpty()) add(prompt)
                    }
                }
                if (categoryName.isNotEmpty() && prompts.isNotEmpty()) {
                    add(categoryName to prompts)
                }
            }
        }
        parsed.takeIf { it.isNotEmpty() }
    }.getOrNull()
}

internal fun loadBuiltinCommandCategories(context: Context): List<Pair<String, List<String>>> {
    val raw = runCatching {
        context.assets.open("command_catalog.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrNull()
    return raw?.let(::parseCommandCategoriesJson) ?: BUILTIN_COMMAND_CATEGORIES
}

internal fun parseCommandRequirementMap(rawJson: String): Map<String, String> {
    return runCatching {
        val root = com.google.gson.JsonParser.parseString(rawJson)
            .takeIf { it.isJsonObject }?.asJsonObject ?: return@runCatching emptyMap()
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
                            else -> "No Accessibility needed"
                        }
                    )
                }
            }
        }
    }.getOrDefault(emptyMap())
}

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
        if (selectedCategory != "All" && category != selectedCategory) {
            return@mapNotNull null
        }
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

@OptIn(ExperimentalMaterial3Api::class)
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

    val filteredCustomActions = remember(customActions, searchQuery, selectedCategory) {
        if (selectedCategory != "All" && selectedCategory != "Learned") {
            emptyList()
        } else if (searchQuery.isBlank()) {
            customActions
        } else {
            val q = searchQuery.trim()
            customActions.filter { it.command.contains(q, ignoreCase = true) }
        }
    }

    val filteredBuiltins = remember(searchQuery, selectedCategory, builtinCategories) {
        if (selectedCategory == "Learned") emptyList()
        else filterBuiltinCommands(searchQuery, selectedCategory, builtinCategories)
    }

    val filterCategories = remember { COMMAND_FILTER_OPTIONS }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Command Library",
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
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCreateCustomCommand()
                },
                modifier = Modifier.navigationBarsPadding(),
                containerColor = colors.accent,
                contentColor = colors.onAccent
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Record New Command"
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            VisualVibe.LiquidBackground()

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding(),
                contentPadding = PaddingValues(
                    start = MaxSpacing.screenHorizontal,
                    end = MaxSpacing.screenHorizontal,
                    top = MaxSpacing.sm,
                    bottom = MaxSpacing.xxxl * 2
                ),
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.md),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item(key = "library_search") {
                    Column(
                        modifier = Modifier
                            .widthIn(max = MaxSpacing.readingMaxWidth)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search voice & chat commands...") },
                            singleLine = true,
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textSecondary)
                            },
                            supportingText = {
                                Text(
                                    text = "Offline quick commands cover core device and top Hindi/English actions. Broader Hindi/Hinglish requests use your BYOK Gemini key.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(MaxSpacing.touchTargetMin)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Clear,
                                            contentDescription = "Clear search",
                                            tint = colors.textSecondary
                                        )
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
                            filterCategories.forEach { option ->
                                FilterChip(
                                    selected = selectedCategory == option.categoryKey,
                                    onClick = { selectedCategory = option.categoryKey },
                                    label = { Text(option.chipLabel) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.accentSubtle,
                                        selectedLabelColor = colors.onAccentSubtle,
                                        containerColor = colors.surfaceRaised,
                                        labelColor = colors.textSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selectedCategory == option.categoryKey,
                                        borderColor = colors.borderHairline,
                                        selectedBorderColor = colors.accent
                                    )
                                )
                            }
                        }
                    }
                }

                if (selectedCategory == "All" || selectedCategory == "Learned") {
                    item(key = "header_learned") {
                        GroupedSectionHeader(
                            title = "Learned Commands",
                            modifier = Modifier
                                .widthIn(max = MaxSpacing.readingMaxWidth)
                                .fillMaxWidth()
                        )
                    }

                    if (filteredCustomActions.isEmpty()) {
                        item(key = "learned_empty") {
                            GroupedInsetContainer(
                                modifier = Modifier
                                    .widthIn(max = MaxSpacing.readingMaxWidth)
                                    .fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(MaxSpacing.lg),
                                    verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                                ) {
                                    Text(
                                        text = if (customActions.isEmpty()) {
                                            "No recorded macros yet"
                                        } else {
                                            "No learned commands match \"$searchQuery\""
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Teach MAX AI custom touch sequences or save reusable instructions directly from your screen.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                    if (customActions.isEmpty()) {
                                        OutlinedButton(
                                            onClick = onCreateCustomCommand,
                                            modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                                            shape = RoundedCornerShape(MaxRadii.control),
                                            border = BorderStroke(1.dp, colors.borderStrong)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = null,
                                                tint = colors.accentText,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(MaxSpacing.xs))
                                            Text("Teach Custom Command", color = colors.accentText)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(
                            items = filteredCustomActions,
                            key = { "learned_${it.id}" },
                            contentType = { "custom_cmd" }
                        ) { action ->
                            Box(
                                modifier = Modifier
                                    .widthIn(max = MaxSpacing.readingMaxWidth)
                                    .fillMaxWidth()
                            ) {
                                CustomCommandItem(
                                    action = action,
                                    onDelete = { actionToDelete = action },
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onCommandSelected(action.command)
                                    }
                                )
                            }
                        }
                    }
                }

                filteredBuiltins.forEach { (category, cmds) ->
                    item(key = "header_$category") {
                        GroupedSectionHeader(
                            title = category,
                            modifier = Modifier
                                .widthIn(max = MaxSpacing.readingMaxWidth)
                                .fillMaxWidth()
                        )
                    }
                    items(
                        items = cmds,
                        key = { cmd -> "cmd_${category}_$cmd" },
                        contentType = { "library_cmd" }
                    ) { cmd ->
                        Box(
                            modifier = Modifier
                                .widthIn(max = MaxSpacing.readingMaxWidth)
                                .fillMaxWidth()
                        ) {
                            LibraryCommandItem(
                                name = cmd,
                                requirementLabel = requirementLabels[cmd]
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCommandSelected(cmd)
                            }
                        }
                    }
                }
            }
        }
    }

    actionToDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { actionToDelete = null },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Delete learned command?", fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "Remove \"${pending.command}\" from your saved commands?",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteAction(pending)
                        actionToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.danger,
                        contentColor = colors.onDanger
                    )
                ) {
                    Text("Delete")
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
    onDelete: () -> Unit,
    onClick: () -> Unit
) {
    val colors = MaxTheme.colors
    val cardShape = RoundedCornerShape(MaxRadii.group)
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
            .groupedInsetCard(shape = cardShape),
        shape = cardShape,
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(MaxSpacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = action.command,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (action.type == ActionType.RECORDED) "Recorded Macro" else "Text Instruction",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accentText
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(MaxSpacing.touchTargetMin)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete ${action.command}",
                    tint = colors.dangerText
                )
            }
        }
    }
}

@Composable
fun LibraryCommandItem(
    name: String,
    requirementLabel: String? = null,
    onClick: () -> Unit
) {
    val colors = MaxTheme.colors
    val cardShape = RoundedCornerShape(MaxRadii.group)
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
            .groupedInsetCard(shape = cardShape),
        shape = cardShape,
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(MaxSpacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium
                )
                if (requirementLabel != null) {
                    val isDirect = requirementLabel == "No Accessibility needed"
                    val isNotif = requirementLabel == "Notification Access"
                    StatusPillBadge(
                        label = requirementLabel,
                        containerColor = when {
                            isDirect -> colors.successContainer
                            isNotif -> colors.warningContainer
                            else -> colors.surfaceHighest
                        },
                        contentColor = when {
                            isDirect -> colors.onSuccessContainer
                            isNotif -> colors.onWarningContainer
                            else -> colors.textSecondary
                        }
                    )
                }
            }
            Spacer(Modifier.width(MaxSpacing.sm))
            Icon(
                imageVector = Icons.Rounded.ArrowOutward,
                contentDescription = "Try in Chat",
                tint = colors.accentText,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
