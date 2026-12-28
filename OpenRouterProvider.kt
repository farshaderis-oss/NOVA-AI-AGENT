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
import kotlin.random.Random

class OpenRouterProvider(
    val fallbackManager: FallbackChainManager = FallbackChainManager(),
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
    private val baseUrl: String = BASE_URL,
    private val retryEngine: SmartRetryEngine = SmartRetryEngine()
) : AiProvider {

    override val id: String = "openrouter"
    override val displayName: String = "OpenRouter (Auto-Failover)"
    override val supportedModels: List<String>
        get() = fallbackManager.entries.value.map { it.id }

    override suspend fun sendMessage(
        apiKey: String,
        request: AiRequest
    ): AiResult<AiResponse> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext ProviderErrorClassifier.missingApiKey(id).toAiFailure()
        }

        val candidates = fallbackManager.getAvailableCandidates(request.model)
        if (candidates.isEmpty()) {
            return@withContext ProviderErrorClassifier.invalidConfiguration(
                providerId = id,
                httpCode = 400,
                messageFa = "همه مدل‌های زنجیره غیرفعال هستند؛ دست‌کم یک مدل را در تنظیمات فعال کنید.",
                messageEn = "All models in the failover chain are disabled; enable at least one model in Settings."
            ).toAiFailure()
        }
        var lastFailure: AiResult.Failure? = null
        var attempts = 0

        for (candidateModel in candidates) {
            attempts += 1
            val attemptResult = retryEngine.execute(providerId = id) {
                callSingleModel(cleanKey, candidateModel, request)
            }
            when (attemptResult) {
                is AiResult.Success -> {
                    fallbackManager.markSuccess(candidateModel)
                    return@withContext AiResult.Success(
                        attemptResult.data.copy(
                            model = candidateModel,
                            failoverAttempts = attempts - 1
                        )
                    )
                }
                is AiResult.Failure -> {
                    lastFailure = attemptResult
                    if (shouldRotateToNextModel(attemptResult.code)) {
                        fallbackManager.markFailed(
                            modelId = candidateModel,
                            httpCode = attemptResult.code,
                            reason = CredentialRedactor.safeSummary(attemptResult.messageEn, cleanKey, 120)
                        )
                        continue
                    } else {
                        return@withContext attemptResult
                    }
                }
            }
        }

        lastFailure ?: ProviderError.Server(
            providerId = id,
            httpCode = 503,
            messageFa = "همه مدل‌های زنجیره OpenRouter موقتاً در دسترس نبودند.",
            messageEn = "All models in the OpenRouter failover chain were temporarily unavailable."
        ).toAiFailure()
    }

    private fun callSingleModel(
        cleanKey: String,
        modelId: String,
        request: AiRequest
    ): AiResult<AiResponse> {
        val messages = JSONArray()
        if (request.systemInstruction.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", request.systemInstruction))
        }
        request.history.takeLast(12).forEach { msg ->
            messages.put(
                JSONObject()
                    .put("role", if (msg.isUser) "user" else "assistant")
                    .put("content", msg.text)
            )
        }
        if (!request.imageBase64.isNullOrBlank()) {
            val contentArray = JSONArray()
                .put(JSONObject().put("type", "text").put("text", request.userPrompt))
                .put(
                    JSONObject()
                        .put("type", "image_url")
                        .put(
                            "image_url",
                            JSONObject().put("url", "data:${request.imageMimeType};base64,${request.imageBase64}")
                        )
                )
            messages.put(JSONObject().put("role", "user").put("content", contentArray))
        } else {
            messages.put(JSONObject().put("role", "user").put("content", request.userPrompt))
        }

        val payload = JSONObject()
            .put("model", modelId)
            .put("messages", messages)

        val httpRequest = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/chat/completions")
            .addHeader("Authorization", "Bearer $cleanKey")
            .addHeader("HTTP-Referer", APP_REFERER)
            .addHeader("X-Title", APP_TITLE)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return try {
            client.newCall(httpRequest).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("")
                    return ProviderErrorClassifier.fromHttpStatus(
                        code = response.code,
                        providerId = "$id:$modelId",
                        retryAfterHeader = response.header("Retry-After"),
                        rawDetail = detail,
                        submittedKey = cleanKey
                    ).toAiFailure()
                }
                val json = JSONObject(rawBody)
                val returnedModel = json.optString("model").ifBlank { modelId }
                val text = json
                    .optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
                    .orEmpty()

                if (text.isEmpty()) {
                    return ProviderErrorClassifier.emptyResponse("$id:$modelId", response.code).toAiFailure()
                }

                val usageJson = json.optJSONObject("usage")
                val usage = AiUsage(
                    promptTokens = usageJson?.optInt("prompt_tokens") ?: GeminiApiProvider.estimateTokens(request.userPrompt),
                    candidateTokens = usageJson?.optInt("completion_tokens") ?: GeminiApiProvider.estimateTokens(text),
                    totalTokens = usageJson?.optInt("total_tokens")
                        ?: (GeminiApiProvider.estimateTokens(request.userPrompt) + GeminiApiProvider.estimateTokens(text))
                )
                AiResult.Success(AiResponse(text = text, model = returnedModel, usage = usage))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ProviderErrorClassifier.fromException(t, "$id:$modelId", cleanKey).toAiFailure()
        }
    }

    override suspend fun testConnection(
        apiKey: String,
        model: String
    ): AiResult<AiUsage> {
        return when (
            val res = sendMessage(
                apiKey = apiKey,
                request = AiRequest(
                    model = model,
                    systemInstruction = "Reply strictly with OK.",
                    history = emptyList(),
                    userPrompt = "Ping"
                )
            )
        ) {
            is AiResult.Success -> AiResult.Success(res.data.usage)
            is AiResult.Failure -> res
        }
    }

    suspend fun fetchFreeModels(apiKey: String): AiResult<List<String>> = withContext(Dispatchers.IO) {
        val reqBuilder = Request.Builder().url("${baseUrl.trimEnd('/')}/models").get()
        val cleanKey = apiKey.trim()
        if (cleanKey.isNotEmpty()) {
            reqBuilder.addHeader("Authorization", "Bearer $cleanKey")
        }
        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext ProviderErrorClassifier.fromHttpStatus(
                        code = resp.code,
                        providerId = id,
                        retryAfterHeader = resp.header("Retry-After"),
                        submittedKey = cleanKey
                    ).toAiFailure()
                }
                val data = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: JSONArray()
                val freeIds = mutableListOf<String>()
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val mid = item.optString("id")
                    if (mid == "openrouter/free" || mid.endsWith(":free")) {
                        freeIds.add(mid)
                    }
                }
                fallbackManager.replaceWithLiveFreeModels(freeIds)
                AiResult.Success(freeIds)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ProviderErrorClassifier.fromException(t, id, cleanKey).toAiFailure()
        }
    }

    companion object {
        private const val BASE_URL = "https://openrouter.ai/api/v1"
        private const val APP_REFERER = "https://github.com/farshaderis-oss/NOVA-AI-AGENT"
        private const val APP_TITLE = "NOVA AI Agent Android"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun shouldRotateToNextModel(httpCode: Int?): Boolean {
            return when (httpCode) {
                401, 403 -> false
                402, 404, 429, 502, 503, 504 -> true
                null -> true
                else -> false
            }
        }

        fun parseRetryAfterMillis(headerValue: String?): Long? =
            SmartRetryEngine.parseRetryAfterMillis(headerValue)

        fun computeBackoffMillis(attempt: Int, retryAfterHeader: String? = null): Long {
            parseRetryAfterMillis(retryAfterHeader)?.let { return it }
            val base = (400L * (1L shl attempt.coerceAtMost(4))).coerceAtMost(8_000L)
            val jitter = Random.nextLong(0L, 250L)
            return base + jitter
        }

        fun mapOpenRouterError(code: Int, modelId: String): AiResult.Failure =
            ProviderErrorClassifier.fromHttpStatus(code = code, providerId = "openrouter:$modelId").toAiFailure()
    }
}
