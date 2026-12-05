package com.maxai.jarvis.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import com.maxai.jarvis.util.PreferenceManager
import kotlinx.coroutines.flow.StateFlow
import timber.log.Timber

class TeachingOverlayManager(
    private val context: Context,
    private val preferenceManager: PreferenceManager? = null
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var currentView: ComposeView? = null
    private val lifecycleOwner = OverlayLifecycleOwner()

    init {
        lifecycleOwner.onCreate()
    }

    fun showFailurePrompt(onTeach: () -> Unit, onCancel: () -> Unit) {
        showOverlay {
            FailurePromptOverlay(onTeachClick = onTeach, onCancelClick = onCancel)
        }
    }

    fun showTeachingOptions(onRecord: () -> Unit, onText: () -> Unit, onCancel: () -> Unit) {
        showOverlay {
            TeachingOptionsOverlay(onRecordClick = onRecord, onTextClick = onText, onCancelClick = onCancel)
        }
    }

    fun showRecordingBubble(stepCountFlow: StateFlow<Int>, onStop: () -> Unit) {
        showOverlay(
            gravity = Gravity.BOTTOM or Gravity.END,
            focusable = false,
            marginXPx = 64,
            marginYPx = 80
        ) {
            val stepCount by stepCountFlow.collectAsState()
            RecordingBubbleOverlay(stepCount = stepCount, onStopClick = onStop)
        }
    }

    fun showCommandNameInput(onSave: (String) -> Unit, onCancel: () -> Unit) {
        showOverlay {
            CommandNameOverlay(onSaveClick = onSave, onCancelClick = onCancel)
        }
    }

    fun showTextInstruction(onSave: (String) -> Unit, onCancel: () -> Unit) {
        showOverlay {
            TextInstructionOverlay(onSaveClick = onSave, onCancelClick = onCancel)
        }
    }

    private fun showOverlay(
        gravity: Int = Gravity.CENTER,
        focusable: Boolean = true,
        marginXPx: Int = 0,
        marginYPx: Int = 0,
        content: @Composable () -> Unit
    ) {
        runOnMainThread {
            if (lifecycleOwner.isDestroyed) return@runOnMainThread
            hideInternal()

            val view = ComposeView(context).apply {
                lifecycleOwner.attachTo(this)
                setContent {
                    OverlayMaxTheme(preferenceManager = preferenceManager) {
                        content()
                    }
                }
            }

            val flags = if (focusable) {
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            } else {
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            }

            val params = WindowManager.LayoutParams(
                if (focusable) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                flags,
                PixelFormat.TRANSLUCENT
            ).apply {
                this.gravity = gravity
                this.x = marginXPx
                this.y = marginYPx
                if (focusable) {
                    @Suppress("DEPRECATION")
                    softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }

            runCatching {
                windowManager.addView(view, params)
                currentView = view
                lifecycleOwner.onStartResume()
            }.onFailure { e ->
                Timber.e(e, "Failed to attach TeachingOverlay")
                currentView = null
            }
        }
    }

    fun hide() {
        runOnMainThread { hideInternal() }
    }

    private fun hideInternal() {
        currentView?.let { view ->
            runCatching {
                if (view.isAttachedToWindow || view.parent != null) {
                    windowManager.removeView(view)
                }
            }.onFailure { e ->
                Timber.e(e, "Failed to remove TeachingOverlay")
            }
            currentView = null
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
