package com.maxai.jarvis.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.maxai.jarvis.R
import com.maxai.jarvis.ui.theme.MAXAITheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpScreen(
    onBack: () -> Unit,
    onNavigateToReport: () -> Unit
) {
    Scaffold(
        modifier = Modifier.testTag("help_screen"),
        topBar = {
            TopAppBar(
                title = { Text("Command & Setup Guide", fontWeight = FontWeight.ExtraBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    "Master Your Commands",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item {
                HelpCategoryCard(
                    title = "Messaging (WhatsApp)",
                    icon = Icons.AutoMirrored.Rounded.Message,
                    examples = listOf(
                        "Send a message to [Name]",
                        "WhatsApp [Name] saying I'm busy",
                        "Tell [Recipient] that I'll call back",
                        "Reply message: Received the documents"
                    )
                )
            }

            item {
                HelpCategoryCard(
                    title = "Media & YouTube",
                    icon = Icons.Rounded.PlayCircle,
                    examples = listOf(
                        "Play [Artist Name] on YouTube",
                        "Search for [Song Name] on Spotify",
                        "Play latest news on YouTube",
                        "Next song / Previous song / Stop music"
                    )
                )
            }

            item {
                HelpCategoryCard(
                    title = "System & Controls",
                    icon = Icons.Rounded.Settings,
                    examples = listOf(
                        "Flashlight on / Torch jalao",
                        "Brightness 50 percent karo",
                        "Volume up / Awaaz badhao",
                        "Open Instagram / Launch YouTube",
                        "Go Home / Back jao / Recent apps"
                    )
                )
            }

            item {
                HelpCategoryCard(
                    title = "Multi-Tasking (Automation)",
                    icon = Icons.Rounded.AutoFixHigh,
                    examples = listOf(
                        "Flashlight on karo aur Bluetooth band kar do",
                        "Message [Name] hello and then go Home",
                        "Screen read karo aur music chalao"
                    )
                )
            }

            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    "Setup & Persistence Guide",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item {
                SetupInstructionStep(
                    step = "1",
                    title = "Accessibility Service",
                    description = "Must be ON. If MAX AI stops responding, toggle this OFF and then ON again."
                )
            }

            item {
                SetupInstructionStep(
                    step = "2",
                    title = "Background Auto-Start",
                    description = "On Xiaomi/Poco/Realme, enable 'Autostart' in settings to prevent system from killing MAX AI."
                )
            }

            item {
                SetupInstructionStep(
                    step = "3",
                    title = "Battery Optimization",
                    description = "Set MAX AI to 'No Restrictions' or 'Don't Optimize' for 24/7 reliability."
                )
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    "Still having issues?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onNavigateToReport,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.BugReport, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Report an Issue")
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@Composable
fun HelpCategoryCard(
    title: String,
    icon: ImageVector,
    examples: List<String>
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        ),
        border = borderStroke()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
            examples.forEach { example ->
                Row(modifier = Modifier.padding(vertical = 4.dp)) {
                    Icon(
                        Icons.Rounded.ChevronRight, 
                        null, 
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        example, 
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun SetupInstructionStep(
    step: String,
    title: String,
    description: String
) {
    Row(
        modifier = Modifier.padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            modifier = Modifier.size(28.dp),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(step, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun borderStroke() = androidx.compose.foundation.BorderStroke(
    1.dp, 
    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
)

@Preview(showBackground = true)
@Composable
fun HelpScreenPreview() {
    MAXAITheme {
        HelpScreen(onBack = {}, onNavigateToReport = {})
    }
}
