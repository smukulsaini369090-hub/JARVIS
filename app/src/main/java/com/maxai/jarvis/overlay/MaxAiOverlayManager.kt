package com.maxai.jarvis.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import com.maxai.jarvis.util.PreferenceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber

class MaxAiOverlayManager(
    private val context: Context,
    private val preferenceManager: PreferenceManager? = null
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var composeView: ComposeView? = null
    private val lifecycleOwner = OverlayLifecycleOwner()

    companion object {
        private val EMPTY_TRANSCRIPT_FLOW: StateFlow<String?> =
            MutableStateFlow<String?>(null).asStateFlow()
    }

    init {
        lifecycleOwner.onCreate()
    }

    fun show(
        statusFlow: StateFlow<MaxAiStatus>,
        partialTranscriptFlow: StateFlow<String?> = EMPTY_TRANSCRIPT_FLOW,
        windowType: Int = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        onClick: () -> Unit = {},
        onLongClick: () -> Unit = {},
        onProactiveAction: (String) -> Unit = {},
        onCloseHub: () -> Unit = {}
    ) {
        runOnMainThread {
            if (lifecycleOwner.isDestroyed || composeView != null) return@runOnMainThread
            if (windowType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY &&
                !Settings.canDrawOverlays(context)
            ) {
                Timber.w("MaxAiOverlayManager: SYSTEM_ALERT_WINDOW not granted; skipping window attach")
                return@runOnMainThread
            }

            val view = ComposeView(context).apply {
                lifecycleOwner.attachTo(this)
                setContent {
                    val status by statusFlow.collectAsState()
                    val partialTranscript by partialTranscriptFlow.collectAsState()
                    OverlayMaxTheme(preferenceManager = preferenceManager) {
                        MaxAiOverlayContent(
                            status = status,
                            partialTranscript = partialTranscript,
                            onClick = onClick,
                            onLongClick = onLongClick,
                            onProactiveAction = onProactiveAction,
                            onCloseHub = onCloseHub
                        )
                    }
                }
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = 100
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }

            runCatching {
                windowManager.addView(view, params)
                composeView = view
                lifecycleOwner.onStartResume()
            }.onFailure { e ->
                Timber.e(e, "Failed to add overlay view - potential BadTokenException")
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
                Timber.e(e, "Failed to remove overlay view")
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
