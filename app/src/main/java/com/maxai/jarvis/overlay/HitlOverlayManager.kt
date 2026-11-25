package com.maxai.jarvis.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.maxai.jarvis.MaxAiAccessibilityService
import com.maxai.jarvis.ui.theme.VisualVibe.adaptiveGlass
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Human-In-The-Loop (HITL) WindowManager Dialog.
 * Pauses background execution until the user manually confirms or denies a sensitive action.
 */
@Singleton
class HitlOverlayManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var windowManager: WindowManager? = null
    private var serviceRef: MaxAiAccessibilityService? = null

    fun attachService(service: MaxAiAccessibilityService) {
        this.serviceRef = service
        this.windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    fun detachService() {
        this.serviceRef = null
        this.windowManager = null
    }

    suspend fun awaitUserConfirmation(actionDescription: String): Boolean = suspendCancellableCoroutine { continuation ->
        val wm = windowManager
        val service = serviceRef

        if (wm == null || service == null) {
            Timber.w("HitlOverlayManager: Service or WindowManager not attached. Failing safe (Deny).")
            if (continuation.isActive) continuation.resume(false)
            return@suspendCancellableCoroutine
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 150
        }

        var viewAdded = false
        val composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(service)
            // Reusing the DummySavedStateRegistryOwner trick from FloatingWidgetManager 
            // since AccessibilityService doesn't natively implement SavedStateRegistryOwner.
            setViewTreeSavedStateRegistryOwner(DummySavedStateRegistryOwner())
            
            setContent {
                HitlDialogUI(
                    actionDescription = actionDescription,
                    onAllow = {
                        if (viewAdded && continuation.isActive) {
                            wm.removeView(this)
                            viewAdded = false
                            continuation.resume(true)
                        }
                    },
                    onDeny = {
                        if (viewAdded && continuation.isActive) {
                            wm.removeView(this)
                            viewAdded = false
                            continuation.resume(false)
                        }
                    }
                )
            }
        }

        continuation.invokeOnCancellation {
            MainScope().launch {
                if (viewAdded) {
                    try {
                        wm.removeView(composeView)
                        viewAdded = false
                    } catch (e: Exception) {
                        Timber.e(e, "Error removing HITL view on cancellation")
                    }
                }
            }
        }

        try {
            wm.addView(composeView, params)
            viewAdded = true
        } catch (e: Exception) {
            Timber.e(e, "Failed to add HITL overlay")
            if (continuation.isActive) continuation.resume(false)
        }
    }
}

@Composable
fun HitlDialogUI(actionDescription: String, onAllow: () -> Unit, onDeny: () -> Unit) {
    Surface(
        modifier = Modifier
            .padding(24.dp)
            .fillMaxWidth()
            .adaptiveGlass(shape = RoundedCornerShape(24.dp)),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 16.dp
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "⚠️ Security Guardrail",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "MAX AI is about to execute a sensitive action:",
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 14.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = actionDescription,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                OutlinedButton(
                    onClick = onDeny,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Deny Action")
                }
                Button(
                    onClick = onAllow,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                ) {
                    Text("Allow Execution")
                }
            }
        }
    }
}
