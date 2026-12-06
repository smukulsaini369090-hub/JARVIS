package com.maxai.jarvis.data.remote

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicLong

class GeminiRestClientTest {

    private fun buildClient(
        nowMs: AtomicLong = AtomicLong(1_000_000L),
        handler: (Request) -> Response
    ): GeminiRestClient {
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain -> handler(chain.request()) })
            .build()
        return GeminiRestClient(
            client = okHttp,
            baseUrl = "https://mock.generativelanguage.googleapis.com/v1beta",
            clockMs = { nowMs.get() },
            retryBackoffMs = 0L
        )
    }

    private fun jsonResponse(request: Request, code: Int, json: String, headers: Map<String, String> = emptyMap()): Response {
        val builder = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(json.toResponseBody("application/json; charset=utf-8".toMediaType()))
        for ((k, v) in headers) builder.addHeader(k, v)
        return builder.build()
    }

    @Test
    fun `verifyAndDiscoverModel heals exact 404 without details field and switches to gemini-3_5-flash-lite`() = runTest {
        val seenRequests = mutableListOf<String>()
        val client = buildClient { req ->
            seenRequests.add("${req.method} ${req.url.encodedPath}")
            assertEquals("AIzaTestHeaderKeyValue_1234567890", req.header("x-goog-api-key"))
            assertFalse("API key must never appear in request URL", req.url.toString().contains("AIzaTestHeaderKeyValue"))

            when {
                req.url.encodedPath.endsWith("/models") -> jsonResponse(
                    req,
                    200,
                    """
                    {
                      "models": [
                        {
                          "name": "models/text-embedding-004",
                          "supportedGenerationMethods": ["embedContent"]
                        },
                        {
                          "name": "models/gemini-2.5-flash",
                          "supportedGenerationMethods": ["generateContent"]
                        },
                        {
                          "name": "models/gemini-3.5-flash-lite",
                          "supportedGenerationMethods": ["generateContent"]
                        }
                      ]
                    }
                    """.trimIndent()
                )
                req.url.encodedPath.contains("gemini-2.5-flash:generateContent") -> jsonResponse(
                    req,
                    404,
                    """
                    {
                      "error": {
                        "code": 404,
                        "message": "This model models/gemini-2.5-flash is no longer available to new users. Please update your code to use models/gemini-3.5-flash-lite for the latest features and improvements.",
                        "status": "NOT_FOUND"
                      }
                    }
                    """.trimIndent()
                )
                req.url.encodedPath.contains("gemini-3.5-flash-lite:generateContent") -> jsonResponse(
                    req,
                    200,
                    """
                    {
                      "candidates": [
                        {
                          "content": {
                            "parts": [{"text": "OK"}],
                            "role": "model"
                          }
                        }
                      ]
                    }
                    """.trimIndent()
                )
                else -> jsonResponse(req, 404, """{"error":{"code":404,"message":"Not found","status":"NOT_FOUND"}}""")
            }
        }

        val verified = client.verifyAndDiscoverModel(
            apiKey = "AIzaTestHeaderKeyValue_1234567890",
            preferredCandidates = listOf("gemini-2.5-flash")
        )

        assertEquals("gemini-3.5-flash-lite", verified.modelName)
        assertTrue(verified.discoveredModels.contains("gemini-3.5-flash-lite"))
        assertFalse(verified.discoveredModels.contains("text-embedding-004"))
        assertTrue(seenRequests.any { it.contains("GET /v1beta/models") })
    }

    @Test
    fun `generateContent self-heals on 429 quota and skips cooled-down model on subsequent turns`() = runTest {
        val now = AtomicLong(500_000L)
        val attemptLog = mutableListOf<String>()
        val client = buildClient(nowMs = now) { req ->
            val path = req.url.encodedPath
            attemptLog.add(path)
            when {
                path.contains("gemini-3.5-flash-lite:generateContent") -> jsonResponse(
                    req,
                    429,
                    """{"error":{"code":429,"message":"Rate limit hit","status":"RESOURCE_EXHAUSTED"}}""",
                    headers = mapOf("Retry-After" to "30")
                )
                path.contains("gemini-3.5-flash:generateContent") -> jsonResponse(
                    req,
                    200,
                    """{"candidates":[{"content":{"parts":[{"text":"Reply from fallback flash"}]}}]}"""
                )
                else -> jsonResponse(req, 404, """{"error":{"code":404,"status":"NOT_FOUND"}}""")
            }
        }

        val first = client.generateContent("AIzaKey12345678901234567890", "Hello")
        assertEquals("gemini-3.5-flash", first.modelName)
        assertEquals("Reply from fallback flash", first.text)

        attemptLog.clear()
        val second = client.generateContent("AIzaKey12345678901234567890", "Second turn")
        assertEquals("gemini-3.5-flash", second.modelName)
        // Must skip cooled-down 3.5-flash-lite during cooldown window
        assertFalse(attemptLog.any { it.contains("gemini-3.5-flash-lite") })
    }

    @Test
    fun `parseErrorPayload classifies 401 and invalid key accurately without misclassifying 404`() {
        val notFound = GeminiRestClient.parseErrorPayload(
            httpCode = 404,
            rawBody = """{"error":{"code":404,"message":"This model models/gemini-2.5-flash is no longer available","status":"NOT_FOUND"}}"""
        )
        assertTrue(notFound is GeminiModelUnavailableException)

        val invalid400 = GeminiRestClient.parseErrorPayload(
            httpCode = 400,
            rawBody = """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}"""
        )
        assertTrue(invalid400 is GeminiInvalidApiKeyException)

        val htmlProxy502 = GeminiRestClient.parseErrorPayload(
            httpCode = 502,
            rawBody = "<html><body>Bad Gateway</body></html>"
        )
        assertTrue(htmlProxy502 is GeminiTransientException)
    }

    @Test
    fun `rankDiscoveredModels prioritizes latest stable interactive Gemini versions and filters specialized models`() {
        val ranked = GeminiRestClient.rankDiscoveredModels(
            listOf(
                "models/gemini-2.0-flash",
                "models/imagen-3.0-generate-002",
                "models/gemini-2.5-pro",
                "models/gemini-3-flash-preview",
                "models/gemini-3.5-flash-lite",
                "models/gemini-3.5-flash",
                "models/gemini-embedding-001",
                "models/veo-2.0-generate-001",
                "models/gemini-2.5-flash-tts"
            )
        )

        assertEquals(
            listOf(
                "gemini-3.5-flash-lite",
                "gemini-3.5-flash",
                "gemini-3-flash-preview",
                "gemini-2.5-pro",
                "gemini-2.0-flash"
            ),
            ranked
        )
    }

    @Test
    fun `streamGenerateContentFlow emits SSE delta chunks, skips thought parts, and recovers on pre-token 404`() = runTest {
        val ssePayload = """
            data: {"candidates":[{"content":{"parts":[{"text":"internal reasoning","thought":true}]}}]}

            data: {"candidates":[{"content":{"parts":[{"text":"Hello "}]}}]}

            data: {"candidates":[{"content":{"parts":[{"text":"World!"}]}}]}

            data: [DONE]

        """.trimIndent()

        val client = buildClient { req ->
            when {
                req.url.encodedPath.contains("gemini-3.5-flash-lite:streamGenerateContent") -> jsonResponse(
                    req,
                    404,
                    """{"error":{"code":404,"message":"Retired","status":"NOT_FOUND"}}"""
                )
                req.url.encodedPath.contains("gemini-3.5-flash:streamGenerateContent") -> Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(ssePayload.toResponseBody("text/event-stream; charset=utf-8".toMediaType()))
                    .build()
                else -> jsonResponse(
                    req,
                    200,
                    """{"models":[{"name":"models/gemini-3.5-flash","supportedGenerationMethods":["generateContent"]}]}"""
                )
            }
        }

        val events = client.streamGenerateContentFlow("AIzaTestStreamKey_1234567890", "Hi").toList()
        assertEquals(
            listOf(
                GeminiStreamEvent.Started("gemini-3.5-flash"),
                GeminiStreamEvent.Chunk("Hello "),
                GeminiStreamEvent.Chunk("World!"),
                GeminiStreamEvent.Completed("Hello World!", "gemini-3.5-flash")
            ),
            events
        )
    }

    @Test
    fun `discoverModels handles pagination with nextPageToken`() = runTest {
        val client = buildClient { req ->
            val token = req.url.queryParameter("pageToken")
            if (token == null) {
                jsonResponse(
                    req,
                    200,
                    """
                    {
                      "models": [{"name":"models/gemini-2.5-flash","supportedGenerationMethods":["generateContent"]}],
                      "nextPageToken": "page2"
                    }
                    """.trimIndent()
                )
            } else {
                jsonResponse(
                    req,
                    200,
                    """
                    {
                      "models": [{"name":"models/gemini-4.0-flash-lite","supportedGenerationMethods":["generateContent"]}]
                    }
                    """.trimIndent()
                )
            }
        }

        val models = client.discoverModels("AIzaPageTestKey_1234567890", forceRefresh = true)
        assertEquals(listOf("gemini-4.0-flash-lite", "gemini-2.5-flash"), models)
    }
}
