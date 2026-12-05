package com.maxai.jarvis.util

/**
 * Singleton to store the most recent AI interaction for reporting purposes.
 */
object LastActionRegistry {
    var lastPrompt: String = ""
    var lastResponse: String = ""
    var lastPlatform: String = ""
    var lastRecipient: String = ""

    fun record(prompt: String, action: AiAction?) {
        lastPrompt = prompt
        if (action != null) {
            lastResponse = action.message ?: ""
            lastPlatform = action.platform ?: ""
            lastRecipient = action.recipient ?: ""
        } else {
            lastResponse = "No intent detected"
            lastPlatform = ""
            lastRecipient = ""
        }
    }

    fun getLastCommand(): String = lastPrompt

    fun clear() {
        lastPrompt = ""
        lastResponse = ""
        lastPlatform = ""
        lastRecipient = ""
    }
}
