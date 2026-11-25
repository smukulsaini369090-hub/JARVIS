package com.maxai.jarvis.util

import java.util.Locale

/**
 * Human-In-The-Loop (HITL) Safety Interceptor.
 * Analyzes parsed LLM intents to detect sensitive or potentially destructive actions
 * (e.g., payments, deleting data, sending messages).
 */
object HitlSafetyInterceptor {

    // Keywords that trigger a mandatory human confirmation prompt
    private val SENSITIVE_KEYWORDS = listOf(
        "delete", "pay", "send", "transfer", "uninstall", "buy", "clear", "checkout", "purchase", "format", "reset"
    )

    fun requiresConfirmation(action: AiAction): Boolean {
        // 1. Overtly sensitive action types
        if (action.type == "MESSAGING" || action.type == "CALL") return true

        // 2. Scan critical payload fields for sensitive keywords
        val fieldsToCheck = listOf(
            action.target,
            action.value,
            action.message,
            action.recipient
        )

        for (field in fieldsToCheck) {
            if (field.isNullOrBlank()) continue
            val lowerField = field.lowercase(Locale.getDefault())
            for (keyword in SENSITIVE_KEYWORDS) {
                // We use word boundaries to avoid matching partial words if necessary, 
                // but a simple contains is safer for a broad safety net.
                if (lowerField.contains(keyword)) {
                    return true
                }
            }
        }
        return false
    }

    fun buildActionDescription(action: AiAction): String {
        return when (action.type) {
            "MESSAGING" -> "Send message to ${action.recipient ?: "Unknown"}"
            "CALL" -> "Call ${action.target ?: "Unknown"}"
            "SEMANTIC_CLICK" -> "Click on '${action.target}'"
            "SYSTEM_CONTROL" -> "Change system setting '${action.target}' to '${action.value}'"
            "OPEN_APP" -> "Open application '${action.target}'"
            "AUTOMATION" -> "Execute multi-step automation sequence"
            "EXTRACT_DATA" -> "Extract sensitive data '${action.value}'"
            else -> "Execute ${action.type} action"
        }
    }
}
