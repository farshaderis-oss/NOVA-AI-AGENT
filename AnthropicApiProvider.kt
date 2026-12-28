package com.example.novaaiagent.core.ai

import kotlinx.coroutines.Dispatchers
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
        request.history.takeLast(20).forEach { message ->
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
            .put("max_tokens", 2048)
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
                    val safeDetail = detail.take(180)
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
