package com.maxai.jarvis.util

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.VisibleForTesting
import com.maxai.jarvis.data.model.CustomStep
import com.maxai.jarvis.data.remote.GeminiRestClient
import com.maxai.jarvis.data.remote.OpenAiCompatibleClient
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
 * Includes deterministic multi-signal OEM selector resilience, Agentic Self-Healing,
 * and PiiMaskingEngine enforcement for zero-latency data privacy.
 */
@Singleton
class NodeTreeParser @Inject constructor(
    private val accessibilityRepository: AccessibilityRepository,
    private val keyManager: GeminiKeyManager,
    private val geminiClient: GeminiRestClient,
    private val openAiClient: OpenAiCompatibleClient
) {

    constructor(
        accessibilityRepository: AccessibilityRepository,
        keyManager: GeminiKeyManager
    ) : this(accessibilityRepository, keyManager, GeminiRestClient.shared, OpenAiCompatibleClient.shared)

    constructor(
        accessibilityRepository: AccessibilityRepository,
        keyManager: GeminiKeyManager,
        geminiClient: GeminiRestClient
    ) : this(accessibilityRepository, keyManager, geminiClient, OpenAiCompatibleClient.shared)

    internal data class NodeBounds(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int
    ) {
        val isEmpty: Boolean get() = left >= right || top >= bottom
        fun centerX(): Int = (left + right) / 2
        fun centerY(): Int = (top + bottom) / 2
        fun contains(x: Int, y: Int, tolerancePx: Int = 0): Boolean {
            if (isEmpty) return false
            return x >= (left - tolerancePx) &&
                x < (right + tolerancePx) &&
                y >= (top - tolerancePx) &&
                y < (bottom + tolerancePx)
        }
    }

    @VisibleForTesting
    internal var obtainNodeOverride: ((AccessibilityNodeInfo) -> AccessibilityNodeInfo)? = null

    @VisibleForTesting
    internal var recycleNodeOverride: ((AccessibilityNodeInfo) -> Unit)? = null

    @VisibleForTesting
    internal var boundsReaderOverride: ((AccessibilityNodeInfo) -> NodeBounds?)? = null

    internal data class SelectorCandidate(
        val node: AccessibilityNodeInfo,
        val tier: Int,
        val exactMatch: Boolean,
        val actionable: Boolean,
        val classMatched: Boolean,
        val distanceSq: Long
    )

    internal companion object {
        private const val TIER_EXACT_ID = 0
        private const val TIER_SUFFIX_ID = 1
        private const val TIER_TEXT = 2
        private const val TIER_CONTENT_DESC = 3
        private const val TIER_BOUNDS_ROLE = 4
        private const val MAX_ANCESTOR_HOPS = 3
        private const val BOUNDS_TOLERANCE_PX = 48
        private const val MAX_AI_SUGGESTION_CHARS = 50
        private const val AI_REPAIR_TIMEOUT_MS = 8_000L
        private const val REFERENCE_WIDTH_PX = 1080
        private const val REFERENCE_HEIGHT_PX = 2400

        private val WHITESPACE_REGEX = Regex("\\s+")
        private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}\\s]")

        internal fun normalizeSelectorText(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            val cleaned = NON_ALNUM_REGEX.replace(raw.lowercase(), " ")
            return WHITESPACE_REGEX.replace(cleaned, " ").trim()
        }

        internal fun extractResourceIdSuffix(resourceId: String?): String {
            val trimmed = resourceId?.trim()?.lowercase().orEmpty()
            if (trimmed.isEmpty()) return ""
            val idx = trimmed.indexOf(":id/")
            return if (idx >= 0) trimmed.substring(idx) else ":id/$trimmed"
        }

        internal fun extractSimpleClassName(className: String?): String {
            val trimmed = className?.trim()?.lowercase().orEmpty()
            return trimmed.substringAfterLast('.')
        }

        internal fun selectBestCandidate(candidates: List<SelectorCandidate>): AccessibilityNodeInfo? {
            return candidates.minWithOrNull(
                compareBy<SelectorCandidate>(
                    { it.tier },
                    { !it.exactMatch },
                    { !it.actionable },
                    { !it.classMatched },
                    { it.distanceSq }
                )
            )?.node
        }
    }

    fun obtainAccessibilityNodeInfo(node: AccessibilityNodeInfo): AccessibilityNodeInfo {
        obtainNodeOverride?.let { return it(node) }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AccessibilityNodeInfo(node)
        } else {
            @Suppress("DEPRECATION")
            AccessibilityNodeInfo.obtain(node)
        }
    }

    fun recycleAccessibilityNodeInfo(node: AccessibilityNodeInfo) {
        recycleNodeOverride?.let {
            it(node)
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                @Suppress("DEPRECATION")
                node.recycle()
            }
        }
    }

    private fun readNodeBounds(node: AccessibilityNodeInfo): NodeBounds? {
        boundsReaderOverride?.let { return it(node) }
        return runCatching {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            NodeBounds(rect.left, rect.top, rect.right, rect.bottom).takeUnless { it.isEmpty }
        }.getOrNull()
    }

    /**
     * Looks up an AccessibilityNodeInfo matching [step] using deterministic fallback signals:
     * 1. Exact viewIdResourceName
     * 2. OEM/variant-resilient `:id/<suffix>` resource-id fallback
     * 3. Normalized text match scored by clickability, className, exactness, and coordinate proximity
     * 4. Normalized contentDescription match scored symmetrically
     * 5. Interactive screen-bounds & role proximity fallback when coordinates exist
     * Enforces No-Go Zone halt for financial applications.
     */
    fun findNodeByStep(step: CustomStep, servicePackageName: String): AccessibilityNodeInfo? {
        val candidates = mutableListOf<SelectorCandidate>()
        var chosen: AccessibilityNodeInfo? = null

        accessibilityRepository.useAllWindowRoots { roots ->
            for (root in roots) {
                val pkgName = runCatching { root.packageName?.toString() }.getOrNull().orEmpty()
                if (pkgName == servicePackageName) continue
                if (PiiMaskingEngine.isSensitivePackage(pkgName)) {
                    Timber.w("NodeTreeParser: Financial app detected ($pkgName). Halting search for privacy.")
                    candidates.forEach { recycleAccessibilityNodeInfo(it.node) }
                    candidates.clear()
                    return@useAllWindowRoots
                }
                collectStepCandidatesFromRoot(root, step, candidates)
            }
            chosen = selectBestCandidate(candidates)?.let { obtainAccessibilityNodeInfo(it) }
            candidates.forEach { recycleAccessibilityNodeInfo(it.node) }
            candidates.clear()
        }

        return chosen
    }

    private fun collectStepCandidatesFromRoot(
        root: AccessibilityNodeInfo,
        step: CustomStep,
        candidates: MutableList<SelectorCandidate>
    ) {
        val targetId = step.resourceId?.trim().orEmpty()
        if (targetId.isNotEmpty()) {
            val exactNodes = runCatching { root.findAccessibilityNodeInfosByViewId(targetId) }.getOrNull().orEmpty()
            for (node in exactNodes) {
                if (isNodePasswordProtected(node)) continue
                candidates.add(buildCandidate(node, TIER_EXACT_ID, exact = true, step = step))
            }
            if (candidates.any { it.tier == TIER_EXACT_ID }) return

            val suffix = extractResourceIdSuffix(targetId)
            if (suffix.isNotEmpty()) {
                findNodesMatchingPredicate(root, { node ->
                    !isNodePasswordProtected(node) &&
                        runCatching { node.viewIdResourceName?.lowercase()?.endsWith(suffix) }.getOrDefault(false) == true
                }, candidates, TIER_SUFFIX_ID, step)
            }
            if (candidates.any { it.tier == TIER_SUFFIX_ID }) return
        }

        val targetTextNorm = normalizeSelectorText(step.text)
        if (targetTextNorm.isNotEmpty()) {
            collectNormalizedTextCandidates(root, targetTextNorm, step, candidates)
            if (candidates.any { it.tier == TIER_TEXT }) return
        }

        val targetDescNorm = normalizeSelectorText(step.contentDescription)
        if (targetDescNorm.isNotEmpty()) {
            collectNormalizedDescCandidates(root, targetDescNorm, step, candidates)
            if (candidates.any { it.tier == TIER_CONTENT_DESC }) return
        }

        if (step.x > 0 && step.y > 0) {
            findBoundsFallbackCandidates(root, step, candidates)
        }
    }

    private fun collectNormalizedTextCandidates(
        node: AccessibilityNodeInfo?,
        targetNorm: String,
        step: CustomStep,
        out: MutableList<SelectorCandidate>
    ) {
        if (node == null || isNodePasswordProtected(node)) return
        val rawTxt = runCatching { PiiMaskingEngine.sanitizeNodeText(node) }.getOrDefault("")
        val normTxt = normalizeSelectorText(rawTxt)
        if (normTxt.isNotEmpty() && normTxt.contains(targetNorm)) {
            out.add(buildCandidate(node, TIER_TEXT, exact = normTxt == targetNorm, step = step))
        }
        visitChildren(node) { child -> collectNormalizedTextCandidates(child, targetNorm, step, out) }
    }

    private fun collectNormalizedDescCandidates(
        node: AccessibilityNodeInfo?,
        targetNorm: String,
        step: CustomStep,
        out: MutableList<SelectorCandidate>
    ) {
        if (node == null || isNodePasswordProtected(node)) return
        val rawDesc = runCatching { PiiMaskingEngine.sanitize(node.contentDescription?.toString()) }.getOrDefault("")
        val normDesc = normalizeSelectorText(rawDesc)
        if (normDesc.isNotEmpty() && normDesc.contains(targetNorm)) {
            out.add(buildCandidate(node, TIER_CONTENT_DESC, exact = normDesc == targetNorm, step = step))
        }
        visitChildren(node) { child -> collectNormalizedDescCandidates(child, targetNorm, step, out) }
    }

    private fun findNodesMatchingPredicate(
        node: AccessibilityNodeInfo?,
        predicate: (AccessibilityNodeInfo) -> Boolean,
        out: MutableList<SelectorCandidate>,
        tier: Int,
        step: CustomStep
    ) {
        if (node == null) return
        if (predicate(node)) {
            out.add(buildCandidate(node, tier, exact = true, step = step))
        }
        visitChildren(node) { child -> findNodesMatchingPredicate(child, predicate, out, tier, step) }
    }

    private fun findBoundsFallbackCandidates(
        node: AccessibilityNodeInfo?,
        step: CustomStep,
        out: MutableList<SelectorCandidate>
    ) {
        if (node == null || isNodePasswordProtected(node)) return
        if (isActionableNode(node)) {
            val bounds = readNodeBounds(node)
            if (bounds != null && bounds.contains(step.x, step.y, BOUNDS_TOLERANCE_PX)) {
                val exactContains = bounds.contains(step.x, step.y)
                out.add(buildCandidate(node, TIER_BOUNDS_ROLE, exact = exactContains, step = step))
            }
        }
        visitChildren(node) { child -> findBoundsFallbackCandidates(child, step, out) }
    }

    private fun buildCandidate(
        node: AccessibilityNodeInfo,
        tier: Int,
        exact: Boolean,
        step: CustomStep
    ): SelectorCandidate {
        val actionable = isActionableNode(node) || hasClickableAncestor(node)
        val stepClass = extractSimpleClassName(step.className)
        val nodeClass = extractSimpleClassName(runCatching { node.className?.toString() }.getOrNull())
        val classMatched = stepClass.isNotEmpty() && stepClass == nodeClass
        val distSq = computeDistanceSq(node, step.x, step.y)
        return SelectorCandidate(
            node = obtainAccessibilityNodeInfo(node),
            tier = tier,
            exactMatch = exact,
            actionable = actionable,
            classMatched = classMatched,
            distanceSq = distSq
        )
    }

    private fun computeDistanceSq(node: AccessibilityNodeInfo, targetX: Int, targetY: Int): Long {
        if (targetX <= 0 && targetY <= 0) return 0L
        val bounds = readNodeBounds(node) ?: return Long.MAX_VALUE / 2
        val dx = bounds.centerX().toLong() - targetX.toLong()
        val dy = bounds.centerY().toLong() - targetY.toLong()
        return dx * dx + dy * dy
    }

    private fun isNodePasswordProtected(node: AccessibilityNodeInfo): Boolean {
        return runCatching { node.isPassword }.getOrDefault(false)
    }

    private fun isActionableNode(node: AccessibilityNodeInfo): Boolean {
        return runCatching { node.isClickable || node.isLongClickable || node.isEditable }.getOrDefault(false)
    }

    private fun hasClickableAncestor(node: AccessibilityNodeInfo): Boolean {
        var hops = 0
        var curr = runCatching { node.parent }.getOrNull()
        while (curr != null && hops < MAX_ANCESTOR_HOPS) {
            val next = runCatching { curr.parent }.getOrNull()
            val clickable = runCatching { curr.isClickable || curr.isLongClickable }.getOrDefault(false)
            recycleAccessibilityNodeInfo(curr)
            if (clickable) {
                if (next != null) recycleAccessibilityNodeInfo(next)
                return true
            }
            curr = next
            hops++
        }
        if (curr != null) recycleAccessibilityNodeInfo(curr)
        return false
    }

    private inline fun visitChildren(node: AccessibilityNodeInfo, visitor: (AccessibilityNodeInfo) -> Unit) {
        val count = runCatching { node.childCount }.getOrDefault(0)
        for (i in 0 until count) {
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            try {
                visitor(child)
            } finally {
                recycleAccessibilityNodeInfo(child)
            }
        }
    }

    fun findNodesByTextRecursive(node: AccessibilityNodeInfo?, target: String, result: MutableList<AccessibilityNodeInfo>) {
        if (node == null || isNodePasswordProtected(node)) return
        val txt = runCatching { PiiMaskingEngine.sanitizeNodeText(node) }.getOrDefault("")
        val normTarget = normalizeSelectorText(target)
        if (normTarget.isNotEmpty() && normalizeSelectorText(txt).contains(normTarget)) {
            result.add(obtainAccessibilityNodeInfo(node))
        }
        visitChildren(node) { child -> findNodesByTextRecursive(child, target, result) }
    }

    fun findNodesByContentDescriptionRecursive(node: AccessibilityNodeInfo?, target: String, result: MutableList<AccessibilityNodeInfo>) {
        if (node == null || isNodePasswordProtected(node)) return
        val desc = runCatching { PiiMaskingEngine.sanitize(node.contentDescription?.toString()) }.getOrDefault("")
        val normTarget = normalizeSelectorText(target)
        if (normTarget.isNotEmpty() && normalizeSelectorText(desc).contains(normTarget)) {
            result.add(obtainAccessibilityNodeInfo(node))
        }
        visitChildren(node) { child -> findNodesByContentDescriptionRecursive(child, target, result) }
    }

    fun findInteractiveNodesRecursive(node: AccessibilityNodeInfo?, result: MutableList<AccessibilityNodeInfo>) {
        if (node == null || isNodePasswordProtected(node)) return
        if (isActionableNode(node)) {
            result.add(obtainAccessibilityNodeInfo(node))
        }
        visitChildren(node) { child -> findInteractiveNodesRecursive(child, result) }
    }

    /**
     * Agentic Self-Healing Mechanism:
     * If an app updates or an element's resourceId/text changes, this function re-reads the active screen,
     * runs multi-signal selector recovery, performs fuzzy synonym matching, inspects interactive subtrees,
     * and optionally queries Cloud AI (Gemini) without crashing.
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

        val primaryStep = CustomStep(
            packageName = null,
            className = null,
            resourceId = queryId.ifEmpty { null },
            text = queryText.ifEmpty { null },
            contentDescription = queryDesc.ifEmpty { null },
            x = 0,
            y = 0,
            actionType = "CLICK"
        )
        val directMatch = findNodeByStep(primaryStep, servicePackageName)
        if (directMatch != null) return directMatch

        Timber.w("NodeTreeParser: Target '$queryText' not found via multi-signal match. Initiating Agentic Self-Healing...")
        onStatusUpdate(MaxAiStatus.Executing("Self-healing: Re-scanning UI layout..."))

        val synonymMatch = findSynonymOrSubstringMatch(queryText, queryDesc, servicePackageName)
        if (synonymMatch != null) return synonymMatch

        return performCloudAiRepair(queryText, servicePackageName)
    }

    private fun findSynonymOrSubstringMatch(
        queryText: String,
        queryDesc: String,
        servicePackageName: String
    ): AccessibilityNodeInfo? {
        val synonyms = VisionEngine.findFuzzySynonyms(queryText)
        val normQueryText = normalizeSelectorText(queryText)
        val normQueryDesc = normalizeSelectorText(queryDesc)
        var healedNode: AccessibilityNodeInfo? = null

        accessibilityRepository.useAllWindowRoots { roots ->
            for (root in roots) {
                val pkgName = runCatching { root.packageName?.toString() }.getOrNull().orEmpty()
                if (pkgName == servicePackageName) continue
                if (PiiMaskingEngine.isSensitivePackage(pkgName)) {
                    Timber.w("NodeTreeParser Self-Healing: Financial app detected ($pkgName). Halting search.")
                    return@useAllWindowRoots
                }

                healedNode = scanRootForSynonyms(root, synonyms)
                if (healedNode != null) return@useAllWindowRoots

                healedNode = scanRootInteractiveSubstring(root, normQueryText, normQueryDesc)
                if (healedNode != null) return@useAllWindowRoots
            }
        }
        return healedNode
    }

    private fun scanRootForSynonyms(
        root: AccessibilityNodeInfo,
        synonyms: List<String>
    ): AccessibilityNodeInfo? {
        for (syn in synonyms) {
            if (syn.isBlank()) continue
            val textMatches = mutableListOf<AccessibilityNodeInfo>()
            findNodesByTextRecursive(root, syn, textMatches)
            if (textMatches.isNotEmpty()) {
                val best = textMatches.find { isActionableNode(it) || hasClickableAncestor(it) } ?: textMatches[0]
                val chosen = obtainAccessibilityNodeInfo(best)
                textMatches.forEach { recycleAccessibilityNodeInfo(it) }
                return chosen
            }

            val descMatches = mutableListOf<AccessibilityNodeInfo>()
            findNodesByContentDescriptionRecursive(root, syn, descMatches)
            if (descMatches.isNotEmpty()) {
                val best = descMatches.find { isActionableNode(it) || hasClickableAncestor(it) } ?: descMatches[0]
                val chosen = obtainAccessibilityNodeInfo(best)
                descMatches.forEach { recycleAccessibilityNodeInfo(it) }
                return chosen
            }
        }
        return null
    }

    private fun scanRootInteractiveSubstring(
        root: AccessibilityNodeInfo,
        normQueryText: String,
        normQueryDesc: String
    ): AccessibilityNodeInfo? {
        val interactive = mutableListOf<AccessibilityNodeInfo>()
        findInteractiveNodesRecursive(root, interactive)
        var chosen: AccessibilityNodeInfo? = null
        for (node in interactive) {
            val txt = normalizeSelectorText(runCatching { PiiMaskingEngine.sanitizeNodeText(node) }.getOrDefault(""))
            val desc = normalizeSelectorText(runCatching { PiiMaskingEngine.sanitize(node.contentDescription?.toString()) }.getOrDefault(""))
            val textHit = normQueryText.isNotEmpty() && (txt.contains(normQueryText) || desc.contains(normQueryText))
            val descHit = normQueryDesc.isNotEmpty() && (txt.contains(normQueryDesc) || desc.contains(normQueryDesc))
            if (textHit || descHit) {
                chosen = obtainAccessibilityNodeInfo(node)
                break
            }
        }
        interactive.forEach { recycleAccessibilityNodeInfo(it) }
        return chosen
    }

    private suspend fun performCloudAiRepair(
        queryText: String,
        servicePackageName: String
    ): AccessibilityNodeInfo? {
        val geminiKeys = runCatching { keyManager.getAllApiKeys() }.getOrDefault(emptyList())
        val fallbackCfg = runCatching { keyManager.getFallbackProviderConfig() }.getOrNull()
            ?.takeIf { !keyManager.isFallbackCoolingDown(it) }
        if ((geminiKeys.isEmpty() && fallbackCfg == null) || queryText.isEmpty()) return null

        var screenDesc = ""
        accessibilityRepository.useRootNode { root ->
            screenDesc = VisionEngine.buildScreenDescription(root, REFERENCE_WIDTH_PX, REFERENCE_HEIGHT_PX)
        }
        if (screenDesc == PiiMaskingEngine.FINANCIAL_HALT_SIGNAL || screenDesc.isBlank() || screenDesc.contains("empty")) {
            return null
        }

        val prompt = """
            Target UI element '$queryText' was not found on screen due to layout/app update.
            ACTIVE SCREEN:
            $screenDesc
            
            Identify which button text or content description on screen corresponds to target action.
            Respond ONLY with the exact label (or 'NONE').
        """.trimIndent()

        val suggestedLabel = withContext(Dispatchers.IO) {
            withTimeoutOrNull(AI_REPAIR_TIMEOUT_MS) {
                var text: String? = null
                if (geminiKeys.isNotEmpty()) {
                    text = try {
                        geminiClient.generateContentResilient(
                            apiKeys = geminiKeys,
                            prompt = prompt,
                            keyManager = keyManager,
                            allowInlineQuotaWait = false,
                            hasExternalFallback = (fallbackCfg != null),
                            totalDeadlineMs = if (fallbackCfg != null) 4_500L else AI_REPAIR_TIMEOUT_MS
                        ).text.trim()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.w("NodeTreeParser Self-Healing: Gemini repair failed: ${PiiMaskingEngine.sanitizeDiagnostics(e.message)}")
                        null
                    }
                }
                if (text.isNullOrBlank() && fallbackCfg != null) {
                    text = try {
                        openAiClient.generateChatCompletion(
                            config = fallbackCfg,
                            systemInstruction = "Respond ONLY with the exact UI label or NONE.",
                            userPrompt = prompt,
                            keyManager = keyManager
                        ).text.trim()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.w("NodeTreeParser Self-Healing: Secondary repair failed: ${PiiMaskingEngine.sanitizeDiagnostics(e.message)}")
                        null
                    }
                }
                text
            }
        }
        if (suggestedLabel.isNullOrBlank() || suggestedLabel.contains("NONE") || suggestedLabel.length >= MAX_AI_SUGGESTION_CHARS) {
            return null
        }

        var repairedNode: AccessibilityNodeInfo? = null
        accessibilityRepository.useAllWindowRoots { roots ->
            for (root in roots) {
                val pkg = runCatching { root.packageName?.toString() }.getOrNull()
                if (pkg == servicePackageName || PiiMaskingEngine.isSensitivePackage(pkg)) continue
                val nodes = mutableListOf<AccessibilityNodeInfo>()
                findNodesByTextRecursive(root, suggestedLabel.lowercase(), nodes)
                if (nodes.isNotEmpty()) {
                    val best = nodes.find { isActionableNode(it) || hasClickableAncestor(it) } ?: nodes[0]
                    repairedNode = obtainAccessibilityNodeInfo(best)
                    nodes.forEach { recycleAccessibilityNodeInfo(it) }
                    return@useAllWindowRoots
                }
            }
        }
        return repairedNode
    }
}
