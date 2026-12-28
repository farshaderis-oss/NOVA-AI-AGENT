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
        .build(),
    override val id: String = "local_openai",
    override val displayName: String = "Local / LAN Server (OpenAI-Compatible)",
    private val retryEngine: SmartRetryEngine = SmartRetryEngine()
) : AiProvider {

    override val supportedModels: List<String> = listOf("llama3.2", "qwen2.5:3b", "gemma3:4b", "local-model")

    override suspend fun sendMessage(
        apiKey: String,
        request: AiRequest
    ): AiResult<AiResponse> = withContext(Dispatchers.IO) {
        val base = baseUrlProvider().trim().trimEnd('/')
        if (base.isEmpty()) {
            return@withContext ProviderErrorClassifier.invalidConfiguration(
                providerId = id,
                httpCode = 400,
                messageFa = "آدرس سرور محلی تنظیم نشده است.",
                messageEn = "Local server base URL is empty."
            ).toAiFailure()
        }
        val cleanKey = apiKey.trim()
        val messages = JSONArray()
        if (request.systemInstruction.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", request.systemInstruction))
        }
        request.history.takeLast(10).forEach { msg ->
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

        val builder = Request.Builder()
            .url("$base/chat/completions")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
        if (cleanKey.isNotEmpty()) {
            builder.addHeader("Authorization", "Bearer $cleanKey")
        }
        val httpRequest = builder.build()

        retryEngine.execute(providerId = id) {
            try {
                client.newCall(httpRequest).execute().use { resp ->
                    val rawBody = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val detail = runCatching {
                            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                        }.getOrDefault("")
                        return@execute ProviderErrorClassifier.fromHttpStatus(
                            code = resp.code,
                            providerId = id,
                            retryAfterHeader = resp.header("Retry-After"),
                            rawDetail = detail,
                            submittedKey = cleanKey
                        ).toAiFailure()
                    }
                    val json = JSONObject(rawBody)
                    val text = json
                        .optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        ?.trim()
                        .orEmpty()
                    if (text.isEmpty()) {
                        return@execute ProviderErrorClassifier.emptyResponse(id, resp.code).toAiFailure()
                    }
                    val usageJson = json.optJSONObject("usage")
                    val usage = AiUsage(
                        promptTokens = usageJson?.optInt("prompt_tokens") ?: GeminiApiProvider.estimateTokens(request.userPrompt),
                        candidateTokens = usageJson?.optInt("completion_tokens") ?: GeminiApiProvider.estimateTokens(text),
                        totalTokens = usageJson?.optInt("total_tokens") ?: 0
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
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
