package com.maxai.jarvis.data.remote

import androidx.annotation.VisibleForTesting
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.util.PiiMaskingEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSource
import timber.log.Timber
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed class GeminiApiException(
    message: String,
    val httpCode: Int? = null,
    val apiStatus: String? = null,
    cause: Throwable? = null
) : Exception(message, cause)

class GeminiInvalidApiKeyException(
    message: String,
    httpCode: Int? = null,
    apiStatus: String? = null,
    cause: Throwable? = null
) : GeminiApiException(message, httpCode, apiStatus, cause)

class GeminiModelUnavailableException(
    val modelName: String,
    message: String,
    httpCode: Int? = null,
    apiStatus: String? = null,
    cause: Throwable? = null
) : GeminiApiException(message, httpCode, apiStatus, cause)

class GeminiQuotaExceededException(
    message: String,
    val retryAfterMs: Long? = null,
    httpCode: Int? = 429,
    apiStatus: String? = "RESOURCE_EXHAUSTED",
    cause: Throwable? = null
) : GeminiApiException(message, httpCode, apiStatus, cause)

class GeminiTransientException(
    message: String,
    httpCode: Int? = null,
    apiStatus: String? = null,
    cause: Throwable? = null
) : GeminiApiException(message, httpCode, apiStatus, cause)

data class GeminiGenerationResult(
    val text: String,
    val modelName: String
)

data class GeminiKeyVerificationResult(
    val modelName: String,
    val discoveredModels: List<String>
)

sealed interface GeminiStreamEvent {
    data class Started(val modelName: String) : GeminiStreamEvent
    data class Chunk(val text: String) : GeminiStreamEvent
    data class Completed(val fullText: String, val modelName: String) : GeminiStreamEvent
}

data class GeminiContentTurn(
    val role: String,
    val text: String
)

internal data class SseChunkData(
    val text: String,
    val finishReason: String? = null
)

private enum class ModelHealthReason {
    UNAVAILABLE_404,
    QUOTA_429,
    TRANSIENT_5XX
}

private data class ModelCooldown(
    val expiresAtMs: Long,
    val reason: ModelHealthReason
)

/**
 * Direct REST v1beta Gemini client using OkHttp + resilient Gson tree parsing.
 *
 * Replaces the deprecated `com.google.ai.client.generativeai` SDK so:
 * 1. Missing/optional Google error fields (like `GRpcError.details`) never crash parsing.
 * 2. Live `GET /v1beta/models` discovery tracks active models (e.g. `gemini-3.5-flash-lite`)
 *    across future Google deprecations automatically without shipping an app update.
 * 3. Per-model 404 quarantine + per-key 429 cooldown + `Retry-After <= 8s` backoff +
 *    25s deadline + 2-hop `MAX_TOKENS` auto-continue with overlap deduplication.
 */
@Singleton
class GeminiRestClient private constructor(
    private val httpClient: OkHttpClient,
    private val streamClient: OkHttpClient,
    private val baseUrl: String,
    private val clockMs: () -> Long,
    private val retryBackoffMs: Long,
    private val delayFn: suspend (Long) -> Unit
) {

    @Inject
    constructor() : this(
        httpClient = defaultOkHttpClient(readTimeoutSec = 20L),
        streamClient = defaultOkHttpClient(readTimeoutSec = 25L),
        baseUrl = DEFAULT_BASE_URL,
        clockMs = System::currentTimeMillis,
        retryBackoffMs = 350L,
        delayFn = { ms -> delay(ms) }
    )

    @VisibleForTesting
    internal constructor(
        client: OkHttpClient,
        baseUrl: String = DEFAULT_BASE_URL,
        clockMs: () -> Long = System::currentTimeMillis,
        retryBackoffMs: Long = 0L
    ) : this(
        httpClient = client,
        streamClient = client,
        baseUrl = baseUrl.trimEnd('/'),
        clockMs = clockMs,
        retryBackoffMs = retryBackoffMs,
        delayFn = { ms -> if (ms > 0L) delay(ms) }
    )

    @VisibleForTesting
    internal constructor(
        client: OkHttpClient,
        baseUrl: String = DEFAULT_BASE_URL,
        clockMs: () -> Long = System::currentTimeMillis,
        retryBackoffMs: Long = 0L,
        delayFn: suspend (Long) -> Unit
    ) : this(
        httpClient = client,
        streamClient = client,
        baseUrl = baseUrl.trimEnd('/'),
        clockMs = clockMs,
        retryBackoffMs = retryBackoffMs,
        delayFn = delayFn
    )

    private val modelHealth = ConcurrentHashMap<String, ModelCooldown>()
    private val discoveryMutex = Mutex()
    @Volatile
    private var lastLiveDiscoveryAttemptMs: Long = 0L

    /**
     * Verifies an API key by first querying `GET /v1beta/models` (discovering live models)
     * and then executing a real minimal `generateContent` ping across top healthy candidates.
     * Does not mutate [keyManager] until verification succeeds so invalid keys never overwrite saved state.
     */
    suspend fun verifyAndDiscoverModel(
        apiKey: String,
        preferredCandidates: List<String> = emptyList()
    ): GeminiKeyVerificationResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotBlank()) { "API key cannot be blank." }

        val discovered = runCatching {
            discoverModels(cleanKey, keyManager = null, forceRefresh = true)
        }.onFailure { e ->
            if (e is CancellationException) throw e
            if (e is GeminiInvalidApiKeyException) throw e
            Timber.w("Live /models discovery during key check fell back to seed list: ${e.message}")
        }.getOrDefault(emptyList())

        val candidates = mergeCandidates(
            preferred = discovered.ifEmpty { preferredCandidates },
            seed = GeminiKeyManager.GEMINI_MODEL_PIPELINE
        )

        var firstFailure: Throwable? = null
        for (modelName in candidates) {
            try {
                val reply = requestGenerateContent(
                    apiKey = cleanKey,
                    modelName = modelName,
                    prompt = "Reply strictly with OK."
                )
                if (reply.isNotBlank()) {
                    clearModelCooldown(modelName, cleanKey)
                    val catalog = if (discovered.isNotEmpty()) {
                        (listOf(modelName) + discovered).distinct()
                    } else {
                        listOf(modelName)
                    }
                    return@withContext GeminiKeyVerificationResult(
                        modelName = modelName,
                        discoveredModels = catalog
                    )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (invalid: GeminiInvalidApiKeyException) {
                throw invalid
            } catch (e: GeminiModelUnavailableException) {
                markUnavailable(modelName, e, keyManager = null)
                if (firstFailure == null) firstFailure = e
            } catch (e: GeminiQuotaExceededException) {
                markRateLimited(modelName, cleanKey, e.retryAfterMs)
                if (firstFailure == null) firstFailure = e
            } catch (e: Exception) {
                if (firstFailure == null) firstFailure = e
                Timber.w("Verification ping on '$modelName' failed: ${e.message}")
            }
        }

        throw (firstFailure ?: GeminiTransientException("No responsive Gemini model available right now."))
    }

    /**
     * Generates a complete text response with automatic 404/429/5xx model failover,
     * multi-key rotation, bounded `Retry-After <= 8s` wait, 25s total deadline, and
     * self-healing live `/v1beta/models` refresh.
     */
    suspend fun generateContent(
        apiKey: String,
        prompt: String,
        keyManager: GeminiKeyManager? = null,
        temperature: Float? = null,
        maxOutputTokens: Int? = null
    ): GeminiGenerationResult = withContext(Dispatchers.IO) {
        val candidateKeys = resolveCandidateKeys(apiKey, keyManager)
        generateContentResilient(
            apiKeys = candidateKeys,
            prompt = prompt,
            keyManager = keyManager,
            temperature = temperature,
            maxOutputTokens = maxOutputTokens,
            totalDeadlineMs = DEFAULT_TOTAL_DEADLINE_MS
        )
    }

    suspend fun generateContentResilient(
        apiKeys: List<String>,
        prompt: String,
        keyManager: GeminiKeyManager? = null,
        systemInstruction: String? = null,
        turns: List<GeminiContentTurn>? = null,
        temperature: Float? = null,
        maxOutputTokens: Int? = null,
        totalDeadlineMs: Long = DEFAULT_TOTAL_DEADLINE_MS,
        allowInlineQuotaWait: Boolean = true,
        hasExternalFallback: Boolean = false
    ): GeminiGenerationResult = withContext(Dispatchers.IO) {
        val keys = apiKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (keys.isEmpty()) {
            throw GeminiInvalidApiKeyException("Gemini API key is empty.")
        }

        val deadlineAtMs = clockMs() + totalDeadlineMs.coerceAtLeast(1_000L)
        val locallyInvalidKeys = mutableSetOf<String>()
        var lastError: Throwable? = null
        var invalidKeyError: GeminiInvalidApiKeyException? = null
        var validKeyCount = 0
        var didInlineQuotaWait = false
        var keepTrying = true

        while (keepTrying) {
            keepTrying = false
            var shortestRetryMs: Long? = null
            var hitQuotaThisPass = false
            validKeyCount = 0

            for ((keyIdx, cleanKey) in keys.withIndex()) {
                if (clockMs() >= deadlineAtMs) break
                val isQuarantinedInvalid = cleanKey in locallyInvalidKeys ||
                    (keyManager?.isKeyInvalid(cleanKey, clockMs()) == true)
                if (isQuarantinedInvalid) {
                    if (invalidKeyError == null) {
                        invalidKeyError = GeminiInvalidApiKeyException(
                            "API key was rejected as invalid. Check the pasted key in Google AI Studio."
                        )
                    }
                    continue
                }

                val queue = buildCandidateQueue(keyManager)
                var didRefreshCatalog = false
                var keyInvalid = false
                var idx = 0
                var modelHops = 0
                val maxModelHops = if (hasExternalFallback) MAX_MODEL_HOPS_WITH_FALLBACK else Int.MAX_VALUE
                val displaySlot = resolveKeySlotIndex(cleanKey, keyIdx, keyManager)

                while (idx < queue.size && modelHops < maxModelHops && clockMs() < deadlineAtMs) {
                    val modelName = queue[idx++]
                    if (isModelCoolingDown(modelName, cleanKey)) continue
                    modelHops++

                    val hasOtherHealthyKey = hasHealthyRemainingKey(keys, keyIdx, locallyInvalidKeys, keyManager)
                    val isLastCandidate = !hasOtherHealthyKey && idx >= queue.size && !hasExternalFallback
                    try {
                        val text = executeWithTransientRetry(allowRetry = isLastCandidate) {
                            requestGenerateContent(
                                apiKey = cleanKey,
                                modelName = modelName,
                                prompt = prompt,
                                temperature = temperature,
                                maxOutputTokens = maxOutputTokens,
                                systemInstruction = systemInstruction,
                                turns = turns
                            )
                        }
                        if (text.isNotBlank()) {
                            clearModelCooldown(modelName, cleanKey)
                            keyManager?.clearKeyCooldown(cleanKey)
                            runCatching { keyManager?.saveWorkingModel(modelName) }
                            return@withContext GeminiGenerationResult(
                                text = text,
                                modelName = formatDisplayModelName(modelName, displaySlot)
                            )
                        }
                    } catch (c: CancellationException) {
                        throw c
                    } catch (invalid: GeminiInvalidApiKeyException) {
                        invalidKeyError = invalid
                        locallyInvalidKeys.add(cleanKey)
                        keyManager?.markKeyInvalid(cleanKey, nowMs = clockMs())
                        keyInvalid = true
                        break
                    } catch (unavailable: GeminiModelUnavailableException) {
                        lastError = unavailable
                        markUnavailable(modelName, unavailable, keyManager)
                        if (!didRefreshCatalog) {
                            didRefreshCatalog = true
                            appendLiveDiscoveredModels(cleanKey, keyManager, queue, cleanKey)
                        }
                    } catch (quota: GeminiQuotaExceededException) {
                        lastError = quota
                        hitQuotaThisPass = true
                        val holdMs = (quota.retryAfterMs ?: DEFAULT_QUOTA_COOLDOWN_MS).coerceIn(5_000L, 180_000L)
                        markRateLimited(modelName, cleanKey, holdMs)
                        keyManager?.markKeyRateLimited(cleanKey, holdMs, clockMs())
                        val r = quota.retryAfterMs
                        if (r != null && (shortestRetryMs == null || r < shortestRetryMs)) {
                            shortestRetryMs = r
                        }
                        // Rotate straight to a healthy backup key instead of hammering remaining models on the throttled key.
                        if (hasOtherHealthyKey) {
                            break
                        }
                    } catch (e: Exception) {
                        lastError = e
                        markTransientFailure(modelName, cleanKey)
                        Timber.w("Gemini generateContent failed on '$modelName': ${PiiMaskingEngine.sanitizeDiagnostics(e.message)}")
                    }
                }
                if (!keyInvalid) validKeyCount++
            }

            if (validKeyCount == 0 && invalidKeyError != null) {
                throw invalidKeyError
            }

            val remainingMs = deadlineAtMs - clockMs()
            val retryWait = shortestRetryMs
            if (allowInlineQuotaWait &&
                !didInlineQuotaWait &&
                hitQuotaThisPass &&
                retryWait != null &&
                retryWait <= MAX_INLINE_RETRY_AFTER_MS &&
                remainingMs > retryWait + 500L
            ) {
                didInlineQuotaWait = true
                delayFn(retryWait)
                clearQuotaCooldownsForKeys(keys)
                keepTrying = true
            }
        }

        // Last-ditch bypass of cooldowns once if everything was pre-cooled from an earlier transient blip
        if (lastError == null && invalidKeyError == null && clockMs() < deadlineAtMs) {
            for ((keyIdx, cleanKey) in keys.withIndex()) {
                val displaySlot = resolveKeySlotIndex(cleanKey, keyIdx, keyManager)
                for (modelName in GeminiKeyManager.GEMINI_MODEL_PIPELINE) {
                    if (clockMs() >= deadlineAtMs) break
                    try {
                        val text = requestGenerateContent(
                            apiKey = cleanKey,
                            modelName = modelName,
                            prompt = prompt,
                            temperature = temperature,
                            maxOutputTokens = maxOutputTokens,
                            systemInstruction = systemInstruction,
                            turns = turns
                        )
                        if (text.isNotBlank()) {
                            clearModelCooldown(modelName, cleanKey)
                            keyManager?.clearKeyCooldown(cleanKey)
                            runCatching { keyManager?.saveWorkingModel(modelName) }
                            return@withContext GeminiGenerationResult(
                                text = text,
                                modelName = formatDisplayModelName(modelName, displaySlot)
                            )
                        }
                    } catch (c: CancellationException) {
                        throw c
                    } catch (invalid: GeminiInvalidApiKeyException) {
                        lastError = invalid
                        locallyInvalidKeys.add(cleanKey)
                        keyManager?.markKeyInvalid(cleanKey, nowMs = clockMs())
                        break
                    } catch (e: Exception) {
                        lastError = e
                    }
                }
            }
        }

        throw (lastError ?: invalidKeyError ?: GeminiTransientException("Unable to reach Gemini right now."))
    }

    /**
     * Cold [Flow] streaming SSE chunks (`:streamGenerateContent?alt=sse`) token-by-token on IO.
     * Supports multi-key 429 rotation, `Retry-After <= 8s` wait, 25s request deadline,
     * and up to 2 automatic `MAX_TOKENS` continuations with overlap deduplication.
     */
    fun streamGenerateContentFlow(
        apiKey: String,
        prompt: String,
        keyManager: GeminiKeyManager? = null
    ): Flow<GeminiStreamEvent> = streamGenerateContentResilientFlow(
        apiKeys = resolveCandidateKeys(apiKey, keyManager),
        prompt = prompt,
        keyManager = keyManager
    )

    fun streamGenerateContentResilientFlow(
        apiKeys: List<String>,
        prompt: String,
        keyManager: GeminiKeyManager? = null,
        systemInstruction: String? = null,
        turns: List<GeminiContentTurn>? = null,
        maxOutputTokens: Int? = null,
        totalDeadlineMs: Long = DEFAULT_TOTAL_DEADLINE_MS,
        allowInlineQuotaWait: Boolean = true,
        hasExternalFallback: Boolean = false
    ): Flow<GeminiStreamEvent> = flow {
        val keys = apiKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (keys.isEmpty()) {
            throw GeminiInvalidApiKeyException("Gemini API key is empty.")
        }

        val deadlineAtMs = clockMs() + totalDeadlineMs.coerceAtLeast(1_000L)
        val locallyInvalidKeys = mutableSetOf<String>()
        val accumulated = StringBuilder()
        var emittedStart = false
        var activeModelLabel = ""

        for (hop in 0..MAX_CONTINUATION_HOPS) {
            if (hop > 0 && clockMs() >= deadlineAtMs) {
                break
            }
            val hopPrompt = if (hop == 0) {
                prompt
            } else {
                buildContinuationPrompt(accumulated.toString())
            }
            val hopSystem = systemInstruction
            val hopTurns = if (hop == 0) turns else null

            var hopCompleted = false
            var hopFinishReason: String? = null
            var didInlineQuotaWait = false
            var lastError: Throwable? = null

            while (!hopCompleted) {
                var shortestRetryMs: Long? = null
                var hitQuotaThisPass = false
                var invalidKeyError: GeminiInvalidApiKeyException? = null
                var validKeyCount = 0

                keyLoop@ for ((keyIdx, cleanKey) in keys.withIndex()) {
                    if (clockMs() >= deadlineAtMs) break@keyLoop
                    val isQuarantinedInvalid = cleanKey in locallyInvalidKeys ||
                        (keyManager?.isKeyInvalid(cleanKey, clockMs()) == true)
                    if (isQuarantinedInvalid) {
                        if (invalidKeyError == null) {
                            invalidKeyError = GeminiInvalidApiKeyException(
                                "API key was rejected as invalid. Check the pasted key in Google AI Studio."
                            )
                        }
                        continue@keyLoop
                    }

                    val queue = buildCandidateQueue(keyManager)
                    var didRefreshCatalog = false
                    var keyInvalid = false
                    var idx = 0
                    var modelHops = 0
                    val maxModelHops = if (hasExternalFallback) MAX_MODEL_HOPS_WITH_FALLBACK else Int.MAX_VALUE
                    val displaySlot = resolveKeySlotIndex(cleanKey, keyIdx, keyManager)

                    while (idx < queue.size && modelHops < maxModelHops && clockMs() < deadlineAtMs) {
                        val modelName = queue[idx++]
                        if (isModelCoolingDown(modelName, cleanKey)) continue
                        modelHops++

                        val displayModelLabel = formatDisplayModelName(modelName, displaySlot)
                        val hasOtherHealthyKey = hasHealthyRemainingKey(keys, keyIdx, locallyInvalidKeys, keyManager)
                        val hopBuffer = StringBuilder()
                        val pendingOverlapBuffer = StringBuilder()
                        var hopEmittedToAccumulated = false
                        var needOverlapFlush = hop > 0

                        suspend fun flushOverlapPrefixIfReady(force: Boolean) {
                            if (!needOverlapFlush) return
                            if (!force && pendingOverlapBuffer.length < CONTINUATION_OVERLAP_BUFFER_CHARS) return
                            val delta = computeNonOverlappingContinuationSuffix(
                                accumulated = accumulated.toString(),
                                continuation = pendingOverlapBuffer.toString()
                            )
                            needOverlapFlush = false
                            pendingOverlapBuffer.setLength(0)
                            if (delta.isNotEmpty()) {
                                if (!emittedStart) {
                                    emittedStart = true
                                    activeModelLabel = displayModelLabel
                                    emit(GeminiStreamEvent.Started(displayModelLabel))
                                }
                                accumulated.append(delta)
                                hopBuffer.append(delta)
                                hopEmittedToAccumulated = true
                                emit(GeminiStreamEvent.Chunk(delta))
                            }
                        }

                        try {
                            val finishReason = streamSseRequest(
                                apiKey = cleanKey,
                                modelName = modelName,
                                prompt = hopPrompt,
                                maxOutputTokens = maxOutputTokens,
                                systemInstruction = hopSystem,
                                turns = hopTurns
                            ) { chunk ->
                                if (chunk.isNotEmpty()) {
                                    if (needOverlapFlush) {
                                        pendingOverlapBuffer.append(chunk)
                                        flushOverlapPrefixIfReady(force = false)
                                    } else {
                                        if (!emittedStart) {
                                            emittedStart = true
                                            activeModelLabel = displayModelLabel
                                            emit(GeminiStreamEvent.Started(displayModelLabel))
                                        }
                                        accumulated.append(chunk)
                                        hopBuffer.append(chunk)
                                        hopEmittedToAccumulated = true
                                        emit(GeminiStreamEvent.Chunk(chunk))
                                    }
                                }
                            }
                            flushOverlapPrefixIfReady(force = true)

                            if (hopEmittedToAccumulated || accumulated.isNotEmpty()) {
                                clearModelCooldown(modelName, cleanKey)
                                keyManager?.clearKeyCooldown(cleanKey)
                                activeModelLabel = displayModelLabel
                                runCatching { keyManager?.saveWorkingModel(modelName) }
                                hopFinishReason = finishReason
                                hopCompleted = true
                                break@keyLoop
                            }
                        } catch (c: CancellationException) {
                            throw c
                        } catch (invalid: GeminiInvalidApiKeyException) {
                            invalidKeyError = invalid
                            locallyInvalidKeys.add(cleanKey)
                            keyManager?.markKeyInvalid(cleanKey, nowMs = clockMs())
                            keyInvalid = true
                            if (emittedStart) {
                                throw StreamAwareException(invalid, true)
                            }
                            break
                        } catch (unavailable: GeminiModelUnavailableException) {
                            lastError = unavailable
                            markUnavailable(modelName, unavailable, keyManager)
                            if (emittedStart) {
                                throw StreamAwareException(unavailable, true)
                            }
                            if (!didRefreshCatalog) {
                                didRefreshCatalog = true
                                appendLiveDiscoveredModels(cleanKey, keyManager, queue, cleanKey)
                            }
                        } catch (quota: GeminiQuotaExceededException) {
                            lastError = quota
                            hitQuotaThisPass = true
                            val holdMs = (quota.retryAfterMs ?: DEFAULT_QUOTA_COOLDOWN_MS).coerceIn(5_000L, 180_000L)
                            markRateLimited(modelName, cleanKey, holdMs)
                            keyManager?.markKeyRateLimited(cleanKey, holdMs, clockMs())
                            val r = quota.retryAfterMs
                            if (r != null && (shortestRetryMs == null || r < shortestRetryMs)) {
                                shortestRetryMs = r
                            }
                            if (emittedStart) {
                                throw StreamAwareException(quota, true)
                            }
                            // Rotate straight to a healthy backup key instead of hammering remaining models on the throttled key.
                            if (hasOtherHealthyKey) {
                                break
                            }
                        } catch (e: Exception) {
                            lastError = e
                            markTransientFailure(modelName, cleanKey)
                            Timber.w("Gemini stream '$modelName' failed (emitted=$emittedStart): ${PiiMaskingEngine.sanitizeDiagnostics(e.message)}")
                            if (emittedStart) {
                                throw StreamAwareException(e, true)
                            }
                        }
                    }
                    if (!keyInvalid) validKeyCount++
                }

                if (hopCompleted) break

                if (validKeyCount == 0 && invalidKeyError != null && !emittedStart) {
                    throw invalidKeyError
                }

                val remainingMs = deadlineAtMs - clockMs()
                val retryWait = shortestRetryMs
                if (allowInlineQuotaWait &&
                    !emittedStart &&
                    !didInlineQuotaWait &&
                    hitQuotaThisPass &&
                    retryWait != null &&
                    retryWait <= MAX_INLINE_RETRY_AFTER_MS &&
                    remainingMs > retryWait + 500L
                ) {
                    didInlineQuotaWait = true
                    delayFn(retryWait)
                    clearQuotaCooldownsForKeys(keys)
                    continue
                }

                if (emittedStart && hop > 0 && accumulated.isNotEmpty()) {
                    // Best-effort continuation failed gracefully; finalize existing full text cleanly
                    hopCompleted = true
                    hopFinishReason = "STOP"
                    break
                }

                throw (lastError ?: invalidKeyError ?: GeminiTransientException("Unable to reach Gemini right now."))
            }

            val shouldAutoContinue =
                hopFinishReason.equals("MAX_TOKENS", ignoreCase = true) &&
                    hop < MAX_CONTINUATION_HOPS &&
                    accumulated.isNotEmpty() &&
                    clockMs() < deadlineAtMs - 1_500L

            if (!shouldAutoContinue) {
                break
            }
        }

        if (emittedStart && accumulated.isNotEmpty()) {
            emit(GeminiStreamEvent.Completed(accumulated.toString(), activeModelLabel))
        } else {
            throw GeminiTransientException("Unable to reach Gemini right now.")
        }
    }.flowOn(Dispatchers.IO)

    suspend fun streamGenerateContent(
        apiKey: String,
        prompt: String,
        keyManager: GeminiKeyManager? = null,
        onChunk: suspend (chunk: String) -> Unit
    ): String {
        var winningModel = ""
        streamGenerateContentFlow(apiKey, prompt, keyManager).collect { event ->
            when (event) {
                is GeminiStreamEvent.Started -> winningModel = event.modelName
                is GeminiStreamEvent.Chunk -> onChunk(event.text)
                is GeminiStreamEvent.Completed -> winningModel = event.modelName
            }
        }
        return winningModel
    }

    /**
     * Queries `GET /v1beta/models` (following `nextPageToken` up to 5 pages), keeps `generateContent`
     * chat-capable models, ranks newest/fastest versions first, and caches in [GeminiKeyManager].
     */
    suspend fun discoverModels(
        apiKey: String,
        keyManager: GeminiKeyManager? = null,
        forceRefresh: Boolean = false
    ): List<String> = withContext(Dispatchers.IO) {
        val now = clockMs()
        if (!forceRefresh && keyManager != null && !keyManager.needsModelDiscovery(now)) {
            val cached = keyManager.getCachedDiscoveredModels()
            if (cached.isNotEmpty()) return@withContext cached
        }

        discoveryMutex.withLock {
            val lockNow = clockMs()
            if (!forceRefresh && (lockNow - lastLiveDiscoveryAttemptMs) < DISCOVERY_DEBOUNCE_MS) {
                val cached = keyManager?.getCachedDiscoveredModels().orEmpty()
                if (cached.isNotEmpty()) return@withLock cached
            }
            lastLiveDiscoveryAttemptMs = lockNow

            val collected = mutableListOf<String>()
            var pageToken: String? = null
            var pages = 0

            do {
                val urlBuilder = StringBuilder("$baseUrl/models?pageSize=100")
                if (!pageToken.isNullOrBlank()) {
                    urlBuilder.append("&pageToken=")
                    urlBuilder.append(URLEncoder.encode(pageToken, StandardCharsets.UTF_8.name()))
                }
                val request = Request.Builder()
                    .url(urlBuilder.toString())
                    .header("x-goog-api-key", apiKey)
                    .get()
                    .build()

                val bodyStr = httpClient.newCall(request).awaitResponse().use { response ->
                    val raw = response.body.string()
                    if (!response.isSuccessful) {
                        throw parseErrorPayload(response.code, raw, response.headers, modelName = null)
                    }
                    raw
                }

                val root = parseJsonObject(bodyStr) ?: break
                val modelsArr = root.optArray("models")
                if (modelsArr != null) {
                    for (element in modelsArr) {
                        val modelObj = element.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                        val methods = modelObj.optArray("supportedGenerationMethods")
                            ?.mapNotNull { it.takeIf { p -> p.isJsonPrimitive }?.asString }
                            .orEmpty()
                        if ("generateContent" !in methods) continue

                        val rawName = modelObj.optString("name")?.removePrefix("models/")?.trim().orEmpty()
                        if (rawName.isNotEmpty() && isInteractiveChatModel(rawName)) {
                            collected.add(rawName)
                        }
                    }
                }
                pageToken = root.optString("nextPageToken")
                pages++
            } while (!pageToken.isNullOrBlank() && pages < MAX_MODEL_PAGES)

            val ranked = rankDiscoveredModels(collected)
            if (ranked.isNotEmpty()) {
                runCatching { keyManager?.cacheDiscoveredModels(ranked, clockMs()) }
            }
            ranked
        }
    }

    @VisibleForTesting
    internal fun resetHealthForTest() {
        modelHealth.clear()
        lastLiveDiscoveryAttemptMs = 0L
    }

    private fun buildCandidateQueue(
        keyManager: GeminiKeyManager?
    ): MutableList<String> {
        // Avoid blocking hot-path chat turns on GET /v1beta/models; live refresh runs lazily on 404.
        val localOrder = keyManager?.getOrderedModelPipeline() ?: GeminiKeyManager.GEMINI_MODEL_PIPELINE
        return localOrder.toMutableList()
    }

    private fun hasHealthyRemainingKey(
        keys: List<String>,
        currentIndex: Int,
        locallyInvalidKeys: Set<String>,
        keyManager: GeminiKeyManager?
    ): Boolean {
        val now = clockMs()
        for (i in (currentIndex + 1) until keys.size) {
            val candidate = keys[i]
            if (candidate in locallyInvalidKeys) continue
            if (keyManager?.isKeyCoolingDown(candidate, now) == true) continue
            return true
        }
        return false
    }

    private fun resolveKeySlotIndex(
        apiKey: String,
        fallbackLoopIndex: Int,
        keyManager: GeminiKeyManager?
    ): Int {
        val slot = keyManager?.getKeyIndexLabel(apiKey) ?: -1
        return if (slot >= 0) slot else fallbackLoopIndex
    }

    private fun formatDisplayModelName(modelName: String, keySlotIndex: Int): String =
        if (keySlotIndex > 0) "$modelName (backup #$keySlotIndex)" else modelName

    private suspend fun appendLiveDiscoveredModels(
        apiKey: String,
        keyManager: GeminiKeyManager?,
        queue: MutableList<String>,
        cooldownKey: String = apiKey
    ) {
        val discovered = runCatching {
            discoverModels(apiKey, keyManager, forceRefresh = true)
        }.onFailure { e ->
            if (e is CancellationException) throw e
            if (e is GeminiInvalidApiKeyException) throw e
        }.getOrDefault(emptyList())

        for (candidate in discovered) {
            if (candidate !in queue && !isModelCoolingDown(candidate, cooldownKey)) {
                queue.add(candidate)
            }
        }
    }

    private suspend fun <T> executeWithTransientRetry(
        allowRetry: Boolean,
        block: suspend () -> T
    ): T {
        return try {
            block()
        } catch (transient: GeminiTransientException) {
            if (!allowRetry) throw transient
            if (retryBackoffMs > 0L) delayFn(retryBackoffMs)
            block()
        }
    }

    private suspend fun requestGenerateContent(
        apiKey: String,
        modelName: String,
        prompt: String,
        temperature: Float? = null,
        maxOutputTokens: Int? = null,
        systemInstruction: String? = null,
        turns: List<GeminiContentTurn>? = null
    ): String {
        val bodyJson = buildGenerateRequestJson(
            prompt = prompt,
            temperature = temperature,
            maxOutputTokens = maxOutputTokens,
            systemInstruction = systemInstruction,
            turns = turns
        )
        val encodedModel = encodeModelPathSegment(modelName)
        val request = Request.Builder()
            .url("$baseUrl/models/$encodedModel:generateContent")
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return httpClient.newCall(request).awaitResponse().use { response ->
            val raw = response.body.string()
            if (!response.isSuccessful) {
                throw parseErrorPayload(response.code, raw, response.headers, modelName = modelName)
            }
            extractTextFromResponseJson(raw)
        }
    }

    private suspend fun streamSseRequest(
        apiKey: String,
        modelName: String,
        prompt: String,
        maxOutputTokens: Int? = null,
        systemInstruction: String? = null,
        turns: List<GeminiContentTurn>? = null,
        onChunk: suspend (String) -> Unit
    ): String? {
        val bodyJson = buildGenerateRequestJson(
            prompt = prompt,
            maxOutputTokens = maxOutputTokens,
            systemInstruction = systemInstruction,
            turns = turns
        )
        val encodedModel = encodeModelPathSegment(modelName)
        val request = Request.Builder()
            .url("$baseUrl/models/$encodedModel:streamGenerateContent?alt=sse")
            .header("x-goog-api-key", apiKey)
            .header("Accept", "text/event-stream")
            .header("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        var lastFinishReason: String? = null
        streamClient.newCall(request).awaitResponse().use { response ->
            if (!response.isSuccessful) {
                val rawErr = response.body.string()
                throw parseErrorPayload(response.code, rawErr, response.headers, modelName = modelName)
            }
            val source: BufferedSource = response.body.source()
            val eventData = StringBuilder()

            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                when {
                    line.isEmpty() -> {
                        if (eventData.isNotEmpty()) {
                            val payload = eventData.toString().trim()
                            eventData.setLength(0)
                            if (payload.isNotEmpty() && payload != "[DONE]") {
                                val chunkData = extractChunkDataFromResponseJson(payload)
                                if (!chunkData.finishReason.isNullOrBlank()) {
                                    lastFinishReason = chunkData.finishReason
                                }
                                if (chunkData.text.isNotEmpty()) onChunk(chunkData.text)
                            }
                        }
                    }
                    line.startsWith("data:") -> {
                        if (eventData.isNotEmpty()) eventData.append('\n')
                        eventData.append(line.removePrefix("data:").trim())
                    }
                }
            }

            if (eventData.isNotEmpty()) {
                val payload = eventData.toString().trim()
                if (payload.isNotEmpty() && payload != "[DONE]") {
                    val chunkData = extractChunkDataFromResponseJson(payload)
                    if (!chunkData.finishReason.isNullOrBlank()) {
                        lastFinishReason = chunkData.finishReason
                    }
                    if (chunkData.text.isNotEmpty()) onChunk(chunkData.text)
                }
            }
        }
        return lastFinishReason
    }

    private fun resolveCandidateKeys(apiKey: String, keyManager: GeminiKeyManager?): List<String> {
        val extras = runCatching { keyManager?.getAllApiKeys(clockMs()) }.getOrNull().orEmpty()
        return (listOf(apiKey.trim()) + extras).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    private fun quotaHealthKey(modelName: String, apiKey: String): String =
        "${keyHealthTag(apiKey)}:$modelName"

    private fun isModelCoolingDown(modelName: String, apiKey: String? = null): Boolean {
        val now = clockMs()
        val unavailableEntry = modelHealth[modelName]
        if (unavailableEntry != null) {
            if (now >= unavailableEntry.expiresAtMs) {
                modelHealth.remove(modelName, unavailableEntry)
            } else {
                return true
            }
        }
        if (!apiKey.isNullOrBlank()) {
            val scopedKey = quotaHealthKey(modelName, apiKey)
            val scopedEntry = modelHealth[scopedKey]
            if (scopedEntry != null) {
                if (now >= scopedEntry.expiresAtMs) {
                    modelHealth.remove(scopedKey, scopedEntry)
                } else {
                    return true
                }
            }
        }
        return false
    }

    private fun clearModelCooldown(modelName: String, apiKey: String? = null) {
        modelHealth.remove(modelName)
        if (!apiKey.isNullOrBlank()) {
            modelHealth.remove(quotaHealthKey(modelName, apiKey))
        }
    }

    private fun clearQuotaCooldownsForKeys(keys: List<String>) {
        val tags = keys.map { "${keyHealthTag(it)}:" }
        val iterator = modelHealth.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.value.reason == ModelHealthReason.QUOTA_429 && tags.any { entry.key.startsWith(it) }) {
                iterator.remove()
            }
        }
    }

    private fun markUnavailable(
        modelName: String,
        error: GeminiModelUnavailableException,
        keyManager: GeminiKeyManager?
    ) {
        Timber.w("Quarantining unavailable Gemini model '$modelName' (${error.httpCode}): ${error.message}")
        modelHealth[modelName] = ModelCooldown(
            expiresAtMs = clockMs() + UNAVAILABLE_COOLDOWN_MS,
            reason = ModelHealthReason.UNAVAILABLE_404
        )
        runCatching { keyManager?.invalidateModel(modelName) }
    }

    private fun markRateLimited(modelName: String, apiKey: String, retryAfterMs: Long?) {
        val delayMs = (retryAfterMs ?: DEFAULT_QUOTA_COOLDOWN_MS).coerceIn(5_000L, 180_000L)
        Timber.w("Rate-limited Gemini model '$modelName', cooling down for ${delayMs}ms")
        modelHealth[quotaHealthKey(modelName, apiKey)] = ModelCooldown(
            expiresAtMs = clockMs() + delayMs,
            reason = ModelHealthReason.QUOTA_429
        )
    }

    private fun markTransientFailure(modelName: String, apiKey: String) {
        modelHealth[quotaHealthKey(modelName, apiKey)] = ModelCooldown(
            expiresAtMs = clockMs() + TRANSIENT_COOLDOWN_MS,
            reason = ModelHealthReason.TRANSIENT_5XX
        )
    }

    /**
     * Wraps a streaming exception alongside whether partial text had already been emitted to UI.
     */
    internal class StreamAwareException(
        val original: Throwable,
        val hadEmittedOutput: Boolean
    ) : Exception(original.message, original)

    companion object {
        private const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val MAX_MODEL_PAGES = 5
        private const val DISCOVERY_DEBOUNCE_MS = 30_000L
        private const val UNAVAILABLE_COOLDOWN_MS = 24L * 60L * 60L * 1000L
        private const val DEFAULT_QUOTA_COOLDOWN_MS = 60_000L
        private const val TRANSIENT_COOLDOWN_MS = 15_000L
        internal const val DEFAULT_TOTAL_DEADLINE_MS = 25_000L
        internal const val MAX_INLINE_RETRY_AFTER_MS = 8_000L
        internal const val MAX_CONTINUATION_HOPS = 2
        internal const val MAX_MODEL_HOPS_WITH_FALLBACK = 3
        private const val CONTINUATION_OVERLAP_BUFFER_CHARS = 180

        private val EXCLUDED_MODEL_TOKENS = listOf(
            "embedding",
            "aqa",
            "imagen",
            "veo",
            "tts",
            "native-audio",
            "audio",
            "robotics",
            "computer-use",
            "deep-research",
            "customtools"
        )

        val shared: GeminiRestClient by lazy { GeminiRestClient() }

        private fun defaultOkHttpClient(readTimeoutSec: Long): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .retryOnConnectionFailure(false)
                .build()
        }

        private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { cancel() }
            enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) {
                        cont.resume(response)
                    } else {
                        response.close()
                    }
                }
            })
        }

        private fun encodeModelPathSegment(modelName: String): String {
            val clean = modelName.removePrefix("models/").trim()
            return URLEncoder.encode(clean, StandardCharsets.UTF_8.name()).replace("+", "%20")
        }

        internal fun buildGenerateRequestJson(
            prompt: String,
            temperature: Float? = null,
            maxOutputTokens: Int? = null,
            systemInstruction: String? = null,
            turns: List<GeminiContentTurn>? = null
        ): String {
            val contents = JsonArray()
            if (!turns.isNullOrEmpty()) {
                for (turn in turns) {
                    if (turn.text.isBlank()) continue
                    val role = if (turn.role.equals("model", ignoreCase = true) || turn.role.equals("assistant", ignoreCase = true)) {
                        "model"
                    } else {
                        "user"
                    }
                    contents.add(JsonObject().apply {
                        addProperty("role", role)
                        add("parts", JsonArray().apply { add(JsonObject().apply { addProperty("text", turn.text) }) })
                    })
                }
            }
            val part = JsonObject().apply { addProperty("text", prompt) }
            val parts = JsonArray().apply { add(part) }
            val content = JsonObject().apply {
                addProperty("role", "user")
                add("parts", parts)
            }
            contents.add(content)

            val root = JsonObject().apply {
                if (!systemInstruction.isNullOrBlank()) {
                    add("system_instruction", JsonObject().apply {
                        add("parts", JsonArray().apply { add(JsonObject().apply { addProperty("text", systemInstruction.trim()) }) })
                    })
                }
                add("contents", contents)
                if (temperature != null || maxOutputTokens != null) {
                    val genCfg = JsonObject()
                    if (temperature != null) genCfg.addProperty("temperature", temperature)
                    if (maxOutputTokens != null) genCfg.addProperty("maxOutputTokens", maxOutputTokens)
                    add("generationConfig", genCfg)
                }
            }
            return root.toString()
        }

        internal fun buildContinuationPrompt(accumulatedText: String): String {
            val tail = accumulatedText.takeLast(320).trimStart()
            return "Continue seamlessly from exact cutoff without repeating any prior text. " +
                "Previous ending:\n\"\"\"$tail\"\"\"\nContinue immediately:"
        }

        /**
         * Returns the suffix of [continuation] that does not overlap the tail of [accumulated].
         * Strips duplicated boundary phrases created by `MAX_TOKENS` auto-continuation hops.
         */
        internal fun computeNonOverlappingContinuationSuffix(
            accumulated: String,
            continuation: String
        ): String {
            if (accumulated.isEmpty() || continuation.isEmpty()) return continuation
            val accLower = accumulated
            val maxOverlap = minOf(accLower.length, continuation.length, 240)
            for (len in maxOverlap downTo 4) {
                val suffix = accLower.substring(accLower.length - len)
                if (continuation.startsWith(suffix)) {
                    val idxBefore = accLower.length - len - 1
                    val startsOnBoundary = len >= 8 || idxBefore < 0 || !accLower[idxBefore].isLetterOrDigit()
                    if (startsOnBoundary) {
                        return continuation.substring(len)
                    }
                }
            }
            // Handle leading whitespace difference when continuation restarts on trimmed suffix
            val trimmedCont = continuation.trimStart()
            if (trimmedCont.length != continuation.length && trimmedCont.isNotEmpty()) {
                val maxTrimOverlap = minOf(accLower.length, trimmedCont.length, 240)
                for (len in maxTrimOverlap downTo 4) {
                    val suffix = accLower.substring(accLower.length - len)
                    if (trimmedCont.startsWith(suffix)) {
                        val idxBefore = accLower.length - len - 1
                        val startsOnBoundary = len >= 8 || idxBefore < 0 || !accLower[idxBefore].isLetterOrDigit()
                        if (startsOnBoundary) {
                            return trimmedCont.substring(len)
                        }
                    }
                }
            }
            return continuation
        }

        internal fun mergeContinuationWithOverlapDedupe(accumulated: String, continuation: String): String =
            accumulated + computeNonOverlappingContinuationSuffix(accumulated, continuation)

        private fun keyHealthTag(apiKey: String): String {
            val bytes = java.security.MessageDigest.getInstance("SHA-256")
                .digest(apiKey.toByteArray(StandardCharsets.UTF_8))
            return bytes.take(6).joinToString("") { "%02x".format(it) }
        }

        internal fun extractTextFromResponseJson(rawJson: String): String =
            extractChunkDataFromResponseJson(rawJson).text

        internal fun extractChunkDataFromResponseJson(rawJson: String): SseChunkData {
            val root = parseJsonObject(rawJson) ?: return SseChunkData("")
            val candidates = root.optArray("candidates") ?: return SseChunkData("")
            if (candidates.size() == 0) return SseChunkData("")
            val firstCandidate = candidates[0].takeIf { it.isJsonObject }?.asJsonObject ?: return SseChunkData("")
            val finishReason = firstCandidate.optString("finishReason")
            val content = firstCandidate.optObject("content") ?: return SseChunkData("", finishReason)
            val parts = content.optArray("parts") ?: return SseChunkData("", finishReason)

            val answerText = StringBuilder()
            for (partEl in parts) {
                val partObj = partEl.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                if (partObj.optBoolean("thought")) continue
                val text = partObj.optString("text") ?: continue
                answerText.append(text)
            }
            return SseChunkData(text = answerText.toString(), finishReason = finishReason)
        }

        /**
         * Defensive parser for Gemini REST error JSON. Handles omitted `details`, plain text,
         * HTML error proxies, and Retry-After hints without ever throwing serialization errors.
         */
        internal fun parseErrorPayload(
            httpCode: Int,
            rawBody: String,
            headers: Headers = Headers.headersOf(),
            modelName: String? = null
        ): GeminiApiException {
            val root = parseJsonObject(rawBody)
            val errObj = root?.optObject("error")
            val apiCode = errObj?.optInt("code") ?: httpCode
            val apiStatus = errObj?.optString("status")
            val apiMessage = errObj?.optString("message")?.takeIf { it.isNotBlank() }
                ?.let { PiiMaskingEngine.sanitizeDiagnostics(it) }
                ?: PiiMaskingEngine.sanitizeDiagnostics(rawBody.trim().take(240)).ifBlank { "HTTP $httpCode" }

            val detailReasons = mutableListOf<String>()
            var retryDelayMs = parseRetryAfterHeaderMs(headers["Retry-After"])
            errObj?.optArray("details")?.forEach { detailEl ->
                val detailObj = detailEl.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
                detailObj.optString("reason")?.let { detailReasons.add(it) }
                if (retryDelayMs == null) {
                    retryDelayMs = parseGoogleDurationMs(detailObj.optString("retryDelay"))
                }
            }

            val lowerMsg = apiMessage.lowercase(Locale.US)
            val upperStatus = apiStatus?.uppercase(Locale.US).orEmpty()
            val reasonsUpper = detailReasons.joinToString(" ").uppercase(Locale.US)

            val isKeyProblem = httpCode == 401 ||
                apiCode == 401 ||
                reasonsUpper.contains("API_KEY_INVALID") ||
                reasonsUpper.contains("API_KEY_SERVICE_BLOCKED") ||
                lowerMsg.contains("api key not valid") ||
                lowerMsg.contains("api_key_invalid") ||
                lowerMsg.contains("api key expired") ||
                lowerMsg.contains("invalid api key")

            if (isKeyProblem) {
                return GeminiInvalidApiKeyException(
                    message = "API key was rejected as invalid. Check the pasted key in Google AI Studio.",
                    httpCode = apiCode,
                    apiStatus = apiStatus
                )
            }

            val isModelUnavailable = httpCode == 404 ||
                apiCode == 404 ||
                upperStatus == "NOT_FOUND" ||
                lowerMsg.contains("no longer available") ||
                lowerMsg.contains("is not found") ||
                lowerMsg.contains("not supported for generatecontent") ||
                lowerMsg.contains("deprecated")

            if (isModelUnavailable) {
                return GeminiModelUnavailableException(
                    modelName = modelName ?: "unknown",
                    message = apiMessage,
                    httpCode = apiCode,
                    apiStatus = apiStatus
                )
            }

            if (httpCode == 429 || apiCode == 429 || upperStatus == "RESOURCE_EXHAUSTED" || lowerMsg.contains("quota")) {
                return GeminiQuotaExceededException(
                    message = apiMessage,
                    retryAfterMs = retryDelayMs,
                    httpCode = apiCode,
                    apiStatus = apiStatus ?: "RESOURCE_EXHAUSTED"
                )
            }

            if (httpCode in 500..599 || httpCode == 408) {
                return GeminiTransientException(
                    message = apiMessage,
                    httpCode = apiCode,
                    apiStatus = apiStatus
                )
            }

            if (httpCode == 403) {
                return GeminiInvalidApiKeyException(
                    message = "API key lacks Gemini API permissions ($apiMessage).",
                    httpCode = apiCode,
                    apiStatus = apiStatus
                )
            }

            return GeminiTransientException(
                message = apiMessage,
                httpCode = apiCode,
                apiStatus = apiStatus
            )
        }

        internal fun isInteractiveChatModel(modelId: String): Boolean {
            val lower = modelId.lowercase(Locale.US)
            if (!lower.startsWith("gemini-")) return false
            if (EXCLUDED_MODEL_TOKENS.any { token -> lower.contains(token) }) return false
            return true
        }

        /**
         * Ranks live models so latest stable high-speed Gemini versions (`3.5-flash-lite`, `3.5-flash`, etc.)
         * precede older or preview models automatically across future Google releases.
         */
        internal fun rankDiscoveredModels(models: List<String>): List<String> {
            return models
                .map { it.removePrefix("models/").trim() }
                .filter { it.isNotEmpty() && isInteractiveChatModel(it) }
                .distinct()
                .sortedWith(compareByDescending<String> { modelSortScore(it) }.thenBy { it.length }.thenBy { it })
        }

        internal fun mergeCandidates(preferred: List<String>, seed: List<String>): List<String> {
            return (preferred + seed)
                .map { it.removePrefix("models/").trim() }
                .filter { it.isNotEmpty() }
                .distinct()
        }

        private fun modelSortScore(modelId: String): Long {
            val lower = modelId.lowercase(Locale.US)
            val versionMatch = Regex("""^gemini-(\d+)(?:\.(\d+))?""").find(lower)
            val major = versionMatch?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
            val minor = versionMatch?.groupValues?.getOrNull(2)?.toLongOrNull() ?: 0L
            val isLatestAlias = lower.endsWith("-latest")

            // Generation points: versioned models sorted strictly by major.minor; -latest aliases sit right under top GA tier
            val genScore = if (versionMatch != null) {
                (major * 100L + minor) * 1_000_000L
            } else if (isLatestAlias) {
                290L * 1_000_000L
            } else {
                100L * 1_000_000L
            }

            // Tier preference: flash-lite > flash > pro > other (optimizes mobile latency & free-tier RPM)
            val tierScore = when {
                lower.contains("flash-lite") || lower.contains("flash-8b") -> 40_000L
                lower.contains("flash") -> 30_000L
                lower.contains("pro") -> 20_000L
                else -> 10_000L
            }

            // Stability bonus: GA > latest alias > preview/exp; canonical alias > dated snapshot (-001 / -08-2026)
            val stabilityScore = when {
                lower.contains("preview") || lower.contains("-exp") -> 100L
                isLatestAlias -> 300L
                else -> 500L
            }
            val snapshotPenalty = if (Regex("""-\d{3,}$|-\d{2}-\d{2,4}$""").containsMatchIn(lower)) -50L else 0L

            return genScore + tierScore + stabilityScore + snapshotPenalty
        }

        private fun parseRetryAfterHeaderMs(headerValue: String?): Long? {
            val seconds = headerValue?.trim()?.toLongOrNull() ?: return null
            return seconds.coerceAtLeast(1L) * 1000L
        }

        private fun parseGoogleDurationMs(duration: String?): Long? {
            val trimmed = duration?.trim()?.removeSuffix("s") ?: return null
            val seconds = trimmed.toDoubleOrNull() ?: return null
            return (seconds * 1000.0).toLong().coerceAtLeast(1000L)
        }

        private fun parseJsonObject(raw: String): JsonObject? {
            if (raw.isBlank()) return null
            return runCatching {
                JsonParser.parseString(raw).takeIf { it.isJsonObject }?.asJsonObject
            }.getOrNull()
        }

        private fun JsonObject.optObject(key: String): JsonObject? {
            val el: JsonElement = get(key) ?: return null
            return if (el.isJsonObject) el.asJsonObject else null
        }

        private fun JsonObject.optArray(key: String): JsonArray? {
            val el: JsonElement = get(key) ?: return null
            return if (el.isJsonArray) el.asJsonArray else null
        }

        private fun JsonObject.optString(key: String): String? {
            val el: JsonElement = get(key) ?: return null
            return if (el.isJsonPrimitive) el.asString else null
        }

        private fun JsonObject.optInt(key: String): Int? {
            val el: JsonElement = get(key) ?: return null
            return if (el.isJsonPrimitive) runCatching { el.asInt }.getOrNull() else null
        }

        private fun JsonObject.optBoolean(key: String): Boolean {
            val el: JsonElement = get(key) ?: return false
            return if (el.isJsonPrimitive) runCatching { el.asBoolean }.getOrDefault(false) else false
        }
    }
}
