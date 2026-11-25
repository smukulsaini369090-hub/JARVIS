package com.maxai.jarvis.util

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityNodeInfo
import com.maxai.jarvis.data.repository.AccessibilityRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Action Engine: Handles all low-level gesture dispatches (Clicks, Swipes, Scrolls, Node Taps)
 * independently without mixing business or service logic.
 */
@Singleton
class GestureExecutor @Inject constructor(
    private val accessibilityRepository: AccessibilityRepository
) {
    private var serviceRef: AccessibilityService? = null

    fun attachService(service: AccessibilityService) {
        this.serviceRef = service
    }

    fun detachService() {
        this.serviceRef = null
    }

    /**
     * Performs a programmatic coordinate click gesture at (x, y).
     */
    fun clickAt(x: Int, y: Int): Boolean {
        if (x <= 0 || y <= 0) return false
        val service = serviceRef ?: return false
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val gestureBuilder = GestureDescription.Builder().apply {
            addStroke(GestureDescription.StrokeDescription(path, 0, AutomationConstants.GESTURE_STROKE_MS))
        }
        return service.dispatchGesture(gestureBuilder.build(), null, null)
    }

    /**
     * Recursively attempts click on the node or its parent.
     */
    fun attemptClickOnNodeOrParent(node: AccessibilityNodeInfo?): Boolean {
        var curr = node
        while (curr != null) {
            if (curr.isClickable && accessibilityRepository.safePerformAction(curr, AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            curr = curr.parent
        }
        return false
    }

    /**
     * Performs directional swipe gestures.
     */
    fun performSwipe(direction: String, screenWidth: Int, screenHeight: Int): Boolean {
        val service = serviceRef ?: return false
        val path = Path()
        val startX = screenWidth / 2f
        val startY = screenHeight / 2f

        when (direction.lowercase()) {
            "up" -> {
                path.moveTo(startX, startY + 400)
                path.lineTo(startX, startY - 400)
            }
            "down" -> {
                path.moveTo(startX, startY - 400)
                path.lineTo(startX, startY + 400)
            }
            "left" -> {
                path.moveTo(startX + 300, startY)
                path.lineTo(startX - 300, startY)
            }
            "right" -> {
                path.moveTo(startX - 300, startY)
                path.lineTo(startX + 300, startY)
            }
            else -> return false
        }

        val gestureBuilder = GestureDescription.Builder().apply {
            addStroke(GestureDescription.StrokeDescription(path, 0, 300))
        }
        return service.dispatchGesture(gestureBuilder.build(), null, null)
    }

    /**
     * Dispatches global accessibility actions (Home, Back, Recents, Notifications).
     */
    fun performGlobalAction(action: Int): Boolean {
        return accessibilityRepository.performGlobalAction(action)
    }
}
