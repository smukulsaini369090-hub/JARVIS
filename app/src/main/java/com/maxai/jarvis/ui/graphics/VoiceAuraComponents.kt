package com.maxai.jarvis.ui.graphics

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.overlay.MaxAiStatus
import com.maxai.jarvis.ui.theme.MaxPalette
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MotionSpecs
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

private const val WAVE_TWO_PI = (2.0 * PI).toFloat()

/**
 * Normalizes a raw `SpeechRecognizer` RMS dB value to `[0f, 1f]`, guarding non-finite inputs.
 */
fun normalizeRms(rawRms: Float): Float {
    if (!rawRms.isFinite()) return 0f
    return (rawRms.coerceIn(0f, 10f) / 10f)
}

/**
 * Extracts raw RMS energy from [status], returning `0f` for states without live audio input.
 */
fun rmsForStatus(status: MaxAiStatus): Float = when (status) {
    is MaxAiStatus.Listening -> status.rms
    is MaxAiStatus.Dictating -> status.rms
    is MaxAiStatus.Processing -> status.rms
    else -> 0f
}

@Immutable
private data class OrbPalette(
    val inner: Color,
    val outer: Color,
    val ring: Color
)

@Composable
private fun rememberOrbPalette(status: MaxAiStatus): OrbPalette {
    val themeColors = MaxTheme.colors
    val idleInner = if (themeColors.isDark) MaxPalette.StudioDarkAccentStart else MaxPalette.StudioSplashIndigo
    val idleOuter = if (themeColors.isDark) MaxPalette.StudioDarkAccentEnd else MaxPalette.StudioSplashSky
    // Key on status::class so live RMS ticks within Listening/Dictating/Processing never invalidate brushes.
    return remember(status::class, themeColors) {
        when (status) {
            is MaxAiStatus.Listening -> OrbPalette(
                inner = MaxPalette.AuroraSky,
                outer = MaxPalette.AuroraIndigo,
                ring = MaxPalette.AuroraSky.copy(alpha = 0.72f)
            )
            is MaxAiStatus.Dictating -> OrbPalette(
                inner = MaxPalette.AuroraCyan,
                outer = MaxPalette.Emerald400,
                ring = MaxPalette.Emerald400.copy(alpha = 0.7f)
            )
            is MaxAiStatus.Processing, is MaxAiStatus.Executing -> OrbPalette(
                inner = idleInner,
                outer = idleOuter,
                ring = idleInner.copy(alpha = 0.68f)
            )
            is MaxAiStatus.Error -> OrbPalette(
                inner = MaxPalette.AuroraCoral,
                outer = MaxPalette.Crimson400,
                ring = MaxPalette.AuroraCoral.copy(alpha = 0.7f)
            )
            else -> OrbPalette(
                inner = idleInner,
                outer = idleOuter.copy(alpha = 0.72f),
                ring = idleOuter.copy(alpha = 0.44f)
            )
        }
    }
}

/**
 * Audio-reactive presence orb driven by normalized `rms` and [MaxAiStatus].
 * Pre-caches radial brushes via [drawWithCache] keyed only on geometry/palette while reading
 * animated [State] values solely in [graphicsLayer] and `onDrawBehind` (zero per-frame allocation).
 */
@Composable
fun AudioReactiveOrb(
    status: MaxAiStatus,
    modifier: Modifier = Modifier,
    orbSize: Dp = 36.dp
) {
    val reducedMotion = MaxTheme.reducedMotion
    val normRms = normalizeRms(rmsForStatus(status))
    val palette = rememberOrbPalette(status)

    val isActiveAudio = status is MaxAiStatus.Listening ||
        status is MaxAiStatus.Dictating ||
        status is MaxAiStatus.Processing

    val targetScale = when {
        reducedMotion -> 1f
        isActiveAudio -> 0.96f + 0.16f * normRms
        else -> 1f
    }
    val scaleState = animateFloatAsState(
        targetValue = targetScale,
        animationSpec = MotionSpecs.standardTween(
            durationMs = MotionSpecs.FeedbackDurationMs,
            reducedMotion = reducedMotion
        ),
        label = "orb_scale"
    )

    val targetHaloAlpha = when {
        reducedMotion -> 0.25f
        isActiveAudio -> (0.28f + 0.34f * normRms).coerceIn(0.25f, 0.62f)
        else -> 0.20f
    }
    val haloAlphaState = animateFloatAsState(
        targetValue = targetHaloAlpha,
        animationSpec = MotionSpecs.standardTween(
            durationMs = MotionSpecs.FeedbackDurationMs,
            reducedMotion = reducedMotion
        ),
        label = "orb_halo_alpha"
    )

    Spacer(
        modifier = modifier
            .size(orbSize)
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
            }
            .drawWithCache {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxR = size.minDimension / 2f
                val coreR = maxR * 0.62f
                val haloR = maxR * 0.95f
                val borderStroke = Stroke(width = 1.dp.toPx())

                val haloBrush = Brush.radialGradient(
                    colors = listOf(palette.outer.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = haloR
                )
                val coreBrush = Brush.radialGradient(
                    colors = listOf(palette.inner, palette.outer),
                    center = Offset(cx - coreR * 0.18f, cy - coreR * 0.18f),
                    radius = coreR * 1.1f
                )

                onDrawBehind {
                    drawCircle(
                        brush = haloBrush,
                        radius = haloR,
                        center = Offset(cx, cy),
                        alpha = haloAlphaState.value
                    )
                    drawCircle(
                        brush = coreBrush,
                        radius = coreR,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = palette.ring,
                        radius = coreR - 0.5.dp.toPx(),
                        center = Offset(cx, cy),
                        style = borderStroke
                    )
                }
            }
    )
}

/**
 * Crisp capsule voice waveform driven by normalized [MaxAiStatus] RMS energy and [MotionSpecs].
 */
@Composable
fun VoiceWaveform(
    status: MaxAiStatus,
    modifier: Modifier = Modifier,
    barCount: Int = 14,
    barWidth: Dp = 3.dp,
    barGap: Dp = 3.dp,
    maxHeight: Dp = 14.dp
) {
    val reducedMotion = MaxTheme.reducedMotion
    val themeColors = MaxTheme.colors
    val normRms = normalizeRms(rmsForStatus(status))

    val smoothRmsState = animateFloatAsState(
        targetValue = normRms,
        animationSpec = MotionSpecs.standardTween(
            durationMs = MotionSpecs.FeedbackDurationMs,
            reducedMotion = reducedMotion
        ),
        label = "wave_rms"
    )

    val isLive = status is MaxAiStatus.Listening ||
        status is MaxAiStatus.Dictating ||
        status is MaxAiStatus.Processing

    val phaseState: State<Float> = if (!reducedMotion && isLive) {
        val transition = rememberInfiniteTransition(label = "voice_wave")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = WAVE_TWO_PI,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "voice_wave_phase"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val barColor = remember(status::class, themeColors) {
        when (status) {
            is MaxAiStatus.Listening, is MaxAiStatus.Dictating ->
                if (themeColors.isDark) MaxPalette.AuroraCyan else themeColors.accent
            is MaxAiStatus.Processing, is MaxAiStatus.Executing ->
                if (themeColors.isDark) MaxPalette.AuroraBlue else themeColors.accentText
            is MaxAiStatus.Error -> themeColors.dangerText
            else -> themeColors.textMuted
        }
    }

    val totalWidth = (barWidth * barCount) + (barGap * (barCount - 1).coerceAtLeast(0))

    Canvas(
        modifier = modifier
            .width(totalWidth)
            .height(maxHeight)
    ) {
        val barW = barWidth.toPx()
        val gapW = barGap.toPx()
        val maxH = size.height
        val minH = (barW * 0.9f).coerceAtMost(maxH)
        val centerY = maxH / 2f
        val halfCount = (barCount - 1) / 2f
        val smoothRms = smoothRmsState.value
        val effectiveEnergy = when {
            reducedMotion || !isLive -> 0f
            status is MaxAiStatus.Processing -> 0.36f
            else -> smoothRms.coerceAtLeast(0.18f)
        }
        val barAlpha = if (reducedMotion || !isLive) 0.42f else 0.72f + 0.28f * smoothRms

        for (i in 0 until barCount) {
            // Symmetric bell taper so center bars rise highest like a calibrated voice meter
            val normalizedPos = if (halfCount > 0f) (i - halfCount) / halfCount else 0f
            val bellTaper = exp((-normalizedPos.pow(2) * 1.4f).toDouble()).toFloat()
            val harmonic = if (reducedMotion || !isLive) {
                0.08f
            } else {
                val wave = 0.5f + 0.5f * sin((phaseState.value + i * 0.72f).toDouble()).toFloat()
                (0.28f + 0.72f * wave) * effectiveEnergy * bellTaper
            }
            val barH = (minH + (maxH - minH) * harmonic).coerceIn(minH, maxH)
            val leftX = i * (barW + gapW)

            drawRoundRect(
                color = barColor.copy(alpha = barAlpha),
                topLeft = Offset(leftX, centerY - barH / 2f),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}
