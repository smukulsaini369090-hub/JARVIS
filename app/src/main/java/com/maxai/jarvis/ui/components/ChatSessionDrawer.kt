package com.maxai.jarvis.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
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
import com.maxai.jarvis.ui.design.MaxEmptyState
import com.maxai.jarvis.ui.studio.StudioGradientButton
import com.maxai.jarvis.ui.studio.StudioSearchBar
import com.maxai.jarvis.ui.studio.rememberStudioTokens
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.MotionSpecs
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
    val s = rememberStudioTokens()
    if (isPermanent) {
        PermanentDrawerSheet(
            modifier = Modifier
                .width(308.dp)
                .border(0.75.dp, s.borderSubtle),
            drawerContainerColor = s.sheetSurface,
            drawerContentColor = s.textPrimary
        ) {
            DrawerInnerContent(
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
            modifier = Modifier.width(312.dp),
            drawerShape = RoundedCornerShape(topEnd = s.cardRadius, bottomEnd = s.cardRadius),
            drawerContainerColor = s.sheetSurface,
            drawerContentColor = s.textPrimary
        ) {
            DrawerInnerContent(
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
private fun DrawerInnerContent(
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
    var renamingSession by remember { mutableStateOf<ChatSessionSummary?>(null) }
    var renameDraft by rememberSaveable { mutableStateOf("") }
    var deletingSession by remember { mutableStateOf<ChatSessionSummary?>(null) }

    val pinned = remember(sessions) { sessions.filter { it.isPinned } }
    val unpinned = remember(sessions) { sessions.filterNot { it.isPinned } }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md),
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = "Conversations",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = "${sessions.size} saved locally",
                    style = MaxTypographyExtras.TabularLabel,
                    color = colors.textMuted
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(colors.accentSubtle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Forum,
                    contentDescription = null,
                    tint = colors.accentText,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        StudioGradientButton(
            text = "New conversation",
            icon = Icons.Rounded.Add,
            onClick = onNewChat,
            modifier = Modifier.fillMaxWidth()
        )

        StudioSearchBar(
            query = searchQuery,
            onQueryChange = onSearchQueryChange,
            placeholder = "Search conversations..."
        )

        if (sessions.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                MaxEmptyState(
                    icon = Icons.Rounded.Forum,
                    title = if (searchQuery.isBlank()) "No conversations yet" else "No matching chats",
                    description = if (searchQuery.isBlank()) {
                        "Your encrypted Room conversations appear here automatically."
                    } else {
                        "Try a shorter keyword or clear the search filter."
                    },
                    actionLabel = if (searchQuery.isBlank()) null else "Clear search",
                    onAction = if (searchQuery.isBlank()) null else ({ onSearchQueryChange("") })
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = MaxSpacing.xs)
            ) {
                if (pinned.isNotEmpty()) {
                    item(key = "hdr_pinned") {
                        Text(
                            text = "PINNED",
                            style = MaxTypographyExtras.SectionEyebrow,
                            color = colors.textMuted,
                            modifier = Modifier.padding(horizontal = MaxSpacing.sm, vertical = 4.dp)
                        )
                    }
                    items(pinned, key = { "pin_${it.sessionId}" }) { session ->
                        SessionCardItem(
                            session = session,
                            isActive = session.sessionId == activeSessionId,
                            onSelect = { onSelectSession(session.sessionId) },
                            onTogglePin = { onTogglePinSession(session.sessionId) },
                            onStartRename = {
                                renameDraft = session.title
                                renamingSession = session
                            },
                            onRequestDelete = { deletingSession = session }
                        )
                    }
                }

                if (unpinned.isNotEmpty()) {
                    item(key = "hdr_recent") {
                        Text(
                            text = "RECENT",
                            style = MaxTypographyExtras.SectionEyebrow,
                            color = colors.textMuted,
                            modifier = Modifier.padding(
                                start = MaxSpacing.sm,
                                end = MaxSpacing.sm,
                                top = if (pinned.isNotEmpty()) MaxSpacing.md else 4.dp,
                                bottom = 4.dp
                            )
                        )
                    }
                    items(unpinned, key = { "rec_${it.sessionId}" }) { session ->
                        SessionCardItem(
                            session = session,
                            isActive = session.sessionId == activeSessionId,
                            onSelect = { onSelectSession(session.sessionId) },
                            onTogglePin = { onTogglePinSession(session.sessionId) },
                            onStartRename = {
                                renameDraft = session.title
                                renamingSession = session
                            },
                            onRequestDelete = { deletingSession = session }
                        )
                    }
                }
            }
        }
    }

    val targetRename = renamingSession
    if (targetRename != null) {
        AlertDialog(
            onDismissRequest = { renamingSession = null },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Rename conversation") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it.take(80) },
                    singleLine = true,
                    label = { Text("Title") },
                    colors = MaxAiFieldDefaults.outlinedColors(colors),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleaned = renameDraft.trim()
                        if (cleaned.isNotEmpty()) onRenameSession(targetRename.sessionId, cleaned)
                        renamingSession = null
                    }
                ) {
                    Text("Save", color = colors.accentText, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingSession = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    val targetDelete = deletingSession
    if (targetDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingSession = null },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = { Text("Delete conversation?") },
            text = {
                Text("This removes \"${targetDelete.title}\" and all its local messages permanently.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSession(targetDelete.sessionId)
                        deletingSession = null
                    }
                ) {
                    Text("Delete", color = colors.dangerText, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingSession = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun SessionCardItem(
    session: ChatSessionSummary,
    isActive: Boolean,
    onSelect: () -> Unit,
    onTogglePin: () -> Unit,
    onStartRename: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val colors = MaxTheme.colors
    val s = rememberStudioTokens()
    val haptic = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    val container by animateColorAsState(
        targetValue = if (isActive) s.pillActive else Color.Transparent,
        animationSpec = MotionSpecs.iosInteractiveSpring(MaxTheme.reducedMotion),
        label = "session_bg"
    )
    val border = if (isActive) BorderStroke(0.75.dp, s.borderTopSpecular.copy(alpha = 0.6f)) else null

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { selected = isActive }
            .clip(RoundedCornerShape(MaxRadii.control + 2.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = androidx.compose.material3.ripple()
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelect()
            },
        shape = RoundedCornerShape(MaxRadii.control + 2.dp),
        color = container,
        border = border
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp)
                .padding(start = MaxSpacing.md, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (session.isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = colors.accentText,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = session.title.ifBlank { "Untitled conversation" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isActive) colors.onAccentSubtle else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${formatSessionDate(session.updatedAt)} · ${session.messageCount} msgs",
                    style = MaxTypographyExtras.TabularLabel,
                    color = if (isActive) colors.onAccentSubtle.copy(alpha = 0.78f) else colors.textMuted,
                    maxLines = 1
                )
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Conversation actions",
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = colors.surfaceElevated
                ) {
                    DropdownMenuItem(
                        text = { Text(if (session.isPinned) "Unpin" else "Pin to top", color = colors.textPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.PushPin, null, tint = colors.accentText) },
                        onClick = {
                            menuExpanded = false
                            onTogglePin()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Rename", color = colors.textPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = colors.textSecondary) },
                        onClick = {
                            menuExpanded = false
                            onStartRename()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = colors.dangerText) },
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = colors.dangerText) },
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

internal fun formatMessageTime(timestampMs: Long): String =
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestampMs))

internal fun formatSessionDate(timestampMs: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = timestampMs }
    return when {
        now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR) -> "Today"
        now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) - then.get(Calendar.DAY_OF_YEAR) == 1 -> "Yesterday"
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestampMs))
    }
}
