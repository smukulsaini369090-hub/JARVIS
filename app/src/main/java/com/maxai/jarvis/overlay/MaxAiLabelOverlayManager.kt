package com.maxai.jarvis.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.MotionSpecs
import com.maxai.jarvis.util.PreferenceManager
import timber.log.Timber

class MaxAiLabelOverlayManager(
    private val context: Context,
    private val preferenceManager: PreferenceManager? = null
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var composeView: ComposeView? = null
    private val lifecycleOwner = OverlayLifecycleOwner()

    private var labels by mutableStateOf<List<LabelInfo>>(emptyList())

    data class LabelInfo(val id: Int, val centerX: Int, val centerY: Int)

    init {
        lifecycleOwner.onCreate()
    }

    fun drawLabels(nodes: List<AccessibilityNodeInfo>, visionBlocks: List<Rect> = emptyList()) {
        runOnMainThread {
            if (lifecycleOwner.isDestroyed) return@runOnMainThread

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
                showOverlayInternal()
            }
        }
    }

    fun clearLabels() {
        runOnMainThread {
            labels = emptyList()
            hideOverlayInternal()
        }
    }

    private fun showOverlayInternal() {
        if (lifecycleOwner.isDestroyed || composeView != null) return

        val view = ComposeView(context).apply {
            lifecycleOwner.attachTo(this)
            setContent {
                OverlayMaxTheme(preferenceManager = preferenceManager) {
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
        ).apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        runCatching {
            windowManager.addView(view, params)
            composeView = view
            lifecycleOwner.onStartResume()
        }.onFailure { e ->
            Timber.e(e, "Failed to add label overlay")
            composeView = null
        }
    }

    private fun hideOverlayInternal() {
        composeView?.let { view ->
            runCatching {
                if (view.isAttachedToWindow || view.parent != null) {
                    windowManager.removeView(view)
                }
            }.onFailure { e ->
                Timber.e(e, "Failed to remove label overlay")
            }
            composeView = null
            lifecycleOwner.onPauseStop()
        }
    }

    fun destroy() {
        runOnMainThread {
            labels = emptyList()
            hideOverlayInternal()
            lifecycleOwner.onDestroy()
        }
    }

    @Composable
    private fun LabelsContainer(labels: List<LabelInfo>) {
        val density = LocalDensity.current
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
        ) {
            val maxWPx = with(density) { maxWidth.toPx() }.toInt()
            val maxHPx = with(density) { maxHeight.toPx() }.toInt()
            labels.forEach { label ->
                key(label.id) {
                    NumericLabel(label = label, containerWidthPx = maxWPx, containerHeightPx = maxHPx)
                }
            }
        }
    }

    @Composable
    private fun NumericLabel(label: LabelInfo, containerWidthPx: Int, containerHeightPx: Int) {
        val colors = MaxTheme.colors
        val reducedMotion = MaxTheme.reducedMotion
        var visible by remember { mutableStateOf(reducedMotion) }
        LaunchedEffect(reducedMotion) {
            visible = true
        }

        val density = LocalDensity.current
        val minSize = 28.dp
        val sizePx = with(density) { minSize.toPx() }.toInt()
        val maxX = (containerWidthPx - sizePx).coerceAtLeast(0)
        val maxY = (containerHeightPx - sizePx).coerceAtLeast(0)

        Box(
            modifier = Modifier.offset {
                IntOffset(
                    x = (label.centerX - sizePx / 2).coerceIn(0, maxX),
                    y = (label.centerY - sizePx / 2).coerceIn(0, maxY)
                )
            }
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = if (reducedMotion) {
                    fadeIn(MotionSpecs.standardTween(reducedMotion = true))
                } else {
                    fadeIn(MotionSpecs.standardTween(MotionSpecs.FeedbackDurationMs, false)) +
                        scaleIn(
                            initialScale = 0.85f,
                            animationSpec = MotionSpecs.standardTween(MotionSpecs.FeedbackDurationMs, false)
                        )
                }
            ) {
                Surface(
                    shape = RoundedCornerShape(MaxRadii.pill),
                    color = colors.accentSubtle.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, colors.accentText.copy(alpha = 0.65f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier.sizeIn(minWidth = minSize, minHeight = minSize)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = label.id.toString(),
                            style = MaxTypographyExtras.TabularMetric,
                            color = colors.onAccentSubtle
                        )
                    }
                }
            }
        }
    }
}
