package com.example.novaaiagent.core.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GeminiApiProvider(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
    private val baseUrl: String = BASE_URL,
    private val retryEngine: SmartRetryEngine = SmartRetryEngine()
) : AiProvider {

    override val id: String = "gemini"
    override val displayName: String = "Google Gemini API"
    override val supportedModels: List<String> = listOf(
        "gemini-2.5-flash",
        "gemini-2.5-pro",
        "gemini-2.0-flash"
    )

    override suspend fun sendMessage(
        apiKey: String,
        request: AiRequest
    ): AiResult<AiResponse> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext ProviderErrorClassifier.missingApiKey(id).toAiFailure()
        }

        val payload = JSONObject().apply {
            if (request.systemInstruction.isNotBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", request.systemInstruction))
                    )
                )
            }
            val contents = JSONArray()
            request.history.takeLast(12).forEach { msg ->
                contents.put(
                    JSONObject()
                        .put("role", if (msg.isUser) "user" else "model")
                        .put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                )
            }
            val userParts = JSONArray().put(JSONObject().put("text", request.userPrompt))
            if (!request.imageBase64.isNullOrBlank()) {
                userParts.put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", request.imageMimeType)
                            .put("data", request.imageBase64)
                    )
                )
            }
            contents.put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", userParts)
            )
            put("contents", contents)
        }

        val endpoint = "${baseUrl.trimEnd('/')}/${request.model}:generateContent"
        val httpRequest = Request.Builder()
            .url(endpoint)
            // Use official header auth to avoid placing API keys inside URLs or proxy logs.
            .addHeader("x-goog-api-key", cleanKey)
            .addHeader("content-type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        retryEngine.execute(providerId = id) {
            try {
                client.newCall(httpRequest).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val detail = runCatching {
                            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                        }.getOrDefault("")
                        return@execute ProviderErrorClassifier.fromHttpStatus(
                            code = response.code,
                            providerId = id,
                            retryAfterHeader = response.header("Retry-After"),
                            rawDetail = detail,
                            submittedKey = cleanKey
                        ).toAiFailure()
                    }
                    val json = JSONObject(rawBody)
                    val text = json
                        .optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text")
                        ?.trim()
                        .orEmpty()

                    if (text.isEmpty()) {
                        return@execute ProviderErrorClassifier.emptyResponse(id, response.code).toAiFailure()
                    }

                    val meta = json.optJSONObject("usageMetadata")
                    val usage = AiUsage(
                        promptTokens = meta?.optInt("promptTokenCount") ?: estimateTokens(request.userPrompt),
                        candidateTokens = meta?.optInt("candidatesTokenCount") ?: estimateTokens(text),
                        totalTokens = meta?.optInt("totalTokenCount")
                            ?: (estimateTokens(request.userPrompt) + estimateTokens(text))
                    )
                    AiResult.Success(AiResponse(text = text, model = request.model, usage = usage))
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                ProviderErrorClassifier.fromException(t, id, cleanKey).toAiFailure()
            }
        }
    }

    override suspend fun testConnection(
        apiKey: String,
        model: String
    ): AiResult<AiUsage> {
        val ping = sendMessage(
            apiKey = apiKey,
            request = AiRequest(
                model = model,
                systemInstruction = "Reply strictly with OK.",
                history = emptyList(),
                userPrompt = "Ping"
            )
        )
        return when (ping) {
            is AiResult.Success -> AiResult.Success(ping.data.usage)
            is AiResult.Failure -> ping
        }
    }

    companion object {
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun estimateTokens(text: String): Int {
            val words = text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
            return (words * 1.35).toInt().coerceAtLeast(if (text.isBlank()) 0 else 1)
        }

        fun mapHttpError(code: Int): AiResult.Failure =
            ProviderErrorClassifier.fromHttpStatus(code = code, providerId = "gemini").toAiFailure()
    }
}
