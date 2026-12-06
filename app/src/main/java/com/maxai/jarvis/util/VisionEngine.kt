package com.maxai.jarvis.util

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import timber.log.Timber

object VisionEngine {

    enum class ScanBucket {
        MANUAL,
        PROACTIVE
    }

    @Volatile
    private var lastManualScanTime = 0L

    @Volatile
    private var lastProactiveScanTime = 0L

    private const val SCAN_THROTTLE_MS = 2000L

    /**
     * Builds a semantic description of the current screen by traversing the accessibility tree.
     * Integrates [PiiMaskingEngine] for zero-latency data privacy and financial app halt protection.
     */
    fun buildScreenDescription(
        root: AccessibilityNodeInfo?,
        screenWidth: Int,
        screenHeight: Int,
        bucket: ScanBucket = ScanBucket.MANUAL
    ): String {
        if (root == null) return "Screen is empty or not accessible."

        val pkgName = root.packageName?.toString().orEmpty()
        if (PiiMaskingEngine.isSensitivePackage(pkgName)) {
            Timber.w("VisionEngine: Financial application detected ($pkgName). Halting parsing for privacy.")
            return PiiMaskingEngine.FINANCIAL_HALT_SIGNAL
        }

        val currentTime = System.currentTimeMillis()
        val lastScan = if (bucket == ScanBucket.MANUAL) lastManualScanTime else lastProactiveScanTime
        if (currentTime - lastScan < SCAN_THROTTLE_MS) {
            return "Scan throttled. Please wait a moment."
        }
        if (bucket == ScanBucket.MANUAL) {
            lastManualScanTime = currentTime
        } else {
            lastProactiveScanTime = currentTime
        }

        val interactiveElements = mutableListOf<UIElement>()
        traverseAndCollect(root, interactiveElements)

        if (interactiveElements.isEmpty()) return "I see a screen, but no interactive elements were found."

        val description = StringBuilder("CONTEXT: The user is currently in '$pkgName'.\n")
        description.append("I see the following on the screen:\n")
        
        // Group by vertical zones
        val topZone = screenHeight * 0.25
        val bottomZone = screenHeight * 0.75

        interactiveElements.sortBy { it.bounds.top }

        interactiveElements.forEach { element ->
            val position = when {
                element.bounds.centerY() < topZone -> "at the top"
                element.bounds.centerY() > bottomZone -> "at the bottom"
                else -> "in the middle"
            }
            
            val horizontalPos = when {
                element.bounds.centerX() < screenWidth * 0.33 -> "left"
                element.bounds.centerX() > screenWidth * 0.66 -> "right"
                else -> "center"
            }

            val type = when {
                element.isPassword -> "password field"
                element.isEditable -> "input"
                element.isClickable -> "button/link"
                else -> "text"
            }

            val label = if (element.isPassword) "[REDACTED_PASSWORD]" else PiiMaskingEngine.sanitize(element.text ?: element.contentDescription ?: "unlabeled")
            description.append("[$horizontalPos $type $position]: '$label'\n")
        }

        return description.toString()
    }

    private fun traverseAndCollect(node: AccessibilityNodeInfo?, elements: MutableList<UIElement>) {
        if (node == null) return

        if (isImportantElement(node)) {
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            if (!bounds.isEmpty) {
                val sanitizedText = if (node.isPassword) "[REDACTED_PASSWORD]" else PiiMaskingEngine.sanitizeNodeText(node)
                elements.add(
                    UIElement(
                        text = sanitizedText,
                        contentDescription = PiiMaskingEngine.sanitize(node.contentDescription?.toString()),
                        bounds = bounds,
                        isClickable = node.isClickable,
                        isEditable = node.isEditable,
                        isPassword = node.isPassword
                    )
                )
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            traverseAndCollect(child, elements)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                child.recycle()
            }
        }
    }

    private fun isImportantElement(node: AccessibilityNodeInfo): Boolean {
        return node.isClickable || node.isEditable || !node.text.isNullOrBlank() || !node.contentDescription.isNullOrBlank()
    }

    /**
     * Maps common UI target intent terms to potential fuzzy synonyms across Android apps.
     */
    fun findFuzzySynonyms(target: String): List<String> {
        val lower = target.lowercase().trim()
        val synonyms = mutableListOf(lower)
        when {
            lower.contains("send") || lower.contains("bhejo") -> synonyms.addAll(listOf("submit", "share", "post", "forward", "send message", "paper plane", "bhejein"))
            lower.contains("search") || lower.contains("dhundo") -> synonyms.addAll(listOf("find", "query", "magnifier", "search bar", "go", "kholo"))
            lower.contains("cart") || lower.contains("buy") -> synonyms.addAll(listOf("bag", "basket", "checkout", "add to cart", "buy now"))
            lower.contains("profile") || lower.contains("account") -> synonyms.addAll(listOf("me", "user", "my account", "avatar"))
            lower.contains("settings") -> synonyms.addAll(listOf("options", "preferences", "gear", "config"))
            lower.contains("like") -> synonyms.addAll(listOf("heart", "thumbs up", "favorite"))
            lower.contains("comment") -> synonyms.addAll(listOf("reply", "add comment", "type a message"))
            lower.contains("play") -> synonyms.addAll(listOf("resume", "start", "video", "baja"))
        }
        return synonyms.distinct()
    }

    data class UIElement(
        val text: String?,
        val contentDescription: String?,
        val bounds: Rect,
        val isClickable: Boolean,
        val isEditable: Boolean,
        val isPassword: Boolean = false
    )
}
