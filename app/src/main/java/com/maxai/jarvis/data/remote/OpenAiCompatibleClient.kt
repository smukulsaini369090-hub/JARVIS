package com.maxai.jarvis.data.remote

import androidx.annotation.VisibleForTesting
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.maxai.jarvis.data.security.FallbackProviderConfig
import com.maxai.jarvis.util.PiiMaskingEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSource
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class FallbackProviderException(
    message: String,
    val httpCode: Int? = null,
    cause: Throwable? = null
) : Exception(message, cause)

/**
 * Lightweight zero-dependency OpenAI-compatible SSE client (`Groq`, `Cerebras`, `OpenRouter`, custom)
 * using existing OkHttp + Gson. Sanitizes every outbound message with [PiiMaskingEngine] first.
 */
@Singleton
class OpenAiCompatibleClient @VisibleForTesting internal constructor(
    private val streamClient: OkHttpClient,
    private val clockMs: () -> Long
) {
    @Inject
    constructor() : this(
        streamClient = defaultClient(),
        clockMs = System::currentTimeMillis
    )

    fun streamChatCompletion(
        config: FallbackProviderConfig,
        systemInstruction: String,
        historyTurns: List<Pair<String, String>>,
        userPrompt: String,
        deadlineMs: Long = DEFAULT_DEADLINE_MS,
        maxTokens: Int? = null
    ): Flow<GeminiStreamEvent> = flow {
        val cleanUrl = validateEndpointBaseUrl(config.baseUrl)
        val cleanKey = config.apiKey.trim()
        val cleanModel = config.modelName.trim()
        require(cleanKey.isNotEmpty() && cleanModel.isNotEmpty()) {
            "Secondary provider API key and model name are required."
        }

        val deadlineAtMs = clockMs() + deadlineMs.coerceAtLeast(1_500L)
        val label = "${config.presetId}/$cleanModel"

        val bodyJson = buildSanitizedRequestBody(
            modelName = cleanModel,
            systemInstruction = systemInstruction,
            historyTurns = historyTurns,
            userPrompt = userPrompt,
            stream = true,
            maxTokens = maxTokens
        )

        val request = Request.Builder()
            .url("$cleanUrl/chat/completions")
            .header("Authorization", "Bearer $cleanKey")
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val accumulated = StringBuilder()
        var emittedStart = false

        try {
            streamClient.newCall(request).awaitResponse().use { response ->
                if (!response.isSuccessful) {
                    val rawErr = runCatching { response.body.string() }.getOrDefault("")
                    throw FallbackProviderException(
                        message = parseErrorMessage(response.code, rawErr),
                        httpCode = response.code
                    )
                }

                val source: BufferedSource = response.body.source()
                while (!source.exhausted()) {
                    if (clockMs() > deadlineAtMs && !emittedStart) {
                        throw FallbackProviderException("Secondary provider deadline exceeded.")
                    }
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val payload = line.removePrefix("data:").trim()
                    if (payload.isEmpty()) continue
                    if (payload == "[DONE]") break

                    val deltaText = extractDeltaText(payload)
                    if (deltaText.isNotEmpty()) {
                        if (!emittedStart) {
                            emittedStart = true
                            emit(GeminiStreamEvent.Started(label))
                        }
                        accumulated.append(deltaText)
                        emit(GeminiStreamEvent.Chunk(deltaText))
                    }
                }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (e: FallbackProviderException) {
            if (emittedStart && accumulated.isNotEmpty()) {
                emit(GeminiStreamEvent.Completed(accumulated.toString(), label))
                return@flow
            }
            throw e
        } catch (e: IOException) {
            if (emittedStart && accumulated.isNotEmpty()) {
                emit(GeminiStreamEvent.Completed(accumulated.toString(), label))
                return@flow
            }
            throw FallbackProviderException("Network error calling secondary provider: ${e.message}", cause = e)
        }

        if (accumulated.isNotEmpty()) {
            emit(GeminiStreamEvent.Completed(accumulated.toString(), label))
        } else {
            throw FallbackProviderException("Secondary provider returned empty response.")
        }
    }.flowOn(Dispatchers.IO)

    companion object {
        private const val DEFAULT_DEADLINE_MS = 25_000L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        val shared: OpenAiCompatibleClient by lazy { OpenAiCompatibleClient() }

        private fun defaultClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(true)
                .build()
        }

        internal fun validateEndpointBaseUrl(rawUrl: String): String {
            val clean = rawUrl.trim().trimEnd('/')
            val parsed = clean.toHttpUrlOrNull()
                ?: throw FallbackProviderException("Secondary provider URL is invalid.")
            if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
                throw FallbackProviderException("Secondary provider URL must not embed credentials.")
            }
            val host = parsed.host.lowercase(Locale.US)
            val isExactLoopback = host == "localhost" || host == "127.0.0.1" || host == "::1"
            if (!parsed.isHttps && !isExactLoopback) {
                throw FallbackProviderException("Secondary provider URL must use HTTPS.")
            }
            return clean
        }

        /**
         * Builds an OpenAI-compatible chat completion JSON request after passing every field
         * through [PiiMaskingEngine.sanitize] so raw PII never leaks to external fallback providers.
         */
        internal fun buildSanitizedRequestBody(
            modelName: String,
            systemInstruction: String,
            historyTurns: List<Pair<String, String>>,
            userPrompt: String,
            stream: Boolean = true,
            maxTokens: Int? = null
        ): String {
            val messages = JsonArray()
            val safeSystem = PiiMaskingEngine.sanitize(systemInstruction).trim()
            if (safeSystem.isNotEmpty()) {
                messages.add(JsonObject().apply {
                    addProperty("role", "system")
                    addProperty("content", safeSystem)
                })
            }
            for ((roleRaw, contentRaw) in historyTurns) {
                val safeText = PiiMaskingEngine.sanitize(contentRaw).trim()
                if (safeText.isEmpty()) continue
                val normalizedRole = when {
                    roleRaw.equals("rolling_summary", ignoreCase = true) -> "system"
                    roleRaw.equals("user", ignoreCase = true) -> "user"
                    else -> "assistant"
                }
                val content = if (roleRaw.equals("rolling_summary", ignoreCase = true)) {
                    "Prior session summary: $safeText"
                } else {
                    safeText
                }
                messages.add(JsonObject().apply {
                    addProperty("role", normalizedRole)
                    addProperty("content", content)
                })
            }
            val safeUser = PiiMaskingEngine.sanitize(userPrompt).trim()
            messages.add(JsonObject().apply {
                addProperty("role", "user")
                addProperty("content", safeUser)
            })

            return JsonObject().apply {
                addProperty("model", modelName)
                add("messages", messages)
                addProperty("stream", stream)
                if (maxTokens != null) {
                    addProperty("max_tokens", maxTokens)
                }
            }.toString()
        }

        internal fun extractDeltaText(rawJson: String): String {
            val root = runCatching {
                JsonParser.parseString(rawJson).takeIf { it.isJsonObject }?.asJsonObject
            }.getOrNull() ?: return ""
            val choices = root.get("choices")?.takeIf { it.isJsonArray }?.asJsonArray ?: return ""
            if (choices.size() == 0) return ""
            val first = choices[0]?.takeIf { it.isJsonObject }?.asJsonObject ?: return ""
            val delta = first.get("delta")?.takeIf { it.isJsonObject }?.asJsonObject
            val deltaText = delta?.get("content")?.takeIf { it.isJsonPrimitive }?.asString
            if (!deltaText.isNullOrEmpty()) return deltaText
            val msg = first.get("message")?.takeIf { it.isJsonObject }?.asJsonObject
            return msg?.get("content")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
        }

        private fun parseErrorMessage(code: Int, rawBody: String): String {
            val root = runCatching {
                JsonParser.parseString(rawBody).takeIf { it.isJsonObject }?.asJsonObject
            }.getOrNull()
            val errEl: JsonElement? = root?.get("error")
            val msg = when {
                errEl != null && errEl.isJsonObject ->
                    errEl.asJsonObject.get("message")?.takeIf { it.isJsonPrimitive }?.asString
                errEl != null && errEl.isJsonPrimitive -> errEl.asString
                else -> null
            }
            return msg?.takeIf { it.isNotBlank() } ?: "Secondary provider HTTP $code"
        }

        private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { cancel() }
            enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) cont.resume(response) else response.close()
                }
            })
        }
    }
}
