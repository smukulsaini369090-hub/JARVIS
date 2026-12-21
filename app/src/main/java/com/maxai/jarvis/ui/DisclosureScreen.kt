package com.maxai.jarvis.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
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
import androidx.compose.material.icons.rounded.CheckCircle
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.R
import com.maxai.jarvis.ui.components.GroupedInsetContainer
import com.maxai.jarvis.ui.components.GroupedInsetDivider
import com.maxai.jarvis.ui.components.IconWell
import com.maxai.jarvis.ui.components.StatusPillBadge
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.VisualVibe

@Composable
fun DisclosureScreen(
    onAgree: () -> Unit,
    onExit: () -> Unit
) {
    val colors = MaxTheme.colors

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
                .displayCutoutPadding()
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
                Spacer(Modifier.height(MaxSpacing.xs))
                Surface(
                    modifier = Modifier.size(64.dp),
                    shape = CircleShape,
                    color = colors.accentSubtle,
                    border = BorderStroke(0.75.dp, colors.accentText.copy(alpha = 0.25f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = colors.accentText,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.disclosure_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    modifier = Modifier.semantics { heading() }
                )

                StatusPillBadge(
                    label = "Accessibility is optional",
                    containerColor = colors.successContainer,
                    contentColor = colors.onSuccessContainer,
                    icon = Icons.Rounded.CheckCircle
                )

                Text(
                    text = stringResource(R.string.disclosure_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )

                Spacer(Modifier.height(MaxSpacing.xs))

                GroupedInsetContainer {
                    DisclosureRow(
                        icon = Icons.Rounded.AccessibilityNew,
                        iconBg = colors.accentSubtle,
                        iconTint = colors.accentText,
                        title = stringResource(R.string.disclosure_a11y_title),
                        description = stringResource(R.string.disclosure_a11y_desc)
                    )
                    GroupedInsetDivider(startInset = 60.dp)
                    DisclosureRow(
                        icon = Icons.Rounded.Mic,
                        iconBg = colors.accentSubtle,
                        iconTint = colors.accentText,
                        title = stringResource(R.string.disclosure_mic_title),
                        description = stringResource(R.string.disclosure_mic_desc)
                    )
                    GroupedInsetDivider(startInset = 60.dp)
                    DisclosureRow(
                        icon = Icons.Rounded.Visibility,
                        iconBg = colors.warningContainer,
                        iconTint = colors.warningText,
                        title = stringResource(R.string.disclosure_context_title),
                        description = stringResource(R.string.disclosure_context_desc)
                    )
                    GroupedInsetDivider(startInset = 60.dp)
                    DisclosureRow(
                        icon = Icons.Rounded.Lock,
                        iconBg = colors.successContainer,
                        iconTint = colors.success,
                        title = stringResource(R.string.disclosure_data_title),
                        description = stringResource(R.string.disclosure_data_desc)
                    )
                }

                Spacer(Modifier.height(MaxSpacing.sm))
            }

            Column(
                modifier = Modifier
                    .widthIn(max = MaxSpacing.readingMaxWidth)
                    .fillMaxWidth()
                    .padding(top = MaxSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
            ) {
                Text(
                    text = stringResource(R.string.disclosure_footer_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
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
                        text = stringResource(R.string.agree_continue),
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
                        text = stringResource(R.string.exit_app),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun DisclosureRow(
    icon: ImageVector,
    iconBg: androidx.compose.ui.graphics.Color,
    iconTint: androidx.compose.ui.graphics.Color,
    title: String,
    description: String
) {
    val colors = MaxTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = MaxSpacing.lg, vertical = MaxSpacing.md),
        verticalAlignment = Alignment.Top
    ) {
        IconWell(
            icon = icon,
            containerColor = iconBg,
            tint = iconTint,
            size = 32.dp,
            iconSize = 18.dp
        )
        Spacer(Modifier.width(MaxSpacing.md))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}
