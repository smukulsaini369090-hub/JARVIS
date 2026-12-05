package com.maxai.jarvis.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.theme.MAXAITheme
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MotionSpecs
import kotlinx.coroutines.delay

/**
 * Quiet, instrument-grade startup splash respecting OS reduced-motion, safe cutouts, and OLED contrast.
 */
@Composable
fun SplashScreen(onAnimationFinished: () -> Unit) {
    val reducedMotion = MaxTheme.reducedMotion
    val colors = MaxTheme.colors
    var visible by remember { mutableStateOf(reducedMotion) }

    val contentAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = MotionSpecs.standardTween(
            durationMs = MotionSpecs.EmphasisDurationMs,
            reducedMotion = reducedMotion
        ),
        label = "splashAlpha"
    )
    val contentScale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.96f,
        animationSpec = MotionSpecs.standardTween(
            durationMs = MotionSpecs.EmphasisDurationMs,
            reducedMotion = reducedMotion
        ),
        label = "splashScale"
    )

    LaunchedEffect(reducedMotion) {
        visible = true
        delay(if (reducedMotion) 400L else 950L)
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(colors.accent, CircleShape)
                )
                Text(
                    text = "MAX AI",
                    style = MaterialTheme.typography.displayMedium,
                    color = colors.textPrimary
                )
            }

            Spacer(modifier = Modifier.height(MaxSpacing.sm))

            Text(
                text = "Android voice & automation assistant",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }

        Text(
            text = "Private local-first runtime",
            style = MaterialTheme.typography.labelMedium,
            color = colors.textMuted,
            modifier = Modifier
                .padding(top = MaxSpacing.xxl)
                .graphicsLayer { alpha = contentAlpha }
        )
    }
}

@Preview(showBackground = true)
@Composable
fun NeuralSplashPreview() {
    MAXAITheme {
        SplashScreen(onAnimationFinished = {})
    }
}
