package com.maxai.jarvis.util

import android.content.Context
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.maxai.jarvis.data.repository.AccessibilityRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Smart Auto-Scroll Engine:
 * Infinitely scrolls short-form video feeds (Reels, Shorts).
 * Halts safely upon user intervention (touch/scroll) or foreground app changes.
 */
@Singleton
class AutoScrollEngine @Inject constructor(
    private val accessibilityRepository: AccessibilityRepository,
    private val gestureExecutor: GestureExecutor,
    @ApplicationContext private val context: Context
) {
    private var scrollJob: Job? = null
    private val engineScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var activePackageName: String? = null
    private var lastAutoScrollTime = 0L

    fun startScrolling(intervalMs: Long = 12000L) {
        if (scrollJob?.isActive == true) return
        
        activePackageName = accessibilityRepository.getCurrentPackageName()
        Timber.d("AutoScrollEngine: Started continuous scrolling for $activePackageName")

        scrollJob = engineScope.launch {
            while (isActive) {
                // Pre-flight check: App switch
                val currentPkg = accessibilityRepository.getCurrentPackageName()
                if (currentPkg != null && currentPkg != activePackageName) {
                    Timber.i("AutoScrollEngine: App changed from $activePackageName to $currentPkg. Aborting loop.")
                    stopScrolling()
                    break
                }

                // Smart Detection & Interval Wait
                var sleptMs = 0L
                var swipedEarly = false
                while (sleptMs < intervalMs && isActive) {
                    delay(1000)
                    sleptMs += 1000
                    
                    if (isVideoFinishedEarly()) {
                        Timber.d("AutoScrollEngine: Smart detection triggered video end. Swiping early.")
                        swipeUp()
                        swipedEarly = true
                        break
                    }
                }

                // If no smart detection, fallback to interval swipe
                if (!swipedEarly && isActive) {
                    Timber.d("AutoScrollEngine: Time interval reached. Swiping.")
                    swipeUp()
                }
            }
        }
    }

    fun stopScrolling() {
        if (scrollJob?.isActive == true) {
            Timber.i("AutoScrollEngine: Scrolling sequence stopped.")
        }
        scrollJob?.cancel()
        scrollJob = null
        activePackageName = null
    }

    fun isScrolling(): Boolean = scrollJob?.isActive == true

    /**
     * Call this from MaxAiAccessibilityService.onAccessibilityEvent to detect user interventions.
     */
    fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!isScrolling()) return

        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val newPackage = event.packageName?.toString()
                if (newPackage != null && newPackage != activePackageName) {
                    Timber.d("AutoScrollEngine: Intercepted App Change -> $newPackage. Stopping.")
                    stopScrolling()
                }
            }
            AccessibilityEvent.TYPE_VIEW_SCROLLED,
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                // Ensure we don't cancel ourselves. Give a 500ms grace period after an auto-swipe.
                val timeSinceAutoSwipe = System.currentTimeMillis() - lastAutoScrollTime
                if (timeSinceAutoSwipe > 1000L) {
                    Timber.d("AutoScrollEngine: Intercepted manual user touch/scroll. Halting automation.")
                    stopScrolling()
                }
            }
            else -> Unit
        }
    }

    private fun swipeUp() {
        val metrics = context.resources.displayMetrics
        lastAutoScrollTime = System.currentTimeMillis()
        gestureExecutor.performSwipe("up", metrics.widthPixels, metrics.heightPixels)
    }

    private suspend fun isVideoFinishedEarly(): Boolean = withContext(Dispatchers.IO) {
        var finished = false
        accessibilityRepository.useRootNode { root ->
            if (root == null) return@useRootNode
            
            // Indicators of a finished short video
            val keywords = listOf("replay", "play again", "loop")
            val nodes = mutableListOf<AccessibilityNodeInfo>()
            
            findNodesByTextRecursive(root, keywords, nodes)
            findNodesByContentDescriptionRecursive(root, keywords, nodes)
            
            if (nodes.isNotEmpty()) {
                finished = true
            }
        }
        return@withContext finished
    }

    private fun findNodesByTextRecursive(node: AccessibilityNodeInfo?, keywords: List<String>, result: MutableList<AccessibilityNodeInfo>) {
        if (node == null) return
        val text = node.text?.toString()?.lowercase() ?: ""
        if (keywords.any { text.contains(it) }) result.add(node)
        for (i in 0 until node.childCount) {
            findNodesByTextRecursive(node.getChild(i), keywords, result)
        }
    }

    private fun findNodesByContentDescriptionRecursive(node: AccessibilityNodeInfo?, keywords: List<String>, result: MutableList<AccessibilityNodeInfo>) {
        if (node == null) return
        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        if (keywords.any { desc.contains(it) }) result.add(node)
        for (i in 0 until node.childCount) {
            findNodesByContentDescriptionRecursive(node.getChild(i), keywords, result)
        }
    }
}
