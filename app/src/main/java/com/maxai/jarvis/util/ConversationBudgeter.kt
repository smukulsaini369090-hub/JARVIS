package com.maxai.jarvis.util

/**
 * Result of budgeting a conversation against per-turn, memory, and rolling summary token limits.
 */
data class BudgetedConversation(
    val rollingSummary: String,
    val compactedTurnCount: Int,
    val recentTurns: List<Pair<String, String>>,
    val turnsForRepository: List<Pair<String, String>>,
    val estimatedTotalHistoryTokens: Int
)

/**
 * Deterministic token estimator, per-turn/memory capper, and rolling-summary compactor.
 * Prevents unbounded conversation history and memory strings from exhausting model RPM/TPM quotas.
 */
object ConversationBudgeter {

    const val CHARS_PER_TOKEN = 4
    const val MAX_MEMORY_TOKENS = 400
    const val MAX_TURN_TOKENS = 350
    const val MAX_ROLLING_SUMMARY_TOKENS = 320
    const val MAX_TOTAL_HISTORY_TOKENS = 2200
    const val RECENT_VERBATIM_TURNS = 6
    const val CONCISE_VERBATIM_TURNS = 4
    const val ROLLING_SUMMARY_ROLE = "rolling_summary"

    private const val TRIM_MARKER = "\n...[trimmed]...\n"
    private const val SUMMARY_OMIT_MARKER = "[Older summary compressed]\n"

    fun estimateTokens(text: String?): Int {
        if (text.isNullOrBlank()) return 0
        val trimmed = text.trim()
        return (trimmed.length + CHARS_PER_TOKEN - 1) / CHARS_PER_TOKEN
    }

    /**
     * Caps an arbitrary block of text strictly within [maxTokens] estimated tokens.
     * Preserves head and tail context cleanly without splitting surrogate pairs.
     */
    fun capToTokenBudget(
        rawText: String,
        maxTokens: Int,
        keepHeadAndTail: Boolean = true
    ): String {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || maxTokens <= 0) return ""
        val maxChars = maxTokens * CHARS_PER_TOKEN
        if (trimmed.length <= maxChars) return trimmed

        if (!keepHeadAndTail || maxChars <= TRIM_MARKER.length + 16) {
            return sliceCleanlyEnd(trimmed, maxChars)
        }

        val available = maxChars - TRIM_MARKER.length
        val headChars = (available * 2) / 3
        val tailChars = available - headChars
        val head = sliceCleanlyEnd(trimmed, headChars).trimEnd()
        val tail = sliceCleanlyStart(trimmed, tailChars).trimStart()
        return "$head$TRIM_MARKER$tail"
    }

    /**
     * Caps `MemoryManager.getAllFactsSummary` output strictly within [maxTokens] (default 400 tokens).
     */
    fun capMemorySummary(
        rawMemory: String?,
        maxTokens: Int = MAX_MEMORY_TOKENS
    ): String {
        val trimmed = rawMemory?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals("None", ignoreCase = true)) return "None"
        val maxChars = maxTokens * CHARS_PER_TOKEN
        if (trimmed.length <= maxChars) return trimmed

        val lines = trimmed.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        val out = StringBuilder()
        for (line in lines) {
            val sanitizedLine = if (line.length > 240) sliceCleanlyEnd(line, 237) + "..." else line
            val candidateLen = if (out.isEmpty()) sanitizedLine.length else out.length + 1 + sanitizedLine.length
            if (candidateLen > maxChars) break
            if (out.isNotEmpty()) out.append('\n')
            out.append(sanitizedLine)
        }
        if (out.isEmpty()) {
            return capToTokenBudget(trimmed, maxTokens, keepHeadAndTail = false)
        }
        return out.toString()
    }

    /**
     * Caps an individual conversation turn strictly within [maxTokens] (default 350 tokens).
     */
    fun capTurnContent(
        rawTurn: String,
        maxTokens: Int = MAX_TURN_TOKENS
    ): String = capToTokenBudget(rawTurn, maxTokens, keepHeadAndTail = true)

    /**
     * Folds dropped historical turns into an existing [priorSummary], bounding the output
     * strictly within [maxTokens] (default 320 tokens) by dropping oldest lines when full.
     */
    fun compactTurnsIntoSummary(
        priorSummary: String,
        newlyDroppedTurns: List<Pair<String, String>>,
        maxTokens: Int = MAX_ROLLING_SUMMARY_TOKENS
    ): String {
        val maxChars = maxTokens * CHARS_PER_TOKEN
        val lines = mutableListOf<String>()

        priorSummary.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals(SUMMARY_OMIT_MARKER.trim(), ignoreCase = true) }
            .forEach { lines.add(it) }

        for ((role, content) in newlyDroppedTurns) {
            if (role == ROLLING_SUMMARY_ROLE || content.isBlank()) continue
            val normalized = content.replace(Regex("\\s+"), " ").trim()
            val snippet = if (normalized.length > 140) normalized.take(137).trimEnd() + "..." else normalized
            val tag = if (role.equals("user", ignoreCase = true)) "User" else "Assistant"
            lines.add("- $tag: $snippet")
        }

        if (lines.isEmpty()) return ""

        val selected = mutableListOf<String>()
        var runningChars = 0
        for (line in lines.asReversed()) {
            val lineLen = line.length + if (selected.isEmpty()) 0 else 1
            if (runningChars + lineLen > maxChars) {
                if (selected.isEmpty()) {
                    selected.add(sliceCleanlyEnd(line, maxChars))
                }
                break
            }
            selected.add(line)
            runningChars += lineLen
        }
        val ordered = selected.asReversed()
        val body = ordered.joinToString("\n")
        return if (ordered.size < lines.size && body.length + SUMMARY_OMIT_MARKER.length <= maxChars) {
            "$SUMMARY_OMIT_MARKER$body"
        } else {
            body
        }
    }

    /**
     * Budgets full session history cleanly:
     * - Caps every kept turn at [maxTurnTokens] (`<= 350` tokens)
     * - Preserves the most recent turns verbatim while staying within [recentWindow] and [maxTotalHistoryTokens]
     * - Compacts overflow older turns into a single bounded rolling summary (`<= MAX_ROLLING_SUMMARY_TOKENS`)
     */
    fun budgetConversation(
        allTurns: List<Pair<String, String>>,
        priorSummary: String = "",
        priorCompactedCount: Int = 0,
        concise: Boolean = false,
        maxTurnTokens: Int = MAX_TURN_TOKENS,
        maxTotalHistoryTokens: Int = MAX_TOTAL_HISTORY_TOKENS
    ): BudgetedConversation {
        val sanitizedTurns = allTurns.filter { (role, text) ->
            role != ROLLING_SUMMARY_ROLE && text.isNotBlank()
        }
        if (sanitizedTurns.isEmpty()) {
            val cleanPrior = capToTokenBudget(priorSummary, MAX_ROLLING_SUMMARY_TOKENS, keepHeadAndTail = false)
            val repoTurns = if (cleanPrior.isNotBlank()) listOf(ROLLING_SUMMARY_ROLE to cleanPrior) else emptyList()
            return BudgetedConversation(
                rollingSummary = cleanPrior,
                compactedTurnCount = 0,
                recentTurns = emptyList(),
                turnsForRepository = repoTurns,
                estimatedTotalHistoryTokens = estimateTokens(cleanPrior)
            )
        }

        val targetRecentCount = if (concise) CONCISE_VERBATIM_TURNS else RECENT_VERBATIM_TURNS
        var startIdx = (sanitizedTurns.size - targetRecentCount).coerceAtLeast(0)

        var cappedRecent = sanitizedTurns.subList(startIdx, sanitizedTurns.size).map { (role, text) ->
            role to capTurnContent(text, maxTurnTokens)
        }

        val reservedSummaryTokens = if (startIdx > 0 || priorSummary.isNotBlank()) MAX_ROLLING_SUMMARY_TOKENS else 0
        while (cappedRecent.size > 2) {
            val recentTokens = cappedRecent.sumOf { estimateTokens(it.second) + 4 }
            if (recentTokens + reservedSummaryTokens <= maxTotalHistoryTokens) break
            startIdx++
            cappedRecent = sanitizedTurns.subList(startIdx, sanitizedTurns.size).map { (role, text) ->
                role to capTurnContent(text, maxTurnTokens)
            }
        }

        val safePriorCount = priorCompactedCount.coerceIn(0, startIdx)
        val newlyDropped = if (startIdx > safePriorCount) {
            sanitizedTurns.subList(safePriorCount, startIdx)
        } else {
            emptyList()
        }

        val rollingSummary = when {
            startIdx == 0 && priorSummary.isBlank() -> ""
            newlyDropped.isNotEmpty() -> compactTurnsIntoSummary(priorSummary, newlyDropped)
            else -> capToTokenBudget(priorSummary, MAX_ROLLING_SUMMARY_TOKENS, keepHeadAndTail = false)
        }

        val turnsForRepo = buildList {
            if (rollingSummary.isNotBlank()) {
                add(ROLLING_SUMMARY_ROLE to rollingSummary)
            }
            addAll(cappedRecent)
        }

        val totalTokens = estimateTokens(rollingSummary) + cappedRecent.sumOf { estimateTokens(it.second) + 4 }
        return BudgetedConversation(
            rollingSummary = rollingSummary,
            compactedTurnCount = startIdx,
            recentTurns = cappedRecent,
            turnsForRepository = turnsForRepo,
            estimatedTotalHistoryTokens = totalTokens
        )
    }

    private fun sliceCleanlyEnd(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        if (maxChars <= 0) return ""
        var end = maxChars.coerceAtMost(text.length)
        if (end > 0 && end < text.length && Character.isHighSurrogate(text[end - 1])) {
            end--
        }
        return text.substring(0, end)
    }

    private fun sliceCleanlyStart(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        if (maxChars <= 0) return ""
        var start = (text.length - maxChars).coerceAtLeast(0)
        if (start > 0 && start < text.length && Character.isLowSurrogate(text[start])) {
            start++
        }
        return text.substring(start)
    }
}
