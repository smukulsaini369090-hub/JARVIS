package com.maxai.jarvis.overlay

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.maxai.jarvis.ui.theme.MaxThemeMode
import com.maxai.jarvis.util.PreferenceManager

/**
 * Shared lifecycle, saved-state, and ViewModelStore owner for WindowManager-hosted Compose overlays.
 * Supports repeated show/hide cycles (`ON_START`/`ON_RESUME` <-> `ON_PAUSE`/`ON_STOP`) and clean
 * terminal teardown (`ON_DESTROY` + [ViewModelStore.clear]).
 */
class OverlayLifecycleOwner internal constructor(
    useMainThreadEnforcement: Boolean
) : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    constructor() : this(useMainThreadEnforcement = true)

    @SuppressLint("VisibleForTests")
    private val lifecycleRegistry = if (useMainThreadEnforcement) {
        LifecycleRegistry(this)
    } else {
        LifecycleRegistry.createUnsafe(this)
    }
    private val _viewModelStore = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = _viewModelStore
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    val isDestroyed: Boolean
        get() = lifecycleRegistry.currentState == Lifecycle.State.DESTROYED

    fun onCreate() {
        if (lifecycleRegistry.currentState == Lifecycle.State.INITIALIZED) {
            savedStateController.performRestore(null)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        }
    }

    fun onStartResume() {
        onCreate()
        if (isDestroyed) return
        if (lifecycleRegistry.currentState == Lifecycle.State.CREATED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        }
        if (lifecycleRegistry.currentState == Lifecycle.State.STARTED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
    }

    fun onPauseStop() {
        if (isDestroyed) return
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
    }

    fun onDestroy() {
        onPauseStop()
        if (!isDestroyed && lifecycleRegistry.currentState != Lifecycle.State.INITIALIZED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
        _viewModelStore.clear()
    }

    fun attachTo(view: View) {
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeViewModelStoreOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
    }
}

private val overlayMainHandler = Handler(Looper.getMainLooper())

/**
 * Runs [block] synchronously if already on the Android main thread, otherwise posts it to the main looper.
 */
internal fun runOnMainThread(block: () -> Unit) {
    if (Looper.myLooper() == Looper.getMainLooper()) {
        block()
    } else {
        overlayMainHandler.post(block)
    }
}

/**
 * Wraps overlay Compose trees in [MAXAITheme] while following the user's configured
 * [PreferenceManager.themeMode] and [PreferenceManager.isDynamicColorEnabled] when available.
 */
@Composable
fun OverlayMaxTheme(
    preferenceManager: PreferenceManager? = null,
    content: @Composable () -> Unit
) {
    if (preferenceManager != null) {
        val rawMode by preferenceManager.themeMode.collectAsStateWithLifecycle(initialValue = MaxThemeMode.SYSTEM.storageValue)
        val dynamicColor by preferenceManager.isDynamicColorEnabled.collectAsStateWithLifecycle(initialValue = false)
        MAXAITheme(
            themeMode = MaxThemeMode.fromStorage(rawMode),
            dynamicColor = dynamicColor,
            content = content
        )
    } else {
        MAXAITheme(content = content)
    }
}
