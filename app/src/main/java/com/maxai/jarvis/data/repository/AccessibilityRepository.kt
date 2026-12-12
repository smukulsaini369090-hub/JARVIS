package com.maxai.jarvis.data.repository

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import timber.log.Timber
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class AccessibilityRepository @Inject constructor() {

    private var serviceRef: WeakReference<AccessibilityService>? = null

    fun registerService(service: AccessibilityService) {
        serviceRef = WeakReference(service)
    }

    fun getRootNode(): AccessibilityNodeInfo? {
        val service = serviceRef?.get() ?: return null
        return service.rootInActiveWindow
    }

    /**
     * Helper to safely use the root node and handle recycling.
     */
    open fun <T> useRootNode(block: (AccessibilityNodeInfo?) -> T): T {
        val root = getRootNode()
        return try {
            block(root)
        } finally {
            if (root != null && android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                root.recycle()
            }
        }
    }

    /**
     * Searches across all visible windows for a root node. 
     * Useful for overlays like Notification Shade or floating dialogs.
     */
    open fun useAllWindowRoots(block: (List<AccessibilityNodeInfo>) -> Unit) {
        val service = serviceRef?.get() ?: return
        val roots = mutableListOf<AccessibilityNodeInfo>()
        
        // Always include rootInActiveWindow first
        service.rootInActiveWindow?.let { roots.add(it) }
        
        // Then add roots from all other windows if available
        service.windows.forEach { window ->
            window.root?.let { if (it != service.rootInActiveWindow) roots.add(it) }
        }

        try {
            block(roots)
        } finally {
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                roots.forEach { it.recycle() }
            }
        }
    }

    fun performGlobalAction(action: Int): Boolean {
        return serviceRef?.get()?.performGlobalAction(action) ?: false
    }

    /**
     * Institutional Grade Safe Action Execution.
     * Prevents crashes during rapid UI changes, RemoteExceptions, or SecurityExceptions.
     */
    fun safePerformAction(node: AccessibilityNodeInfo?, action: Int, arguments: Bundle? = null): Boolean {
        if (node == null) return false
        return runCatching {
            node.performAction(action, arguments)
        }.getOrElse { e ->
            Timber.e("Action $action failed on ${node.className}: ${e.message}")
            // Catching everything from RemoteException to IllegalStateException (node recycled)
            false
        }
    }

    fun safeGetFocus(type: Int): AccessibilityNodeInfo? {
        return runCatching {
            serviceRef?.get()?.rootInActiveWindow?.findFocus(type)
        }.getOrNull()
    }

    fun getCurrentPackageName(): String? {
        return serviceRef?.get()?.rootInActiveWindow?.packageName?.toString()
    }
}
