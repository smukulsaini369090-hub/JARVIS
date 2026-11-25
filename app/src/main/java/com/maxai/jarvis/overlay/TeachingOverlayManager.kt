package com.maxai.jarvis.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import kotlinx.coroutines.flow.StateFlow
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
import com.maxai.jarvis.ui.theme.MAXAITheme

class TeachingOverlayManager(private val context: Context) : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var currentView: ComposeView? = null

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val _viewModelStore = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = _viewModelStore
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    init {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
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
            marginXPx = 80,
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
        hide()

        currentView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(this@TeachingOverlayManager)
            setViewTreeViewModelStoreOwner(this@TeachingOverlayManager)
            setViewTreeSavedStateRegistryOwner(this@TeachingOverlayManager)

            setContent {
                MAXAITheme {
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
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            this.gravity = gravity
            this.x = marginXPx
            this.y = marginYPx
        }

        runCatching {
            windowManager.addView(currentView, params)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
    }

    fun hide() {
        currentView?.let { view ->
            runCatching {
                if (view.isAttachedToWindow) {
                    windowManager.removeView(view)
                }
            }
            currentView = null
        }
    }
}
