package com.maxai.jarvis.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.input.InputManager
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.annotation.MainThread
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.maxai.jarvis.ui.graphics.AuroraEdgeGlow
import com.maxai.jarvis.ui.graphics.isAuraVisible
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MotionSpecs
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.ThermalMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Manages a separate `MATCH_PARENT`, strictly non-touchable perimeter window rendering [AuroraEdgeGlow].
 *
 * Touch pass-through is guaranteed by [EDGE_GLOW_WINDOW_FLAGS] (`FLAG_NOT_TOUCHABLE` + `FLAG_NOT_FOCUSABLE`)
 * plus Android 12+ (`API 31+`) `maximumObscuringOpacityForTouch` compliance when using `TYPE_APPLICATION_OVERLAY`,
 * ensuring underlying apps never have touch events intercepted or blocked by `BLOCK_UNTRUSTED_TOUCHES`.
 */
class EdgeGlowOverlayManager(
    private val context: Context,
    private val preferenceManager: PreferenceManager? = null
) : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    companion object {
        const val EDGE_GLOW_WINDOW_FLAGS: Int =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

        /**
         * Resolves a safe window alpha for non-touchable overlays. On API 31+ with
         * `TYPE_APPLICATION_OVERLAY`, clamping `alpha` to [maxObscuringOpacity] avoids
         * `InputDispatcher` dropping underlying touches (`BLOCK_UNTRUSTED_TOUCHES`).
         */
        internal fun resolveOverlayAlpha(
            windowType: Int,
            sdkInt: Int,
            maxObscuringOpacity: Float = 0.8f
        ): Float {
            return if (sdkInt >= Build.VERSION_CODES.S &&
                windowType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            ) {
                maxObscuringOpacity.coerceIn(0.1f, 0.8f)
            } else {
                1.0f
            }
        }
    }

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val uiScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var composeView: ComposeView? = null
    private var isAddedToWindow = false
    private var hideJob: Job? = null
    private var isContentVisible by mutableStateOf(false)

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val _viewModelStore = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = _viewModelStore
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    val isShowing: Boolean get() = composeView != null

    init {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    /**
     * Attaches (or fades back in) the strictly non-touchable perimeter edge-glow overlay window.
     */
    @MainThread
    fun show(
        statusFlow: StateFlow<MaxAiStatus>,
        windowType: Int = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
    ) {
        if (lifecycleRegistry.currentState == Lifecycle.State.DESTROYED) return

        // Cancel pending fade-out detach if returning from Idle quickly.
        hideJob?.cancel()
        hideJob = null
        isContentVisible = true

        if (composeView != null) return

        if (windowType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY &&
            !Settings.canDrawOverlays(context)
        ) {
            Timber.w("EdgeGlowOverlayManager: SYSTEM_ALERT_WINDOW missing for application overlay")
            isContentVisible = false
            return
        }

        val initialStatus = statusFlow.value
        val initialAuraVisible = isAuraVisible(initialStatus)
        val initialSemanticStatus = normalizeSemanticStatus(initialStatus)
        val auraVisibleFlow = statusFlow.map(::isAuraVisible).distinctUntilChanged()
        val semanticStatusFlow = statusFlow.map(::normalizeSemanticStatus).distinctUntilChanged()

        val view = ComposeView(context).apply {
            setViewTreeLifecycleOwner(this@EdgeGlowOverlayManager)
            setViewTreeViewModelStoreOwner(this@EdgeGlowOverlayManager)
            setViewTreeSavedStateRegistryOwner(this@EdgeGlowOverlayManager)

            setContent {
                val auraVisible by auraVisibleFlow.collectAsState(initial = initialAuraVisible)
                val semanticStatus by semanticStatusFlow.collectAsState(initial = initialSemanticStatus)
                OverlayMaxTheme(preferenceManager = preferenceManager) {
                    val reducedMotion = MaxTheme.reducedMotion
                    var lastActiveStatus by remember { mutableStateOf<MaxAiStatus?>(null) }
                    if (auraVisible && isAuraVisible(semanticStatus)) {
                        lastActiveStatus = semanticStatus
                    }
                    val displayStatus = lastActiveStatus
                    val visible = isContentVisible && auraVisible

                    if (displayStatus != null) {
                        AnimatedVisibility(
                            visible = visible,
                            enter = fadeIn(
                                animationSpec = MotionSpecs.standardTween(
                                    durationMs = MotionSpecs.TransitionDurationMs,
                                    reducedMotion = reducedMotion
                                )
                            ),
                            exit = fadeOut(
                                animationSpec = MotionSpecs.standardTween(
                                    durationMs = MotionSpecs.TransitionDurationMs,
                                    reducedMotion = reducedMotion
                                )
                            )
                        ) {
                            AuroraEdgeGlow(status = displayStatus)
                        }
                    }
                }
            }
        }

        val maxObscuring = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(InputManager::class.java)?.maximumObscuringOpacityForTouch ?: 0.8f
        } else {
            1.0f
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            windowType,
            EDGE_GLOW_WINDOW_FLAGS,
            PixelFormat.TRANSLUCENT
        ).also { lp ->
            lp.alpha = resolveOverlayAlpha(
                windowType = windowType,
                sdkInt = Build.VERSION.SDK_INT,
                maxObscuringOpacity = maxObscuring
            )
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        runCatching {
            windowManager.addView(view, params)
            composeView = view
            isAddedToWindow = true
            advanceLifecycleToResumed()
            Timber.d("EdgeGlowOverlayManager: attached non-touchable edge glow window")
        }.onFailure { e ->
            Timber.e(e, "EdgeGlowOverlayManager: failed to attach edge glow window")
            composeView = null
            isAddedToWindow = false
            isContentVisible = false
        }
    }

    /**
     * Fades out the aura and cleanly detaches the overlay window while keeping this manager reusable.
     */
    @MainThread
    fun hide() {
        val currentView = composeView ?: return
        if (hideJob != null) return

        isContentVisible = false
        val effectiveReduced = MotionSpecs.isSystemReducedMotion(context) || ThermalMonitor.isThrottling.value
        val fadeDelayMs = MotionSpecs.durationMs(
            normalMs = MotionSpecs.TransitionDurationMs,
            reducedMotion = effectiveReduced
        ).toLong()

        if (fadeDelayMs == 0L) {
            detachWindowNow(currentView)
            return
        }

        hideJob = uiScope.launch {
            delay(fadeDelayMs)
            hideJob = null
            detachWindowNow(composeView)
        }
    }

    /**
     * Synchronously detaches the window, transitions lifecycle to `ON_DESTROY`, and clears [viewModelStore].
     */
    @MainThread
    fun destroy() {
        hideJob?.cancel()
        hideJob = null
        isContentVisible = false
        detachWindowNow(composeView)
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
            runCatching {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            }
        }
        _viewModelStore.clear()
        uiScope.cancel()
        Timber.d("EdgeGlowOverlayManager: destroyed")
    }

    private fun detachWindowNow(targetView: ComposeView?) {
        if (targetView == null) return
        if (isAddedToWindow || targetView.isAttachedToWindow || targetView.parent != null) {
            runCatching {
                windowManager.removeView(targetView)
            }.onFailure { e ->
                Timber.e(e, "EdgeGlowOverlayManager: failed to remove edge glow window")
            }
        }
        isAddedToWindow = false
        if (composeView === targetView) {
            composeView = null
        }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            runCatching { lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE) }
        }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            runCatching { lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP) }
        }
        Timber.d("EdgeGlowOverlayManager: detached edge glow window")
    }

    private fun advanceLifecycleToResumed() {
        if (lifecycleRegistry.currentState == Lifecycle.State.CREATED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        }
        if (lifecycleRegistry.currentState == Lifecycle.State.STARTED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
    }

    private fun normalizeSemanticStatus(status: MaxAiStatus): MaxAiStatus = when (status) {
        is MaxAiStatus.Listening -> MaxAiStatus.Listening(0f)
        is MaxAiStatus.Dictating -> MaxAiStatus.Dictating(0f)
        is MaxAiStatus.Processing -> MaxAiStatus.Processing(0f)
        else -> status
    }
}
