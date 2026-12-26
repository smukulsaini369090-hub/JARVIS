package com.maxai.jarvis.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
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
import com.maxai.jarvis.MaxAiAccessibilityService
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.util.ServiceUtils
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.util.PreferenceManager
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * System Overlay Floating Widget (drag handle bubble) allowing the user to trigger MAX AI from any screen.
 */
@Singleton
class FloatingWidgetManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferenceManager: PreferenceManager
) {
    private var windowManager: WindowManager? = null
    private var floatingView: ComposeView? = null
    private var widgetLifecycleOwner: OverlayLifecycleOwner? = null
    private var widgetLayoutParams: WindowManager.LayoutParams? = null
    private var isAddedToWindow = false
    private var isShowing = false

    fun isWidgetShowing() = isShowing

    @SuppressLint("ClickableViewAccessibility")
    fun showWidget(@Suppress("UNUSED_PARAMETER") service: MaxAiAccessibilityService) {
        runOnMainThread {
            if (!Settings.canDrawOverlays(context)) {
                Timber.e("FloatingWidgetManager: SYSTEM_ALERT_WINDOW permission not granted.")
                return@runOnMainThread
            }
            if (isShowing) return@runOnMainThread

            windowManager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                x = 0
                y = 300
            }

            val owner = OverlayLifecycleOwner().apply { onCreate() }
            val view = ComposeView(context).apply {
                owner.attachTo(this)
                setContent {
                    OverlayMaxTheme(preferenceManager = preferenceManager) {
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
            var edgeSnapAnimator: ValueAnimator? = null
            view.alpha = 0.72f

            view.setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        edgeSnapAnimator?.cancel()
                        view.alpha = 1.0f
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
                            val isRtl = view.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
                            val dxRaw = (event.rawX - initialTouchX).toInt()
                            params.x = if (isRtl) initialX + dxRaw else initialX - dxRaw
                            params.y = initialY + (event.rawY - initialTouchY).toInt()
                            clampParamsToDisplayBounds(params, view)
                            runCatching { windowManager?.updateViewLayout(view, params) }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        view.animate().alpha(0.72f).setDuration(180L).start()
                        if (!isDragging && event.action == MotionEvent.ACTION_UP) {
                            v.performClick()
                            sendActivateIntent()
                        } else if (isDragging) {
                            val (minX, maxX) = horizontalSnapBounds(view)
                            val targetX = if (params.x <= (minX + maxX) / 2) minX else maxX
                            val startX = params.x
                            edgeSnapAnimator = ValueAnimator.ofInt(startX, targetX).apply {
                                duration = 220L
                                interpolator = DecelerateInterpolator()
                                addUpdateListener { animator ->
                                    if (!isShowing || (!view.isAttachedToWindow && view.parent == null)) {
                                        cancel()
                                        return@addUpdateListener
                                    }
                                    params.x = animator.animatedValue as Int
                                    runCatching { windowManager?.updateViewLayout(view, params) }
                                }
                                start()
                            }
                        }
                        true
                    }
                    else -> false
                }
            }

            try {
                windowManager?.addView(view, params)
                owner.onStartResume()
                floatingView = view
                widgetLifecycleOwner = owner
                widgetLayoutParams = params
                isAddedToWindow = true
                isShowing = true
                view.post {
                    if (isShowing && (view.isAttachedToWindow || view.parent != null)) {
                        clampParamsToDisplayBounds(params, view)
                        runCatching { windowManager?.updateViewLayout(view, params) }
                    }
                }
                Timber.d("FloatingWidgetManager: Widget added to screen.")
            } catch (e: Exception) {
                Timber.e(e, "FloatingWidgetManager: Failed to add floating widget")
                owner.onDestroy()
                floatingView = null
                widgetLifecycleOwner = null
                widgetLayoutParams = null
                isAddedToWindow = false
                isShowing = false
            }
        }
    }

    /**
     * Re-clamps the floating bubble inside visible screen bounds after configuration/rotation changes.
     */
    fun reclampToBounds() {
        runOnMainThread {
            val view = floatingView ?: return@runOnMainThread
            val params = widgetLayoutParams ?: return@runOnMainThread
            val wm = windowManager ?: return@runOnMainThread
            if (!isShowing || (!view.isAttachedToWindow && view.parent == null)) return@runOnMainThread
            clampParamsToDisplayBounds(params, view)
            runCatching { wm.updateViewLayout(view, params) }
                .onFailure { Timber.w(it, "FloatingWidgetManager: failed to reclamp on rotation") }
        }
    }

    private fun horizontalSnapBounds(view: ComposeView): Pair<Int, Int> {
        val metrics = context.resources.displayMetrics
        val viewW = if (view.width > 0) view.width else (48 * metrics.density).toInt()
        val wm = windowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val windowMetrics = wm.currentWindowMetrics
            val bounds = windowMetrics.bounds
            val insets = windowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            val isRtl = view.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
            val startInset = if (isRtl) insets.left else insets.right
            val endInset = if (isRtl) insets.right else insets.left
            val minX = startInset
            val maxX = (bounds.width() - endInset - viewW).coerceAtLeast(minX)
            minX to maxX
        } else {
            0 to (metrics.widthPixels - viewW).coerceAtLeast(0)
        }
    }

    private fun clampParamsToDisplayBounds(params: WindowManager.LayoutParams, view: ComposeView) {
        val metrics = context.resources.displayMetrics
        val viewW = if (view.width > 0) view.width else (48 * metrics.density).toInt()
        val viewH = if (view.height > 0) view.height else (48 * metrics.density).toInt()
        val wm = windowManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val windowMetrics = wm.currentWindowMetrics
            val bounds = windowMetrics.bounds
            val insets = windowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            val isRtl = view.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
            val startInset = if (isRtl) insets.left else insets.right
            val endInset = if (isRtl) insets.right else insets.left
            val minX = startInset
            val maxX = (bounds.width() - endInset - viewW).coerceAtLeast(minX)
            val minY = insets.top
            val maxY = (bounds.height() - insets.bottom - viewH).coerceAtLeast(minY)
            params.x = params.x.coerceIn(minX, maxX)
            params.y = params.y.coerceIn(minY, maxY)
        } else {
            val statusBarOffset = (24 * metrics.density).toInt()
            val maxX = (metrics.widthPixels - viewW).coerceAtLeast(0)
            val maxY = (metrics.heightPixels - viewH).coerceAtLeast(statusBarOffset)
            params.x = params.x.coerceIn(0, maxX)
            params.y = params.y.coerceIn(statusBarOffset, maxY)
        }
    }

    /**
     * Detaches the floating widget window and tears down its Compose [LifecycleOwner] (`ON_DESTROY`)
     * and [ViewModelStoreOwner]. Safe to call even if `showWidget` is invoked again later.
     */
    fun hideWidget() {
        runOnMainThread {
            val currentView = floatingView
            val currentOwner = widgetLifecycleOwner
            if (!isShowing && !isAddedToWindow && currentView == null && currentOwner == null) return@runOnMainThread

            try {
                if (currentView != null && (isAddedToWindow || currentView.isAttachedToWindow || currentView.parent != null)) {
                    windowManager?.removeView(currentView)
                }
            } catch (e: Exception) {
                Timber.e(e, "FloatingWidgetManager: Failed to remove floating widget")
            } finally {
                floatingView = null
                widgetLayoutParams = null
                windowManager = null
                isAddedToWindow = false
                isShowing = false
                currentOwner?.onDestroy()
                widgetLifecycleOwner = null
                Timber.d("FloatingWidgetManager: Widget removed and lifecycle destroyed.")
            }
        }
    }

    private fun sendActivateIntent() {
        Timber.d("FloatingWidgetManager: Bubble clicked, sending ACTIVATE_LISTENER broadcast")
        val intent = Intent("com.maxai.jarvis.ACTIVATE_LISTENER").apply {
            setPackage(context.packageName)
        }
        context.sendBroadcast(intent, ServiceUtils.INTERNAL_COMMAND_PERMISSION)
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
                color = colors.surfaceElevated,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(MaxSpacing.touchTargetMin)) {
            val strokePx = 1.75.dp.toPx()
            val insetRadius = (size.minDimension - strokePx) / 2f
            drawCircle(
                brush = androidx.compose.ui.graphics.Brush.sweepGradient(
                    colors = listOf(colors.accent, colors.accentSecondary, colors.accent)
                ),
                radius = insetRadius,
                style = Stroke(width = strokePx)
            )
        }
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = "Activate MAX AI",
            tint = colors.accentText,
            modifier = Modifier.size(22.dp)
        )
    }
}
