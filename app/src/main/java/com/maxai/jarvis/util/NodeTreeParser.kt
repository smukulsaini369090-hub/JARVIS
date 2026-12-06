package com.maxai.jarvis.util

import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import com.google.ai.client.generativeai.GenerativeModel
import com.maxai.jarvis.data.model.CustomStep
import com.maxai.jarvis.data.repository.AccessibilityRepository
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.overlay.MaxAiStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * UI Parser: Dedicated strictly to reading, traversing, and mapping UI elements / node trees.
 * Includes Agentic Self-Healing capabilities and PiiMaskingEngine for zero-latency data privacy.
 */
@Singleton
class NodeTreeParser @Inject constructor(
    private val accessibilityRepository: AccessibilityRepository,
    private val keyManager: GeminiKeyManager
) {

    fun obtainAccessibilityNodeInfo(node: AccessibilityNodeInfo): AccessibilityNodeInfo {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AccessibilityNodeInfo(node)
        } else {
            @Suppress("DEPRECATION")
            AccessibilityNodeInfo.obtain(node)
        }
    }

    fun recycleAccessibilityNodeInfo(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            @Suppress("DEPRECATION")
            node.recycle()
        }
    }

    /**
     * Looks up an AccessibilityNodeInfo matching the specified step parameters.
     * Enforces No-Go Zone halt for financial applications.
     */
    fun findNodeByStep(step: CustomStep, servicePackageName: String): AccessibilityNodeInfo? {
        var foundNode: AccessibilityNodeInfo? = null

        accessibilityRepository.useAllWindowRoots { roots ->
            for (root in roots) {
                val pkgName = root.packageName?.toString().orEmpty()
                if (pkgName == servicePackageName) continue

                // Check No-Go Zone for financial & banking apps
                if (PiiMaskingEngine.isSensitivePackage(pkgName)) {
                    Timber.w("NodeTreeParser: Financial app detected ($pkgName). Halting search for privacy.")
                    return@useAllWindowRoots
                }

                // 1. Try exact Resource ID
                if (!step.resourceId.isNullOrEmpty()) {
                    val nodes = root.findAccessibilityNodeInfosByViewId(step.resourceId)
                    if (!nodes.isNullOrEmpty()) {
                        foundNode = obtainAccessibilityNodeInfo(nodes[0])
                        return@useAllWindowRoots
                    }
                }

                // 2. Try Text (Case-insensitive)
                if (!step.text.isNullOrEmpty()) {
                    val nodes = mutableListOf<AccessibilityNodeInfo>()
                    findNodesByTextRecursive(root, step.text.lowercase(), nodes)
                    if (nodes.isNotEmpty()) {
                        val best = nodes.find { it.isClickable } ?: nodes[0]
                        foundNode = obtainAccessibilityNodeInfo(best)
                        return@useAllWindowRoots
                    }
                }

                // 3. Try Content Description
                if (!step.contentDescription.isNullOrEmpty()) {
                    val nodes = mutableListOf<AccessibilityNodeInfo>()
                    findNodesByContentDescriptionRecursive(root, step.contentDescription.lowercase(), nodes)
                    if (nodes.isNotEmpty()) {
                        foundNode = obtainAccessibilityNodeInfo(nodes[0])
                        return@useAllWindowRoots
                    }
                }
            }
        }

        return foundNode
    }

    fun findNodesByTextRecursive(node: AccessibilityNodeInfo?, target: String, result: MutableList<AccessibilityNodeInfo>) {
        if (node == null) return
        
        // Zero-Latency PII & Password Sanitization
        val txt = PiiMaskingEngine.sanitizeNodeText(node).lowercase()
        if (txt.contains(target)) {
            result.add(obtainAccessibilityNodeInfo(node))
        }
        for (i in 0 until node.childCount) {
            findNodesByTextRecursive(node.getChild(i), target, result)
        }
    }

    fun findNodesByContentDescriptionRecursive(node: AccessibilityNodeInfo?, target: String, result: MutableList<AccessibilityNodeInfo>) {
        if (node == null) return
        
        // Zero-Latency PII Sanitization
        val desc = PiiMaskingEngine.sanitize(node.contentDescription?.toString()).lowercase()
        if (desc.contains(target)) {
            result.add(obtainAccessibilityNodeInfo(node))
        }
        for (i in 0 until node.childCount) {
            findNodesByContentDescriptionRecursive(node.getChild(i), target, result)
        }
    }

    fun findInteractiveNodesRecursive(node: AccessibilityNodeInfo?, result: MutableList<AccessibilityNodeInfo>) {
        if (node == null) return
        if (node.isClickable || node.isLongClickable) {
            result.add(obtainAccessibilityNodeInfo(node))
        }
        for (i in 0 until node.childCount) {
            findInteractiveNodesRecursive(node.getChild(i), result)
        }
    }

    /**
     * Agentic Self-Healing Mechanism:
     * If an app updates or an element's resourceId/text changes, this function re-reads the active screen,
     * performs fuzzy synonym matching, inspects parent/child nodes, and optionally queries Cloud AI (Gemini)
     * to resolve the modified target element without failing or crashing.
     */
    suspend fun performSelfHealingLookup(
        targetText: String? = null,
        resourceId: String? = null,
        contentDesc: String? = null,
        servicePackageName: String,
        onStatusUpdate: (MaxAiStatus) -> Unit = {}
    ): AccessibilityNodeInfo? {
        val queryText = targetText?.trim()?.lowercase().orEmpty()
        val queryId = resourceId?.trim().orEmpty()
        val queryDesc = contentDesc?.trim()?.lowercase().orEmpty()

        if (queryText.isEmpty() && queryId.isEmpty() && queryDesc.isEmpty()) return null

        // 1. Primary Exact Lookup
        val dummyStep = CustomStep(
            packageName = null, className = null,
            resourceId = queryId.ifEmpty { null },
            text = queryText.ifEmpty { null },
            contentDescription = queryDesc.ifEmpty { null },
            x = 0, y = 0, actionType = "CLICK"
        )
        val exactNode = findNodeByStep(dummyStep, servicePackageName)
        if (exactNode != null) return exactNode

        Timber.w("NodeTreeParser: Target '$queryText' not found via exact match. Initiating Agentic Self-Healing...")
        onStatusUpdate(MaxAiStatus.Executing("Self-healing: Re-scanning UI layout..."))

        // 2. Fuzzy Synonym Search
        val synonyms = VisionEngine.findFuzzySynonyms(queryText)
        var healedNode: AccessibilityNodeInfo? = null

        accessibilityRepository.useAllWindowRoots { roots ->
            for (root in roots) {
                val pkgName = root.packageName?.toString().orEmpty()
                if (pkgName == servicePackageName) continue

                if (PiiMaskingEngine.isSensitivePackage(pkgName)) {
                    Timber.w("NodeTreeParser Self-Healing: Financial app detected ($pkgName). Halting search.")
                    return@useAllWindowRoots
                }

                for (syn in synonyms) {
                    if (syn.isEmpty()) continue
                    val textMatches = mutableListOf<AccessibilityNodeInfo>()
                    findNodesByTextRecursive(root, syn, textMatches)
                    if (textMatches.isNotEmpty()) {
                        val best = textMatches.find { it.isClickable } ?: textMatches[0]
                        healedNode = obtainAccessibilityNodeInfo(best)
                        Timber.i("NodeTreeParser Self-Healing: Found fuzzy synonym node '$syn' for '$queryText'")
                        return@useAllWindowRoots
                    }

                    val descMatches = mutableListOf<AccessibilityNodeInfo>()
                    findNodesByContentDescriptionRecursive(root, syn, descMatches)
                    if (descMatches.isNotEmpty()) {
                        healedNode = obtainAccessibilityNodeInfo(descMatches[0])
                        Timber.i("NodeTreeParser Self-Healing: Found content description synonym '$syn' for '$queryText'")
                        return@useAllWindowRoots
                    }
                }
            }
        }
        if (healedNode != null) return healedNode

        // 3. Subtree & Interactive Parent Walk
        accessibilityRepository.useAllWindowRoots { roots ->
            for (root in roots) {
                val pkgName = root.packageName?.toString().orEmpty()
                if (pkgName == servicePackageName) continue

                if (PiiMaskingEngine.isSensitivePackage(pkgName)) {
                    return@useAllWindowRoots
                }

                val interactive = mutableListOf<AccessibilityNodeInfo>()
                findInteractiveNodesRecursive(root, interactive)
                for (node in interactive) {
                    val txt = PiiMaskingEngine.sanitizeNodeText(node).lowercase()
                    val desc = PiiMaskingEngine.sanitize(node.contentDescription?.toString()).lowercase()
                    if ((queryText.isNotEmpty() && (txt.contains(queryText) || desc.contains(queryText))) ||
                        (queryDesc.isNotEmpty() && (txt.contains(queryDesc) || desc.contains(queryDesc)))
                    ) {
                        healedNode = obtainAccessibilityNodeInfo(node)
                        Timber.i("NodeTreeParser Self-Healing: Found partial substring node '${node.text}' for '$queryText'")
                        return@useAllWindowRoots
                    }
                }
            }
        }
        if (healedNode != null) return healedNode

        // 4. Cloud AI Agentic Repair (Gemini)
        val cloudKey = keyManager.getApiKey()
        if (!cloudKey.isNullOrBlank() && queryText.isNotEmpty()) {
            try {
                var screenDesc = ""
                accessibilityRepository.useRootNode { root ->
                    screenDesc = VisionEngine.buildScreenDescription(root, 1080, 2400)
                }

                if (screenDesc == PiiMaskingEngine.FINANCIAL_HALT_SIGNAL) {
                    Timber.w("NodeTreeParser Self-Healing: Financial application halt signal received. Cancelling Cloud AI repair.")
                    return null
                }

                if (screenDesc.isNotBlank() && !screenDesc.contains("empty")) {
                    val prompt = """
                        Target UI element '$queryText' was not found on screen due to layout/app update.
                        ACTIVE SCREEN:
                        $screenDesc
                        
                        Identify which button text or content description on screen corresponds to target action.
                        Respond ONLY with the exact label (or 'NONE').
                    """.trimIndent()

                    val suggestedLabel = withContext(Dispatchers.IO) {
                        withTimeoutOrNull(8_000L) {
                            var found: String? = null
                            for (modelName in keyManager.getOrderedModelPipeline()) {
                                try {
                                    val model = GenerativeModel(modelName = modelName, apiKey = cloudKey)
                                    val res = model.generateContent(prompt).text?.trim()
                                    if (!res.isNullOrBlank()) {
                                        keyManager.saveWorkingModel(modelName)
                                        found = res
                                        break
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Timber.w("NodeTreeParser Self-Healing: Model '$modelName' failed: ${e.message}")
                                }
                            }
                            found
                        }
                    }

                    if (!suggestedLabel.isNullOrBlank() && !suggestedLabel.contains("NONE") && suggestedLabel.length < 50) {
                        Timber.i("NodeTreeParser Self-Healing: Gemini suggested new label '$suggestedLabel'")
                        accessibilityRepository.useAllWindowRoots { roots ->
                            for (root in roots) {
                                val pkg = root.packageName?.toString()
                                if (pkg == servicePackageName || PiiMaskingEngine.isSensitivePackage(pkg)) continue
                                val nodes = mutableListOf<AccessibilityNodeInfo>()
                                findNodesByTextRecursive(root, suggestedLabel.lowercase(), nodes)
                                if (nodes.isNotEmpty()) {
                                    val best = nodes.find { it.isClickable } ?: nodes[0]
                                    healedNode = obtainAccessibilityNodeInfo(best)
                                    return@useAllWindowRoots
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Timber.w("NodeTreeParser Self-Healing: Cloud AI repair failed: ${e.message}")
            }
        }

        return healedNode
    }
}
