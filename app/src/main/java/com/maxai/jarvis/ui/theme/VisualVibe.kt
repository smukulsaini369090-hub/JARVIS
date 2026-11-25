package com.maxai.jarvis.ui.theme

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.util.CompatibilityManager
import com.maxai.jarvis.util.PerformanceTier
import com.maxai.jarvis.util.ThermalMonitor
import androidx.compose.runtime.collectAsState

object VisualVibe {

    @Composable
    fun getTier(): PerformanceTier {
        val context = LocalContext.current
        return remember { CompatibilityManager.getPerformanceTier(context) }
    }

    @Composable
    fun LiquidBackground(modifier: Modifier = Modifier) {
        val tier = getTier()
        val isThrottling by ThermalMonitor.isThrottling.collectAsState()

        // If Low-End OR Currently Throttling, simplify background to solid color
        if (tier == PerformanceTier.LOW_END || isThrottling) {
            Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
            return
        }

        val infiniteTransition = rememberInfiniteTransition(label = "liquid")
        val animValue by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(10000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "offset"
        )

        Box(modifier = modifier.fillMaxSize().background(Color(0xFF020617)).blur(80.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF3B82F6).copy(alpha = 0.3f), Color.Transparent)
                    ),
                    radius = size.width * 0.8f,
                    center = Offset(size.width * animValue, size.height * (1f - animValue))
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF8B5CF6).copy(alpha = 0.2f), Color.Transparent)
                    ),
                    radius = size.width * 0.6f,
                    center = Offset(size.width * (1f - animValue), size.height * animValue)
                )
            }
        }
    }

    @Composable
    fun Modifier.adaptiveGlass(
        shape: RoundedCornerShape = RoundedCornerShape(16.dp),
        borderWidth: Dp = 1.dp
    ): Modifier {
        val tier = getTier()
        val colorScheme = MaterialTheme.colorScheme
        
        return when (tier) {
            PerformanceTier.HIGH_END -> {
                // Use theme-aware colors instead of hardcoded White
                val glassTint = colorScheme.surfaceVariant.copy(alpha = 0.4f)
                val glassBorder = colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
                
                this.then(
                    Modifier
                        .clip(shape)
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    glassTint,
                                    glassTint.copy(alpha = 0.15f)
                                )
                            )
                        )
                        .border(
                            width = borderWidth,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    glassBorder,
                                    glassBorder.copy(alpha = 0.1f)
                                )
                            ),
                            shape = shape
                        )
                )
            }
            PerformanceTier.MID_RANGE -> {
                this.then(
                    Modifier
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .border(borderWidth, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), shape)
                )
            }
            PerformanceTier.LOW_END -> {
                this.then(
                    Modifier
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(borderWidth, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), shape)
                )
            }
        }
    }
}
