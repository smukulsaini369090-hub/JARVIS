package com.maxai.jarvis.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.maxai.jarvis.ui.theme.MAXAITheme
import com.maxai.jarvis.ui.theme.MaxPalette
import com.maxai.jarvis.ui.theme.MaxTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Selectable native Compose choreography matching the MAX AI Splash Screen preview:
 * - [GLASS_BLOOM] — Apple Glass Bloom (default): rounded glass tile, sheen sweep, drawn M-spark, pulse ring
 * - [NEURAL_SYNC] — Neural Sync Pulse: circular pill tile, dual ripple rings, rotating dashed orbit
 * - [MINIMAL_KINETIC] — Minimal Kinetic: compact tile and skewed kinetic slide reveal
 */
enum class SplashStyle(val baseDurationMs: Int) {
    GLASS_BLOOM(baseDurationMs = 2500),
    NEURAL_SYNC(baseDurationMs = 2350),
    MINIMAL_KINETIC(baseDurationMs = 2050)
}

internal object SplashPalette {
    val DarkStage = Color(0xFF090B12)
    val LightStage = Color(0xFFF8FAFC)
    val AccentIndigo = Color(0xFF6366F1)
    val AccentSky = Color(0xFF38BDF8)

    val DarkTitle = Color(0xFFF8FAFC)
    val DarkTagline = Color(0xADE2E8F0)
    val DarkMuted = Color(0xB894A3B8)
    val DarkTrack = Color(0x1FFFFFFF)
    val DarkTileTop = Color(0x29FFFFFF)
    val DarkTileBottom = Color(0x08FFFFFF)
    val DarkTileBorder = Color(0x38FFFFFF)

    val LightTitle = Color(0xFF0F172A)
    val LightTagline = Color(0xBF1E293B)
    val LightMuted = Color(0xCC475569)
    val LightTrack = Color(0x1A0F172A)
    val LightTileTop = Color(0xEBFFFFFF)
    val LightTileBottom = Color(0xB8F1F5F9)
    val LightTileBorder = Color(0x1A0F172A)

    val SheenWhite = Color(0x61FFFFFF)
}

private data class AuraParticle(
    val baseX: Float,
    val baseY: Float,
    val radiusDp: Float,
    val vxPerSec: Float,
    val vyPerSec: Float,
    val alpha: Float
)

private val AppleEase: Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val DrawStrokeEase: Easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
private val RippleEase: Easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val ProgressEase: Easing = CubicBezierEasing(0.45f, 0f, 0.25f, 1f)

internal fun segmentProgress(elapsedMs: Float, startMs: Float, durationMs: Float): Float {
    if (durationMs <= 0f) return 1f
    return ((elapsedMs - startMs) / durationMs).coerceIn(0f, 1f)
}

internal fun evalBarFill(rawT: Float): Float {
    val t = rawT.coerceIn(0f, 1f)
    return when {
        t <= 0.35f -> (t / 0.35f) * 0.42f
        t <= 0.75f -> 0.42f + ((t - 0.35f) / 0.40f) * 0.42f
        else -> 0.84f + ((t - 0.75f) / 0.25f) * 0.16f
    }
}

private fun evalPopSpringScale(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return when {
        x <= 0.65f -> 0.55f + AppleEase.transform(x / 0.65f) * (1.06f - 0.55f)
        else -> 1.06f - ((x - 0.65f) / 0.35f) * 0.06f
    }
}

private fun evalPopSpringOffsetY(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return when {
        x <= 0.65f -> 18f + AppleEase.transform(x / 0.65f) * (-2f - 18f)
        else -> -2f + ((x - 0.65f) / 0.35f) * 2f
    }
}

private fun buildDeterministicParticles(): List<AuraParticle> {
    val count = 28
    return List(count) { i ->
        val seed = (i + 1) * 1.6180339f
        val x = ((seed * 17.3f) % 1f + 1f) % 1f
        val y = ((seed * 29.7f) % 1f + 1f) % 1f
        val angle = seed * 2f * PI.toFloat()
        val speed = 0.012f + ((i * 7) % 10) * 0.0022f
        AuraParticle(
            baseX = x,
            baseY = y,
            radiusDp = 1.1f + ((i * 3) % 5) * 0.45f,
            vxPerSec = cos(angle) * speed,
            vyPerSec = sin(angle) * speed,
            alpha = 0.14f + ((i * 5) % 8) * 0.04f
        )
    }
}

/**
 * Native 60–120fps GPU-accelerated MAX AI splash screen faithful to the HTML preview
 * (Apple Glass Bloom default, plus Neural Sync Pulse and Minimal Kinetic modes).
 * Honors [MaxTheme.colors.isDark], [MaxTheme.reducedMotion], safe cutouts, and WCAG readability.
 */
@Composable
fun SplashScreen(
    onAnimationFinished: () -> Unit,
    style: SplashStyle = SplashStyle.GLASS_BLOOM,
    appName: String = "MAX AI",
    tagline: String = "Intelligence, synced."
) {
    val reducedMotion = MaxTheme.reducedMotion
    val isDark = MaxTheme.colors.isDark

    val stageBg = if (isDark) SplashPalette.DarkStage else SplashPalette.LightStage
    val titleColor = if (isDark) SplashPalette.DarkTitle else SplashPalette.LightTitle
    val taglineColor = if (isDark) SplashPalette.DarkTagline else SplashPalette.LightTagline
    val mutedColor = if (isDark) SplashPalette.DarkMuted else SplashPalette.LightMuted
    val trackColor = if (isDark) SplashPalette.DarkTrack else SplashPalette.LightTrack
    val glowAlpha = if (isDark) 0.42f else 0.18f

    val totalDurationMs = style.baseDurationMs
    val timeline = remember { Animatable(if (reducedMotion) totalDurationMs.toFloat() else 0f) }
    val exitProgress = remember { Animatable(0f) }
    var statusText by remember(style) {
        mutableStateOf(if (style == SplashStyle.NEURAL_SYNC) "SYNCING FOLDERS" else "PREPARING WORKSPACE")
    }
    var frameElapsedMs by remember { mutableLongStateOf(0L) }
    val particles = remember { buildDeterministicParticles() }

    LaunchedEffect(reducedMotion, style) {
        if (reducedMotion) {
            timeline.snapTo(totalDurationMs.toFloat())
            statusText = "READY"
            delay(60L)
            onAnimationFinished()
            return@LaunchedEffect
        }

        statusText = if (style == SplashStyle.NEURAL_SYNC) "SYNCING FOLDERS" else "PREPARING WORKSPACE"
        timeline.snapTo(0f)
        exitProgress.snapTo(0f)
        timeline.animateTo(
            targetValue = totalDurationMs.toFloat(),
            animationSpec = tween(durationMillis = totalDurationMs, easing = { it })
        )
    }

    LaunchedEffect(reducedMotion, style) {
        if (reducedMotion) return@LaunchedEffect
        delay((totalDurationMs * 0.72f).toLong())
        statusText = "READY"
        val remaining = (totalDurationMs * 0.28f).toLong().coerceAtLeast(100L)
        delay(remaining)
        exitProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 420, easing = AppleEase)
        )
        onAnimationFinished()
    }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        val startNanos = withFrameNanos { it }
        while (isActive) {
            withFrameNanos { now ->
                frameElapsedMs = (now - startNanos) / 1_000_000L
            }
        }
    }

    val elapsed = timeline.value
    val exitT = exitProgress.value

    val tileStartMs = 0f
    val tileDurationMs = when (style) {
        SplashStyle.GLASS_BLOOM -> 850f
        SplashStyle.NEURAL_SYNC -> 700f
        SplashStyle.MINIMAL_KINETIC -> 600f
    }
    val tileT = segmentProgress(elapsed, tileStartMs, tileDurationMs)
    val tileAlpha = if (style == SplashStyle.MINIMAL_KINETIC) AppleEase.transform(tileT) else (tileT / 0.55f).coerceIn(0f, 1f)
    val tileScale = if (style == SplashStyle.MINIMAL_KINETIC) 1f else evalPopSpringScale(tileT)
    val tileOffsetY = if (style == SplashStyle.MINIMAL_KINETIC) (1f - AppleEase.transform(tileT)) * 28f else evalPopSpringOffsetY(tileT)

    val strokeStartMs = when (style) {
        SplashStyle.GLASS_BLOOM -> 180f
        SplashStyle.NEURAL_SYNC -> 120f
        SplashStyle.MINIMAL_KINETIC -> 100f
    }
    val strokeDurationMs = when (style) {
        SplashStyle.GLASS_BLOOM -> 900f
        SplashStyle.NEURAL_SYNC -> 750f
        SplashStyle.MINIMAL_KINETIC -> 650f
    }
    val strokeT = DrawStrokeEase.transform(segmentProgress(elapsed, strokeStartMs, strokeDurationMs))
    val sparkAlpha = ((strokeT - 0.1f) / 0.55f).coerceIn(0f, 1f)

    val sheenT = segmentProgress(elapsed, 550f, 950f)

    val ring1Start = if (style == SplashStyle.NEURAL_SYNC) 250f else 450f
    val ring1Dur = if (style == SplashStyle.NEURAL_SYNC) 1100f else 1350f
    val ring1T = RippleEase.transform(segmentProgress(elapsed, ring1Start, ring1Dur))
    val ring1Alpha = if (style == SplashStyle.MINIMAL_KINETIC || elapsed < ring1Start) 0f else (1f - ring1T) * 0.75f

    val ring2T = RippleEase.transform(segmentProgress(elapsed, 650f, 1100f))
    val ring2Alpha = if (style != SplashStyle.NEURAL_SYNC || elapsed < 650f) 0f else (1f - ring2T) * 0.75f

    val orbitRawT = segmentProgress(elapsed, 200f, 1800f)
    val orbitAlpha = when {
        style != SplashStyle.NEURAL_SYNC || elapsed < 200f -> 0f
        orbitRawT <= 0.25f -> (orbitRawT / 0.25f) * 0.55f
        else -> (1f - (orbitRawT - 0.25f) / 0.75f) * 0.55f
    }

    val titleStartMs = when (style) {
        SplashStyle.GLASS_BLOOM -> 520f
        SplashStyle.NEURAL_SYNC -> 480f
        SplashStyle.MINIMAL_KINETIC -> 280f
    }
    val titleT = AppleEase.transform(segmentProgress(elapsed, titleStartMs, 750f))
    val titleLetterSpacing = if (style == SplashStyle.GLASS_BLOOM) {
        (0.28f - titleT * 0.14f).em
    } else {
        0.14.em
    }

    val taglineStartMs = when (style) {
        SplashStyle.GLASS_BLOOM -> 880f
        SplashStyle.NEURAL_SYNC -> 780f
        SplashStyle.MINIMAL_KINETIC -> 550f
    }
    val taglineT = AppleEase.transform(segmentProgress(elapsed, taglineStartMs, 650f))

    val barStartMs = when (style) {
        SplashStyle.GLASS_BLOOM -> 400f
        SplashStyle.NEURAL_SYNC -> 350f
        SplashStyle.MINIMAL_KINETIC -> 250f
    }
    val barDurationMs = when (style) {
        SplashStyle.GLASS_BLOOM -> 1850f
        SplashStyle.NEURAL_SYNC -> 1750f
        SplashStyle.MINIMAL_KINETIC -> 1550f
    }
    val barFill = evalBarFill(ProgressEase.transform(segmentProgress(elapsed, barStartMs, barDurationMs)))

    val emblemWrapSize = if (style == SplashStyle.MINIMAL_KINETIC) 72.dp else 112.dp
    val tileSize = if (style == SplashStyle.MINIMAL_KINETIC) 64.dp else 88.dp
    val tileShape = when (style) {
        SplashStyle.GLASS_BLOOM -> RoundedCornerShape(24.dp)
        SplashStyle.NEURAL_SYNC -> CircleShape
        SplashStyle.MINIMAL_KINETIC -> RoundedCornerShape(18.dp)
    }
    val ringShape = if (style == SplashStyle.NEURAL_SYNC) CircleShape else RoundedCornerShape(28.dp)
    val accentGradient = remember {
        Brush.linearGradient(listOf(SplashPalette.AccentIndigo, SplashPalette.AccentSky))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("splash_screen")
            .background(stageBg)
    ) {
        // Ambient radial aura + drifting particles (zero per-frame allocations)
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val centerGlow = Offset(size.width * 0.5f, size.height * 0.42f)
                    val glowRadius = (maxOf(size.width, size.height) * 0.56f).coerceAtLeast(1f)
                    val auraBrush = Brush.radialGradient(
                        colors = listOf(SplashPalette.AccentIndigo.copy(alpha = glowAlpha), Color.Transparent),
                        center = centerGlow,
                        radius = glowRadius
                    )
                    onDrawBehind {
                        drawRect(brush = auraBrush)
                        if (!reducedMotion) {
                            val sec = frameElapsedMs / 1000f
                            val alphaFactor = if (isDark) 1f else 0.6f
                            for (p in particles) {
                                val nx = (((p.baseX + p.vxPerSec * sec) % 1f) + 1f) % 1f
                                val ny = (((p.baseY + p.vyPerSec * sec) % 1f) + 1f) % 1f
                                drawCircle(
                                    color = SplashPalette.AccentIndigo,
                                    radius = p.radiusDp.dp.toPx(),
                                    center = Offset(nx * size.width, ny * size.height),
                                    alpha = p.alpha * alphaFactor * (1f - exitT)
                                )
                            }
                        }
                    }
                }
        )

        // Centered splash content with exit scale + fade
        Column(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp)
                .graphicsLayer {
                    alpha = 1f - exitT
                    val exitScale = 1f + exitT * 0.045f
                    scaleX = exitScale
                    scaleY = exitScale
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Emblem stack: optional orbit, expanding pulse rings, frosted glass tile, sheen & drawn M-spark
            Box(
                modifier = Modifier.size(emblemWrapSize),
                contentAlignment = Alignment.Center
            ) {
                if (style == SplashStyle.NEURAL_SYNC) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val orbitScale = 0.7f + orbitRawT * 0.38f
                                scaleX = orbitScale
                                scaleY = orbitScale
                                rotationZ = orbitRawT * 180f
                                alpha = orbitAlpha
                            }
                    ) {
                        drawCircle(
                            color = SplashPalette.AccentIndigo,
                            radius = size.minDimension * 0.54f,
                            style = Stroke(
                                width = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                            )
                        )
                    }
                }

                if (style != SplashStyle.MINIMAL_KINETIC) {
                    Box(
                        modifier = Modifier
                            .size(tileSize + 12.dp)
                            .graphicsLayer {
                                val s = 0.85f + ring1T * 0.80f
                                scaleX = s
                                scaleY = s
                                alpha = ring1Alpha
                            }
                            .border(width = 1.5.dp, color = SplashPalette.AccentIndigo, shape = ringShape)
                    )
                }

                if (style == SplashStyle.NEURAL_SYNC) {
                    Box(
                        modifier = Modifier
                            .size(tileSize + 12.dp)
                            .graphicsLayer {
                                val s = 0.85f + ring2T * 0.80f
                                scaleX = s
                                scaleY = s
                                alpha = ring2Alpha
                            }
                            .border(width = 1.5.dp, color = SplashPalette.AccentIndigo, shape = ringShape)
                    )
                }

                val tileFill = remember(isDark) {
                    Brush.linearGradient(
                        if (isDark) listOf(SplashPalette.DarkTileTop, SplashPalette.DarkTileBottom)
                        else listOf(SplashPalette.LightTileTop, SplashPalette.LightTileBottom)
                    )
                }
                val tileBorder = if (isDark) SplashPalette.DarkTileBorder else SplashPalette.LightTileBorder

                Box(
                    modifier = Modifier
                        .size(tileSize)
                        .graphicsLayer {
                            alpha = tileAlpha
                            scaleX = tileScale
                            scaleY = tileScale
                            translationY = tileOffsetY.dp.toPx()
                        }
                        .shadow(
                            elevation = 20.dp,
                            shape = tileShape,
                            ambientColor = SplashPalette.AccentIndigo.copy(alpha = 0.42f),
                            spotColor = SplashPalette.AccentIndigo.copy(alpha = 0.42f)
                        )
                        .clip(tileShape)
                        .background(tileFill)
                        .border(width = 1.dp, color = tileBorder, shape = tileShape),
                    contentAlignment = Alignment.Center
                ) {
                    // Stylized M + Neural Spark drawn progressively via cached PathMeasure (zero per-frame alloc)
                    val iconSize = if (style == SplashStyle.MINIMAL_KINETIC) 34.dp else 46.dp
                    Spacer(
                        modifier = Modifier
                            .size(iconSize)
                            .drawWithCache {
                                val sx = size.width / 48f
                                val sy = size.height / 48f
                                val fullPath = Path().apply {
                                    moveTo(10f * sx, 35f * sy)
                                    lineTo(10f * sx, 14.5f * sy)
                                    cubicTo(10f * sx, 13.4f * sy, 11.3f * sx, 12.8f * sy, 12.1f * sx, 13.5f * sy)
                                    lineTo(24f * sx, 24.5f * sy)
                                    lineTo(35.9f * sx, 13.5f * sy)
                                    cubicTo(36.7f * sx, 12.8f * sy, 38f * sx, 13.4f * sy, 38f * sx, 14.5f * sy)
                                    lineTo(38f * sx, 35f * sy)
                                }
                                val measure = PathMeasure().apply { setPath(fullPath, false) }
                                val totalLen = measure.length
                                val partial = Path()
                                val strokeStyle = Stroke(
                                    width = 4f * sx,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                                val sparkCenter = Offset(24f * sx, 11f * sy)
                                val sparkRadius = 2.8f * sx
                                onDrawBehind {
                                    partial.reset()
                                    measure.getSegment(0f, totalLen * strokeT, partial, true)
                                    drawPath(
                                        path = partial,
                                        brush = accentGradient,
                                        style = strokeStyle,
                                        alpha = 0.2f + strokeT * 0.8f
                                    )
                                    drawCircle(
                                        brush = accentGradient,
                                        radius = sparkRadius,
                                        center = sparkCenter,
                                        alpha = sparkAlpha
                                    )
                                }
                            }
                    )

                    // Diagonal specular sheen sweep (Glass Bloom)
                    if (style == SplashStyle.GLASS_BLOOM && !reducedMotion && sheenT in 0.001f..0.999f) {
                        val sheenBrush = remember {
                            Brush.linearGradient(
                                0.0f to Color.Transparent,
                                0.45f to SplashPalette.SheenWhite,
                                0.55f to SplashPalette.SheenWhite,
                                1.0f to Color.Transparent
                            )
                        }
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val shift = (-1.2f + sheenT * 2.5f) * size.width
                            withTransform({
                                translate(left = shift)
                                rotate(degrees = 10f, pivot = center)
                            }) {
                                drawRect(
                                    brush = sheenBrush,
                                    topLeft = Offset(-size.width * 0.2f, -size.height * 0.4f),
                                    size = Size(size.width * 1.4f, size.height * 1.8f)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (style == SplashStyle.MINIMAL_KINETIC) 18.dp else 26.dp))

            Text(
                text = appName.uppercase(),
                color = titleColor,
                fontSize = 32.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = titleLetterSpacing,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .semantics { heading() }
                    .graphicsLayer {
                        alpha = titleT
                        translationY = (1f - titleT) * (if (style == SplashStyle.MINIMAL_KINETIC) 28f else 16f).dp.toPx()
                    }
            )

            if (tagline.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = tagline,
                    color = taglineColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.graphicsLayer {
                        alpha = taglineT
                        translationY = (1f - taglineT) * 10.dp.toPx()
                    }
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Sleek gradient progress indicator
            Box(
                modifier = Modifier
                    .width(176.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(trackColor)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            scaleX = barFill
                        }
                        .clip(CircleShape)
                        .background(accentGradient)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = statusText,
                color = mutedColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.4.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .graphicsLayer {
                        alpha = taglineT
                        translationY = (1f - taglineT) * 10.dp.toPx()
                    }
            )
        }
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
