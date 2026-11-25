package com.maxai.jarvis.overlay

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maxai.jarvis.ui.theme.MAXAITheme
import com.maxai.jarvis.ui.theme.VisualVibe.adaptiveGlass

sealed class MaxAiStatus(val message: String) {
    object Idle : MaxAiStatus("")
    data class Listening(val rms: Float = 0f) : MaxAiStatus("Listening...")
    data class Processing(val rms: Float = 0f) : MaxAiStatus("Processing...")
    data class Dictating(val rms: Float = 0f) : MaxAiStatus("Dictating...")
    data class Executing(val action: String) : MaxAiStatus(action)
    data class Error(val error: String) : MaxAiStatus(error)
    data class Proactive(val suggestion: String, val actionCommand: String? = null) : MaxAiStatus(suggestion)
    data class Clipboard(val snippet: String, val actions: List<ClipboardChip>) : MaxAiStatus("Copied: $snippet")
    data class ActionHub(val currentApp: String) : MaxAiStatus("Action Hub")
}

data class ContextSuggestion(val label: String, val command: String)

fun getContextSuggestions(packageName: String): List<ContextSuggestion> {
    val lowerPkg = packageName.lowercase()
    return when {
        lowerPkg.contains("youtube") -> listOf(
            ContextSuggestion("Summarize", "summarize video"),
            ContextSuggestion("Search Lyrics", "search lyrics for this")
        )
        lowerPkg.contains("whatsapp") -> listOf(
            ContextSuggestion("Summarize Chat", "summarize chat"),
            ContextSuggestion("Reply Busy", "reply that i am busy")
        )
        lowerPkg.contains("amazon") || lowerPkg.contains("flipkart") -> listOf(
            ContextSuggestion("Price Drop?", "check price history"),
            ContextSuggestion("Similar", "find similar products")
        )
        else -> emptyList() // Removed non-functional generic options
    }
}

data class ClipboardChip(val label: String, val command: String)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MaxAiOverlayContent(
    status: MaxAiStatus,
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onProactiveAction: (String) -> Unit = {},
    onCloseHub: () -> Unit = {}
) {
    if (status is MaxAiStatus.ActionHub) {
        ActionHubContent(status = status, onClose = onCloseHub, onAction = onProactiveAction)
        return
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing)
        ),
        label = "rotation"
    )

    Surface(
        modifier = Modifier
            .padding(16.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .adaptiveGlass(shape = RoundedCornerShape(32.dp)),
        // Fixed: Set background to surface color with transparency for glass effect
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (status == MaxAiStatus.Idle) 12.dp else 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Original Material 3 AI Orb
            Box(
                modifier = Modifier
                    .size(if (status == MaxAiStatus.Idle) 32.dp else 36.dp)
                    .graphicsLayer {
                        if (status is MaxAiStatus.Listening || status is MaxAiStatus.Dictating) {
                            scaleX = pulseScale
                            scaleY = pulseScale
                        }
                        if (status is MaxAiStatus.Processing || status.message == "Thinking...") {
                            rotationZ = rotation
                        }
                    }
                    .background(
                        brush = Brush.radialGradient(
                            colors = when (status) {
                                is MaxAiStatus.Error -> listOf(MaterialTheme.colorScheme.error, Color.Transparent)
                                is MaxAiStatus.Dictating -> listOf(Color(0xFF10B981), Color.Transparent)
                                else -> listOf(MaterialTheme.colorScheme.primary, Color.Transparent)
                            }
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (status) {
                        is MaxAiStatus.Error -> Icons.Rounded.Warning
                        else -> Icons.Rounded.AutoAwesome
                    },
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(if (status == MaxAiStatus.Idle) 18.dp else 20.dp)
                )
            }
            
            if (status != MaxAiStatus.Idle) {
                Column {
                    Text(
                        text = status.message,
                        // Fixed: Use onSurface color so it flips between White/Black based on theme
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    
                    if (status is MaxAiStatus.Clipboard) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            status.actions.take(2).forEach { chip ->
                                Text(
                                    text = chip.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { onProactiveAction(chip.command) }
                                )
                            }
                        }
                    } else if (status is MaxAiStatus.Executing || status is MaxAiStatus.Processing) {
                        Text(
                            "Tap pill to stop & reply", 
                            style = MaterialTheme.typography.labelSmall, 
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Text(
                            "MAX AI", 
                            style = MaterialTheme.typography.labelSmall, 
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            } else {
                Text(
                    "MAX AI", 
                    style = MaterialTheme.typography.labelMedium, 
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun ActionHubContent(
    status: MaxAiStatus,
    onClose: () -> Unit,
    onAction: (String) -> Unit
) {
    Surface(
        modifier = Modifier
            .padding(16.dp)
            .width(320.dp)
            .adaptiveGlass(shape = RoundedCornerShape(24.dp)),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 16.dp
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("MAX AI HUB", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                }
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, null, modifier = Modifier.size(20.dp))
                }
            }

            Spacer(Modifier.height(20.dp))

            // Quick Actions Grid (2x3 or flexible)
            Text("Control Center", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HubActionCard(Icons.Rounded.Home, "Home", Modifier.weight(1f)) { onAction("home") }
                    HubActionCard(Icons.Rounded.Search, "Search", Modifier.weight(1f)) { onAction("search") }
                    HubActionCard(Icons.Rounded.Mic, "Listen", Modifier.weight(1f)) { onAction("listen") }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HubActionCard(Icons.Rounded.FlashlightOn, "Torch", Modifier.weight(1f)) { onAction("flashlight") }
                    HubActionCard(Icons.Rounded.ContentPasteOff, "Clear", Modifier.weight(1f)) { onAction("clear clipboard") }
                    HubActionCard(Icons.Rounded.Screenshot, "Snap", Modifier.weight(1f)) { onAction("take screenshot") }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HubActionCard(Icons.Rounded.ViewQuilt, "Recents", Modifier.weight(1f)) { onAction("open recents") }
                    HubActionCard(Icons.Rounded.RecordVoiceOver, "Voice", Modifier.weight(1f)) { onAction("toggle jarvis voice") }
                    HubActionCard(Icons.Rounded.Sos, "SOS", Modifier.weight(1f), isUrgent = true) { onAction("emergency sos") }
                }
            }

            Spacer(Modifier.height(24.dp))

            // --- SMART CONTEXT SECTION ---
            val currentApp = (status as? MaxAiStatus.ActionHub)?.currentApp ?: "System"
            val suggestions = getContextSuggestions(currentApp)
            
            if (suggestions.isNotEmpty()) {
                Text("Recommended for $currentApp", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(10.dp))
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    suggestions.forEach { suggestion ->
                        SuggestionChip(
                            onClick = { onAction(suggestion.command) },
                            label = { Text(suggestion.label, style = MaterialTheme.typography.labelSmall) },
                            colors = SuggestionChipDefaults.suggestionChipColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
            
            // Status bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(8.dp).background(Color(0xFF10B981), CircleShape))
                Spacer(Modifier.width(8.dp))
                Text("SYSTEMS SECURE & ONLINE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
            }
        }
    }
}

@Composable
fun HubActionCard(
    icon: ImageVector, 
    label: String, 
    modifier: Modifier = Modifier, 
    isUrgent: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(72.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (isUrgent) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        contentColor = if (isUrgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, if (isUrgent) MaterialTheme.colorScheme.error.copy(alpha = 0.2f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, null, modifier = Modifier.size(24.dp), tint = if (isUrgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun GridOverlayContent() {
    val textColor = Color.White.copy(alpha = 0.6f)
    val lineColor = Color.White.copy(alpha = 0.2f)
    
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rows = 10
            val cols = 10
            val cellWidth = size.width / cols
            val cellHeight = size.height / rows

            // Draw vertical lines
            for (i in 1 until cols) {
                drawLine(
                    color = lineColor,
                    start = androidx.compose.ui.geometry.Offset(i * cellWidth, 0f),
                    end = androidx.compose.ui.geometry.Offset(i * cellWidth, size.height),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Draw horizontal lines
            for (i in 1 until rows) {
                drawLine(
                    color = lineColor,
                    start = androidx.compose.ui.geometry.Offset(0f, i * cellHeight),
                    end = androidx.compose.ui.geometry.Offset(size.width, i * cellHeight),
                    strokeWidth = 1.dp.toPx()
                )
            }
        }

        // Draw numbers
        Column(modifier = Modifier.fillMaxSize()) {
            for (r in 0 until 10) {
                Row(modifier = Modifier.weight(1f)) {
                    for (c in 0 until 10) {
                        val number = r * 10 + c + 1
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = number.toString(),
                                color = textColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
