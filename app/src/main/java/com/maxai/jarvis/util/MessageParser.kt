@file:Suppress("DEPRECATION")
package com.maxai.jarvis.util

import android.content.Context
import android.app.ActivityManager
import androidx.annotation.VisibleForTesting
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.tasks.await
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.maxai.jarvis.data.model.NotificationCategory
import com.maxai.jarvis.data.remote.GeminiQuotaExceededException
import com.maxai.jarvis.data.remote.GeminiRestClient
import com.maxai.jarvis.data.remote.OpenAiCompatibleClient
import com.maxai.jarvis.data.security.GeminiKeyManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.seconds

data class AiAction(
    val type: String, // "MESSAGING", "SYSTEM_CONTROL", "NAVIGATION", "AUTOMATION", "VISION", "CHAT", "OPEN_APP", "SEARCH", "CALL", "MEDIA", "ALARM", "TIMER", "STOPWATCH", "CALENDAR", "NOTE", "TRANSLATION", "CALCULATION", "ROUTINE", "SEMANTIC_CLICK", "EXTRACT_DATA"
    val recipient: String? = null,
    val platform: String? = null,
    val message: String? = null,
    val target: String? = null, 
    val value: String? = null, 
    val response: String? = null, 
    val steps: List<AiAction>? = null, 
    val continueOnError: Boolean = true, 
    val time: String? = null, 
    val title: String? = null,
    val payloadKey: String? = null, // Key to store/retrieve data in a session
)

data class LocalChatReply(
    val text: String,
    val modelId: String,
    val displayName: String
)

object MessageParser {

    @Suppress("DEPRECATION")
    @Volatile
    private var llmInference: LlmInference? = null
    @Volatile
    private var loadedModelId: String? = null
    @Volatile
    private var unloadPending: Boolean = false
    private val generationEpoch = AtomicLong(0L)
    private val isNativeInferenceInFlight = AtomicBoolean(false)
    private val llmExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "MaxAi-LocalLlm").apply { isDaemon = true }
    }
    private val quarantinedModelReasons = ConcurrentHashMap<String, String>()
    private val llmMutex = Mutex()
    private var idleReleaseJob: Job? = null
    // Native MediaPipe/LiteRT init and close must always stay off the main thread.
    private val parserScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @VisibleForTesting
    internal var localChatRunnerOverride: (suspend (Context, String, String) -> LocalChatReply?)? = null

    @VisibleForTesting
    internal var localReadyOverride: ((Context) -> Boolean)? = null

    fun clearModelQuarantine(modelId: String? = null) {
        if (modelId.isNullOrBlank()) {
            quarantinedModelReasons.clear()
        } else {
            quarantinedModelReasons.remove(modelId.trim())
        }
    }

    fun isModelQuarantined(modelId: String): Boolean =
        quarantinedModelReasons.containsKey(modelId.trim())

    fun hasReadyLocalModel(context: Context): Boolean {
        localReadyOverride?.let { return it(context) }
        if (!CompatibilityManager.isLlmSupported(context)) return false
        val ready = runCatching { ModelDownloader.resolveReadyModel(context) }.getOrNull() ?: return false
        val (entry, _) = ready
        if (isModelQuarantined(entry.id)) return false
        val availMb = readAvailableRamMb(context)
        return availMb >= maxOf(LocalModelCatalog.MIN_RUNTIME_AVAILABLE_RAM_MB.toLong(), entry.minAvailableRamMb.toLong())
    }

    private fun readAvailableRamMb(context: Context): Long = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0L
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        info.availMem / (1024L * 1024L)
    }.getOrDefault(0L)

    @VisibleForTesting
    internal fun resetLocalLlmForTest() {
        quarantinedModelReasons.clear()
        localChatRunnerOverride = null
        localReadyOverride = null
        unloadPending = false
        generationEpoch.incrementAndGet()
    }

    internal fun parseAiActionJson(rawJson: String): AiAction? {
        val el = runCatching { JsonParser.parseString(rawJson) }.getOrNull() ?: return null
        val obj = el.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        return aiActionFromJsonObject(obj)
    }

    internal fun aiActionFromJsonObject(obj: JsonObject): AiAction? {
        val type = obj.optString("type")?.takeIf { it.isNotBlank() } ?: return null
        val stepsArr = obj.get("steps")?.takeIf { it.isJsonArray }?.asJsonArray
        val steps = stepsArr?.mapNotNull { stepEl ->
            stepEl.takeIf { it.isJsonObject }?.asJsonObject?.let { aiActionFromJsonObject(it) }
        }
        return AiAction(
            type = type,
            recipient = obj.optString("recipient"),
            platform = obj.optString("platform"),
            message = obj.optString("message"),
            target = obj.optString("target"),
            value = obj.optString("value"),
            response = obj.optString("response"),
            steps = steps,
            continueOnError = obj.optBoolean("continueOnError", default = true),
            time = obj.optString("time"),
            title = obj.optString("title"),
            payloadKey = obj.optString("payloadKey")
        )
    }

    internal fun aiActionToJsonObject(action: AiAction): JsonObject {
        return JsonObject().apply {
            addProperty("type", action.type)
            action.recipient?.let { addProperty("recipient", it) }
            action.platform?.let { addProperty("platform", it) }
            action.message?.let { addProperty("message", it) }
            action.target?.let { addProperty("target", it) }
            action.value?.let { addProperty("value", it) }
            action.response?.let { addProperty("response", it) }
            action.steps?.let { list ->
                val arr = JsonArray()
                list.forEach { child -> arr.add(aiActionToJsonObject(child)) }
                add("steps", arr)
            }
            addProperty("continueOnError", action.continueOnError)
            action.time?.let { addProperty("time", it) }
            action.title?.let { addProperty("title", it) }
            action.payloadKey?.let { addProperty("payloadKey", it) }
        }
    }

    private fun JsonObject.optString(key: String): String? {
        val el: JsonElement = get(key) ?: return null
        return if (el.isJsonPrimitive) el.asString else null
    }

    private fun JsonObject.optBoolean(key: String, default: Boolean): Boolean {
        val el: JsonElement = get(key) ?: return default
        return if (el.isJsonPrimitive) runCatching { el.asBoolean }.getOrDefault(default) else default
    }

    private fun ensureLlmInitializedLocked(context: Context): Pair<LocalModelEntry, LlmInference>? {
        if (!CompatibilityManager.isLlmSupported(context)) return null

        val readyModel = runCatching { ModelDownloader.resolveReadyModel(context) }.getOrNull() ?: return null
        val (entry, modelFile) = readyModel
        if (isModelQuarantined(entry.id)) return null

        val availMb = readAvailableRamMb(context)
        if (availMb < maxOf(LocalModelCatalog.MIN_RUNTIME_AVAILABLE_RAM_MB.toLong(), entry.minAvailableRamMb.toLong())) {
            return null
        }

        val current = llmInference
        if (current != null && loadedModelId == entry.id) {
            resetIdleTimer()
            return entry to current
        }

        if (current != null && loadedModelId != entry.id) {
            runCatching { current.close() }
            llmInference = null
            loadedModelId = null
        }

        if (!modelFile.exists() || modelFile.length() != entry.sizeBytes) {
            quarantinedModelReasons[entry.id] = "Model file missing or size mismatch"
            return null
        }

        return try {
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelFile.absolutePath)
                .setMaxTokens(512)
                .build()
            val instance = LlmInference.createFromOptions(context, options)
            llmInference = instance
            loadedModelId = entry.id
            unloadPending = false
            resetIdleTimer()
            entry to instance
        } catch (oom: OutOfMemoryError) {
            Timber.e(oom, "LLM Init OOM for ${entry.id}; quarantining until switched or re-downloaded")
            quarantinedModelReasons[entry.id] = "Out of memory loading ${entry.displayName}"
            closeLlmUnlocked()
            null
        } catch (e: Exception) {
            Timber.e(e, "LLM Init Error for ${entry.id}; quarantining until switched or re-downloaded")
            quarantinedModelReasons[entry.id] = e.message ?: "Failed to load ${entry.displayName}"
            closeLlmUnlocked()
            null
        }
    }

    @VisibleForTesting
    internal suspend fun <T> runOnBoundedExecutorWithTimeout(
        timeoutMs: Long,
        onFinallyOnWorker: () -> Unit = {},
        block: () -> T
    ): T? {
        if (!isNativeInferenceInFlight.compareAndSet(false, true)) {
            return null
        }
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<T?> { cont ->
                val future = try {
                    llmExecutor.submit {
                        try {
                            val result = block()
                            if (cont.isActive) {
                                cont.resumeWith(Result.success(result))
                            }
                        } catch (t: Throwable) {
                            if (cont.isActive) {
                                cont.resumeWith(Result.failure(t))
                            }
                        } finally {
                            runCatching { onFinallyOnWorker() }
                            isNativeInferenceInFlight.set(false)
                        }
                    }
                } catch (e: Exception) {
                    isNativeInferenceInFlight.set(false)
                    if (cont.isActive) {
                        cont.resumeWith(Result.failure(e))
                    }
                    return@suspendCancellableCoroutine
                }
                cont.invokeOnCancellation {
                    future.cancel(true)
                }
            }
        }
    }

    private fun closeLlmUnlocked() {
        if (isNativeInferenceInFlight.get()) {
            unloadPending = true
            return
        }
        runCatching { llmInference?.close() }
        llmInference = null
        loadedModelId = null
        unloadPending = false
    }

    private suspend fun runLocalInferenceSafely(
        context: Context,
        prompt: String,
        timeoutMs: Long = 15_000L
    ): Pair<LocalModelEntry, String>? = withContext(Dispatchers.IO) {
        val myEpoch = generationEpoch.get()
        llmMutex.withLock {
            if (myEpoch != generationEpoch.get() || isNativeInferenceInFlight.get()) return@withLock null
            val (entry, llm) = ensureLlmInitializedLocked(context) ?: return@withLock null
            try {
                val reply = runOnBoundedExecutorWithTimeout(
                    timeoutMs = timeoutMs,
                    onFinallyOnWorker = {
                        if (myEpoch != generationEpoch.get() || unloadPending) {
                            runCatching { llmInference?.close() }
                            llmInference = null
                            loadedModelId = null
                            unloadPending = false
                        }
                    }
                ) {
                    llm.generateResponse(prompt)
                }
                if (myEpoch != generationEpoch.get() || unloadPending) {
                    closeLlmUnlocked()
                    return@withLock null
                }
                if (reply.isNullOrBlank()) return@withLock null
                resetIdleTimer()
                entry to reply.trim()
            } catch (c: CancellationException) {
                generationEpoch.incrementAndGet()
                if (unloadPending) closeLlmUnlocked()
                throw c
            } catch (oom: OutOfMemoryError) {
                Timber.e(oom, "Local LLM inference OOM for ${entry.id}; quarantining safely")
                quarantinedModelReasons[entry.id] = "Out of memory during generation"
                closeLlmUnlocked()
                null
            } catch (e: Exception) {
                Timber.e(e, "Local LLM inference failed for ${entry.id}; quarantining safely")
                quarantinedModelReasons[entry.id] = e.message ?: "Inference error"
                closeLlmUnlocked()
                null
            }
        }
    }

    private fun resetIdleTimer() {
        idleReleaseJob?.cancel()
        idleReleaseJob = parserScope.launch {
            delay(50.seconds) // 50 seconds idle
            forceUnload()
        }
    }

    fun forceUnload() {
        generationEpoch.incrementAndGet()
        unloadPending = true
        parserScope.launch {
            if (!llmMutex.tryLock()) {
                // Active inference will observe unloadPending/epoch change and close safely on exit.
                return@launch
            }
            try {
                if (llmInference != null) {
                    Timber.i("System Resource Release: Unloading LLM Model")
                    closeLlmUnlocked()
                } else {
                    unloadPending = false
                }
            } finally {
                llmMutex.unlock()
            }
        }
    }

    /**
     * Dedicated conversational Tier 4 local LLM reply generator with clean chat framing
     * (no JSON action-extraction overhead and no naive "my X is Y" auto-memory hijack).
     */
    suspend fun generateLocalChatReply(
        context: Context,
        userPrompt: String,
        historySummary: String = "None"
    ): LocalChatReply? = withContext(Dispatchers.IO) {
        localChatRunnerOverride?.let { override ->
            return@withContext override(context, userPrompt, historySummary)
        }
        val cleanPrompt = userPrompt.trim()
        if (cleanPrompt.isEmpty()) return@withContext null

        val safeHistory = historySummary.trim()
            .takeIf { it.isNotEmpty() && !it.equals("None", ignoreCase = true) }
            ?.take(600)
        val chatPrompt = buildString {
            appendLine("You are MAX AI, a concise, helpful offline Android assistant.")
            appendLine("Answer naturally in plain Markdown. Do not output JSON schemas.")
            if (safeHistory != null) {
                appendLine()
                appendLine("Recent context: $safeHistory")
            }
            appendLine()
            appendLine("User: $cleanPrompt")
            append("Assistant:")
        }
        val (entry, reply) = runLocalInferenceSafely(context, chatPrompt, timeoutMs = 15_000L)
            ?: return@withContext null
        val sanitized = ContextLeakageSanitizer.sanitizeQuery(reply) ?: return@withContext null
        LocalChatReply(
            text = sanitized.trim(),
            modelId = entry.id,
            displayName = entry.displayName
        )
    }

    private suspend fun generateWithGemini(
        apiKey: String,
        prompt: String,
        keyManager: GeminiKeyManager? = null,
        geminiClient: GeminiRestClient = GeminiRestClient.shared,
        allowInlineQuotaWait: Boolean = true,
        hasExternalFallback: Boolean = false
    ): String? {
        // Acquire Firebase App Check best-effort so non-Firebase debug/test environments stay functional.
        runCatching {
            val appCheckToken = FirebaseAppCheck.getInstance().getAppCheckToken(false).await()
            if (appCheckToken.token.isNotEmpty()) {
                Timber.d("Firebase App Check Token successfully acquired for API Pipeline.")
            }
        }.onFailure { e ->
            if (e is CancellationException) throw e
            Timber.d("Proceeding without App Check token: ${e.message}")
        }

        val keys = buildList {
            keyManager?.getAllApiKeys()?.let { addAll(it) }
            if (apiKey.isNotBlank()) add(apiKey.trim())
        }.distinct()
        if (keys.isEmpty()) return null

        return try {
            geminiClient.generateContentResilient(
                apiKeys = keys,
                prompt = prompt,
                keyManager = keyManager,
                allowInlineQuotaWait = allowInlineQuotaWait,
                hasExternalFallback = hasExternalFallback
            ).text.takeIf { it.isNotBlank() }
        } catch (c: CancellationException) {
            throw c
        } catch (q: GeminiQuotaExceededException) {
            throw q
        } catch (e: Exception) {
            Timber.w("Gemini generation pipeline failed: ${PiiMaskingEngine.sanitizeDiagnostics(e.message)}")
            null
        }
    }

    /**
     * Ultra-Low Latency Streaming Generator:
     * Streams Gemini text tokens chunk by chunk for instant Voice TTS output.
     */
    suspend fun generateStreamWithGemini(
        apiKey: String,
        prompt: String,
        keyManager: GeminiKeyManager? = null,
        geminiClient: GeminiRestClient = GeminiRestClient.shared,
        onChunkReceived: (String) -> Unit
    ) {
        try {
            geminiClient.streamGenerateContent(
                apiKey = apiKey,
                prompt = prompt,
                keyManager = keyManager
            ) { chunk ->
                if (chunk.isNotBlank()) {
                    onChunkReceived(chunk)
                }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            Timber.w("Gemini Streaming pipeline failed: ${PiiMaskingEngine.sanitizeDiagnostics(e.message)}")
        }
    }

    suspend fun parseWithCloud(
        context: Context,
        command: String,
        apiKey: String,
        preferenceManager: PreferenceManager,
        history: String = "None",
        entityContext: String = "{}",
        keyManager: GeminiKeyManager? = null,
        promptRegistry: SystemPromptRegistry? = null,
        geminiClient: GeminiRestClient = GeminiRestClient.shared,
        openAiClient: OpenAiCompatibleClient = OpenAiCompatibleClient.shared,
        isNetworkAvailable: () -> Boolean = { true }
    ): AiAction? = withContext(Dispatchers.IO) {
        val cleanCommand = command.lowercase()
            .replace(Regex("^max ai\\s+", RegexOption.IGNORE_CASE), "")
            .trim()

        // 1. Fast Rule-based first (Saves Cloud Tokens)
        parse(cleanCommand)?.let { return@withContext it }

        // 1b. Instant offline short-circuit (< 50 ms) straight to Tier 4 local runtime
        if (!isNetworkAvailable()) {
            return@withContext parseAsync(context, command, history, entityContext)
        }

        val injectedCommand = command // Keep it separate
        val fallbackCfg = runCatching { keyManager?.getFallbackProviderConfig() }.getOrNull()
            ?.takeIf { cfg -> keyManager?.isFallbackCoolingDown(cfg) != true }
        val hasLocalModel = runCatching { hasReadyLocalModel(context) }.getOrDefault(false)
        val hasExternalFallback = fallbackCfg != null || hasLocalModel

        // 2. Cloud LLM (Gemini key pool -> Tier 3 PII-masked OpenAI-compatible fallback)
        try {
            val memory = ConversationBudgeter.capMemorySummary(MemoryManager.getAllFactsSummary(context))
            val cappedHistory = if (history.isBlank() || history == "None") {
                "None"
            } else {
                ConversationBudgeter.capToTokenBudget(history, ConversationBudgeter.MAX_ROLLING_SUMMARY_TOKENS)
            }
            val cappedEntityContext = if (entityContext.isBlank() || entityContext == "{}") {
                "{}"
            } else {
                ConversationBudgeter.capToTokenBudget(entityContext, ConversationBudgeter.MAX_TURN_TOKENS)
            }
            val isJarvisActive = runCatching { preferenceManager.isJarvisVoiceEnabled.first() }.getOrDefault(false)

            val personaPrompt = if (isJarvisActive) {
                "You are JARVIS, the sophisticated AI from the Iron Man movies. Your tone is extremely polite, British, and calm. Address the user as 'Sir'. Be slightly witty but always helpful."
            } else {
                "You are MAX AI, an advanced AI system for Android. Your goal is to extract structured intents or answer questions with high precision."
            }

            // Using prompt registry directly, completely stripping duplicate prompt code
            val prompt = promptRegistry?.buildPrompt(personaPrompt, memory, cappedHistory, cappedEntityContext, injectedCommand) ?: """
                $personaPrompt
                Respond in JSON when executing actions, or plain text / JSON CHAT for general conversation.


                USER MEMORY:
                $memory

                HISTORY:
                $cappedHistory

                ENTITY CONTEXT:
                $cappedEntityContext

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

                COMMAND: "$command"
            """.trimIndent()

            val startTime = System.currentTimeMillis()
            var rawResponse = if (apiKey.isNotBlank() || keyManager?.getAllApiKeys()?.isNotEmpty() == true) {
                runCatching {
                    generateWithGemini(
                        apiKey = apiKey,
                        prompt = prompt,
                        keyManager = keyManager,
                        geminiClient = geminiClient,
                        allowInlineQuotaWait = !hasExternalFallback,
                        hasExternalFallback = hasExternalFallback
                    )
                }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            } else {
                null
            }

            if (rawResponse.isNullOrBlank() && fallbackCfg != null) {
                rawResponse = runCatching {
                    openAiClient.generateChatCompletion(
                        config = fallbackCfg,
                        systemInstruction = personaPrompt,
                        historyTurns = emptyList(),
                        userPrompt = prompt,
                        keyManager = keyManager
                    ).text.takeIf { it.isNotBlank() }
                }.onFailure { e ->
                    if (e is CancellationException) throw e
                    Timber.w("Secondary provider command parse failed: ${PiiMaskingEngine.sanitizeDiagnostics(e.message)}")
                }.getOrNull()
            }

            if (!rawResponse.isNullOrBlank()) {
                val latency = System.currentTimeMillis() - startTime
                // Record A/B Testing Evaluation Metrics
                promptRegistry?.updateMetrics(latencyMs = latency, promptLength = prompt.length)

                val jsonStart = rawResponse.indexOf("{")
                val jsonEnd = rawResponse.lastIndexOf("}")
                if (jsonStart != -1 && jsonEnd > jsonStart) {
                    try {
                        val action = parseAiActionJson(rawResponse.substring(jsonStart, jsonEnd + 1))
                        if (action != null) {
                            return@withContext ContextLeakageSanitizer.validateAndSanitize(action)
                        }
                    } catch (e: Exception) {
                        Timber.w("JSON parsing failed, falling back to CHAT wrapper: ${e.message}")
                    }
                }
                return@withContext ContextLeakageSanitizer.validateAndSanitize(
                    AiAction(type = "CHAT", response = rawResponse.trim())
                )
            }
        } catch (c: CancellationException) {
            throw c
        } catch (_: GeminiQuotaExceededException) {
            Timber.w("Gemini Quota Exceeded (Parsing). Falling back to local.")
        } catch (e: Exception) {
            Timber.w("Cloud AI Parsing Failed: ${PiiMaskingEngine.sanitizeDiagnostics(e.message)}. Falling back to local.")
        }

        // 3. Fallback to Local LLM if cloud fails
        return@withContext parseAsync(context, command, history, entityContext)
    }

    private val nextRetryTime = AtomicLong(0L)

    suspend fun analyzeShopping(screenDescription: String, apiKey: String, keyManager: GeminiKeyManager? = null): Pair<String, String>? = withContext(Dispatchers.IO) {
        if (System.currentTimeMillis() < nextRetryTime.get()) return@withContext null
        try {
            val prompt = """
                You are MAX AI, an advanced Android Assistant. You are currently analyzing the user's screen.
                
                SCREEN CONTENT:
                $screenDescription
                
                TASK:
                1. Detect if the user is looking at a specific product on Amazon, Flipkart, or any shopping app.
                2. If yes, extract the product name.
                3. Imagine you found a better deal (just for this demo/scenario).
                4. Respond ONLY in this format: 
                   SUGGESTION: [Short catchy suggestion like 'Sir, I found this cheaper on Flipkart.']
                   ACTION: [A command to execute, e.g., 'Search for Sony Headphones on Flipkart']
                
                If no product is clearly detected, respond with "NONE".
            """.trimIndent()

            val response = generateWithGemini(apiKey, prompt, keyManager) ?: return@withContext null
            if (response.contains("NONE")) return@withContext null

            val suggestion = response.lineSequence().find { it.startsWith("SUGGESTION:") }?.removePrefix("SUGGESTION:")?.trim()
            val action = response.lineSequence().find { it.startsWith("ACTION:") }?.removePrefix("ACTION:")?.trim()

            if (suggestion != null && action != null) {
                return@withContext Pair(suggestion, action)
            }
        } catch (c: CancellationException) {
            throw c
        } catch (_: GeminiQuotaExceededException) {
            Timber.w("Gemini Quota Exceeded (Shopping). Cooling down.")
            nextRetryTime.set(System.currentTimeMillis() + 60000L)
        } catch (e: Exception) {
            Timber.e(e, "Shopping Analysis Failed")
        }
        null
    }

    suspend fun classifyNotification(appName: String, title: String, content: String, apiKey: String, keyManager: GeminiKeyManager? = null): NotificationCategory = withContext(Dispatchers.IO) {
        if (System.currentTimeMillis() < nextRetryTime.get()) {
            return@withContext NotificationCategory.UNCERTAIN
        }

        // --- Pre-Classification Filter (Save Quota) ---
        val lowerApp = appName.lowercase()
        val lowerTitle = title.lowercase()
        val lowerContent = content.lowercase()

        // 1. System Filter
        if (lowerApp.contains("system") || lowerApp.contains("android") || lowerApp.contains("ui") ||
            lowerApp.contains("battery") || lowerApp.contains("wifi")) {
            return@withContext NotificationCategory.SYSTEM
        }

        // 2. Transaction Quick Detect
        if (lowerContent.contains("otp") || lowerContent.contains("verification code") ||
            lowerTitle.contains("otp") || lowerTitle.contains("verification") ||
            lowerContent.contains("txn") || lowerContent.contains("credited") || lowerContent.contains("debited")) {
            return@withContext NotificationCategory.TRANSACTION
        }

        // 3. Known Spam/Promo Apps
        val spamApps = listOf("zomato", "swiggy", "myntra", "flipkart", "amazon", "ajio", "lenskart", "meesho")
        if (spamApps.any { lowerApp.contains(it) }) {
            // Only allow delivery updates
            val isDelivery = listOf("delivered", "out for delivery", "on the way", "arriving", "picked up").any { lowerContent.contains(it) }
            if (!isDelivery) return@withContext NotificationCategory.USELESS
        }

        try {
            val prompt = """
                You are MAX AI, a smart assistant. Categorize this Android notification.
                APP: $appName
                TITLE: $title
                CONTENT: $content
                
                CATEGORIES:
                - IMPORTANT: Personal messages (WhatsApp, Telegram from people), family names (Mummy, Dad), urgent work.
                - USELESS: Ads, promotional offers, Zomato/Swiggy spam (unless it's an active delivery update), general app updates.
                - TRANSACTION: OTPs, Bank alerts, payments.
                - SYSTEM: Battery, Wifi, System updates.
                
                Respond ONLY with the category name (IMPORTANT, USELESS, TRANSACTION, SYSTEM).
            """.trimIndent()

            val response = generateWithGemini(apiKey, prompt, keyManager)?.uppercase().orEmpty()
            return@withContext when {
                response.contains("IMPORTANT") -> NotificationCategory.IMPORTANT
                response.contains("USELESS") -> NotificationCategory.USELESS
                response.contains("TRANSACTION") -> NotificationCategory.TRANSACTION
                response.contains("SYSTEM") -> NotificationCategory.SYSTEM
                else -> NotificationCategory.UNCERTAIN
            }
        } catch (c: CancellationException) {
            throw c
        } catch (_: GeminiQuotaExceededException) {
            Timber.w("Gemini Quota Exceeded (Classification). Cooling down for 60s.")
            nextRetryTime.set(System.currentTimeMillis() + 60000L)
            NotificationCategory.UNCERTAIN
        } catch (e: Exception) {
            Timber.e(e, "Notification Classification Failed")
            NotificationCategory.UNCERTAIN
        }
    }

    suspend fun parseAsync(context: Context, command: String, history: String = "None", entityContext: String = "{}"): AiAction? {
        val rawLower = command.lowercase().trim()
        
        // --- 0.1 Proactive Memory Learning ---
        if ((rawLower.contains("my")) && (rawLower.contains("is")) && (rawLower.split(" ").size < 8)) {
            val parts = rawLower.replace("my", "").split("is")
            if (parts.size == 2) {
                val relation = parts[0].trim()
                val name = parts[1].trim()
                MemoryManager.saveFact(context, relation, name)
                return AiAction(type = "CHAT", response = "Sir, I've noted that. Your $relation is $name.")
            }
        }

        // Smart Command Normalization
        val cleanCommand = rawLower
            .replace(Regex("^max ai\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\b(fir|fur|far)\\b", RegexOption.IGNORE_CASE), "phir")
            .replace(Regex("\\b(polo|pollo|kolu|khulu|khul|khol)\\b", RegexOption.IGNORE_CASE), "kholo")
            .replace(Regex("\\b(chalao|chalana|chala|chalado|baja|baja do|chala do)\\b", RegexOption.IGNORE_CASE), "chalao")
            .trim()
            
        // 1. Rule-based and Chained Regex first
        parse(cleanCommand)?.let { return it }
        
        // Try to split into multiple intents BEFORE attempting greedy single intent
        val enhanced = parseEnhanced(context, cleanCommand)
        if ((enhanced != null) && (enhanced.type == "AUTOMATION")) return enhanced

        // 2. Local LLM (Brain) — serialized under llmMutex for thread safety against forceUnload()
        try {
            val memory = MemoryManager.getAllFactsSummary(context)
            val prompt = """
                    You are MAX AI, an advanced AI system for Android. Your goal is to extract structured intents from user commands with high precision, especially in Hinglish (Hindi + English).

                    USER MEMORY:
                    $memory

                    HISTORY:
                    $history

                    ENTITY CONTEXT:
                    $entityContext

                    SCHEMA (Output ONLY JSON):
                    - MESSAGING: {"type": "MESSAGING", "recipient": "Name", "platform": "WhatsApp|Telegram", "message": "Content"}
                    - SYSTEM_CONTROL: {"type": "SYSTEM_CONTROL", "target": "flashlight|brightness|volume|battery|wifi|bluetooth|notification", "value": "on|off|PERCENT%|read_recent|read_next"}
                    - NAVIGATION: {"type": "NAVIGATION", "value": "home|back|recents|notifications|swipe_up|swipe_down|swipe_left|swipe_right"}
                    - OPEN_APP: {"type": "OPEN_APP", "target": "App Name"}
                    - SEARCH: {"type": "SEARCH", "value": "Query", "platform": "Google|YouTube|Maps|Amazon"}
                    - CALL: {"type": "CALL", "target": "Contact Name", "value": "true/false for speaker"}
                    - CHAT: {"type": "CHAT", "response": "Your professional response"}
                    - AUTOMATION: {"type": "AUTOMATION", "steps": [List of AiActions]}
                    - ALARM: {"type": "ALARM", "time": "HH:mm", "target": "Label"}
                    - TIMER: {"type": "TIMER", "value": "seconds", "target": "Label"}
                    - STOPWATCH: {"type": "STOPWATCH", "value": "start|stop|reset"}
                    - CALENDAR: {"type": "CALENDAR", "time": "ISO8601", "title": "Title"}
                    - NOTE: {"type": "NOTE", "target": "save|read", "message": "Content"}
                    - TRANSLATION: {"type": "TRANSLATION", "target": "Language", "message": "Text"}
                    - CALCULATION: {"type": "CALCULATION", "value": "Expression"}
                    - SEMANTIC_CLICK: {"type": "SEMANTIC_CLICK", "target": "Button Text or Description"}
                    - EXTRACT_DATA: {"type": "EXTRACT_DATA", "value": "Keywords to find", "payloadKey": "temp_info"}

                    CRITICAL RULES:
                    1. CHAINED TASKS (Multi-App): If a command involves multiple apps (e.g., "Check X and send to Y"), use 'AUTOMATION'.
                       Example: "Zomato status check karke Mummy ko WhatsApp kar do" -> 
                       {"type": "AUTOMATION", "steps": [
                           {"type": "OPEN_APP", "target": "Zomato"}, 
                           {"type": "EXTRACT_DATA", "value": "status|order|delivery", "payloadKey": "order_info"}, 
                           {"type": "MESSAGING", "recipient": "Mummy", "platform": "WhatsApp", "message": "Booking status is: {order_info}"}
                       ]}
                    2. COMPLEX COMMANDS: If a command has multiple actions, use 'AUTOMATION'.
                    2. ENTITY EXTRACTION: Extract names, times, and values carefully. Resolve relative terms (e.g., "Usko", "Wahan") using HISTORY.
                    3. HINGLISH MASTERY: 
                       - "X ko msg karo" -> recipient: X, type: MESSAGING
                       - "X pe search karo" -> platform: X, type: SEARCH
                       - "X chalao" -> platform: X (if app) or target: X (if media), type: MEDIA/OPEN_APP
                    4. CONTEXTUAL REASONING: Use USER MEMORY to resolve relationships (e.g., "Dad" -> "Suresh").
                    5. TONE: Be professional, concise, and helpful. Respond in the user's language style (mix Hindi/English if they do).
                    6. VISUAL CONTEXT: Use ENTITY CONTEXT to answer questions about what's currently on screen.

                    EXAMPLES:
                    "Instagram kholo aur Mukul ki profile search karo" -> {"type": "AUTOMATION", "steps": [{"type": "OPEN_APP", "target": "Instagram"}, {"type": "SEARCH", "value": "Mukul", "platform": "Instagram"}]}
                    "Tumhe kisne banaya?" -> {"type": "CHAT", "response": "Mujhe Mukul Saini ne banaya hai."}
                    "Tera naam kya hai?" -> {"type": "CHAT", "response": "Mera naam MAX AI hai."}

                    USER COMMAND: "$command"
                    OUTPUT (JSON ONLY):
                """.trimIndent()

            val inferenceResult = runLocalInferenceSafely(context, prompt, timeoutMs = 15_000L)
            inferenceResult?.let { (_, rawLocalReply) ->
                val jsonStart = rawLocalReply.indexOf("{")
                val jsonEnd = rawLocalReply.lastIndexOf("}")
                if ((jsonStart != -1) && (jsonEnd > jsonStart)) {
                    val action = parseAiActionJson(rawLocalReply.substring(jsonStart, jsonEnd + 1))
                    if (action != null) {
                        return ContextLeakageSanitizer.validateAndSanitize(action)
                    }
                }
                if (rawLocalReply.isNotBlank()) {
                    return ContextLeakageSanitizer.validateAndSanitize(
                        AiAction(type = "CHAT", response = rawLocalReply.trim())
                    )
                }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            Timber.e(e, "LLM Inference Failed")
        }

        // 3. Robust Regex Fallback (Greedy single intent as last resort)
        return ContextLeakageSanitizer.validateAndSanitize(enhanced ?: parseSimple(context, cleanCommand))
    }

    suspend fun parseEnhanced(context: Context, command: String): AiAction? {
        val lower = command.lowercase().trim()
        val conjunctions = listOf("aur", "and", "phir", "then", "also", "after that", "saath mein", "ke baad", "karke", ",")
        val regex = Regex("\\s+(${conjunctions.joinToString("|")})\\s+|,\\s*")
        
        val parts = lower.split(regex).map { it.trim() }.filter { it.isNotBlank() }
        
        if (parts.size > 1) {
            val steps = mutableListOf<AiAction>()
            for (p in parts) {
                parseSimple(context, p)?.let { steps.add(it) }
            }
            if (steps.size > 1) return AiAction(type = "AUTOMATION", steps = steps)
        }

        return parseSimple(context, lower)
    }

    private val WORD_BATTERY = Regex("""\bbattery\b""")
    private val WORD_HOME = Regex("""\bhome\b""")
    private val WORD_BACK = Regex("""\bback\b""")
    private val WORD_SCROLL = Regex("""\bscroll\b""")
    private val WORD_CALC_OP = Regex("""\b(?:plus|minus|times|percent)\b""")
    private val ENGLISH_PLATFORM_MSG_PATTERN = Regex(
        """^(?:please\s+)?(?:send|write|drop)?\s*(?:a\s+)?(?:whatsapp|telegram|instagram|insta|snapchat|snap)\s+(?:msg|message|text)\s+to\s+(.+?)(?:\s+(?:saying|that)\s+|\s*:\s*)(.+)$""",
        RegexOption.IGNORE_CASE
    )
    private val DEVANAGARI_TERM_MAP = listOf(
        "फ्लैशलाइट" to "flashlight",
        "टॉर्च" to "flashlight",
        "ब्लूटूथ" to "bluetooth",
        "वाई-फाई" to "wifi",
        "वाईफाई" to "wifi",
        "बैटरी" to "battery",
        "अलार्म" to "alarm",
        "टाइमर" to "timer",
        "स्क्रॉल" to "scroll",
        "चालू करो" to "on",
        "ऑन करो" to "on",
        "बंद करो" to "off",
        "ऑफ करो" to "off",
        "खोलो" to "kholo",
        "वापस" to "back",
        "पीछे" to "back",
        "होम" to "home",
        "रुको" to "stop",
        "रोको" to "stop",
        "रोक" to "stop",
        "नीचे" to "down",
        "ऊपर" to "up"
    )

    /**
     * Lightweight zero-dependency Devanagari normalization for top offline commands.
     */
    internal fun normalizeDevanagariCommands(input: String): String {
        var out = input
        for ((src, dst) in DEVANAGARI_TERM_MAP) {
            if (out.contains(src)) {
                out = out.replace(src, " $dst ")
            }
        }
        return out.replace(Regex("\\s+"), " ").trim()
    }

    internal fun parseSimple(
        context: Context,
        command: String,
        relationResolver: (Context, String) -> String = MemoryManager::resolveRelation
    ): AiAction? {
        val lower = normalizeDevanagariCommands(command.trim().lowercase(java.util.Locale.ROOT))

        // 0. High-Priority System Controls (Flashlight/Battery)
        if (WORD_BATTERY.containsMatchIn(lower)) return AiAction(type = "SYSTEM_CONTROL", target = "battery")
        if (lower.contains("flashlight") || lower.contains("torch")) {
            val on = !Regex("""\b(?:off|band)\b""").containsMatchIn(lower)
            return AiAction(type = "SYSTEM_CONTROL", target = "flashlight", value = if (on) "on" else "off")
        }
        if (lower.contains("bluetooth")) {
            val on = !lower.contains("off") && !lower.contains("band")
            return AiAction(type = "SYSTEM_CONTROL", target = "bluetooth", value = if (on) "on" else "off")
        }
        if (lower.contains("wifi") || lower.contains("wi-fi")) {
            val on = !lower.contains("off") && !lower.contains("band")
            return AiAction(type = "SYSTEM_CONTROL", target = "wifi", value = if (on) "on" else "off")
        }
        if (lower.contains("mobile data") || lower.contains("cellular data")) {
            val on = !lower.contains("off") && !lower.contains("band")
            return AiAction(type = "SYSTEM_CONTROL", target = "mobile_data", value = if (on) "on" else "off")
        }
        if (lower.contains("location") || lower.contains("gps")) {
            val on = !lower.contains("off") && !lower.contains("band")
            return AiAction(type = "SYSTEM_CONTROL", target = "location", value = if (on) "on" else "off")
        }
        if (lower.contains("airplane mode") || lower.contains("flight mode")) {
            val on = !lower.contains("off") && !lower.contains("band")
            return AiAction(type = "SYSTEM_CONTROL", target = "airplane_mode", value = if (on) "on" else "off")
        }
        if (lower.contains("hotspot")) {
            val on = !lower.contains("off") && !lower.contains("band")
            return AiAction(type = "SYSTEM_CONTROL", target = "hotspot", value = if (on) "on" else "off")
        }
        if (lower.contains("dark mode") || lower.contains("night mode")) {
            val on = !lower.contains("off") && !lower.contains("band")
            return AiAction(type = "SYSTEM_CONTROL", target = "dark_mode", value = if (on) "on" else "off")
        }
        if (lower.contains("auto rotate") || lower.contains("rotation")) {
            val on = !lower.contains("off") && !lower.contains("band")
            return AiAction(type = "SYSTEM_CONTROL", target = "auto_rotate", value = if (on) "on" else "off")
        }
        if (lower.contains("do not disturb") || lower.contains("dnd")) {
            val on = !lower.contains("off") && !lower.contains("band")
            return AiAction(type = "SYSTEM_CONTROL", target = "dnd", value = if (on) "on" else "off")
        }

        // 1. App Opening
        if (lower.startsWith("open") || lower.startsWith("launch") || lower.contains("kholo")) {
            val target = lower.replace(Regex("^(open|launch|start|kholo)\\s+"), "").replace(Regex("\\s+(kholo)$"), "").trim()
            if (target.isNotEmpty()) return AiAction(type = "OPEN_APP", target = target)
        }

        // 2. Searching
        if (lower.startsWith("search") || lower.contains("dhundo")) {
            val query = lower.replace(Regex("^(search|dhundo)\\s+"), "").replace(Regex("\\s+(dhundo)$"), "").trim()
            if (query.isNotEmpty()) return AiAction(type = "SEARCH", value = query)
        }

        // 5. Messaging
        val plat = if (lower.contains("whatsapp")) "WhatsApp" else if (lower.contains("telegram")) "Telegram" else "WhatsApp"
        val markers = listOf(" ko ", " se ", " ke pass ")
        for (m in markers) {
            if (lower.contains(m)) {
                val idx = lower.indexOf(m)
                val recipient = lower.substring(0, idx).replace(Regex("(?i)\\b(whatsapp|send|msg|message)\\b"), "").trim()
                val restOfBody = lower.substring(idx + m.length).trim()
                val body = extractMessageBody(restOfBody)
                
                if ((recipient.isNotEmpty()) && (body.isNotEmpty())) {
                    val resolvedRecipient = relationResolver(context, recipient)
                    val capitalizedRecipient = resolvedRecipient.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.getDefault()) else it.toString() }
                    return AiAction(type = "MESSAGING", recipient = capitalizedRecipient, platform = plat, message = body)
                }
            }
        }

        // 6. Navigation (word-boundary guarded so e.g. "homepage" / "background" / "playback" do not misfire)
        if (WORD_HOME.containsMatchIn(lower) || Regex("""\bghar\b""").containsMatchIn(lower)) {
            return AiAction(type = "NAVIGATION", value = "home")
        }
        if (WORD_BACK.containsMatchIn(lower) || Regex("""\bpichhe\b""").containsMatchIn(lower)) {
            return AiAction(type = "NAVIGATION", value = "back")
        }

        // 7. Alarms & Timers
        if (lower.contains("alarm")) {
            extractTime(lower)?.let { return AiAction(type = "ALARM", time = it) }
        }
        if (lower.contains("timer")) {
            extractSeconds(lower)?.let { return AiAction(type = "TIMER", value = it.toString()) }
        }

        // 7.1 Stopwatch
        if (lower.contains("stopwatch")) {
            val action = when {
                lower.contains("start") || lower.contains("chalao") -> "start"
                lower.contains("stop") || lower.contains("rok") -> "stop"
                lower.contains("reset") -> "reset"
                else -> "start"
            }
            return AiAction(type = "STOPWATCH", value = action)
        }

        // 8. Vision Control
        if ((lower.contains("vision control")) || (lower.contains("ankhon se control")) || (lower.contains("eye control"))) {
            val on = !lower.contains("off") && !lower.contains("band") && !lower.contains("stop")
            return AiAction(type = "VISION_CONTROL", value = if (on) "on" else "off")
        }

        // 9. Dictation
        if ((lower.contains("start dictation")) || (lower.contains("type karna shuru karo")) || (lower.contains("likhna shuru karo")) || (lower.contains("notes likho"))) {
            return AiAction(type = "DICTATION", value = "start")
        }
        if ((lower.contains("stop dictation")) || (lower.contains("type karna band karo"))) {
            return AiAction(type = "DICTATION", value = "stop")
        }

        // 10. Module 5 Quick Rules (word-boundary guarded so "sometimes" / "surplus" do not trigger calc)
        if (lower.startsWith("calculate") || lower.startsWith("hisab karo") || WORD_CALC_OP.containsMatchIn(lower)) {
            return AiAction(type = "CALCULATION", value = lower.replace(Regex("^(calculate|hisab karo)\\s+"), ""))
        }
        if (lower.startsWith("translate") || lower.startsWith("anuvad karo")) {
            val content = lower.replace(Regex("^(translate|anuvad karo)\\s+"), "").trim()
            val targetLang = when {
                content.contains(" in hindi") || content.contains(" to hindi") -> "Hindi"
                content.contains(" in french") || content.contains(" to french") -> "French"
                content.contains(" in german") || content.contains(" to german") -> "German"
                content.contains(" in spanish") || content.contains(" to spanish") -> "Spanish"
                else -> "Hindi"
            }
            val textToTranslate = content.replace(Regex("(?i)\\s+(?:in|to)\\s+(?:hindi|french|german|spanish)$"), "").trim()
            if (textToTranslate.isNotEmpty()) return AiAction(type = "TRANSLATION", target = targetLang, message = textToTranslate)
        }
        if (lower.startsWith("take a note") || lower.startsWith("ek note likho")) {
            val content = lower.replace(Regex("^(take a note|ek note likho)\\s+"), "").trim()
            if (content.isNotEmpty()) return AiAction(type = "NOTE", target = "save", message = content)
        }
        if (lower.contains("read my notes") || lower.contains("mere notes padho")) {
            return AiAction(type = "NOTE", target = "read")
        }
        if (lower.contains("good morning") || lower.contains("shubh prabhat")) {
            return AiAction(type = "ROUTINE", target = "morning")
        }
        if (lower.startsWith("take me to") || lower.contains("le chalo")) {
            val destination = lower.replace(Regex("^(take me to|le chalo)\\s+"), "").trim()
            if (destination.isNotEmpty()) return AiAction(type = "SEARCH", platform = "Maps", value = destination)
        }

        // 11. Semantic Click (Regex)
        if (lower.contains("click on") || lower.contains("tap on") || lower.contains("pe click karo") || lower.contains("dabao")) {
            val target = lower
                .replace(Regex("^(click on|tap on|dabao|click|tap)\\s+"), "")
                .replace(Regex("\\s+(pe click karo|dabao|pe tap karo|button)$"), "")
                .replace("button", "")
                .trim()
            if (target.isNotEmpty() && target.split(" ").size < 5) {
                return AiAction(type = "SEMANTIC_CLICK", target = target)
            }
        }

        // 12. Auto Scroll (word-boundary guarded)
        if (WORD_SCROLL.containsMatchIn(lower) || lower.contains("auto swipe") || lower.contains("reels chalao")) {
            if (Regex("""\b(?:stop|rok|band)\b""").containsMatchIn(lower)) {
                return AiAction(type = "AUTO_SCROLL", value = "stop")
            }
            return AiAction(type = "AUTO_SCROLL", value = "start")
        }

        return null
    }

    fun parse(command: String): AiAction? {
        val lower = command.lowercase().trim()
        
        // Conjunction protection
        val conjunctions = listOf(" aur ", " and ", " phir ", " then ", " also ", " saath mein ")
        if (conjunctions.any { lower.contains(it) }) return null

        // 1. Identify Platform
        val platform = when {
            lower.contains("whatsapp") -> "WhatsApp"
            lower.contains("instagram") || lower.contains("insta") -> "Instagram"
            lower.contains("snapchat") || lower.contains("snap") -> "Snapchat"
            lower.contains("telegram") -> "Telegram"
            lower.contains("youtube") -> "YouTube"
            lower.contains("spotify") -> "Spotify"
            else -> null
        } ?: return null
        
        if ((platform == "YouTube") || (platform == "Spotify")) {
            val query = lower
                .replace(platform.lowercase(), "")
                .replace(Regex("(?i)\\b(pe|par|p|chalao|chala|do|baja|gaana|song|latest|search|on|karo|search karo|dhundo|play)\\b"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (query.isNotEmpty()) {
                return AiAction(type = "MEDIA", target = platform, value = query)
            }
        }

        var recipient = ""
        var message = ""

        // Pattern 1: Platform-first
        val platIdx = lower.indexOf(platform.lowercase())
        if ((platIdx == 0) || ((platIdx < 15) && (lower.substring(0, platIdx).matches(Regex("^(in|on|open|via|app|send)?\\s*$"))))) {
            val afterPlat = lower.substring(platIdx + platform.length).trim()
            val cleanAfter = afterPlat.replace(Regex("^(p|par|pe|per|m|me|mein|main|app|on|in)\\s+"), "").trim()
            
            val markerRegex = Regex("""(?<!\p{L})(?:ko|ke pass|se)\s+""")
            val found = markerRegex.find(cleanAfter)
            if (found != null) {
                recipient = cleanAfter.substring(0, found.range.first).trim()
                val rest = cleanAfter.substring(found.range.last + 1).trim()
                message = extractMessageBody(rest)
            }
        }

        // Pattern 2: Recipient-first (word-boundary guarded so "please" does not match "se ")
        if (recipient.isEmpty()) {
            val markerRegex = Regex("""(?<!\p{L})(?:ko|ke pass|se)\s+""")
            val found = markerRegex.find(lower)
            if (found != null) {
                recipient = lower.substring(0, found.range.first).trim()
                val afterMarker = lower.substring(found.range.last + 1).trim()
                val cleanedAfterMarker = afterMarker
                    .replace(Regex("(?i)\\b$platform\\b|(p|par|pe|per|m|me|mein|main|on|in)\\b"), " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()

                message = extractMessageBody(cleanedAfterMarker)
            }
        }

        // Pattern 3: English "send message to <recipient> on <platform> ..."
        if (recipient.isEmpty()) {
            val toIdx = lower.indexOf(" to ")
            if (toIdx != -1) {
                val afterTo = lower.substring(toIdx + 4).trim()
                val onPlatIdx = afterTo.indexOf(" on ${platform.lowercase()}")
                if (onPlatIdx != -1) {
                    recipient = afterTo.substring(0, onPlatIdx).trim()
                    val afterPlat = afterTo.substring(onPlatIdx + 4 + platform.length).trim()
                    message = extractMessageBody(afterPlat)
                }
            }
        }

        // Pattern 4: English "send a <platform> message to <recipient> saying <message>"
        if (recipient.isEmpty()) {
            val match = ENGLISH_PLATFORM_MSG_PATTERN.matchEntire(lower)
            if (match != null) {
                recipient = match.groupValues[1].trim()
                message = extractMessageBody(match.groupValues[2].trim())
            }
        }

        recipient = recipient
            .replace(Regex("(?i)\\b(send|a|the|i|please|example|now|on|to|for|message|msg|text|karo|kro|bhejo|bhej|do)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if ((recipient.isEmpty()) || (message.isEmpty())) return null
        
        return AiAction(type = "MESSAGING", recipient = recipient.replaceFirstChar { it.uppercase() }, platform = platform, message = message)
    }

    private fun extractMessageBody(text: String): String {
        var result = text.trim()

        // Strip leading message/action keywords
        // We use a broader regex and handle multiple occurrences
        val triggerWords = listOf("msg", "message", "text", "karo", "kro", "bhejo", "bhej", "do", "saying", "that", "ki", "batao", "bol", "bolo", "bolna", "kaho", "keh", "likh", "likho", "example")
        val triggerRegex = Regex("^(?:${triggerWords.joinToString("|")})\\s+", RegexOption.IGNORE_CASE)
        
        var previous: String
        do {
            previous = result
            result = result.replace(triggerRegex, "").trim()
        } while (result != previous)

        // If 'ki', 'that', 'saying' or 'say' is in the middle, content is after it
        val delimiters = listOf(" ki ", " saying ", " that ", " bol ", " bolo ", " bolna ", " kaho ", " keh do ", " likh do ", " likh ")
        for (delim in delimiters) {
            val lowerResult = result.lowercase()
            val dIdx = lowerResult.indexOf(delim)
            if (dIdx != -1) {
                val candidate = result.substring(dIdx + delim.length).trim()
                if (candidate.isNotEmpty()) return candidate
            }
        }

        return result
    }

    private fun extractTime(text: String): String? {
        val regex = Regex("(\\d{1,2})[:\\s]*(\\d{2})?\\s*(am|pm)?", RegexOption.IGNORE_CASE)
        val match = regex.find(text) ?: return null

        var hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = if (match.groupValues[2].isEmpty()) 0 else (match.groupValues[2].toIntOrNull() ?: return null)
        if (hour > 23 || minute > 59) return null
        val amPm = match.groupValues[3].lowercase()

        if ((amPm == "pm") && (hour < 12)) hour += 12
        if ((amPm == "am") && (hour == 12)) hour = 0
        if (hour !in 0..23) return null

        return String.format(java.util.Locale.US, "%02d:%02d", hour, minute)
    }

    internal fun extractSeconds(text: String): Int? {
        val numberRegex = Regex("(\\d+)")
        val match = numberRegex.find(text) ?: return null
        val number = match.groupValues[1].toLongOrNull() ?: return null
        val multiplier = when {
            text.contains("hour") || text.contains("ghanta") -> 3600L
            text.contains("minute") || text.contains("min") -> 60L
            else -> 1L
        }
        return (number.coerceAtMost(Int.MAX_VALUE / multiplier) * multiplier).toInt()
    }
}
