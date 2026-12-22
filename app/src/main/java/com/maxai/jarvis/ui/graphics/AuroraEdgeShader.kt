package com.maxai.jarvis.ui.graphics

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.SweepGradient
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.overlay.MaxAiStatus
import com.maxai.jarvis.ui.theme.MaxPalette
import com.maxai.jarvis.ui.theme.MotionSpecs
import com.maxai.jarvis.ui.theme.rememberSystemReducedMotion
import com.maxai.jarvis.util.CompatibilityManager
import com.maxai.jarvis.util.PerformanceTier
import com.maxai.jarvis.util.ThermalMonitor
import kotlin.math.PI

/**
 * Selects the edge-glow rendering path based on SDK level, device tier, motion preference, and thermal state.
 */
@Stable
enum class AuraRenderMode {
    /** API 33+ AGSL [RuntimeShader] perimeter glow with pre-allocated uniforms. */
    AGSL,

    /** API 29-32 [SweepGradient] rotated perimeter fallback. */
    SWEEP,

    /** Calm static hairline border for LOW_END devices or thermal throttling. */
    HAIRLINE,

    /** Disabled for inactive states or system reduced-motion. */
    NONE
}

/**
 * Palette and base opacity driving [AuroraEdgeGlow] per [MaxAiStatus].
 */
@Stable
data class AuraColors(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val alpha: Float
)

private val AuraListening = AuraColors(
    primary = MaxPalette.AuroraCyan,
    secondary = MaxPalette.AuroraBlue,
    tertiary = MaxPalette.AuroraIndigo,
    alpha = 0.85f
)

private val AuraProcessing = AuraColors(
    primary = MaxPalette.AuroraBlue,
    secondary = MaxPalette.AuroraIndigo,
    tertiary = MaxPalette.AuroraCyan,
    alpha = 0.72f
)

private val AuraDictating = AuraColors(
    primary = MaxPalette.AuroraCyan,
    secondary = MaxPalette.Emerald400,
    tertiary = MaxPalette.AuroraBlue,
    alpha = 0.80f
)

private val AuraExecuting = AuraColors(
    primary = MaxPalette.Cobalt600,
    secondary = MaxPalette.AuroraBlue,
    tertiary = MaxPalette.AuroraCyan,
    alpha = 0.58f
)

private val AuraError = AuraColors(
    primary = MaxPalette.AuroraCoral,
    secondary = MaxPalette.Crimson400,
    tertiary = MaxPalette.AuroraCoral,
    alpha = 0.72f
)

private val AuraHairline = AuraColors(
    primary = MaxPalette.Cobalt600,
    secondary = MaxPalette.Cobalt600,
    tertiary = MaxPalette.Cobalt600,
    alpha = 0.34f
)

private const val TWO_PI = (2.0 * PI).toFloat()

private const val AURORA_EDGE_AGSL = """
uniform float2 iResolution;
uniform float iPhase;
uniform float iIntensity;
uniform float iStrokePx;
uniform float iCornerRadius;
uniform half4 iColor0;
uniform half4 iColor1;
uniform half4 iColor2;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 fragCoord) {
    float2 halfRes = max(iResolution * 0.5, float2(1.0, 1.0));
    float2 p = fragCoord - halfRes;
    float r = clamp(iCornerRadius, 0.0, min(halfRes.x, halfRes.y));

    float distInside = -sdRoundedBox(p, halfRes, r);
    if (distInside < -1.5) {
        return half4(0.0);
    }

    float angle = atan(p.y, p.x + 1e-5);
    float w1 = 0.5 + 0.5 * sin(angle * 2.0 - iPhase * 2.0 + sin(angle * 3.0 + iPhase) * 0.55);
    float w2 = 0.5 + 0.5 * cos(angle - iPhase);

    half3 gradColor = mix(iColor0.rgb, iColor1.rgb, half(w1));
    gradColor = mix(gradColor, iColor2.rgb, half(w2 * 0.5));

    float glowWidth = max(iStrokePx * (0.7 + 0.5 * iIntensity), 2.0);
    float innerGlow = exp(-max(distInside, 0.0) / glowWidth) * 0.42;
    float lip = (1.0 - smoothstep(0.0, 3.5, max(distInside, 0.0))) * 0.80;
    float outerEdgeMask = smoothstep(-1.5, 0.5, distInside);

    float alpha = clamp((innerGlow + lip) * outerEdgeMask * iColor0.a * (0.65 + 0.35 * iIntensity), 0.0, 1.0);
    return half4(gradColor * half(alpha), half(alpha));
}
"""

/**
 * Returns whether the peripheral edge-glow aura should render for the given [status].
 */
fun isAuraVisible(status: MaxAiStatus): Boolean = when (status) {
    is MaxAiStatus.Listening,
    is MaxAiStatus.Processing,
    is MaxAiStatus.Dictating,
    is MaxAiStatus.Executing,
    is MaxAiStatus.Error -> true
    MaxAiStatus.Idle,
    is MaxAiStatus.Proactive,
    is MaxAiStatus.Clipboard,
    is MaxAiStatus.ActionHub -> false
}

/**
 * Maps an assistant [status] to its calibrated aura color set.
 */
fun auraColorsFor(status: MaxAiStatus): AuraColors = when (status) {
    is MaxAiStatus.Listening -> AuraListening
    is MaxAiStatus.Processing -> AuraProcessing
    is MaxAiStatus.Dictating -> AuraDictating
    is MaxAiStatus.Executing -> AuraExecuting
    is MaxAiStatus.Error -> AuraError
    else -> AuraHairline
}

/**
 * Pure decision function selecting [AuraRenderMode] so hardware/accessibility fallbacks are directly unit-testable.
 */
fun resolveAuraRenderMode(
    status: MaxAiStatus,
    reducedMotion: Boolean,
    isThrottling: Boolean,
    performanceTier: PerformanceTier,
    sdkInt: Int = Build.VERSION.SDK_INT
): AuraRenderMode = when {
    !isAuraVisible(status) || reducedMotion -> AuraRenderMode.NONE
    isThrottling || performanceTier == PerformanceTier.LOW_END -> AuraRenderMode.HAIRLINE
    sdkInt >= Build.VERSION_CODES.TIRAMISU -> AuraRenderMode.AGSL
    else -> AuraRenderMode.SWEEP
}

/**
 * Resolves and remembers the active [AuraRenderMode] from live reduced-motion, thermal, and tier state.
 */
@Composable
fun rememberAuraRenderMode(status: MaxAiStatus): AuraRenderMode {
    val context = LocalContext.current
    val systemReducedMotion = rememberSystemReducedMotion()
    val isThrottling by ThermalMonitor.isThrottling.collectAsStateWithLifecycle()
    val tier = remember(context) { CompatibilityManager.getPerformanceTier(context) }

    return remember(status::class, systemReducedMotion, isThrottling, tier) {
        resolveAuraRenderMode(
            status = status,
            reducedMotion = systemReducedMotion,
            isThrottling = isThrottling,
            performanceTier = tier
        )
    }
}

/**
 * Draws a peripheral edge-glow aura that renders via AGSL [RuntimeShader] on API 33+,
 * rotated [SweepGradient] on API 29-32, static hairline on LOW_END / thermal throttling,
 * and nothing when inactive or reduced-motion is enabled.
 */
@Composable
fun AuroraEdgeGlow(
    status: MaxAiStatus,
    modifier: Modifier = Modifier,
    glowSpread: Dp = 18.dp,
    cornerRadius: Dp = 28.dp
) {
    val resolvedModifier = Modifier.fillMaxSize().then(modifier)
    val mode = rememberAuraRenderMode(status)
    if (mode == AuraRenderMode.NONE) return

    val auraColors = remember(status::class) { auraColorsFor(status) }
    val targetIntensity = when (status) {
        is MaxAiStatus.Listening, is MaxAiStatus.Dictating -> {
            0.45f + 0.55f * normalizeRms(rmsForStatus(status))
        }
        is MaxAiStatus.Processing -> 0.65f
        is MaxAiStatus.Executing -> 0.48f
        is MaxAiStatus.Error -> 0.85f
        else -> 0.35f
    }
    val smoothIntensityState = animateFloatAsState(
        targetValue = targetIntensity,
        animationSpec = tween(durationMillis = MotionSpecs.FeedbackDurationMs, easing = MotionSpecs.StandardEasing),
        label = "aura_intensity"
    )

    when (mode) {
        AuraRenderMode.AGSL -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                AgslEdgeAura(
                    auraColors = auraColors,
                    intensityState = smoothIntensityState,
                    glowSpread = glowSpread,
                    cornerRadius = cornerRadius,
                    modifier = resolvedModifier
                )
            } else {
                SweepGradientEdgeAura(
                    auraColors = auraColors,
                    intensityState = smoothIntensityState,
                    glowSpread = glowSpread,
                    cornerRadius = cornerRadius,
                    modifier = resolvedModifier
                )
            }
        }
        AuraRenderMode.SWEEP -> {
            SweepGradientEdgeAura(
                auraColors = auraColors,
                intensityState = smoothIntensityState,
                glowSpread = glowSpread,
                cornerRadius = cornerRadius,
                modifier = resolvedModifier
            )
        }
        AuraRenderMode.HAIRLINE -> {
            HairlineEdgeAura(
                auraColors = auraColors,
                cornerRadius = cornerRadius,
                modifier = resolvedModifier
            )
        }
        AuraRenderMode.NONE -> Unit
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslEdgeAura(
    auraColors: AuraColors,
    intensityState: State<Float>,
    glowSpread: Dp,
    cornerRadius: Dp,
    modifier: Modifier
) {
    val shader = remember {
        runCatching { RuntimeShader(AURORA_EDGE_AGSL) }.getOrNull()
    }
    if (shader == null) {
        SweepGradientEdgeAura(
            auraColors = auraColors,
            intensityState = intensityState,
            glowSpread = glowSpread,
            cornerRadius = cornerRadius,
            modifier = modifier
        )
        return
    }
    val nativePaint = remember(shader) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.shader = shader
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "agsl_aurora")
    val phaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = TWO_PI,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "agsl_phase"
    )

    Canvas(modifier = modifier) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas

        shader.setFloatUniform("iResolution", size.width, size.height)
        shader.setFloatUniform("iPhase", phaseState.value)
        shader.setFloatUniform("iIntensity", intensityState.value)
        shader.setFloatUniform("iStrokePx", glowSpread.toPx())
        shader.setFloatUniform("iCornerRadius", cornerRadius.toPx())
        shader.setFloatUniform(
            "iColor0",
            auraColors.primary.red,
            auraColors.primary.green,
            auraColors.primary.blue,
            auraColors.alpha
        )
        shader.setFloatUniform(
            "iColor1",
            auraColors.secondary.red,
            auraColors.secondary.green,
            auraColors.secondary.blue,
            auraColors.alpha
        )
        shader.setFloatUniform(
            "iColor2",
            auraColors.tertiary.red,
            auraColors.tertiary.green,
            auraColors.tertiary.blue,
            auraColors.alpha
        )

        drawContext.canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, nativePaint)
    }
}

private class SweepShaderCache {
    var width: Float = -1f
    var height: Float = -1f
    var colors: AuraColors? = null
    var shader: SweepGradient? = null
}

@Composable
private fun SweepGradientEdgeAura(
    auraColors: AuraColors,
    intensityState: State<Float>,
    glowSpread: Dp,
    cornerRadius: Dp,
    modifier: Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "sweep_aurora")
    val angleState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep_angle"
    )

    val gradientStops = remember(auraColors) {
        intArrayOf(
            auraColors.primary.copy(alpha = auraColors.alpha).toArgb(),
            auraColors.secondary.copy(alpha = auraColors.alpha * 0.72f).toArgb(),
            auraColors.tertiary.copy(alpha = auraColors.alpha * 0.85f).toArgb(),
            auraColors.primary.copy(alpha = auraColors.alpha * 0.45f).toArgb(),
            auraColors.primary.copy(alpha = auraColors.alpha).toArgb()
        )
    }
    val shaderCache = remember { SweepShaderCache() }
    val matrix = remember { Matrix() }
    val outerRect = remember { RectF() }
    val lipRect = remember { RectF() }
    val outerGlowPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    }
    val lipPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    }

    Canvas(modifier = modifier) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas

        val cx = size.width / 2f
        val cy = size.height / 2f
        val cached = shaderCache.shader
        val shader = if (cached != null &&
            shaderCache.width == size.width &&
            shaderCache.height == size.height &&
            shaderCache.colors == auraColors
        ) {
            cached
        } else {
            SweepGradient(cx, cy, gradientStops, null).also {
                shaderCache.width = size.width
                shaderCache.height = size.height
                shaderCache.colors = auraColors
                shaderCache.shader = it
            }
        }

        matrix.setRotate(angleState.value, cx, cy)
        shader.setLocalMatrix(matrix)

        val intensity = intensityState.value
        val cornerPx = cornerRadius.toPx()
        val glowStrokePx = (glowSpread.toPx() * (0.45f + 0.25f * intensity)).coerceAtLeast(4f)
        val lipStrokePx = 2.5.dp.toPx()

        val glowInset = glowStrokePx / 2f
        outerRect.set(glowInset, glowInset, size.width - glowInset, size.height - glowInset)
        outerGlowPaint.shader = shader
        outerGlowPaint.strokeWidth = glowStrokePx
        outerGlowPaint.alpha = (95 * intensity).toInt().coerceIn(24, 130)

        val lipInset = lipStrokePx / 2f
        lipRect.set(lipInset, lipInset, size.width - lipInset, size.height - lipInset)
        lipPaint.shader = shader
        lipPaint.strokeWidth = lipStrokePx
        lipPaint.alpha = (180 + 75 * intensity).toInt().coerceIn(140, 255)

        val canvas = drawContext.canvas.nativeCanvas
        canvas.drawRoundRect(outerRect, cornerPx, cornerPx, outerGlowPaint)
        canvas.drawRoundRect(lipRect, cornerPx, cornerPx, lipPaint)
    }
}

@Composable
private fun HairlineEdgeAura(
    auraColors: AuraColors,
    cornerRadius: Dp,
    modifier: Modifier
) {
    val hairlineColor = remember(auraColors) { auraColors.primary.copy(alpha = 0.40f) }
    Canvas(modifier = modifier) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val strokePx = 1.dp.toPx()
        val inset = strokePx / 2f
        val cornerPx = cornerRadius.toPx()
        drawRoundRect(
            color = hairlineColor,
            topLeft = Offset(inset, inset),
            size = Size(size.width - strokePx, size.height - strokePx),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
    }
}
