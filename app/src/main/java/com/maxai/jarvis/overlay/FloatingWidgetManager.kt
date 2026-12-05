package com.maxai.jarvis.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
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
import com.maxai.jarvis.MaxAiAccessibilityService
import com.maxai.jarvis.ui.theme.MAXAITheme
import com.maxai.jarvis.ui.theme.MaxPalette
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Legacy saved-state helper retained for [HitlOverlayManager] window attachment compatibility.
 */
class DummySavedStateRegistryOwner : SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val controller = SavedStateRegistryController.create(this)

    init {
        controller.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override val savedStateRegistry: SavedStateRegistry
        get() = controller.savedStateRegistry

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry
}

/**
 * Scoped lifecycle, saved-state, and ViewModelStore owner dedicated to one attached floating bubble.
 * Advances cleanly through `ON_DESTROY` and clears its [ViewModelStore] when the widget hides.
 */
private class FloatingWidgetLifecycleOwner :
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val _viewModelStore = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = _viewModelStore
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    fun onCreate() {
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    fun onResume() {
        if (lifecycleRegistry.currentState == Lifecycle.State.CREATED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        }
        if (lifecycleRegistry.currentState == Lifecycle.State.STARTED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
    }

    fun onDestroy() {
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
        _viewModelStore.clear()
    }
}

/**
 * System Overlay Floating Widget (drag handle bubble) allowing the user to trigger MAX AI from any screen.
 */
@Singleton
class FloatingWidgetManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var windowManager: WindowManager? = null
    private var floatingView: ComposeView? = null
    private var widgetLifecycleOwner: FloatingWidgetLifecycleOwner? = null
    private var isAddedToWindow = false
    private var isShowing = false

    fun isWidgetShowing() = isShowing

    @SuppressLint("ClickableViewAccessibility")
    fun showWidget(@Suppress("UNUSED_PARAMETER") service: MaxAiAccessibilityService) {
        if (!Settings.canDrawOverlays(context)) {
            Timber.e("FloatingWidgetManager: SYSTEM_ALERT_WINDOW permission not granted.")
            return
        }
        if (isShowing) return

        windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 0
            y = 300
        }

        val owner = FloatingWidgetLifecycleOwner().apply { onCreate() }
        val view = ComposeView(context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                MAXAITheme {
                    FloatingTriggerBubble()
                }
            }
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var isDragging = false

        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = abs(event.rawX - initialTouchX)
                    val dy = abs(event.rawY - initialTouchY)
                    if (dx > touchSlop || dy > touchSlop) {
                        isDragging = true
                    }
                    if (isDragging) {
                        params.x = initialX - (event.rawX - initialTouchX).toInt()
                        params.y = initialY + (event.rawY - initialTouchY).toInt()
                        windowManager?.updateViewLayout(view, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        v.performClick()
                        sendActivateIntent()
                    }
                    true
                }
                else -> false
            }
        }

        try {
            windowManager?.addView(view, params)
            owner.onResume()
            floatingView = view
            widgetLifecycleOwner = owner
            isAddedToWindow = true
            isShowing = true
            Timber.d("FloatingWidgetManager: Widget added to screen.")
        } catch (e: Exception) {
            Timber.e(e, "FloatingWidgetManager: Failed to add floating widget")
            owner.onDestroy()
            floatingView = null
            widgetLifecycleOwner = null
            isAddedToWindow = false
            isShowing = false
        }
    }

    /**
     * Detaches the floating widget window and tears down its Compose [LifecycleOwner] (`ON_DESTROY`)
     * and [ViewModelStoreOwner]. Safe to call even if `showWidget` is invoked again later.
     */
    fun hideWidget() {
        val currentView = floatingView
        val currentOwner = widgetLifecycleOwner
        if (!isShowing && !isAddedToWindow && currentView == null && currentOwner == null) return

        try {
            if (currentView != null && (isAddedToWindow || currentView.isAttachedToWindow || currentView.parent != null)) {
                windowManager?.removeView(currentView)
            }
        } catch (e: Exception) {
            Timber.e(e, "FloatingWidgetManager: Failed to remove floating widget")
        } finally {
            floatingView = null
            isAddedToWindow = false
            isShowing = false
            currentOwner?.onDestroy()
            widgetLifecycleOwner = null
            Timber.d("FloatingWidgetManager: Widget removed and lifecycle destroyed.")
        }
    }

    private fun sendActivateIntent() {
        Timber.d("FloatingWidgetManager: Bubble clicked, sending ACTIVATE_LISTENER broadcast")
        val intent = Intent("com.maxai.jarvis.ACTIVATE_LISTENER").apply {
            setPackage(context.packageName)
        }
        context.sendBroadcast(intent, "com.maxai.jarvis.permission.INTERNAL_COMMAND")
    }
}

@Composable
private fun FloatingTriggerBubble() {
    val colors = MaxTheme.colors
    Box(
        modifier = Modifier
            .defaultMinSize(
                minWidth = MaxSpacing.touchTargetMin,
                minHeight = MaxSpacing.touchTargetMin
            )
            .size(MaxSpacing.touchTargetMin)
            .background(
                color = MaxPalette.Obsidian850,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(MaxSpacing.touchTargetMin)) {
            val strokePx = 1.5.dp.toPx()
            val insetRadius = (size.minDimension - strokePx) / 2f
            drawCircle(
                color = colors.accent.copy(alpha = 0.7f),
                radius = insetRadius,
                style = Stroke(width = strokePx)
            )
        }
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = "Activate MAX AI",
            tint = MaxPalette.AuroraCyan,
            modifier = Modifier.size(22.dp)
        )
    }
}
