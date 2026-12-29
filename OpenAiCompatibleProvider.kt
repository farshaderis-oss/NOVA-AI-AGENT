package com.example.novaaiagent.core.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

enum class LocalServerPreset(
    val id: String,
    val label: String,
    val defaultBaseUrl: String,
    val defaultModel: String
) {
    OLLAMA("ollama", "Ollama (:11434)", "http://127.0.0.1:11434/v1", "llama3.2"),
    FREE_LLM_API("freellmapi", "FreeLLMAPI (:31415)", "http://127.0.0.1:31415/v1", "default"),
    LM_STUDIO("lmstudio", "LM Studio (:1234)", "http://127.0.0.1:1234/v1", "local-model"),
    CUSTOM("custom", "Custom OpenAI URL", "http://192.168.1.100:8000/v1", "custom-model")
}

class OpenAiCompatibleProvider(
    private val baseUrlProvider: () -> String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()
) : AiProvider {

    override val id: String = "local_openai"
    override val displayName: String = "Local / LAN Server (OpenAI-Compatible)"
    override val supportedModels: List<String> = listOf("llama3.2", "qwen2.5:3b", "gemma3:4b", "local-model")

    override suspend fun fetchModels(apiKey: String): AiResult<List<String>> = withContext(Dispatchers.IO) {
        val base = baseUrlProvider().trim().trimEnd('/')
        if (!isValidBaseUrl(base)) {
            return@withContext AiResult.Failure(
                code = 400,
                messageFa = "آدرس سرور معتبر نیست.",
                messageEn = "Invalid provider base URL."
            )
        }
        val builder = Request.Builder().url("$base/models").get()
        if (apiKey.isNotBlank()) builder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
        try {
            client.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext AiResult.Failure(
                        code = response.code,
                        messageFa = "دریافت مدل‌ها ناموفق بود (HTTP ${response.code}).",
                        messageEn = "Model discovery failed (HTTP ${response.code}).",
                        retryAfterMillis = ProviderRetryPolicy.parseRetryAfterMillis(response.header("Retry-After"))
                    )
                }
                val json = JSONObject(response.body?.string().orEmpty())
                val data = json.optJSONArray("data")
                val models = buildList {
                    if (data != null) {
                        for (index in 0 until data.length()) {
                            val id = data.optJSONObject(index)?.optString("id").orEmpty().trim()
                            if (id.isNotBlank()) add(id)
                        }
                    }
                }.distinct().sorted()
                if (models.isEmpty()) {
                    AiResult.Failure(
                        code = 502,
                        messageFa = "سرور پاسخ داد، اما فهرست مدل معتبری برنگرداند.",
                        messageEn = "The server returned no valid model IDs."
                    )
                } else {
                    AiResult.Success(models)
                }
            }
        } catch (_: SocketTimeoutException) {
            AiResult.Failure(504, "مهلت دریافت فهرست مدل‌ها به پایان رسید.", "Model discovery timed out.")
        } catch (_: IOException) {
            AiResult.Failure(503, "اتصال به سرویس برای دریافت مدل‌ها برقرار نشد.", "Could not reach provider to fetch models.")
        } catch (_: Exception) {
            AiResult.Failure(502, "پاسخ فهرست مدل‌ها قابل پردازش نیست.", "Could not parse the provider model list.")
        }
    }

    override suspend fun sendMessage(
        apiKey: String,
        request: AiRequest
    ): AiResult<AiResponse> = withContext(Dispatchers.IO) {
        val base = baseUrlProvider().trim().trimEnd('/')
        if (!isValidBaseUrl(base)) {
            return@withContext AiResult.Failure(
                code = 400,
                messageFa = "آدرس سرور محلی معتبر نیست.",
                messageEn = "Invalid local server base URL."
            )
        }
        val messages = JSONArray()
        if (request.systemInstruction.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", request.systemInstruction))
        }
        request.history.takeLast(request.historyLimit ?: 10).forEach { msg ->
            messages.put(
                JSONObject()
                    .put("role", if (msg.isUser) "user" else "assistant")
                    .put("content", msg.text)
            )
        }
        messages.put(JSONObject().put("role", "user").put("content", request.userPrompt))

        val payload = JSONObject()
            .put("model", request.model)
            .put("messages", messages)
        request.maxOutputTokens?.let { payload.put("max_tokens", it) }

        val builder = Request.Builder()
            .url("$base/chat/completions")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
        if (apiKey.isNotBlank()) {
            builder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
        }

        try {
            client.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext AiResult.Failure(
                        code = resp.code,
                        messageFa = "خطای سرور محلی HTTP ${resp.code} در $base",
                        messageEn = "Local server HTTP ${resp.code} at $base"
                    )
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val text = json
                    .optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
                    .orEmpty()
                if (text.isEmpty()) {
                    return@withContext AiResult.Failure(
                        code = 502,
                        messageFa = "سرور محلی پاسخ خالی برگرداند.",
                        messageEn = "Local server returned an empty response."
                    )
                }
                val usageJson = json.optJSONObject("usage")
                val usage = AiUsage(
                    promptTokens = usageJson?.optInt("prompt_tokens") ?: GeminiApiProvider.estimateTokens(request.userPrompt),
                    candidateTokens = usageJson?.optInt("completion_tokens") ?: GeminiApiProvider.estimateTokens(text),
                    totalTokens = usageJson?.optInt("total_tokens") ?: 0
                )
                AiResult.Success(AiResponse(text = text, model = request.model, usage = usage))
            }
        } catch (_: SocketTimeoutException) {
            AiResult.Failure(
                code = 504,
                messageFa = "تایم‌اوت هنگام اتصال به سرور محلی ($base).",
                messageEn = "Timeout connecting to local server ($base)."
            )
        } catch (_: IOException) {
            AiResult.Failure(
                code = 503,
                messageFa = "عدم دسترسی به سرور محلی ($base). شبکه LAN و پورت را بررسی کنید.",
                messageEn = "Cannot reach local server ($base). Check LAN/port."
            )
        } catch (_: Exception) {
            AiResult.Failure(
                code = 502,
                messageFa = "خطا در پردازش پاسخ سرور محلی.",
                messageEn = "Failed to parse local server response."
            )
        }
    }

    override suspend fun testConnection(apiKey: String, model: String): AiResult<AiUsage> {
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

    companion object {
        internal fun isValidBaseUrl(value: String): Boolean {
            val raw = value.trim()
            if (!raw.startsWith("https://", true) && !raw.startsWith("http://", true)) return false
            val url = raw.toHttpUrlOrNull() ?: return false
            return url.username.isEmpty() && url.password.isEmpty() && url.query == null && url.fragment == null
        }

        // A preview must not modify the endpoint used by an active conversation.
        internal fun discoveryPreview(baseUrl: String): AiProvider =
            ReliableAiProvider(OpenAiCompatibleProvider(baseUrlProvider = { baseUrl }))


        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
