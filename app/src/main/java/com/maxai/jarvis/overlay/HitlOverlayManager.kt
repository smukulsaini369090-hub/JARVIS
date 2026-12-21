package com.maxai.jarvis.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.MaxAiAccessibilityService
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import com.maxai.jarvis.ui.theme.VisualVibe.floatingChromeGlass
import com.maxai.jarvis.util.PreferenceManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

enum class HitlOutcome {
    APPROVED,
    DENIED,
    TIMED_OUT,
    CANCELLED,
    UNAVAILABLE
}

/**
 * Human-In-The-Loop (HITL) WindowManager Dialog.
 * Pauses background execution until the user manually confirms or denies a sensitive action,
 * failing safe on timeout, detachment, or command cancellation.
 */
@Singleton
class HitlOverlayManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferenceManager: PreferenceManager
) {
    companion object {
        private const val CONFIRMATION_TIMEOUT_MS = 20_000L
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var serviceRef: MaxAiAccessibilityService? = null
    private var currentView: ComposeView? = null
    private var currentOwner: OverlayLifecycleOwner? = null
    private var activeContinuation: CancellableContinuation<HitlOutcome>? = null

    fun attachService(service: MaxAiAccessibilityService) {
        runOnMainThread {
            this.serviceRef = service
            this.windowManager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        }
    }

    fun detachService(expectedService: MaxAiAccessibilityService? = null) {
        val cleanup = {
            if (expectedService == null || serviceRef === expectedService) {
                dismissInternal(result = HitlOutcome.CANCELLED)
                this.serviceRef = null
                this.windowManager = null
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            cleanup()
        } else {
            mainHandler.post(cleanup)
        }
    }

    fun dismissPending() {
        runOnMainThread {
            dismissInternal(result = HitlOutcome.CANCELLED)
        }
    }

    suspend fun awaitUserConfirmation(actionDescription: String): HitlOutcome {
        val outcome = withTimeoutOrNull(CONFIRMATION_TIMEOUT_MS) {
            awaitDialogResponse(actionDescription)
        }
        if (outcome == null) {
            dismissPending()
            return HitlOutcome.TIMED_OUT
        }
        return outcome
    }

    @SuppressLint("ClickableViewAccessibility")
    private suspend fun awaitDialogResponse(actionDescription: String): HitlOutcome =
        suspendCancellableCoroutine { continuation ->
            val runOnMain = Runnable {
                val wm = windowManager
                val service = serviceRef

                if (!continuation.isActive) {
                    return@Runnable
                }
                if (wm == null || service == null) {
                    Timber.w("HitlOverlayManager: Service or WindowManager not attached. Failing safe.")
                    if (continuation.isActive) continuation.resume(HitlOutcome.UNAVAILABLE)
                    return@Runnable
                }

                // Dismiss any stale prompt before showing a new confirmation card.
                dismissInternal(result = HitlOutcome.CANCELLED)

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = 120
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }

                val owner = OverlayLifecycleOwner().apply { onCreate() }
                val composeView = ComposeView(service).apply {
                    owner.attachTo(this)
                    setOnTouchListener { _, event ->
                        if (event.action == MotionEvent.ACTION_OUTSIDE) {
                            dismissInternal(result = HitlOutcome.DENIED)
                            true
                        } else {
                            false
                        }
                    }
                    setContent {
                        OverlayMaxTheme(preferenceManager = preferenceManager) {
                            HitlDialogUI(
                                actionDescription = actionDescription,
                                onAllow = { dismissInternal(result = HitlOutcome.APPROVED) },
                                onDeny = { dismissInternal(result = HitlOutcome.DENIED) }
                            )
                        }
                    }
                }

                activeContinuation = continuation
                currentView = composeView
                currentOwner = owner

                continuation.invokeOnCancellation {
                    mainHandler.post {
                        if (activeContinuation === continuation) {
                            dismissInternal(result = null)
                        }
                    }
                }

                runCatching {
                    wm.addView(composeView, params)
                    owner.onStartResume()
                }.onFailure { e ->
                    Timber.e(e, "Failed to add HITL overlay")
                    dismissInternal(result = HitlOutcome.UNAVAILABLE)
                }
            }

            if (Looper.myLooper() == Looper.getMainLooper()) {
                runOnMain.run()
            } else {
                mainHandler.post(runOnMain)
            }
        }

    private fun dismissInternal(result: HitlOutcome?) {
        val view = currentView
        val owner = currentOwner
        val continuation = activeContinuation
        val wm = windowManager

        currentView = null
        currentOwner = null
        activeContinuation = null

        if (view != null && wm != null) {
            runCatching {
                if (view.isAttachedToWindow || view.parent != null) {
                    wm.removeView(view)
                }
            }.onFailure { e ->
                Timber.e(e, "Error removing HITL overlay view")
            }
        }
        owner?.onDestroy()

        if (result != null && continuation != null && continuation.isActive) {
            continuation.resume(result)
        }
    }
}

@Composable
fun HitlDialogUI(actionDescription: String, onAllow: () -> Unit, onDeny: () -> Unit) {
    val colors = MaxTheme.colors
    val reducedMotion = MaxTheme.reducedMotion
    val haptic = LocalHapticFeedback.current
    val cardShape = RoundedCornerShape(MaxRadii.group)
    val timeoutProgress = remember(actionDescription) { Animatable(1f) }
    LaunchedEffect(actionDescription, reducedMotion) {
        timeoutProgress.snapTo(1f)
        if (!reducedMotion) {
            timeoutProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 20_000, easing = LinearEasing)
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(MaxSpacing.lg),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .floatingChromeGlass(shape = cardShape),
            shape = cardShape,
            color = Color.Transparent,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(MaxSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(MaxSpacing.md)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                ) {
                    Surface(
                        modifier = Modifier.size(36.dp),
                        shape = RoundedCornerShape(MaxRadii.control),
                        color = colors.dangerContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.GppMaybe,
                                contentDescription = null,
                                tint = colors.dangerText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Confirm sensitive action",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = "Auto-denies in 20s",
                            style = MaxTypographyExtras.TabularLabel,
                            color = colors.textMuted
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { timeoutProgress.value },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(MaxRadii.pill)),
                    color = colors.warning,
                    trackColor = colors.surfaceRaised
                )

                Text(
                    text = "MAX AI paused execution for your approval before continuing:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(MaxRadii.control),
                    color = colors.surfaceRaised,
                    border = BorderStroke(1.dp, colors.borderHairline)
                ) {
                    Text(
                        text = actionDescription,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = colors.accentText,
                        modifier = Modifier.padding(MaxSpacing.md)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDeny()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                        shape = RoundedCornerShape(MaxRadii.control),
                        border = BorderStroke(1.dp, colors.dangerText.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.dangerText)
                    ) {
                        Text("Deny", style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAllow()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = MaxSpacing.touchTargetMin),
                        shape = RoundedCornerShape(MaxRadii.control),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.success,
                            contentColor = colors.onSuccess
                        )
                    ) {
                        Text("Allow", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
