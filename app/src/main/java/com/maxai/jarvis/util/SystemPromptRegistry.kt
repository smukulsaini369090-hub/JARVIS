package com.maxai.jarvis.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

enum class PromptVersion(val title: String) {
    VERSION_A_VERBOSE("Version A (Verbose & CoT)"),
    VERSION_B_CONCISE("Version B (Token-Optimized)")
}

data class EvalMetrics(
    val lastLatencyMs: Long = 0,
    val estimatedTokens: Int = 0,
    val promptVersion: PromptVersion = PromptVersion.VERSION_A_VERBOSE
)

/**
 * Dynamic Prompt Versioning & A/B Testing Engine.
 * Manages active system instructions for LLM and stores evaluation metrics (latency/tokens).
 */
@Singleton
class SystemPromptRegistry() {

    private var preferenceManager: PreferenceManager? = null
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Inject
    constructor(preferenceManager: PreferenceManager) : this() {
        this.preferenceManager = preferenceManager
        persistScope.launch {
            val savedRaw = runCatching { preferenceManager.promptVersion.first() }.getOrNull()
            val saved = PromptVersion.entries.firstOrNull { it.name == savedRaw }
            if (saved != null) {
                _activeVersion.value = saved
            }
        }
    }

    private val _activeVersion = MutableStateFlow(PromptVersion.VERSION_A_VERBOSE)
    val activeVersion = _activeVersion.asStateFlow()

    private val _latestMetrics = MutableStateFlow(EvalMetrics())
    val latestMetrics = _latestMetrics.asStateFlow()

    fun setVersion(version: PromptVersion) {
        _activeVersion.value = version
        preferenceManager?.let { prefs ->
            persistScope.launch {
                runCatching { prefs.setPromptVersion(version.name) }
            }
        }
    }

    fun updateMetrics(latencyMs: Long, promptLength: Int) {
        // Simple heuristic for estimated tokens: ~4 chars per token
        val estimatedTokens = promptLength / 4
        _latestMetrics.value = EvalMetrics(latencyMs, estimatedTokens, _activeVersion.value)
    }

    fun buildPrompt(
        personaPrompt: String,
        memory: String,
        history: String,
        entityContext: String,
        command: String
    ): String {
        return when (_activeVersion.value) {
            PromptVersion.VERSION_A_VERBOSE -> buildVersionAVerbose(personaPrompt, memory, history, entityContext, command)
            PromptVersion.VERSION_B_CONCISE -> buildVersionBConcise(personaPrompt, memory, history, entityContext, command)
        }
    }

    private fun buildVersionAVerbose(
        personaPrompt: String, memory: String, history: String, entityContext: String, command: String
    ): String {
        return """
            ### SYSTEM INSTRUCTIONS ###
            $personaPrompt
            Respond in JSON when executing actions, or plain text / JSON CHAT for general conversation.

            ### CONTEXT BOUNDARY BEGIN ###
            [LONG_TERM_USER_MEMORY]:
            $memory

            [SHORT_TERM_CONVERSATION_HISTORY]:
            $history

            [ACTIVE_SCREEN_CONTEXT]:
            $entityContext
            ### CONTEXT BOUNDARY END ###

            SCHEMA (Output ONLY JSON for actions):
            - MESSAGING: {"type": "MESSAGING", "recipient": "Name", "platform": "WhatsApp|Telegram", "message": "Content"}
            - SYSTEM_CONTROL: {"type": "SYSTEM_CONTROL", "target": "flashlight|brightness|volume|battery|wifi|bluetooth|mobile_data|location|airplane_mode|hotspot|dark_mode|auto_rotate|dnd|notification", "value": "on|off|PERCENT%|read_recent|read_next"}
            - NAVIGATION: {"type": "NAVIGATION", "value": "home|back|recents|notifications|swipe_up|swipe_down|swipe_left|swipe_right"}
            - OPEN_APP: {"type": "OPEN_APP", "target": "App Name"}
            - SEARCH: {"type": "SEARCH", "value": "Query", "platform": "Google|YouTube|Maps|Amazon|WhatsApp|Instagram|Spotify"}
            - CALL: {"type": "CALL", "target": "Contact Name", "value": "true/false for speaker"}
            - CHAT: {"type": "CHAT", "response": "Your professional response"}
            - AUTOMATION: {"type": "AUTOMATION", "steps": [List of AiActions]}
            - SEMANTIC_CLICK: {"type": "SEMANTIC_CLICK", "target": "Button/Contact/Tab Label"}
            - EXTRACT_DATA: {"type": "EXTRACT_DATA", "value": "Keywords to find", "payloadKey": "temp_info"}
            - AUTO_SCROLL: {"type": "AUTO_SCROLL", "value": "start|stop"}

            CHAIN OF THOUGHT (CoT) MULTI-STEP REASONING RULES:
            1. If a command involves multiple actions or apps across time, apply Chain-of-Thought reasoning to decompose it into an AUTOMATION sequence with step-by-step actions.
            2. Explicitly map dependencies between steps (e.g., Open App -> Search Contact/Song -> Perform Action/Click -> Send Message).
            3. Use session payload placeholders like {temp_info} when data extracted from screen needs to be passed to subsequent steps.

            MULTI-STEP COT EXAMPLES:
            - "WhatsApp kholo, Rahul ko search karo, aur usko bol ki main 10 min me aa raha hu":
              {"type": "AUTOMATION", "steps": [
                  {"type": "OPEN_APP", "target": "WhatsApp"},
                  {"type": "SEARCH", "value": "Rahul", "platform": "WhatsApp"},
                  {"type": "SEMANTIC_CLICK", "target": "Rahul"},
                  {"type": "MESSAGING", "recipient": "Rahul", "platform": "WhatsApp", "message": "Main 10 min me aa raha hu"}
              ]}
            - "Bluetooth on karo, Spotify kholo aur Arijit Singh ke songs chalao":
              {"type": "AUTOMATION", "steps": [
                  {"type": "SYSTEM_CONTROL", "target": "bluetooth", "value": "on"},
                  {"type": "OPEN_APP", "target": "Spotify"},
                  {"type": "SEARCH", "value": "Arijit Singh", "platform": "Spotify"}
              ]}

            IDENTITY RULES:
            1. If asked "Who made you?" or "Who is your developer?", respond with "Mukul Saini ne mujhe banaya hai."
            2. If asked "What is your name?", respond with "Mera naam MAX AI hai."

            CRITICAL RULE: NEVER echo or include system context, JSON schemas, or memory variables inside your action parameters (e.g., message or value). When generating text to type or search, extract ONLY the exact semantic query requested by the user.

            ### USER COMMAND BEGIN ###
            "$command"
            ### USER COMMAND END ###
        """.trimIndent()
    }

    private fun buildVersionBConcise(
        personaPrompt: String, memory: String, history: String, entityContext: String, command: String
    ): String {
        return """
            ### SYS ###
            $personaPrompt
            Out JSON for acts, text/CHAT for conv.
            
            ### CTX ###
            Mem:$memory|Hist:$history|Screen:$entityContext
            
            ### SCHEMA ###
            MESSAGING(recipient,platform,message), SYSTEM_CONTROL(target,value), NAVIGATION(value), OPEN_APP(target), SEARCH(value,platform), CALL(target,value), CHAT(response), AUTOMATION(steps[]), SEMANTIC_CLICK(target), EXTRACT_DATA(value,payloadKey), AUTO_SCROLL(value="start"|"stop").
            CoT Rules: Multi-app=AUTOMATION. Map dependencies. Use {temp_info} for extracted data.
            ID: Maker=Mukul Saini, Name=MAX AI.
            
            CRITICAL RULE: NEVER echo internal context or CTX variables inside action parameters. Keep queries clean.
            
            ### CMD ###
            "$command"
        """.trimIndent()
    }
}
