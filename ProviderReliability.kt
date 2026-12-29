package com.example.novaaiagent.core.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

enum class ProviderConnectionStatus {
    NOT_TESTED,
    NOT_CONFIGURED,
    CONNECTING,
    CONNECTED,
    AUTHENTICATION_FAILED,
    RATE_LIMITED,
    NETWORK_UNAVAILABLE,
    SERVER_UNAVAILABLE,
    CONFIGURATION_ERROR,
    UNKNOWN_ERROR
}

data class ProviderErrorClassification(
    val status: ProviderConnectionStatus,
    val retryable: Boolean,
    val messageFa: String,
    val messageEn: String
)

/**
 * Shared provider error mapping. Retryability describes the failure only;
 * callers must still ensure the operation is idempotent before retrying it.
 */
object ProviderErrorClassifier {
    fun classify(httpCode: Int? = null, networkUnavailable: Boolean = false): ProviderErrorClassification =
        when {
            httpCode == 401 || httpCode == 403 -> ProviderErrorClassification(
                ProviderConnectionStatus.AUTHENTICATION_FAILED, false,
                "کلید API یا مجوز دسترسی معتبر نیست؛ تنظیمات ارائه‌دهنده را بررسی کنید.",
                "Provider credentials or permissions are invalid."
            )
            httpCode == 429 -> ProviderErrorClassification(
                ProviderConnectionStatus.RATE_LIMITED, true,
                "محدودیت درخواست فعال شده است؛ کمی بعد دوباره تلاش کنید.",
                "The provider rate limit was reached. Try again later."
            )
            httpCode == 408 || httpCode == 504 -> ProviderErrorClassification(
                ProviderConnectionStatus.NETWORK_UNAVAILABLE, true,
                "مهلت اتصال به پایان رسید؛ اتصال اینترنت یا سرور را بررسی کنید.",
                "The provider request timed out."
            )
            httpCode != null && httpCode in 500..599 -> ProviderErrorClassification(
                ProviderConnectionStatus.SERVER_UNAVAILABLE, true,
                "سرویس‌دهنده موقتاً در دسترس نیست.",
                "The provider server is temporarily unavailable."
            )
            networkUnavailable -> ProviderErrorClassification(
                ProviderConnectionStatus.NETWORK_UNAVAILABLE, true,
                "اتصال شبکه برقرار نیست؛ اینترنت یا شبکه محلی را بررسی کنید.",
                "Network is unavailable. Check your internet or local network."
            )
            httpCode != null && httpCode in 400..499 -> ProviderErrorClassification(
                ProviderConnectionStatus.CONFIGURATION_ERROR, false,
                "درخواست یا تنظیمات ارائه‌دهنده معتبر نیست (HTTP $httpCode).",
                "The provider rejected the request (HTTP $httpCode)."
            )
            else -> ProviderErrorClassification(
                ProviderConnectionStatus.UNKNOWN_ERROR, false,
                "خطای پیش‌بینی‌نشده‌ای در ارتباط با ارائه‌دهنده رخ داد.",
                "An unexpected provider error occurred."
            )
        }
}

/**
 * Bounded exponential backoff for idempotent operations (for example GET /models).
 * Do not automatically wrap chat-generation POST requests unless the server supports
 * an idempotency key; repeating them may create duplicate usage charges.
 */
object ProviderRetryPolicy {
    const val DEFAULT_MAX_ATTEMPTS = 3
    private const val INITIAL_DELAY_MS = 500L
    private const val MAX_DELAY_MS = 8_000L

    fun isRetryableHttpCode(code: Int): Boolean =
        code == 408 || code == 429 || code in 500..599

    fun parseRetryAfterMillis(value: String?): Long? {
        val raw = value?.trim() ?: return null
        val seconds = raw.toLongOrNull() ?: return try {
            val deadline = java.time.ZonedDateTime.parse(raw, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME)
            (deadline.toInstant().toEpochMilli() - System.currentTimeMillis()).coerceIn(0L, 60_000L)
        } catch (_: java.time.DateTimeException) {
            null
        } catch (_: ArithmeticException) {
            null
        }
        if (seconds < 0) return null
        return seconds.coerceIn(0L, 60L) * 1_000L
    }

    fun delayMillis(
        retryIndex: Int,
        retryAfterMillis: Long? = null,
        jitterMillis: Long = 0L
    ): Long {
        require(retryIndex >= 0) { "retryIndex must not be negative" }
        val exponent = retryIndex.coerceAtMost(10)
        val exponential = (INITIAL_DELAY_MS * (1L shl exponent)).coerceAtMost(MAX_DELAY_MS)
        val serverDelay = retryAfterMillis?.coerceIn(0L, 60_000L)
        return ((serverDelay ?: exponential) + jitterMillis.coerceIn(0L, 500L))
            .coerceAtMost(60_500L)
    }
}

/** Executes a bounded retry loop. The supplied block should be idempotent. */
object ProviderRetryExecutor {
    suspend fun <T> execute(
        maxAttempts: Int = ProviderRetryPolicy.DEFAULT_MAX_ATTEMPTS,
        shouldRetry: (Exception) -> Boolean,
        delayForRetry: (retryIndex: Int) -> Long = { ProviderRetryPolicy.delayMillis(it) },
        block: suspend (attempt: Int) -> T
    ): T {
        require(maxAttempts >= 1) { "maxAttempts must be at least one" }
        var attempt = 1
        while (true) {
            try {
                return block(attempt)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (attempt >= maxAttempts || !shouldRetry(error)) throw error
                delay(delayForRetry(attempt - 1).coerceAtLeast(0L))
                attempt++
            }
        }
    }
}

/** Redacts common credential formats before diagnostic text is shown or persisted. */
object ProviderSensitiveDataRedactor {
    private val querySecret = Regex("(?i)([?&](?:key|api_key|apikey|access_token|token)=)[^&\\s]+")
    private val bearerSecret = Regex("(?i)(Bearer\\s+)[A-Za-z0-9._~+/=-]+")
    private val apiKeyHeader = Regex("(?i)((?:x-api-key|x-goog-api-key)\\s*[:=]\\s*)[^,;\\s]+")
    private val rawProviderToken = Regex("\\b(?:sk-[A-Za-z0-9._-]{12,}|AIza[0-9A-Za-z_-]{20,}|nvapi-[A-Za-z0-9._-]{12,}|gsk_[A-Za-z0-9._-]{12,})\\b")
    fun redact(value: String, submittedKey: String = ""): String = value
        .let { if (submittedKey.isBlank()) it else it.replace(submittedKey.trim(), "[REDACTED]") }
        .replace(querySecret) { it.groupValues[1] + "[REDACTED]" }
        .replace(bearerSecret) { it.groupValues[1] + "[REDACTED]" }
        .replace(apiKeyHeader) { it.groupValues[1] + "[REDACTED]" }
            .replace(rawProviderToken, "[REDACTED]")
}

/**
 * Adds bounded retries to provider model discovery only. Chat generation is a POST
 * and is deliberately not retried here to avoid duplicate inference charges.
 */
class ReliableAiProvider(private val delegate: AiProvider) : AiProvider {
    override val id: String get() = delegate.id
    override val displayName: String get() = delegate.displayName
    override val supportedModels: List<String> get() = delegate.supportedModels

    private fun <T> AiResult<T>.sanitized(apiKey: String): AiResult<T> = when (this) {
        is AiResult.Success -> this
        is AiResult.Failure -> copy(
            messageFa = ProviderSensitiveDataRedactor.redact(messageFa, apiKey),
            messageEn = ProviderSensitiveDataRedactor.redact(messageEn, apiKey)
        )
    }

    override suspend fun fetchModels(apiKey: String): AiResult<List<String>> {
        var attempt = 0
        while (true) {
            when (val result = delegate.fetchModels(apiKey)) {
                is AiResult.Success -> return result
                is AiResult.Failure -> {
                    val code = result.code
                    if (code == null || !ProviderRetryPolicy.isRetryableHttpCode(code) ||
                        attempt >= ProviderRetryPolicy.DEFAULT_MAX_ATTEMPTS - 1
                    ) return result.sanitized(apiKey)
                    val jitter = kotlin.random.Random.nextLong(0L, 251L)
                    delay(ProviderRetryPolicy.delayMillis(attempt, result.retryAfterMillis, jitterMillis = jitter))
                    attempt++
                }
            }
        }
    }

    override suspend fun sendMessage(apiKey: String, request: AiRequest): AiResult<AiResponse> =
        delegate.sendMessage(apiKey, request).sanitized(apiKey)

    override suspend fun testConnection(apiKey: String, model: String): AiResult<AiUsage> =
        delegate.testConnection(apiKey, model).sanitized(apiKey)
}


/**
 * Verifies provider reachability without generating billable chat completions.
 * Remote providers use their idempotent model-list GET endpoint. The on-device
 * MediaPipe provider uses its local in-memory model check instead.
 */
object ProviderConnectionProbe {
    suspend fun check(
        provider: AiProvider,
        apiKey: String,
        model: String
    ): AiResult<List<String>> {
        if (provider.id != "local_mediapipe") {
            return provider.fetchModels(apiKey)
        }
        return when (val local = provider.testConnection(apiKey, model)) {
            is AiResult.Success -> AiResult.Success(
                listOf(model.ifBlank { provider.supportedModels.firstOrNull() ?: "on-device-model" })
            )
            is AiResult.Failure -> local
        }
    }
}
