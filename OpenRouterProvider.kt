package com.example.novaaiagent.core.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private val isEnabled: () -> Boolean = { true },
    private val backupKeys: (String) -> List<String> = { emptyList() },
    initialPlatformBlockedUntil: Long = 0L,
    private val persistPlatformBlockedUntil: (Long) -> Unit = {}
) : AiProvider {

    private val profileState = MutableStateFlow<Map<String, AdaptiveModelProfile>>(emptyMap())
    val modelProfiles = profileState.asStateFlow()
    private val routeHealth = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val badKeys = java.util.concurrent.ConcurrentHashMap<String, Long>()
    @Volatile private var platformBlockedUntil = initialPlatformBlockedUntil
    @Volatile private var nextCatalogRefresh = 0L

    private fun keyFingerprint(key: String): String = java.security.MessageDigest.getInstance("SHA-256")
        .digest(key.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }

    private fun eligibleKeys(primary: String): List<String> = (listOf(primary) + backupKeys(primary))
        .map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(4)

    private fun blocked(): AiResult.Failure? {
        val remaining = platformBlockedUntil - System.currentTimeMillis()
        if (remaining <= 0L) return null
        return AiResult.Failure(429, "محدودیت عمومی OpenRouter فعال است؛ تا زمان بازیابی از مسیر آفلاین استفاده کنید.",
            "OpenRouter platform limit is active; use an offline route until reset.", remaining, OpenRouterFailureScope.PLATFORM)
    }

    @Synchronized private fun pausePlatform(failure: AiResult.Failure) {
        val until = System.currentTimeMillis() + (failure.retryAfterMillis ?: if (failure.code == 429) 90_000L else 300_000L).coerceAtLeast(1_000L)
        if (until > platformBlockedUntil) {
            platformBlockedUntil = until
            runCatching { persistPlatformBlockedUntil(until) }
        }
    }

    private fun parseProfiles(data: JSONArray): Map<String, AdaptiveModelProfile> = buildMap {
        fun strings(array: JSONArray?): Set<String> = if (array == null) emptySet() else (0 until array.length()).map { array.optString(it) }.filter { it.isNotBlank() }.toSet()
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val id = item.optString("id").trim()
            if (id.isEmpty()) continue
            val context = item.optInt("context_length", 0)
            val modalities = strings(item.optJSONObject("architecture")?.optJSONArray("input_modalities"))
            val parameters = strings(item.optJSONArray("supported_parameters"))
            put(id, AdaptiveModelProfile(id, context, modalities, parameters, AdaptiveFailoverPolicy.tier(id, parameters)))
        }
    }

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
                profileState.value = parseProfiles(data)
                if (profileState.value.isNotEmpty()) nextCatalogRefresh = System.currentTimeMillis() + 60 * 60 * 1000L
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

        if (!isEnabled()) return@withContext disabledAgent()
        blocked()?.let { return@withContext it }
        // Discovery has no generation charge. Refresh at most once per interval, including on failure.
        if (System.currentTimeMillis() >= nextCatalogRefresh) {
            nextCatalogRefresh = System.currentTimeMillis() + 300_000L
            fetchModels(cleanKey)
        }
        currentCoroutineContext().ensureActive()
        val candidates = AdaptiveFailoverPolicy.candidates(
            request, fallbackManager.entries.value.map { it.id }, profileState.value,
            permitted = { fallbackManager.canRouteModel(it) && !fallbackManager.isCoolingDown(it) },
            reliability = { routeHealth[it] ?: 0 }
        )
        if (candidates.isEmpty()) return@withContext AiResult.Failure(400,
            "مدل مجاز، سازگار و آماده پیدا نشد؛ تنظیمات مدل یا زمان بازیابی را بررسی کنید.",
            "No eligible, compatible, ready model. Check model settings or cooldown.")
        var lastFailure: AiResult.Failure? = null
        var attempts = 0
        var activeRequest = request
        var partial: AiResponse? = null
        var lastKey: String? = null

        fun partialResult(): AiResult<AiResponse>? = partial?.let { previous ->
            AiResult.Success(previous.copy(text = previous.text + "\n\n[پاسخ ناتمام / Response incomplete]",
                incomplete = true, failoverAttempts = (attempts - 1).coerceAtLeast(0)))
        }

        for (candidateModel in candidates) {
            if (attempts >= AdaptiveFailoverPolicy.MAX_ATTEMPTS) break
            currentCoroutineContext().ensureActive()
            if (!isEnabled()) return@withContext disabledAgent()
            blocked()?.let { return@withContext partialResult() ?: it }
            if (!fallbackManager.canRouteModel(candidateModel) || fallbackManager.isCoolingDown(candidateModel)) continue
            // Automatic backup credentials are limited to explicitly free routes. Paid requests use the primary key only.
            val keys = if (isFreeTextRoute(candidateModel)) eligibleKeys(cleanKey) else listOf(cleanKey)
            val orderedKeys = if (lastKey != null && lastKey in keys) listOfNotNull(lastKey) + keys.filter { it != lastKey } else keys
            for (key in orderedKeys) {
                if (attempts >= AdaptiveFailoverPolicy.MAX_ATTEMPTS) break
                currentCoroutineContext().ensureActive()
                if (!isEnabled() || !fallbackManager.canRouteModel(candidateModel)) return@withContext disabledAgent()
                blocked()?.let { return@withContext partialResult() ?: it }
                if (key != cleanKey && key !in eligibleKeys(cleanKey)) continue
                if ((badKeys[keyFingerprint(key)] ?: 0L) > System.currentTimeMillis()) continue
                if (partial != null && !isFreeTextRoute(candidateModel)) continue
                if (profileState.value[candidateModel]?.supports(activeRequest, AdaptiveFailoverPolicy.requiredContext(activeRequest)) == false) continue
                attempts++
                val result = callSingleModel(key, candidateModel, activeRequest)
                currentCoroutineContext().ensureActive()
                if (!isEnabled() || !fallbackManager.canRouteModel(candidateModel)) return@withContext disabledAgent()
                when (result) {
                    is AiResult.Success -> {
                        if (!fallbackManager.isModelEnabled(result.data.model)) return@withContext disabledAgent()
                        fallbackManager.markSuccess(candidateModel)
                        routeHealth.compute(candidateModel) { _, score -> ((score ?: 0) + 1).coerceAtMost(20) }
                        lastKey = key
                        val previous = partial
                        val value = if (previous == null) result.data else result.data.copy(
                            text = AdaptiveFailoverPolicy.mergeContinuation(previous.text, result.data.text),
                            usage = AiUsage(previous.usage.promptTokens + result.data.usage.promptTokens,
                                previous.usage.candidateTokens + result.data.usage.candidateTokens,
                                previous.usage.totalTokens + result.data.usage.totalTokens))
                        if (!value.incomplete) return@withContext AiResult.Success(value.copy(failoverAttempts = attempts - 1))
                        partial = value
                        // One continuation only; never replay tools, images or a paid completion.
                        if (previous != null || !isFreeTextRoute(candidateModel) || !request.imageBase64.isNullOrBlank())
                            return@withContext partialResult()!!
                        activeRequest = request.copy(history = request.history.takeLast(10) + listOf(
                            AiMessage(true, request.userPrompt), AiMessage(false, value.text)),
                            userPrompt = "Continue the immediately preceding incomplete answer from where it stopped. Do not repeat finished content. Keep the original language and task.")
                        break
                    }
                    is AiResult.Failure -> {
                        lastFailure = result
                        when (result.openRouterScope ?: AdaptiveFailoverPolicy.failureScope(result.code ?: 0, null, null, null)) {
                            OpenRouterFailureScope.KEY -> {
                                badKeys[keyFingerprint(key)] = System.currentTimeMillis() + (result.retryAfterMillis ?: 300_000L).coerceAtLeast(1_000L)
                                // A key-specific credit cap is not permission to bypass spending limits on a paid model.
                                if (!isFreeTextRoute(candidateModel)) return@withContext partialResult() ?: result
                                continue
                            }
                            OpenRouterFailureScope.PLATFORM -> {
                                pausePlatform(result)
                                return@withContext partialResult() ?: result
                            }
                            OpenRouterFailureScope.REQUEST -> return@withContext partialResult() ?: result
                            OpenRouterFailureScope.MODEL -> {
                                fallbackManager.markFailed(candidateModel, result.code, result.messageEn, retryAfterMillis = result.retryAfterMillis)
                                routeHealth.compute(candidateModel) { _, score -> ((score ?: 0) - 2).coerceAtLeast(-20) }
                                break
                            }
                        }
                    }
                }
            }
        }
        partialResult() ?: lastFailure ?: AiResult.Failure(503,
            "مسیر مجاز آماده نیست؛ به‌روزرسانی کلید یا بازیابی سرویس را بررسی کنید.",
            "No ready authorized route; check credentials or service recovery.")
    }

    /** Isolated handoff/probe route: one free text request, no paid or configured failover. */
    suspend fun sendSingleFreeText(apiKey: String, request: AiRequest): AiResult<AiResponse> = withContext(Dispatchers.IO) {
        blocked()?.let { return@withContext it }
        val cleanKey = apiKey.trim()
        val model = request.model
        if (cleanKey.isBlank() || !isFreeTextRoute(model) || request.history.isNotEmpty() ||
            request.imageBase64 != null || !isEnabled() || !fallbackManager.canRouteModel(model) ||
            fallbackManager.isCoolingDown(model)) {
            return@withContext AiResult.Failure(400, "مسیر رایگان تک‌مدلی مجاز یا آماده نیست.", "Single free text route unavailable or not authorized.")
        }
        if ((badKeys[keyFingerprint(cleanKey)] ?: 0L) > System.currentTimeMillis()) return@withContext AiResult.Failure(401, "کلید در دوره بازیابی است.", "Key is in recovery.")
        val result = callSingleModel(cleanKey, model, request)
        if (!isEnabled() || !fallbackManager.canRouteModel(model)) return@withContext disabledAgent()
        when (result) {
            is AiResult.Success -> fallbackManager.markSuccess(model)
            is AiResult.Failure -> when (result.openRouterScope ?: AdaptiveFailoverPolicy.failureScope(result.code ?: 0, null, null, null)) {
                OpenRouterFailureScope.PLATFORM -> pausePlatform(result)
                OpenRouterFailureScope.MODEL -> fallbackManager.markFailed(model, result.code, result.messageEn, retryAfterMillis = result.retryAfterMillis)
                else -> Unit
            }
        }
        if (result is AiResult.Success && result.data.incomplete) AiResult.Success(result.data.copy(text = result.data.text + "\n\n[پاسخ ناتمام / Response incomplete]")) else result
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
                    return classifyResponseError(response.code, modelId, rawBody, response.header("Retry-After"), response.header("X-RateLimit-Reset"), response.header("X-Should-Retry"))
                }
                val json = JSONObject(rawBody)
                if (json.optJSONObject("error") != null) {
                    val code = json.optJSONObject("error")?.optInt("code", 502) ?: 502
                    return classifyResponseError(code, modelId, rawBody, response.header("Retry-After"), response.header("X-RateLimit-Reset"), response.header("X-Should-Retry"))
                }
                val returnedModel = json.optString("model").ifBlank { modelId }
                val finishReason = json.optJSONArray("choices")?.optJSONObject(0)?.optString("finish_reason").orEmpty()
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
                if (finishReason == "error") pausePlatform(AiResult.Failure(429, "پاسخ به‌علت خطای نامشخص متوقف شد.", "Response stopped with an unclassified error.", openRouterScope = OpenRouterFailureScope.PLATFORM))
                AiResult.Success(AiResponse(text = text, model = returnedModel, usage = usage, incomplete = finishReason == "length" || finishReason == "error"))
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
                profileState.value = parseProfiles(data)
                if (profileState.value.isNotEmpty()) nextCatalogRefresh = System.currentTimeMillis() + 60 * 60 * 1000L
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
        fun classifyResponseError(code: Int, modelId: String, body: String, retryAfter: String?, reset: String?, shouldRetry: String?, now: Long = System.currentTimeMillis()): AiResult.Failure {
            val metadata = runCatching { JSONObject(body).optJSONObject("error")?.optJSONObject("metadata") }.getOrNull()
            val scope = AdaptiveFailoverPolicy.failureScope(code, metadata?.optString("limit_source")?.takeIf { it.isNotBlank() },
                metadata?.optString("provider_code")?.takeIf { it.isNotBlank() && it != "null" }, shouldRetry?.equals("true", ignoreCase = true))
            val seconds = retryAfter?.trim()?.toLongOrNull()?.takeIf { it >= 0L }?.coerceAtMost(604800L)?.times(1000L)
            val epoch = reset?.trim()?.toLongOrNull()?.let { if (it in 1..9_999_999_999L) it * 1000L else it }
            val wait = maxOf(seconds ?: ProviderRetryPolicy.parseRetryAfterMillis(retryAfter) ?: 0L, (epoch ?: now).minus(now).coerceIn(0L, 604_800_000L)).takeIf { it > 0L }
            val mapped = mapOpenRouterError(code, modelId)
            return when (scope) {
                OpenRouterFailureScope.PLATFORM -> mapped.copy(messageFa = "محدودیت حساب یا سرویس OpenRouter؛ تا بازیابی صبر کنید یا از ایجنت آفلاین استفاده کنید.", messageEn = "OpenRouter account or platform limit; wait for recovery or use an offline agent.", retryAfterMillis = wait, openRouterScope = scope)
                OpenRouterFailureScope.KEY -> mapped.copy(messageFa = "کلید OpenRouter نامعتبر است یا محدودیت اختصاصی کلید فعال شده.", messageEn = "OpenRouter key invalid or key-specific limit reached.", retryAfterMillis = wait, openRouterScope = scope)
                else -> mapped.copy(retryAfterMillis = wait, openRouterScope = scope)
            }
        }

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
