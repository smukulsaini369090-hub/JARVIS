package com.maxai.jarvis.util

import timber.log.Timber

/**
 * Payload Sanitizer (Anti-Hallucination Engine).
 * Prevents the LLM from echoing internal system context (like JSON schemas or memory variables)
 * back into action parameters that would be injected into the target app's UI.
 */
object ContextLeakageSanitizer {

    private val FORBIDDEN_LEAK_PATTERNS = listOf(
        "active_screen_context",
        "active screen context",
        "long_term_user_memory",
        "long term user memory",
        "short_term_conversation_history",
        "short term conversation history",
        "accessibilityenabled",
        "accessibility enabled",
        "visualcontext",
        "visual context",
        "ui summary",
        "uisummary",
        "user_command",
        "user command",
        "temp_info",
        "temp info",
        "json for actions",
        "system_control",
        "system control",
        "semantic_click",
        "semantic click",
        "chain of thought",
        "chain-of-thought",
        "cot examples",
        "cot-examples",
        "system instructions",
        "package: system ui",
        "package system ui",
    )

    /**
     * Checks if a given query or string contains any context leakage keywords.
     */
    fun containsLeakKeyword(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val lower = text.lowercase()
        val normalized = lower.replace("_", " ").replace("-", " ").replace(":", " ")

        return FORBIDDEN_LEAK_PATTERNS.any { pattern ->
            lower.contains(pattern) || normalized.contains(pattern.replace("_", " ").replace("-", " "))
        }
    }

    /**
     * Attempts to sanitize a query string.
     * If the string contains context leakage, it tries to extract the true user command if present.
     * Returns null if the string is pure context leakage.
     */
    fun sanitizeQuery(query: String?): String? {
        if (query.isNullOrBlank()) return null
        if (!containsLeakKeyword(query)) return query.trim()

        // Attempt salvage: look for USER_COMMAND: "..."
        val lower = query.lowercase()
        val userCmdMarker = "user_command:"
        val userCmdSpaceMarker = "user command:"

        var idx = lower.indexOf(userCmdMarker)
        var markerLen = userCmdMarker.length
        if (idx == -1) {
            idx = lower.indexOf(userCmdSpaceMarker)
            markerLen = userCmdSpaceMarker.length
        }

        if (idx != -1) {
            val candidate = query.substring(idx + markerLen).trim().removeSurrounding("\"", "\"")
            if (candidate.isNotBlank() && !containsLeakKeyword(candidate)) {
                Timber.d("ContextLeakageSanitizer: Salvaged user command (len=${candidate.length}) from leaked context payload.")
                return candidate
            }
        }

        Timber.e("ContextLeakageSanitizer: Query (len=${query.length}) contains unrecoverable context leakage. Aborting.")
        return null
    }

    /**
     * Inspects and sanitizes the action payload. Returns null or a CHAT fallback
     * if a context leak hallucination is detected and cannot be salvaged.
     */
    fun validateAndSanitize(action: AiAction?): AiAction? {
        if (action == null) return null

        // Check text-heavy fields where hallucination usually leaks into
        val sanitizedValue = sanitizeQuery(action.value)
        val sanitizedMessage = sanitizeQuery(action.message)
        val sanitizedTarget = sanitizeQuery(action.target)
        val sanitizedResponse = sanitizeQuery(action.response)

        // If any non-null field contained a leak that couldn't be salvaged
        if ((action.value != null && sanitizedValue == null) ||
            (action.message != null && sanitizedMessage == null) ||
            (action.target != null && sanitizedTarget == null) ||
            (action.response != null && sanitizedResponse == null)
        ) {
            Timber.e("ContextLeakageSanitizer: LLM Hallucination detected! Forbidden context leak in action type=${action.type}. Aborting action.")
            return AiAction(
                type = "CHAT",
                response = "Sir, I encountered a context processing error and safely aborted the action.",
            )
        }

        val updatedAction = action.copy(
            value = sanitizedValue,
            message = sanitizedMessage,
            target = sanitizedTarget,
            response = sanitizedResponse,
        )

        // Recursively check nested steps in AUTOMATION
        if (updatedAction.type == "AUTOMATION" && !updatedAction.steps.isNullOrEmpty()) {
            val sanitizedSteps = mutableListOf<AiAction>()
            for (step in updatedAction.steps) {
                val sanitizedStep = validateAndSanitize(step)
                if (sanitizedStep == null || sanitizedStep.type == "CHAT") {
                    Timber.e("ContextLeakageSanitizer: Hallucination detected in nested automation step.")
                    return AiAction(
                        type = "CHAT",
                        response = "Sir, one of the automation steps contained invalid data and was safely aborted.",
                    )
                }
                sanitizedSteps.add(sanitizedStep)
            }
            return updatedAction.copy(steps = sanitizedSteps)
        }

        return updatedAction
    }
}
