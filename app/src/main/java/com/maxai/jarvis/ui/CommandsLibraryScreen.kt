package com.maxai.jarvis.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import com.maxai.jarvis.data.model.CustomAction
import com.maxai.jarvis.ui.viewmodel.CustomCommandsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommandsLibraryScreen(
    onBack: () -> Unit,
    onCommandSelected: (String) -> Unit,
    onCreateCustomCommand: () -> Unit,
    viewModel: CustomCommandsViewModel = hiltViewModel()
) {
    val haptic = LocalHapticFeedback.current
    val customActions by viewModel.customActions.collectAsState()
    val categories = remember {
        mapOf(
            "Core Navigation & System" to listOf(
                "Go Home / Ghar jao", 
                "Go Back / Pichhe jao", 
                "Open Recents / Recent apps", 
                "Open Notifications", 
                "Show Grid / Grid dikhao",
                "Set Alarm for [Time]",
                "Set Timer for [X] minutes",
                "Start/Stop Stopwatch",
                "Close All Apps / Sari apps band karo",
                "System Status / Phone ki halat", 
                "Battery Level / Battery kitni hai"
            ),
            "Communication & Messaging" to listOf(
                "Call [Contact] / Phone lagao", 
                "Start conference call with [Name] and [Name]",
                "Send WhatsApp to [Name] saying [Message]", 
                "Reply [Message] / Jawab do", 
                "Read last message / Pichhla message padho",
                "Save number [Number] as [Name]",
                "Delete contact [Name] / Contact mitao",
                "Block this number / Number block karo",
                "Enable Driving Mode / Driving mode on karo"
            ),
            "Media, Reels & Reading" to listOf(
                "Play/Pause/Skip",
                "Rewind/Fast Forward",
                "Start Reading / Padhna shuru karo",
                "Faster / Slower (Reading Speed)",
                "Next Reel / Agli reel",
                "Previous Reel / Pichhli reel",
                "Set Sleep Timer for [X] minutes"
            ),
            "AI Productivity & Tools" to listOf(
                "Calculate [Math Expression]",
                "Translate [Text] to [Language]",
                "Take a note: [Content]",
                "Read my notes / Mere notes padho",
                "Good Morning / Shubh prabhat (Routine)",
                "Take me to [Place] / Le chalo (Navigation)"
            ),
            "Device Controls & Typing" to listOf(
                "Flashlight On/Off", 
                "Bluetooth On/Off", 
                "Set Volume to [X] percent", 
                "Set Brightness to [X] percent",
                "Type [Text] / Likho [Text]",
                "Bina space ke likho [Text]"
            ),
            "Vision & Camera" to listOf(
                "Take a selfie / Selfie khincho",
                "Click a photo / Photo click karo",
                "Read Screen / Screen padho"
            )
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("MAX AI Command Library", fontWeight = FontWeight.ExtraBold) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        "Discover everything MAX AI can do. Speak these commands naturally.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                }

            item {
                Surface(
                    onClick = { 
                        android.util.Log.d("MaxAI", "Button clicked in list item")
                        onCreateCustomCommand() 
                    },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    tonalElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.Add, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Create Custom Command", fontWeight = FontWeight.Bold)
                    }
                }
            }

                if (customActions.isNotEmpty()) {
                    item(key = "header_custom") {
                        Text(
                            text = "Learned Commands (Custom Actions)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(
                        items = customActions,
                        key = { "custom_${it.id}" },
                        contentType = { "custom_action" }
                    ) { action ->
                        CustomCommandItem(
                            action = action,
                            onDelete = { viewModel.deleteAction(action) },
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCommandSelected(action.command)
                            }
                        )
                    }
                }

                categories.forEach { (category, cmds) ->
                    item(key = "header_$category", contentType = "header") {
                        Text(
                            text = category,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(
                        items = cmds,
                        key = { "cmd_$it" },
                        contentType = { "library_cmd" }
                    ) { cmd ->
                        LibraryCommandItem(cmd) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCommandSelected(cmd)
                        }
                    }
                }
                
                item { Spacer(modifier = Modifier.height(80.dp)) }
            }
        }

        // Floating Action Button with zIndex to ensure it's on top
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(32.dp)
                .zIndex(10f)
        ) {
            FloatingActionButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCreateCustomCommand()
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Create Custom Command")
            }
        }
    }
}

@Composable
fun CustomCommandItem(
    action: CustomAction,
    onDelete: () -> Unit,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().graphicsLayer(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f))
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    action.command,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (action.type == com.maxai.jarvis.data.model.ActionType.RECORDED) "Recorded Macro" else "Text Instruction",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = "Delete Command",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
fun LibraryCommandItem(name: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().graphicsLayer(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                name, 
                style = MaterialTheme.typography.bodyLarge, 
                modifier = Modifier.weight(1f),
                fontWeight = FontWeight.Medium
            )
            Icon(
                Icons.Rounded.ArrowOutward, 
                null, 
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), 
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
