package com.maxai.jarvis.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.theme.MAXAITheme
import com.maxai.jarvis.ui.theme.MaxPalette
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MotionSpecs
import kotlinx.coroutines.delay

/**
 * Quiet, instrument-grade startup splash rendering the precision MAX AI geometric mark
 * synced with the adaptive launcher icon, honoring OS reduced-motion and safe cutouts.
 */
@Composable
fun SplashScreen(onAnimationFinished: () -> Unit) {
    val reducedMotion = MaxTheme.reducedMotion
    val colors = MaxTheme.colors
    var visible by remember { mutableStateOf(reducedMotion) }

    val contentAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = MotionSpecs.iosFloatSpring(reducedMotion),
        label = "splashAlpha"
    )
    val contentScale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.94f,
        animationSpec = MotionSpecs.iosFloatSpring(reducedMotion),
        label = "splashScale"
    )

    LaunchedEffect(reducedMotion) {
        visible = true
        delay(if (reducedMotion) 60L else 360L)
        onAnimationFinished()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("splash_screen")
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MaxSpacing.xxl, vertical = MaxSpacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(1.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                alpha = contentAlpha
                scaleX = contentScale
                scaleY = contentScale
            }
        ) {
            MaxPrecisionMark(modifier = Modifier.size(64.dp))
            Spacer(modifier = Modifier.height(MaxSpacing.lg))
            Text(
                text = "MAX AI",
                style = MaterialTheme.typography.displayMedium,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(MaxSpacing.xs))
            Text(
                text = "Private voice & automation assistant",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }

        Text(
            text = "Encrypted on-device runtime",
            style = MaterialTheme.typography.labelMedium,
            color = colors.textMuted,
            modifier = Modifier
                .padding(top = MaxSpacing.xxl)
                .graphicsLayer { alpha = contentAlpha }
        )
    }
}

@Composable
internal fun MaxPrecisionMark(modifier: Modifier = Modifier) {
    val colors = MaxTheme.colors
    val orbitColor = if (colors.isDark) MaxPalette.AuroraBlue else colors.accent
    val coreColor = if (colors.isDark) MaxPalette.Cobalt400 else colors.accentText
    val frameFill = colors.surfaceRaised
    val frameStroke = colors.accentText.copy(alpha = 0.42f)
    val tickColor = colors.textPrimary

    Canvas(modifier = modifier) {
        val side = size.minDimension
        val inset = side * 0.06f
        val rectSize = side - inset * 2f
        val corner = side * 0.26f
        drawRoundRect(
            color = frameFill,
            topLeft = Offset(inset, inset),
            size = Size(rectSize, rectSize),
            cornerRadius = CornerRadius(corner, corner)
        )
        drawRoundRect(
            color = frameStroke,
            topLeft = Offset(inset, inset),
            size = Size(rectSize, rectSize),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = side * 0.032f)
        )
        val orbitRadius = side * 0.26f
        drawArc(
            color = orbitColor,
            startAngle = -90f,
            sweepAngle = 295f,
            useCenter = false,
            topLeft = Offset(center.x - orbitRadius, center.y - orbitRadius),
            size = Size(orbitRadius * 2f, orbitRadius * 2f),
            style = Stroke(width = side * 0.052f, cap = StrokeCap.Round)
        )
        drawCircle(
            color = coreColor,
            radius = side * 0.11f,
            center = center
        )
        val tickStroke = side * 0.038f
        val outer = side * 0.39f
        val inner = side * 0.32f
        drawLine(tickColor, Offset(center.x, center.y - outer), Offset(center.x, center.y - inner), tickStroke, StrokeCap.Round)
        drawLine(tickColor, Offset(center.x, center.y + inner), Offset(center.x, center.y + outer), tickStroke, StrokeCap.Round)
        drawLine(tickColor, Offset(center.x - outer, center.y), Offset(center.x - inner, center.y), tickStroke, StrokeCap.Round)
        drawLine(tickColor, Offset(center.x + inner, center.y), Offset(center.x + outer, center.y), tickStroke, StrokeCap.Round)
    }
}

@Preview(showBackground = true)
@Composable
fun NeuralSplashPreview() {
    MAXAITheme {
        SplashScreen(onAnimationFinished = {})
    }
}
