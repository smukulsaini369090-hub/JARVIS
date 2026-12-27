package com.maxai.jarvis.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.components.IconWell
import com.maxai.jarvis.ui.design.MaxPrimaryButton
import com.maxai.jarvis.ui.design.MaxSecondaryButton
import com.maxai.jarvis.ui.studio.StudioAmbientBackdrop
import com.maxai.jarvis.ui.studio.StudioBrandMarkTile
import com.maxai.jarvis.ui.studio.StudioDivider
import com.maxai.jarvis.ui.studio.StudioGlassCard
import com.maxai.jarvis.ui.studio.rememberStudioTokens
import com.maxai.jarvis.ui.theme.MaxSpacing

/**
 * Spatial v2.0 Prominent Disclosure screen preserving required Play/Android consent copy
 * and `disclosure_screen` test tag.
 */
@Composable
fun DisclosureScreen(
    onAgree: () -> Unit,
    onExit: () -> Unit
) {
    val s = rememberStudioTokens()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("disclosure_screen")
    ) {
        StudioAmbientBackdrop()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = MaxSpacing.readingMaxWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.xxl)
                    .padding(top = MaxSpacing.xxl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.xl)
            ) {
                StudioBrandMarkTile(tileSize = 68.dp, cornerRadius = 22.dp)

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Prominent Disclosure",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = s.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "MAX AI runs locally on your phone. Review what optional Android permissions enable before continuing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = s.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }

                StudioGlassCard(activeRim = true) {
                    DisclosureRow(
                        icon = Icons.Rounded.AccessibilityNew,
                        title = "Accessibility Service (Optional)",
                        body = "Reads active screen text only when executing your voice commands or recording custom workflows. Banking & sensitive apps are automatically halted."
                    )
                    StudioDivider(startInset = 68.dp)
                    DisclosureRow(
                        icon = Icons.Rounded.Mic,
                        title = "Microphone & Offline Wake Word",
                        body = "Listens locally via Vosk for \"Hey Max\" and captures dictation strictly when you activate voice control."
                    )
                    StudioDivider(startInset = 68.dp)
                    DisclosureRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "Notification Access (Optional)",
                        body = "Lets MAX AI summarize and reply to incoming messages by voice. Sensitive clipboard items are skipped."
                    )
                    StudioDivider(startInset = 68.dp)
                    DisclosureRow(
                        icon = Icons.Rounded.Lock,
                        title = "Local SQLCipher Encryption",
                        body = "Chats, memory, and your BYOK keys stay encrypted on device. Direct cloud chat sends only your active prompt to the provider you configure."
                    )
                }

                Text(
                    text = "You can disable any permission anytime in Android Settings or erase all local memory inside MAX AI Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = s.textMuted,
                    textAlign = TextAlign.Center
                )
            }

            Column(
                modifier = Modifier
                    .widthIn(max = MaxSpacing.readingMaxWidth)
                    .fillMaxWidth()
                    .padding(horizontal = MaxSpacing.screenHorizontal, vertical = MaxSpacing.md),
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
            ) {
                MaxPrimaryButton(
                    text = "Agree & Continue",
                    onClick = onAgree,
                    modifier = Modifier.fillMaxWidth()
                )
                MaxSecondaryButton(
                    text = "Exit",
                    onClick = onExit,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun DisclosureRow(
    icon: ImageVector,
    title: String,
    body: String
) {
    val s = rememberStudioTokens()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(MaxSpacing.lg),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
    ) {
        IconWell(
            icon = icon,
            containerColor = s.wellFocused,
            tint = s.accentEnd,
            size = 36.dp,
            iconSize = 19.dp
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = s.textPrimary
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = s.textSecondary
            )
        }
    }
}
