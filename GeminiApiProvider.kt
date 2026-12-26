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

class GeminiApiProvider(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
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
            return@withContext AiResult.Failure(
                code = 401,
                messageFa = "کلید API وارد نشده است. لطفاً در تنظیمات > پیکربندی API آن را ذخیره کنید.",
                messageEn = "API key is missing. Please save it in Settings > API Configuration."
            )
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

        val endpoint = "$BASE_URL/${request.model}:generateContent?key=$cleanKey"
        val httpRequest = Request.Builder()
            .url(endpoint)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        try {
            client.newCall(httpRequest).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext mapHttpError(response.code)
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
                    return@withContext AiResult.Failure(
                        code = response.code,
                        messageFa = "پاسخ متنی معتبری از مدل دریافت نشد.",
                        messageEn = "Model returned an empty response."
                    )
                }

                val meta = json.optJSONObject("usageMetadata")
                val usage = AiUsage(
                    promptTokens = meta?.optInt("promptTokenCount") ?: estimateTokens(request.userPrompt),
                    candidateTokens = meta?.optInt("candidatesTokenCount") ?: estimateTokens(text),
                    totalTokens = meta?.optInt("totalTokenCount") ?: (estimateTokens(request.userPrompt) + estimateTokens(text))
                )
                AiResult.Success(AiResponse(text = text, model = request.model, usage = usage))
            }
        } catch (_: SocketTimeoutException) {
            AiResult.Failure(
                messageFa = "مهلت زمانی اتصال به Gemini به پایان رسید (Timeout). اتصال اینترنت را بررسی کنید.",
                messageEn = "Gemini request timed out. Check your internet connection."
            )
        } catch (_: IOException) {
            AiResult.Failure(
                messageFa = "خطای شبکه هنگام اتصال به سرور Google Gemini.",
                messageEn = "Network error while contacting Google Gemini."
            )
        } catch (_: Exception) {
            AiResult.Failure(
                messageFa = "خطا در پردازش پاسخ دریافتی از مدل.",
                messageEn = "Failed to parse model response."
            )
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

        fun mapHttpError(code: Int): AiResult.Failure {
            val (fa, en) = when (code) {
                400 -> "درخواست نامعتبر است (400). نام مدل یا فرمت ورودی را بررسی کنید." to "Bad request (400). Check model name or payload."
                401 -> "کلید API نامعتبر یا منقضی است (401)." to "Invalid or unauthorized API key (401)."
                403 -> "دسترسی به این مدل یا API مجاز نیست (403)." to "Access denied for this API key or model (403)."
                429 -> "سهمیه یا محدودیت نرخ درخواست پر شده است (429)." to "Rate limit or quota exceeded (429)."
                in 500..599 -> "خطای داخلی سرور Google Gemini ($code). کمی بعد تلاش کنید." to "Gemini server error ($code). Please retry shortly."
                else -> "خطای HTTP غیرمنتظره ($code)." to "Unexpected HTTP error ($code)."
            }
            return AiResult.Failure(code = code, messageFa = fa, messageEn = en)
        }
    }
}
