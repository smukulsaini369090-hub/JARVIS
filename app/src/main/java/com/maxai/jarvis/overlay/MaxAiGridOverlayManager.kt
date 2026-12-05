package com.maxai.jarvis.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import com.maxai.jarvis.util.PreferenceManager
import timber.log.Timber

class MaxAiGridOverlayManager(
    private val context: Context,
    private val preferenceManager: PreferenceManager? = null
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var composeView: ComposeView? = null
    private val lifecycleOwner = OverlayLifecycleOwner()

    init {
        lifecycleOwner.onCreate()
    }

    fun show() {
        runOnMainThread {
            if (lifecycleOwner.isDestroyed || composeView != null) return@runOnMainThread

            val view = ComposeView(context).apply {
                lifecycleOwner.attachTo(this)
                setContent {
                    OverlayMaxTheme(preferenceManager = preferenceManager) {
                        GridOverlayContent()
                    }
                }
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }

            runCatching {
                windowManager.addView(view, params)
                composeView = view
                lifecycleOwner.onStartResume()
                Timber.d("Grid Overlay Shown")
            }.onFailure { e ->
                Timber.e(e, "Failed to show Grid Overlay")
                composeView = null
            }
        }
    }

    fun hide() {
        runOnMainThread { hideInternal() }
    }

    private fun hideInternal() {
        composeView?.let { view ->
            runCatching {
                if (view.isAttachedToWindow || view.parent != null) {
                    windowManager.removeView(view)
                }
            }.onFailure { e ->
                Timber.e(e, "Failed to hide Grid Overlay")
            }
            composeView = null
            lifecycleOwner.onPauseStop()
        }
    }

    fun destroy() {
        runOnMainThread {
            hideInternal()
            lifecycleOwner.onDestroy()
        }
    }
}
