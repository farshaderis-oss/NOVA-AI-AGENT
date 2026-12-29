package com.example.novaaiagent.core.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/**
 * Native Anthropic Messages API adapter.
 *
 * Kept separate from OpenAiCompatibleProvider because Anthropic uses
 * /messages, x-api-key and anthropic-version rather than /chat/completions.
 */
class AnthropicApiProvider(
    private val baseUrlProvider: () -> String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) : AiProvider {

    override val id: String = "anthropic"
    override val displayName: String = "Anthropic Messages API"
    override val supportedModels: List<String> = listOf(
        "claude-3-5-sonnet-20241022",
        "claude-3-5-haiku-20241022"
    )

    override suspend fun fetchModels(apiKey: String): AiResult<List<String>> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isBlank()) return@withContext AiResult.Failure(401, "کلید API آنتروپیک وارد نشده است.", "Anthropic API key is missing.")
        val base = baseUrlProvider().trim().trimEnd('/')
        if (base.isBlank()) return@withContext AiResult.Failure(400, "آدرس پایه API آنتروپیک تنظیم نشده است.", "Anthropic API base URL is empty.")
        try {
            val models = linkedSetOf<String>()
            var afterId: String? = null
            var pages = 0
            do {
                val urlBuilder = "$base/models".toHttpUrl().newBuilder().addQueryParameter("limit", "100")
                afterId?.let { urlBuilder.addQueryParameter("after_id", it) }
                val request = Request.Builder().url(urlBuilder.build()).get()
                    .addHeader("x-api-key", key)
                    .addHeader("anthropic-version", "2023-06-01")
                    .build()
                var nextAfterId: String? = null
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) return@withContext AiResult.Failure(
                        response.code,
                        "دریافت مدل‌های آنتروپیک ناموفق بود (HTTP " + response.code + ").",
                        "Anthropic model discovery failed (HTTP " + response.code + ").",
                        retryAfterMillis = ProviderRetryPolicy.parseRetryAfterMillis(response.header("Retry-After"))
                    )
                    val json = JSONObject(body)
                    val data = json.optJSONArray("data") ?: JSONArray()
                    for (index in 0 until data.length()) {
                        val id = data.optJSONObject(index)?.optString("id").orEmpty().trim()
                        if (id.isNotBlank()) models.add(id)
                    }
                    if (json.optBoolean("has_more")) nextAfterId = json.optString("last_id").takeIf { it.isNotBlank() }
                }
                afterId = nextAfterId
                pages++
            } while (afterId != null && pages < 10)
            if (models.isEmpty()) AiResult.Failure(502, "آنتروپیک فهرست مدل معتبری برنگرداند.", "Anthropic returned no valid model IDs.")
            else AiResult.Success(models.sorted())
        } catch (_: SocketTimeoutException) {
            AiResult.Failure(504, "مهلت دریافت مدل‌های آنتروپیک تمام شد.", "Anthropic model discovery timed out.")
        } catch (_: IOException) {
            AiResult.Failure(503, "اتصال به سرویس آنتروپیک برقرار نشد.", "Could not reach Anthropic.")
        } catch (_: Exception) {
            AiResult.Failure(502, "پاسخ فهرست مدل‌های آنتروپیک قابل پردازش نیست.", "Could not parse Anthropic model list.")
        }
    }

    override suspend fun sendMessage(
        apiKey: String,
        request: AiRequest
    ): AiResult<AiResponse> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) {
            return@withContext AiResult.Failure(
                code = 401,
                messageFa = "کلید API آنتروپیک وارد نشده است.",
                messageEn = "Anthropic API key is missing."
            )
        }

        val base = baseUrlProvider().trim().trimEnd('/')
        if (base.isBlank()) {
            return@withContext AiResult.Failure(
                code = 400,
                messageFa = "آدرس پایه API آنتروپیک تنظیم نشده است.",
                messageEn = "Anthropic API base URL is empty."
            )
        }

        val messages = JSONArray()
        request.history.takeLast(request.historyLimit ?: 20).forEach { message ->
            messages.put(
                JSONObject()
                    .put("role", if (message.isUser) "user" else "assistant")
                    .put("content", message.text)
            )
        }

        val userContent: Any = if (!request.imageBase64.isNullOrBlank()) {
            JSONArray()
                .put(JSONObject().put("type", "text").put("text", request.userPrompt))
                .put(
                    JSONObject()
                        .put("type", "image")
                        .put(
                            "source",
                            JSONObject()
                                .put("type", "base64")
                                .put("media_type", request.imageMimeType)
                                .put("data", request.imageBase64)
                        )
                )
        } else {
            request.userPrompt
        }
        messages.put(JSONObject().put("role", "user").put("content", userContent))

        val payload = JSONObject()
            .put("model", request.model)
            .put("max_tokens", request.maxOutputTokens ?: 2048)
            .put("messages", messages)
        if (request.systemInstruction.isNotBlank()) {
            payload.put("system", request.systemInstruction)
        }

        val httpRequest = Request.Builder()
            .url("$base/messages")
            .addHeader("x-api-key", key)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("content-type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        try {
            client.newCall(httpRequest).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = runCatching {
                        JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("")
                    val safeDetail = ProviderSensitiveDataRedactor.redact(detail, key).take(180)
                    return@withContext AiResult.Failure(
                        code = response.code,
                        messageFa = "خطای API آنتروپیک (${response.code})${if (safeDetail.isNotBlank()) ": $safeDetail" else ""}",
                        messageEn = "Anthropic API error (${response.code})${if (safeDetail.isNotBlank()) ": $safeDetail" else ""}"
                    )
                }

                val json = JSONObject(body)
                val content = json.optJSONArray("content") ?: JSONArray()
                val text = buildString {
                    for (i in 0 until content.length()) {
                        val item = content.optJSONObject(i) ?: continue
                        if (item.optString("type") == "text") {
                            val part = item.optString("text")
                            if (part.isNotBlank()) {
                                if (isNotEmpty()) append('\n')
                                append(part)
                            }
                        }
                    }
                }.trim()

                if (text.isEmpty()) {
                    return@withContext AiResult.Failure(
                        code = 502,
                        messageFa = "آنتروپیک پاسخ متنی معتبری برنگرداند.",
                        messageEn = "Anthropic returned no usable text content."
                    )
                }

                val usageJson = json.optJSONObject("usage")
                val inputTokens = usageJson?.optInt("input_tokens") ?: 0
                val outputTokens = usageJson?.optInt("output_tokens") ?: 0
                AiResult.Success(
                    AiResponse(
                        text = text,
                        model = json.optString("model").ifBlank { request.model },
                        usage = AiUsage(
                            promptTokens = inputTokens,
                            candidateTokens = outputTokens,
                            totalTokens = inputTokens + outputTokens
                        )
                    )
                )
            }
        } catch (_: SocketTimeoutException) {
            AiResult.Failure(
                code = 504,
                messageFa = "اتصال به API آنتروپیک با تایم‌اوت مواجه شد.",
                messageEn = "Anthropic API request timed out."
            )
        } catch (_: IOException) {
            AiResult.Failure(
                code = 503,
                messageFa = "خطای شبکه هنگام اتصال به آنتروپیک.",
                messageEn = "Network error while contacting Anthropic."
            )
        } catch (_: Exception) {
            AiResult.Failure(
                code = 502,
                messageFa = "پردازش پاسخ آنتروپیک ناموفق بود.",
                messageEn = "Failed to process the Anthropic response."
            )
        }
    }

    override suspend fun testConnection(apiKey: String, model: String): AiResult<AiUsage> {
        return when (
            val result = sendMessage(
                apiKey = apiKey,
                request = AiRequest(
                    model = model,
                    systemInstruction = "Reply with OK only.",
                    history = emptyList(),
                    userPrompt = "Ping"
                )
            )
        ) {
            is AiResult.Success -> AiResult.Success(result.data.usage)
            is AiResult.Failure -> result
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
