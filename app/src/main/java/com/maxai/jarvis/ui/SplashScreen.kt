package com.maxai.jarvis.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maxai.jarvis.ui.theme.MAXAITheme
import com.maxai.jarvis.util.CompatibilityManager
import com.maxai.jarvis.util.PerformanceTier
import com.maxai.jarvis.util.ThermalMonitor
import kotlinx.coroutines.delay

/**
 * Optimized Netflix-style Splash Screen with AI Theme integration.
 * Features a high-end cinematic zoom and theme-consistent primary colors.
 * Automatically scales quality based on Performance Tier.
 */
@Composable
fun SplashScreen(onAnimationFinished: () -> Unit) {
    var startAnimation by remember { mutableStateOf(false) }
    
    // Performance Tier Detection
    val context = androidx.compose.ui.platform.LocalContext.current
    val performanceTier = remember { CompatibilityManager.getPerformanceTier(context) }
    val isHighEnd = performanceTier == PerformanceTier.HIGH_END
    
    // Real-time Thermal Status
    val isThrottling by ThermalMonitor.isThrottling.collectAsState()

    // Cinematic Zoom - Adjusted for Thermal Throttling
    val animationDuration = if (isThrottling) 2500 else 1800
    val scaleAnim by animateFloatAsState(
        targetValue = if (startAnimation) 1.1f else 0.9f,
        animationSpec = tween(durationMillis = animationDuration, easing = LinearOutSlowInEasing),
        label = "zoom"
    )

    val contentAlpha by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(durationMillis = 800, easing = EaseInExpo),
        label = "alpha"
    )

    // Breathing Glow Intensity
    val infiniteTransition = rememberInfiniteTransition(label = "glow")
    val glowIntensity by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "intensity"
    )

    // Theme Colors
    val primaryColor = MaterialTheme.colorScheme.primary

    LaunchedEffect(Unit) {
        startAnimation = true
        delay(2200) // Optimal duration for branding without annoying the user
        onAnimationFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("splash_screen")
            .background(Color(0xFF030712)), // High-end Midnight Black
        contentAlignment = Alignment.Center
    ) {
        // Theme-Related Ethereal Background Glow
        // DISABLED on Low-End GPUs to avoid jank (RenderEffect/Blur is heavy)
        if (isHighEnd) {
            Canvas(modifier = Modifier
                .fillMaxSize()
                .alpha(contentAlpha * 0.4f)
                .blur(60.dp)
            ) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.3f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = size.width * glowIntensity
                    ),
                    radius = size.width,
                    center = center
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                scaleX = scaleAnim
                scaleY = scaleAnim
                alpha = contentAlpha
            }
        ) {
            // Metallic/Shiny Text Gradient using Theme's Primary and Secondary
            val textBrush = Brush.linearGradient(
                colors = listOf(
                    primaryColor,
                    primaryColor.copy(alpha = 0.8f),
                    Color.White,
                    primaryColor
                ),
                start = Offset.Zero,
                end = Offset.Infinite
            )

            Text(
                text = "MAX",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 82.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 16.sp,
                    brush = textBrush
                )
            )

            Spacer(modifier = Modifier.height(2.dp))

            // Clear and basic subtitle for better user understanding
            Text(
                text = "AI ASSISTANT",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = primaryColor.copy(alpha = 0.5f),
                    letterSpacing = 8.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
        
        // Clear user-centric tagline
        Text(
            text = "OPERATE ANDROID HANDS-FREE",
            style = MaterialTheme.typography.bodySmall.copy(
                color = Color.White.copy(alpha = 0.2f),
                letterSpacing = 3.sp,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 50.dp)
                .alpha(contentAlpha)
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview
@Composable
fun NeuralSplashPreview() {
    MAXAITheme {
        SplashScreen(onAnimationFinished = {})
    }
}
