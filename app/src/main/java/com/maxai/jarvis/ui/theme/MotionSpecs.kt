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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxai.jarvis.util.ThermalMonitor

/**
 * Spatial v2.0 GPU-only motion tokens aligned to Apple HIG x HarmonyOS v3.0.0:
 * Enter `(0.16, 1, 0.3, 1)`, Exit `(0.4, 0, 1, 1)` (faster), <= 350ms ceiling,
 * with live reduced-motion and thermal-throttling gates.
 */
object MotionSpecs {
    const val FeedbackDurationMs = 140
    const val ExitDurationMs = 170
    const val TransitionDurationMs = 230
    const val EmphasisDurationMs = 340

    val EnterEasing: Easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val ExitEasing: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    val StandardEasing: Easing = EnterEasing
    val IosDecelerationEasing: Easing = EnterEasing

    fun durationMs(normalMs: Int, reducedMotion: Boolean): Int {
        return if (reducedMotion) 0 else normalMs
    }

    fun <T> standardTween(
        durationMs: Int = TransitionDurationMs,
        reducedMotion: Boolean = false
    ): FiniteAnimationSpec<T> {
        return tween(
            durationMillis = durationMs(durationMs, reducedMotion),
            easing = EnterEasing
        )
    }

    fun <T> exitTween(
        durationMs: Int = ExitDurationMs,
        reducedMotion: Boolean = false
    ): FiniteAnimationSpec<T> {
        return tween(
            durationMillis = durationMs(durationMs, reducedMotion),
            easing = ExitEasing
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

    fun <T> iosPushSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> {
        return if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = 0.94f,
                stiffness = 430f
            )
        }
    }

    fun <T> iosInteractiveSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> {
        return if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = 0.86f,
                stiffness = 520f
            )
        }
    }

    fun <T> iosFloatSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> {
        return if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = 0.84f,
                stiffness = 390f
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
