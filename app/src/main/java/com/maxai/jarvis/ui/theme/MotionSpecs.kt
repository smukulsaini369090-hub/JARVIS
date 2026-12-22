package com.maxai.jarvis.ui.theme

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.maxai.jarvis.util.ThermalMonitor

/**
 * Shared motion timings and easing tokens with live reduced-motion and thermal-throttling gates.
 */
object MotionSpecs {
    const val FeedbackDurationMs = 150
    const val TransitionDurationMs = 240
    const val EmphasisDurationMs = 360

    val StandardEasing: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val IosDecelerationEasing: Easing = CubicBezierEasing(0.28f, 0.12f, 0.22f, 1.0f)

    fun durationMs(normalMs: Int, reducedMotion: Boolean): Int {
        return if (reducedMotion) 0 else normalMs
    }

    fun <T> standardTween(
        durationMs: Int = TransitionDurationMs,
        reducedMotion: Boolean = false
    ): FiniteAnimationSpec<T> {
        return tween(
            durationMillis = durationMs(durationMs, reducedMotion),
            easing = StandardEasing
        )
    }

    fun <T> settleSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> {
        return if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        }
    }

    /**
     * Interruptible iOS-style push/pop transition spring (critically damped, brisk settle).
     */
    fun <T> iosPushSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> {
        return if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = 0.94f,
                stiffness = 420f
            )
        }
    }

    /**
     * Crisp spring for tactile micro-interactions (cards, pills, chips, press release).
     */
    fun <T> iosInteractiveSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> {
        return if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = 0.86f,
                stiffness = 500f
            )
        }
    }

    /**
     * Fluid spring for floating surfaces, FABs, and overlay expansions.
     */
    fun <T> iosFloatSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> {
        return if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = 0.84f,
                stiffness = 380f
            )
        }
    }

    fun isSystemReducedMotion(context: Context): Boolean {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        }.getOrDefault(1f)
        return scale <= 0f
    }
}

@Composable
fun rememberSystemReducedMotion(): Boolean {
    if (LocalInspectionMode.current) return false
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var systemReduced by remember(context) { mutableStateOf(MotionSpecs.isSystemReducedMotion(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val resolver = context.contentResolver
        val scaleUri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                systemReduced = MotionSpecs.isSystemReducedMotion(context)
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME || event == Lifecycle.Event.ON_START) {
                systemReduced = MotionSpecs.isSystemReducedMotion(context)
            }
        }
        runCatching {
            resolver.registerContentObserver(scaleUri, false, contentObserver)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { resolver.unregisterContentObserver(contentObserver) }
        }
    }

    return systemReduced
}

@Composable
fun rememberReducedMotion(): Boolean {
    if (LocalInspectionMode.current) return false
    val systemReduced = rememberSystemReducedMotion()
    val isThrottling by ThermalMonitor.isThrottling.collectAsStateWithLifecycle()
    return systemReduced || isThrottling
}

val LocalReducedMotion = staticCompositionLocalOf { false }
