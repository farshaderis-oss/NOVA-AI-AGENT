package com.example.novaaiagent.core.ai

import com.example.novaaiagent.domain.model.OfflineResponseProfile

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
    val imageMimeType: String = "image/jpeg",
    val historyLimit: Int? = null,
    val maxOutputTokens: Int? = null
)

/** Constrain context without truncating the current prompt or changing a loaded model. */
fun AiRequest.withOfflineResponseProfile(
    profile: OfflineResponseProfile,
    isFa: Boolean,
    onDevice: Boolean
): AiRequest {
    val recent = history.takeLast(profile.historyMessages)
    val context = if (onDevice) {
        var remaining = profile.deviceHistoryChars
        recent.asReversed().mapNotNull { msg ->
            if (remaining <= 0) null
            else {
                val text = msg.text.takeLast(remaining)
                remaining -= text.length
                msg.copy(text = text)
            }
        }.asReversed()
    } else recent
    val style = if (isFa) "شیوهٔ پاسخ: ${profile.detailFa}." else "Response style: ${profile.detailEn}."
    return copy(
        systemInstruction = listOf(systemInstruction, style).filter { it.isNotBlank() }.joinToString("\n"),
        history = context,
        historyLimit = profile.historyMessages,
        // MediaPipe has a fixed total token limit at model load; do not reload it or claim a native effort setting.
        maxOutputTokens = if (onDevice) null else profile.serverOutputTokens
    )
}

/** Cloud models share response styles, while only known adapters receive a token budget. */
fun AiRequest.withCloudResponseProfile(
    profile: OfflineResponseProfile,
    isFa: Boolean,
    supportsOutputBudget: Boolean
): AiRequest {
    val contextLimit = profile.historyMessages * 2
    val style = if (isFa) "شیوهٔ پاسخ: ${profile.detailFa}." else "Response style: ${profile.detailEn}."
    return copy(
        systemInstruction = listOf(systemInstruction, style).filter { it.isNotBlank() }.joinToString("\n"),
        history = history.takeLast(contextLimit),
        historyLimit = contextLimit,
        maxOutputTokens = if (supportsOutputBudget) profile.serverOutputTokens * 2 else null
    )
}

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
