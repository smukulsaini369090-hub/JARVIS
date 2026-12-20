package com.maxai.jarvis.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe
import com.maxai.jarvis.ui.theme.VisualVibe.adaptiveGlass

@Composable
fun DisclosureScreen(
    onAgree: () -> Unit,
    onExit: () -> Unit
) {
    val colors = MaxTheme.colors
    val cardShape = RoundedCornerShape(MaxRadii.card)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("disclosure_screen")
    ) {
        VisualVibe.LiquidBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = MaxSpacing.readingMaxWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
            ) {
                Surface(
                    modifier = Modifier.size(68.dp),
                    shape = CircleShape,
                    color = colors.accentSubtle,
                    border = BorderStroke(1.dp, colors.borderHairline)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = colors.accentText,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                Text(
                    text = "Prominent Disclosure",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    modifier = Modifier.semantics { heading() }
                )

                Text(
                    text = "MAX AI runs locally on your device. Review how optional automation and core permissions are used before continuing.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .adaptiveGlass(shape = cardShape),
                    shape = cardShape,
                    color = Color.Transparent
                ) {
                    Column(
                        modifier = Modifier.padding(MaxSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(MaxSpacing.lg)
                    ) {
                        DisclosureItem(
                            icon = Icons.Rounded.AccessibilityNew,
                            title = "Optional Accessibility Service API",
                            description = "Disabled by default. Used solely when enabled and explicitly commanded to read visible UI elements, perform taps, scroll screens, or automate multi-step tasks. Core AI Chat, Knowledge Base, and Q&A continue to work if you keep Accessibility disabled."
                        )
                        DisclosureItem(
                            icon = Icons.Rounded.Mic,
                            title = "Microphone & Wake Word",
                            description = "Used only when you tap voice input or turn on hands-free wake detection to transcribe spoken prompts locally or send prompts you initiate."
                        )
                        DisclosureItem(
                            icon = Icons.Rounded.Visibility,
                            title = "On-Demand Screen & Clipboard Context",
                            description = "Screen hierarchy is read only during active screen commands you trigger. When Accessibility is on during a voice session, copied text may trigger quick-action pills (preview hidden as \"Text copied\") and be attached to your next command. Android 13+ automatically skips items flagged sensitive; Android 10–12 cannot auto-detect sensitive copies."
                        )
                        DisclosureItem(
                            icon = Icons.Rounded.Lock,
                            title = "Private Storage & User Control",
                            description = "Chat history, learned commands, and your BYOK Gemini key stay encrypted on this device and can be wiped anytime in Settings."
                        )
                    }
                }
            }

            Spacer(Modifier.height(MaxSpacing.md))

            Column(
                modifier = Modifier
                    .widthIn(max = MaxSpacing.readingMaxWidth)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
            ) {
                Text(
                    text = "AI Chat, BYOK Gemini Q&A, and Knowledge Base work immediately without Accessibility.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Button(
                    onClick = onAgree,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp),
                    shape = RoundedCornerShape(MaxRadii.control),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text(
                        text = "Agree & Continue",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                TextButton(
                    onClick = onExit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = MaxSpacing.touchTargetMin)
                ) {
                    Text(
                        text = "Decline & Exit",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun DisclosureItem(
    icon: ImageVector,
    title: String,
    description: String
) {
    val colors = MaxTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            modifier = Modifier.size(36.dp),
            shape = RoundedCornerShape(MaxRadii.control),
            color = colors.accentSubtle
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accentText,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.width(MaxSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}
