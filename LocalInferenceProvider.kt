package com.example.novaaiagent.core.ai

import com.example.novaaiagent.platform.localai.LocalInferenceEngine

class LocalInferenceProvider(
    private val engine: LocalInferenceEngine
) : AiProvider {

    override val id: String = "local_mediapipe"
    override val displayName: String = "On-Device Offline (MediaPipe)"
    override val supportedModels: List<String>
        get() = listOf(engine.status.value.loadedModelName ?: "none-loaded")

    override suspend fun sendMessage(
        apiKey: String,
        request: AiRequest
    ): AiResult<AiResponse> {
        val loaded = engine.status.value.loadedModelName
        if (loaded == null) {
            return AiResult.Failure(
                code = 404,
                messageFa = "هیچ مدل آفلاینی بارگذاری نشده است. از بخش مدل‌های آفلاین یک فایل .task/.bin بارگذاری کنید.",
                messageEn = "No offline model loaded. Import and load a .task/.bin model in Local Models."
            )
        }
        val promptBuilder = buildString {
            if (request.systemInstruction.isNotBlank()) appendLine(request.systemInstruction)
            request.history.takeLast(request.historyLimit ?: 6).forEach {
                appendLine(if (it.isUser) "User: ${it.text}" else "Assistant: ${it.text}")
            }
            append("User: ${request.userPrompt}\nAssistant:")
        }
        val res = engine.generate(promptBuilder)
        return res.fold(
            onSuccess = { text ->
                AiResult.Success(
                    AiResponse(
                        text = text.ifBlank { "(empty)" },
                        model = loaded,
                        usage = AiUsage(
                            promptTokens = GeminiApiProvider.estimateTokens(promptBuilder),
                            candidateTokens = GeminiApiProvider.estimateTokens(text),
                            totalTokens = GeminiApiProvider.estimateTokens(promptBuilder) + GeminiApiProvider.estimateTokens(text)
                        )
                    )
                )
            },
            onFailure = { err ->
                AiResult.Failure(
                    code = 500,
                    messageFa = "خطا در اجرای آفلاین: ${err.message ?: "نامشخص"}",
                    messageEn = "Offline inference error: ${err.message ?: "unknown"}"
                )
            }
        )
    }

    override suspend fun testConnection(apiKey: String, model: String): AiResult<AiUsage> {
        return if (engine.status.value.loadedModelName != null) {
            AiResult.Success(AiUsage(0, 0, 0))
        } else {
            AiResult.Failure(
                code = 404,
                messageFa = "ابتدا یک مدل آفلاین در RAM بارگذاری کنید.",
                messageEn = "Load an offline model into RAM first."
            )
        }
    }
}
