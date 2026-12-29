package com.example.novaaiagent.core.ai

data class AiMessage(
    val isUser: Boolean,
    val text: String
)

data class AiRequest(
    val model: String,
    val systemInstruction: String,
    val history: List<AiMessage>,
    val userPrompt: String,
    val imageBase64: String? = null,
    val imageMimeType: String = "image/jpeg"
)

data class AiUsage(
    val promptTokens: Int = 0,
    val candidateTokens: Int = 0,
    val totalTokens: Int = 0
)

data class AiResponse(
    val text: String,
    val model: String,
    val usage: AiUsage,
    val failoverAttempts: Int = 0
)

sealed class AiResult<out T> {
    data class Success<T>(val data: T) : AiResult<T>()
    data class Failure(
        val code: Int? = null,
        val messageFa: String,
        val messageEn: String,
        val retryAfterMillis: Long? = null
    ) : AiResult<Nothing>()
}

interface AiProvider {
    val id: String
    val displayName: String
    val supportedModels: List<String>

    suspend fun sendMessage(
        apiKey: String,
        request: AiRequest
    ): AiResult<AiResponse>

    suspend fun testConnection(
        apiKey: String,
        model: String
    ): AiResult<AiUsage>

    /** Returns live model IDs when supported; native providers may expose their known models. */
    suspend fun fetchModels(apiKey: String): AiResult<List<String>> =
        if (supportedModels.isNotEmpty()) AiResult.Success(supportedModels)
        else AiResult.Failure(
            code = 501,
            messageFa = "دریافت فهرست مدل‌ها برای این ارائه‌دهنده پشتیبانی نمی‌شود.",
            messageEn = "Live model discovery is not supported by this provider."
        )
}
