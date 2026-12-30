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
                return AiResult.Failure(
                    500,
                    basicReply("خواندن وضعیت دستگاه ناموفق بود.", true),
                    basicReply("Device diagnostic failed.", false)
                )
            }
            val response = basicReply(diagnostic, fa)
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
        private const val OLD_SETUP_FA = "هستهٔ زبانی نوا هنوز بارگذاری نشده است. برای پاسخ‌گویی کامل، مدل Gemma 3 1B IT را دانلود کنید؛ سپس فایل .task را در مدل‌های آفلاین وارد و بارگذاری کنید."
        private const val OLD_SETUP_EN = "NOVA's language model is not loaded yet. For full chat, download Gemma 3 1B IT, then import and load the .task file in Offline Models."
        private const val SETUP_FA = "هستهٔ زبانی نوا هنوز بارگذاری نشده است. مدل Qwen 2.5 0.5B را با دکمهٔ دانلود داخل نوا دریافت و فعال کنید."
        private const val SETUP_EN = "NOVA's language model is not loaded yet. Download and activate Qwen 2.5 0.5B directly in NOVA."

        // The localized notice is persisted with the reply, so setup actions survive
        // a restart even when the in-memory model metadata is no longer available.
        fun basicReply(diagnostic: String?, isFa: Boolean): String {
            val notice = if (isFa) SETUP_FA else SETUP_EN
            return listOfNotNull(diagnostic?.takeIf { it.isNotBlank() }, notice).joinToString("\n\n")
        }

        fun hasSetupNotice(reply: String): Boolean =
            reply.endsWith(SETUP_FA) || reply.endsWith(SETUP_EN) ||
                reply.endsWith(OLD_SETUP_FA) || reply.endsWith(OLD_SETUP_EN)
    }
}
