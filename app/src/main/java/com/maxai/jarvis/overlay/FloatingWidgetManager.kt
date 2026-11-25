package com.maxai.jarvis.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import com.maxai.jarvis.MaxAiAccessibilityService
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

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
 * System Overlay Floating Widget (Agent Bubble):
 * Draggable icon allowing the user to trigger MAX AI from any screen.
 */
@Singleton
class FloatingWidgetManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var windowManager: WindowManager? = null
    private var floatingView: ComposeView? = null
    private var isShowing = false

    fun isWidgetShowing() = isShowing

    @SuppressLint("ClickableViewAccessibility")
    fun showWidget(service: MaxAiAccessibilityService) {
        if (!Settings.canDrawOverlays(context)) {
            Timber.e("FloatingWidgetManager: SYSTEM_ALERT_WINDOW permission not granted.")
            return
        }

        if (isShowing) return

        windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or 
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or 
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )

        params.gravity = Gravity.TOP or Gravity.END
        params.x = 0
        params.y = 300

        floatingView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(service)
            setViewTreeSavedStateRegistryOwner(DummySavedStateRegistryOwner())
            setContent {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color(0xFF6200EE), CircleShape), // Material Primary
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "MAX AI Bubble",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var isDragging = false

        floatingView?.setOnTouchListener { view, event ->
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
                        // For Gravity.END, moving left (negative X) increases X offset, moving right decreases it
                        params.x = initialX - (event.rawX - initialTouchX).toInt()
                        params.y = initialY + (event.rawY - initialTouchY).toInt()
                        windowManager?.updateViewLayout(floatingView, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        view.performClick()
                        sendActivateIntent()
                    }
                    true
                }
                else -> false
            }
        }

        try {
            windowManager?.addView(floatingView, params)
            isShowing = true
            Timber.d("FloatingWidgetManager: Widget added to screen.")
        } catch (e: Exception) {
            Timber.e(e, "FloatingWidgetManager: Failed to add floating widget")
        }
    }

    fun hideWidget() {
        if (!isShowing || floatingView == null) return
        try {
            windowManager?.removeView(floatingView)
            floatingView = null
            isShowing = false
            Timber.d("FloatingWidgetManager: Widget removed from screen.")
        } catch (e: Exception) {
            Timber.e(e, "FloatingWidgetManager: Failed to remove floating widget")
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
