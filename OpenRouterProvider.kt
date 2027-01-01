package com.example.novaaiagent.core.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlin.random.Random
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

class OpenRouterProvider(
    val fallbackManager: FallbackChainManager = FallbackChainManager(),
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
    private val modelsEndpoint: String = "https://openrouter.ai/api/v1/models",
    private val isEnabled: () -> Boolean = { true }
) : AiProvider {

    override val id: String = "openrouter"
    override val displayName: String = "OpenRouter (Auto-Failover)"
    override val supportedModels: List<String>
        get() = fallbackManager.entries.value.map { it.id }

    override suspend fun fetchModels(apiKey: String): AiResult<List<String>> = withContext(Dispatchers.IO) {
        if (!isEnabled()) return@withContext disabledAgent()
        val key = apiKey.trim()
        if (key.isBlank()) return@withContext AiResult.Failure(401, "کلید API اوپن‌روتر وارد نشده است.", "OpenRouter API key is missing.")
        val request = Request.Builder()
            .url(modelsEndpoint)
            .get()
            .addHeader("Authorization", "Bearer " + key)
            .build()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) return@withContext AiResult.Failure(
                    response.code,
                    "دریافت مدل‌های OpenRouter ناموفق بود (HTTP " + response.code + ").",
                    "OpenRouter model discovery failed (HTTP " + response.code + ").",
                    retryAfterMillis = ProviderRetryPolicy.parseRetryAfterMillis(response.header("Retry-After"))
                )
                val data = JSONObject(body).optJSONArray("data") ?: JSONArray()
                val models = buildList {
                    for (index in 0 until data.length()) {
                        val id = data.optJSONObject(index)?.optString("id").orEmpty().trim()
                        if (id.isNotBlank()) add(id)
                    }
                }.distinct().sorted()
                if (models.isEmpty()) AiResult.Failure(502, "OpenRouter مدل معتبری برنگرداند.", "OpenRouter returned no valid model IDs.")
                else AiResult.Success(models)
            }
        } catch (_: SocketTimeoutException) {
            AiResult.Failure(504, "مهلت دریافت مدل‌های OpenRouter تمام شد.", "OpenRouter model discovery timed out.")
        } catch (_: IOException) {
            AiResult.Failure(503, "اتصال به OpenRouter برقرار نشد.", "Could not reach OpenRouter.")
        } catch (_: Exception) {
            AiResult.Failure(502, "پاسخ فهرست مدل‌های OpenRouter قابل پردازش نیست.", "Could not parse OpenRouter model list.")
        }
    }

    override suspend fun sendMessage(
        apiKey: String,
        request: AiRequest
    ): AiResult<AiResponse> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext AiResult.Failure(
                code = 401,
                messageFa = "کلید OpenRouter وارد نشده است. کلید sk-or-v1-... را در تنظیمات > پیکربندی API ذخیره کنید.",
                messageEn = "OpenRouter API key is missing. Save your sk-or-v1-... key in Settings > API Configuration."
            )
        }

        val candidates = fallbackManager.getAvailableCandidates(request.model)
        if (candidates.isEmpty()) {
            return@withContext AiResult.Failure(
                code = 400,
                messageFa = "همه مدل‌های زنجیره غیرفعال هستند؛ دست‌کم یک مدل را در تنظیمات فعال کنید.",
                messageEn = "All models in the failover chain are disabled; enable at least one model in Settings."
            )
        }
        var lastFailure: AiResult.Failure? = null
        var attempts = 0

        for (candidateModel in candidates) {
            if (!isEnabled()) return@withContext disabledAgent()
            if (!fallbackManager.canRouteModel(candidateModel)) continue
            attempts += 1
            val attemptResult = callSingleModel(cleanKey, candidateModel, request)
            if (!isEnabled()) return@withContext disabledAgent()
            if (!fallbackManager.canRouteModel(candidateModel)) continue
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
                            reason = attemptResult.messageEn
                        )
                        continue
                    } else {
                        // Fatal auth error (e.g. 401 invalid key) — no point rotating
                        return@withContext attemptResult
                    }
                }
            }
        }

        lastFailure ?: AiResult.Failure(
            messageFa = "همه مدل‌های زنجیره OpenRouter موقتاً در دسترس نبودند.",
            messageEn = "All models in the OpenRouter failover chain were temporarily unavailable."
        )
    }

    /** Isolated handoff/probe route: one free text request, no paid or configured failover. */
    suspend fun sendSingleFreeText(apiKey: String, request: AiRequest): AiResult<AiResponse> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val model = request.model
        val configured = fallbackManager.entries.value.firstOrNull { it.id == model }
        if (cleanKey.isBlank() || !isFreeTextRoute(model) || request.history.isNotEmpty() ||
            request.imageBase64 != null || !isEnabled() || !fallbackManager.canRouteModel(model) ||
            (configured?.cooldownUntilMillis ?: 0L) > System.currentTimeMillis()) {
            return@withContext AiResult.Failure(400, "مسیر رایگان تک‌مدلی مجاز یا آماده نیست.", "Single free text route unavailable or not authorized.")
        }
        val result = callSingleModel(cleanKey, model, request)
        if (!isEnabled() || !fallbackManager.canRouteModel(model)) return@withContext disabledAgent()
        when (result) {
            is AiResult.Success -> fallbackManager.markSuccess(model)
            is AiResult.Failure -> if (shouldRotateToNextModel(result.code)) fallbackManager.markFailed(model, result.code, result.messageEn)
        }
        result
    }

    private fun disabledAgent() = AiResult.Failure(403, "این ایجنت غیرفعال است.", "This agent is disabled.")

    private fun callSingleModel(
        cleanKey: String,
        modelId: String,
        request: AiRequest
    ): AiResult<AiResponse> {
        if (!isEnabled() || !fallbackManager.canRouteModel(modelId)) return disabledAgent()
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
            .url(CHAT_COMPLETIONS_URL)
            .addHeader("Authorization", "Bearer $cleanKey")
            .addHeader("HTTP-Referer", APP_REFERER)
            .addHeader("X-Title", APP_TITLE)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return try {
            client.newCall(httpRequest).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return mapOpenRouterError(response.code, modelId)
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
                    return AiResult.Failure(
                        code = 502,
                        messageFa = "مدل $modelId پاسخ خالی برگرداند؛ انتقال به مدل بعدی…",
                        messageEn = "Model $modelId returned an empty reply; rotating…"
                    )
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
        } catch (_: SocketTimeoutException) {
            AiResult.Failure(
                code = 504,
                messageFa = "تایم‌اوت در مدل $modelId؛ در حال جابه‌جایی به مدل بعدی…",
                messageEn = "Timeout on $modelId; rotating to next model…"
            )
        } catch (_: IOException) {
            AiResult.Failure(
                code = 503,
                messageFa = "خطای شبکه هنگام اتصال به OpenRouter ($modelId).",
                messageEn = "Network error contacting OpenRouter ($modelId)."
            )
        } catch (_: Exception) {
            AiResult.Failure(
                code = 502,
                messageFa = "خطا در پردازش پاسخ OpenRouter ($modelId).",
                messageEn = "Failed to parse OpenRouter response ($modelId)."
            )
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
        if (!isEnabled()) return@withContext disabledAgent()
        val reqBuilder = Request.Builder().url(MODELS_URL).get()
        val cleanKey = apiKey.trim()
        if (cleanKey.isNotEmpty()) {
            reqBuilder.addHeader("Authorization", "Bearer $cleanKey")
        }
        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext mapOpenRouterError(resp.code, "models")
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
        } catch (_: Exception) {
            AiResult.Failure(
                code = 503,
                messageFa = "دریافت لیست زنده مدل‌های رایگان OpenRouter ناموفق بود.",
                messageEn = "Failed to fetch live OpenRouter free models list."
            )
        }
    }

    companion object {
        fun isFreeTextRoute(modelId: String): Boolean = modelId == "openrouter/free" ||
            (modelId.length in 8..180 && Regex("[A-Za-z0-9._-]+/[A-Za-z0-9._-]+:free").matches(modelId))
        private const val BASE_URL = "https://openrouter.ai/api/v1"
        private const val CHAT_COMPLETIONS_URL = "$BASE_URL/chat/completions"
        private const val MODELS_URL = "$BASE_URL/models"
        private const val APP_REFERER = "https://github.com/farshaderis-oss/NOVA-AI-AGENT"
        private const val APP_TITLE = "NOVA AI Agent Android"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun shouldRotateToNextModel(httpCode: Int?): Boolean {
            return when (httpCode) {
                // Authentication errors are account-wide; model/provider availability errors can fail over.
                401 -> false
                402, 404, 429, 502, 503, 504 -> true
                null -> true
                else -> false
            }
        }

        fun parseRetryAfterMillis(headerValue: String?): Long? {
            val seconds = headerValue?.trim()?.toLongOrNull() ?: return null
            return (seconds * 1000L).coerceIn(500L, 60_000L)
        }

        fun computeBackoffMillis(attempt: Int, retryAfterHeader: String? = null): Long {
            parseRetryAfterMillis(retryAfterHeader)?.let { return it }
            val base = (400L * (1L shl attempt.coerceAtMost(4))).coerceAtMost(8_000L)
            val jitter = Random.nextLong(0L, 250L)
            return base + jitter
        }

        fun mapOpenRouterError(code: Int, modelId: String): AiResult.Failure {
            val (fa, en) = when (code) {
                401 -> "کلید OpenRouter نامعتبر یا منقضی است (401)." to "Invalid or expired OpenRouter API key (401)."
                402 -> "سهمیه/اعتبار مدل $modelId کافی نیست (402)؛ انتقال خودکار به مدل بعدی." to "Credits/limit reached on $modelId (402); rotating."
                404 -> "مدل یا Endpoint برای $modelId در دسترس نیست (404)." to "Model or endpoint unavailable for $modelId (404)."
                429 -> "محدودیت نرخ (429) روی $modelId؛ در حال جابه‌جایی خودکار." to "Rate limit (429) on $modelId; rotating automatically."
                502, 503, 504 -> "سرویس‌دهنده مدل $modelId موقتاً خارج از دسترس است ($code)." to "Upstream provider unavailable for $modelId ($code)."
                else -> "خطای HTTP $code در OpenRouter ($modelId)." to "OpenRouter HTTP $code error ($modelId)."
            }
            return AiResult.Failure(code = code, messageFa = fa, messageEn = en)
        }
    }
}
