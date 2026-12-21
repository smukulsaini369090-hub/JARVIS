package com.maxai.jarvis.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.data.db.ChatSessionSummary
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun ChatSessionsDrawerSheetContent(
    isPermanent: Boolean,
    sessions: List<ChatSessionSummary>,
    activeSessionId: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onNewChat: () -> Unit,
    onSelectSession: (String) -> Unit,
    onTogglePinSession: (String) -> Unit,
    onRenameSession: (String, String) -> Unit,
    onDeleteSession: (String) -> Unit
) {
    val colors = MaxTheme.colors
    if (isPermanent) {
        PermanentDrawerSheet(
            modifier = Modifier.width(308.dp),
            drawerContainerColor = colors.surface,
            drawerContentColor = colors.textPrimary
        ) {
            DrawerInnerBody(
                sessions = sessions,
                activeSessionId = activeSessionId,
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                onNewChat = onNewChat,
                onSelectSession = onSelectSession,
                onTogglePinSession = onTogglePinSession,
                onRenameSession = onRenameSession,
                onDeleteSession = onDeleteSession
            )
        }
    } else {
        ModalDrawerSheet(
            modifier = Modifier.width(316.dp),
            drawerContainerColor = colors.surface,
            drawerContentColor = colors.textPrimary
        ) {
            DrawerInnerBody(
                sessions = sessions,
                activeSessionId = activeSessionId,
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                onNewChat = onNewChat,
                onSelectSession = onSelectSession,
                onTogglePinSession = onTogglePinSession,
                onRenameSession = onRenameSession,
                onDeleteSession = onDeleteSession
            )
        }
    }
}

@Composable
private fun DrawerInnerBody(
    sessions: List<ChatSessionSummary>,
    activeSessionId: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onNewChat: () -> Unit,
    onSelectSession: (String) -> Unit,
    onTogglePinSession: (String) -> Unit,
    onRenameSession: (String, String) -> Unit,
    onDeleteSession: (String) -> Unit
) {
    val colors = MaxTheme.colors
    val haptic = LocalHapticFeedback.current
    var renameTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameDraft by rememberSaveable { mutableStateOf("") }
    var deleteTargetId by rememberSaveable { mutableStateOf<String?>(null) }

    val renameTarget = remember(sessions, renameTargetId) {
        renameTargetId?.let { id -> sessions.firstOrNull { it.sessionId == id } }
    }
    val deleteTarget = remember(sessions, deleteTargetId) {
        deleteTargetId?.let { id -> sessions.firstOrNull { it.sessionId == id } }
    }

    val pinnedSessions = remember(sessions) { sessions.filter { it.isPinned } }
    val bucketedRecent = remember(sessions) {
        bucketSessionsByDate(sessions.filterNot { it.isPinned })
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = MaxSpacing.md, vertical = MaxSpacing.md),
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
            ) {
                Icon(Icons.Rounded.Forum, contentDescription = null, tint = colors.accentText)
                Text(
                    text = "Conversations",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            }
            Button(
                onClick = onNewChat,
                modifier = Modifier.defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                shape = RoundedCornerShape(MaxRadii.control),
                contentPadding = PaddingValues(horizontal = MaxSpacing.md),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                )
            ) {
                Icon(Icons.Rounded.AddComment, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(MaxSpacing.xs))
                Text("New Chat", style = MaterialTheme.typography.labelLarge)
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Search chats & messages...") },
            singleLine = true,
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textSecondary)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSearchQueryChange("")
                        },
                        modifier = Modifier.size(MaxSpacing.touchTargetMin)
                    ) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Clear search", tint = colors.textSecondary)
                    }
                }
            },
            shape = RoundedCornerShape(MaxRadii.pill),
            colors = MaxAiFieldDefaults.outlinedColors(colors),
            modifier = Modifier.fillMaxWidth()
        )

        HorizontalDivider(color = colors.borderHairline)

        if (sessions.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (searchQuery.isBlank()) {
                        "Your conversations appear here."
                    } else {
                        "No chats matching \"$searchQuery\"."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
            ) {
                if (pinnedSessions.isNotEmpty()) {
                    item(key = "section_pinned") {
                        Text(
                            text = "Pinned",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accentText,
                            modifier = Modifier
                                .semantics { heading() }
                                .padding(horizontal = MaxSpacing.xs, vertical = MaxSpacing.xs)
                        )
                    }
                    items(
                        items = pinnedSessions,
                        key = { "pin_${it.sessionId}" },
                        contentType = { "session_row" }
                    ) { session ->
                        SessionDrawerRow(
                            session = session,
                            isSelected = session.sessionId == activeSessionId,
                            onSelect = { onSelectSession(session.sessionId) },
                            onTogglePin = { onTogglePinSession(session.sessionId) },
                            onRequestRename = {
                                renameTargetId = session.sessionId
                                renameDraft = session.title
                            },
                            onRequestDelete = { deleteTargetId = session.sessionId }
                        )
                    }
                }

                bucketedRecent.forEach { (bucketLabel, bucketItems) ->
                    item(key = "section_$bucketLabel") {
                        Text(
                            text = bucketLabel.uppercase(),
                            style = MaxTypographyExtras.SectionEyebrow,
                            color = colors.textMuted,
                            modifier = Modifier
                                .semantics { heading() }
                                .padding(horizontal = MaxSpacing.xs, vertical = MaxSpacing.xs)
                        )
                    }
                    items(
                        items = bucketItems,
                        key = { "rec_${it.sessionId}" },
                        contentType = { "session_row" }
                    ) { session ->
                        SessionDrawerRow(
                            session = session,
                            isSelected = session.sessionId == activeSessionId,
                            onSelect = { onSelectSession(session.sessionId) },
                            onTogglePin = { onTogglePinSession(session.sessionId) },
                            onRequestRename = {
                                renameTargetId = session.sessionId
                                renameDraft = session.title
                            },
                            onRequestDelete = { deleteTargetId = session.sessionId }
                        )
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTargetId = null },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Rename Conversation", fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    label = { Text("Conversation title") },
                    colors = MaxAiFieldDefaults.outlinedColors(colors),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRenameSession(target.sessionId, renameDraft)
                        renameTargetId = null
                    },
                    enabled = renameDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTargetId = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTargetId = null },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.dangerText,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Delete Conversation?", fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "\"${target.title}\" and all ${target.messageCount} messages inside it will be permanently deleted from this device."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDeleteSession(target.sessionId)
                        deleteTargetId = null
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
                TextButton(onClick = { deleteTargetId = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun SessionDrawerRow(
    session: ChatSessionSummary,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onTogglePin: () -> Unit,
    onRequestRename: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val colors = MaxTheme.colors
    val haptic = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        onClick = onSelect,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
            .semantics { selected = isSelected },
        shape = RoundedCornerShape(MaxRadii.control),
        color = if (isSelected) colors.accentSubtle else Color.Transparent,
        border = if (isSelected) BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)) else null
    ) {
        Row(
            modifier = Modifier.padding(start = MaxSpacing.md, end = MaxSpacing.xs, top = MaxSpacing.sm, bottom = MaxSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                ) {
                    if (session.isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = if (isSelected) colors.onAccentSubtle else colors.accentText,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = session.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isSelected) colors.onAccentSubtle else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${session.messageCount} msgs • ${formatSessionDate(session.updatedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) colors.onAccentSubtle.copy(alpha = 0.8f) else colors.textMuted,
                    maxLines = 1
                )
            }

            Box {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        menuExpanded = true
                    },
                    modifier = Modifier.size(MaxSpacing.touchTargetMin)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Options for ${session.title}",
                        tint = if (isSelected) colors.onAccentSubtle else colors.textSecondary
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(if (session.isPinned) "Unpin" else "Pin") },
                        leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePin()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRequestRename()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = colors.dangerText) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = colors.dangerText) },
                        onClick = {
                            menuExpanded = false
                            onRequestDelete()
                        }
                    )
                }
            }
        }
    }
}

private val dateFormatCache = object : ThreadLocal<MutableMap<Pair<String, Locale>, SimpleDateFormat>>() {
    override fun initialValue(): MutableMap<Pair<String, Locale>, SimpleDateFormat> = HashMap()
}

private fun formatWithCachedDatePattern(timestampMs: Long, pattern: String): String {
    val locale = Locale.getDefault()
    val cache = dateFormatCache.get() ?: HashMap<Pair<String, Locale>, SimpleDateFormat>().also {
        dateFormatCache.set(it)
    }
    val formatter = cache.getOrPut(pattern to locale) { SimpleDateFormat(pattern, locale) }
    return formatter.format(Date(timestampMs))
}

internal fun formatMessageTime(timestampMs: Long): String =
    formatWithCachedDatePattern(timestampMs, "HH:mm")

internal fun formatSessionDate(timestampMs: Long): String =
    formatWithCachedDatePattern(timestampMs, "MMM d")

private fun bucketSessionsByDate(
    sessions: List<ChatSessionSummary>,
    nowMs: Long = System.currentTimeMillis()
): List<Pair<String, List<ChatSessionSummary>>> {
    if (sessions.isEmpty()) return emptyList()
    val cal = Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val startOfToday = cal.timeInMillis
    val startOfYesterday = startOfToday - 86_400_000L
    val startOf7Days = startOfToday - 7L * 86_400_000L

    val today = mutableListOf<ChatSessionSummary>()
    val yesterday = mutableListOf<ChatSessionSummary>()
    val week = mutableListOf<ChatSessionSummary>()
    val older = mutableListOf<ChatSessionSummary>()

    sessions.forEach { s ->
        when {
            s.updatedAt >= startOfToday -> today.add(s)
            s.updatedAt >= startOfYesterday -> yesterday.add(s)
            s.updatedAt >= startOf7Days -> week.add(s)
            else -> older.add(s)
        }
    }

    return buildList {
        if (today.isNotEmpty()) add("Today" to today)
        if (yesterday.isNotEmpty()) add("Yesterday" to yesterday)
        if (week.isNotEmpty()) add("Previous 7 days" to week)
        if (older.isNotEmpty()) add("Older" to older)
    }
}
