package com.maxai.jarvis.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

class MaxAiLabelOverlayManager(private val context: Context) : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var composeView: ComposeView? = null

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val _viewModelStore = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = _viewModelStore
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    private var labels by mutableStateOf<List<LabelInfo>>(emptyList())

    data class LabelInfo(val id: Int, val centerX: Int, val centerY: Int)

    init {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    fun drawLabels(nodes: List<AccessibilityNodeInfo>, visionBlocks: List<Rect> = emptyList()) {
        val nodeLabels = nodes.mapIndexed { index, node ->
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            LabelInfo(index + 1, bounds.centerX(), bounds.centerY())
        }
        
        val offset = nodeLabels.size
        val visionLabels = visionBlocks.mapIndexed { index, bounds ->
            LabelInfo(offset + index + 1, bounds.centerX(), bounds.centerY())
        }
        
        labels = nodeLabels + visionLabels

        if (composeView == null) {
            showOverlay()
        }
    }

    fun clearLabels() {
        labels = emptyList()
        hideOverlay()
    }

    private fun showOverlay() {
        composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(this@MaxAiLabelOverlayManager)
            setViewTreeViewModelStoreOwner(this@MaxAiLabelOverlayManager)
            setViewTreeSavedStateRegistryOwner(this@MaxAiLabelOverlayManager)

            setContent {
                MAXAITheme {
                    LabelsContainer(labels)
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
        )

        runCatching {
            windowManager.addView(composeView, params)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }.onFailure { e ->
            timber.log.Timber.e(e, "Failed to add label overlay")
            composeView = null
        }
    }

    private fun hideOverlay() {
        composeView?.let { view ->
            runCatching {
                if (view.isAttachedToWindow) {
                    windowManager.removeView(view)
                }
            }.onFailure { e ->
                timber.log.Timber.e(e, "Failed to remove label overlay")
            }
            composeView = null
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
    }

    @Composable
    private fun LabelsContainer(labels: List<LabelInfo>) {
        Box(modifier = Modifier.fillMaxSize()) {
            labels.forEach { label ->
                key(label.id) {
                    NumericLabel(label)
                }
            }
        }
    }

    @Composable
    private fun NumericLabel(label: LabelInfo) {
        var visible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            visible = true
        }

        val density = LocalDensity.current
        val minSize = 28.dp
        val sizePx = with(density) { minSize.toPx() }.toInt()

        Box(
            modifier = Modifier.offset {
                IntOffset(
                    label.centerX - sizePx / 2,
                    label.centerY - sizePx / 2
                )
            }
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(animationSpec = spring()) + scaleIn(
                    initialScale = 0.5f,
                    animationSpec = spring()
                ),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shadowElevation = 4.dp,
                    modifier = Modifier.sizeIn(minWidth = minSize, minHeight = minSize)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(4.dp)
                    ) {
                        Text(
                            text = label.id.toString(),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}
