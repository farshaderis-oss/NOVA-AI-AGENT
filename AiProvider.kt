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
    val imageMimeType: String = "image/jpeg",
    val bridgeSystemInstructionEn: String? = null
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
    val failoverAttempts: Int = 0,
    val incomplete: Boolean = false
)

sealed class AiResult<out T> {
    data class Success<T>(val data: T) : AiResult<T>()
    data class Failure(
        val code: Int? = null,
        val messageFa: String,
        val messageEn: String,
        val retryAfterMillis: Long? = null,
        val openRouterScope: OpenRouterFailureScope? = null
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


/** Capabilities reflect implemented request paths, not model marketing names. */
data class ChatCapabilities(
    val text: Boolean,
    val dictation: Boolean,
    val liveVoice: Boolean,
    val imageInput: Boolean = false,
    val fileInput: Boolean = false,
    val imageGeneration: Boolean = false,
    val videoGeneration: Boolean = false,
    val audioGeneration: Boolean = false,
    val advancedWork: Boolean = false
) {
    companion object {
        fun resolve(
            providerId: String,
            configured: Boolean,
            localModelLoaded: Boolean,
            networkAvailable: Boolean,
            internetAvailable: Boolean,
            speechAvailable: Boolean,
            ttsAvailable: Boolean
        ): ChatCapabilities {
            val onDevice = providerId == "local_mediapipe"
            val lan = providerId in setOf("local_openai", "ollama", "lm_studio", "freellmapi", "custom")
            val text = configured && (onDevice || lan || networkAvailable && internetAvailable)
            // The currently implemented speech recognizer may use a remote service.
            // Never enable it for offline/on-device or private LAN sessions.
            val dictation = text && !onDevice && !lan && internetAvailable && speechAvailable
            return ChatCapabilities(
                text = text,
                dictation = dictation,
                liveVoice = dictation && ttsAvailable,
                advancedWork = text && (!onDevice || localModelLoaded)
            )
        }
    }
}
