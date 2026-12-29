package com.example.novaaiagent.core.ai

import com.example.novaaiagent.platform.localai.LocalInferenceEngine

class LocalInferenceProvider(
    private val engine: LocalInferenceEngine,
    private val diagnostics: suspend (String, Boolean) -> String? = { _, _ -> null }
) : AiProvider {

    override val id: String = "local_mediapipe"
    override val displayName: String = "On-Device Offline (MediaPipe)"
    override val supportedModels: List<String>
        get() = listOf(engine.status.value.loadedModelName ?: CORE_MODEL)

    override suspend fun sendMessage(
        apiKey: String,
        request: AiRequest
    ): AiResult<AiResponse> {
        if (request.imageBase64 != null) {
            return AiResult.Failure(400, "این مسیر فقط متن را پشتیبانی می‌کند.", "This inference path supports text only.")
        }
        val loaded = engine.status.value.loadedModelName
        if (loaded == null) {
            val fa = request.systemInstruction.contains("فارسی")
            val command = request.userPrompt.trim().lowercase()
            val diagnostic = try {
                diagnostics(command, fa)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return AiResult.Failure(500, "خواندن وضعیت دستگاه ناموفق بود.", "Device diagnostic failed.")
            }
            val response = diagnostic ?: if (fa) {
                "نوا کور در حالت پایه آفلاین فعال است. می‌توانم وضعیت باتری، دستگاه و اتصال شبکه را بخوانم. برای چت آزاد و تحلیل، یک مدل سازگار را از بخش مدل‌های آفلاین بارگذاری کنید. هیچ درخواست خارجی ارسال نشد."
            } else {
                "NOVA Core is active in basic offline mode. I can read battery, device and network status. Load a compatible model in Local Models for general chat and analysis. No external request was sent."
            }
            return AiResult.Success(AiResponse(response, CORE_MODEL, AiUsage()))
        }
        val promptBuilder = buildString {
            if (request.systemInstruction.isNotBlank()) appendLine(request.systemInstruction)
            request.history.takeLast(6).forEach {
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
    companion object {
        const val CORE_MODEL = "nova-core-basic"
    }
}
