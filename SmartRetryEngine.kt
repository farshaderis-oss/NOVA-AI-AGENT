package com.example.novaaiagent.core.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.min
import kotlin.random.Random

data class RetryConfig(
    val maxRetries: Int = 2,
    val baseDelayMillis: Long = 400L,
    val maxDelayMillis: Long = 10_000L,
    val jitterRatio: Double = 0.25,
    val maxTotalAttempts: Int = 5
) {
    val effectiveMaxAttempts: Int
        get() = min((maxRetries.coerceIn(0, 5)) + 1, maxTotalAttempts.coerceIn(1, 6))
}

class SmartRetryEngine(
    val config: RetryConfig = RetryConfig(),
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
    private val jitterSource: () -> Double = { Random.nextDouble() },
    private val nowMillisProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val inFlightMutex = Mutex()
    private val inFlightKeys = mutableSetOf<String>()

    suspend fun <T> execute(
        providerId: String,
        requestKey: String? = null,
        block: suspend (attempt: Int) -> AiResult<T>
    ): AiResult<T> {
        val dedupeKey = requestKey?.trim()?.takeIf { it.isNotEmpty() }
        if (dedupeKey != null) {
            val acquired = inFlightMutex.withLock { inFlightKeys.add(dedupeKey) }
            if (!acquired) {
                return ProviderError.InvalidConfiguration(
                    providerId = providerId,
                    httpCode = 409,
                    messageFa = "درخواست مشابه در حال ارسال است. لطفاً کمی صبر کنید.",
                    messageEn = "An identical request is already in progress. Please wait."
                ).toAiFailure()
            }
        }

        try {
            val maxAttempts = config.effectiveMaxAttempts
            var lastFailure: AiResult.Failure? = null

            for (attempt in 0 until maxAttempts) {
                val result = try {
                    block(attempt)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    ProviderErrorClassifier.fromException(t, providerId).toAiFailure()
                }

                when (result) {
                    is AiResult.Success -> return result
                    is AiResult.Failure -> {
                        lastFailure = result
                        val canRetry = result.retryable && attempt < maxAttempts - 1
                        if (!canRetry) {
                            return result
                        }
                        val waitMs = computeDelayMillis(
                            attempt = attempt,
                            retryAfterMillis = result.retryAfterMillis
                        )
                        delayFn(waitMs)
                    }
                }
            }

            return lastFailure ?: ProviderError.Unknown(
                providerId = providerId,
                httpCode = null,
                messageFa = "تلاش‌های مجدد برای ارتباط با $providerId به پایان رسید.",
                messageEn = "Retry attempts exhausted contacting $providerId."
            ).toAiFailure()
        } finally {
            if (dedupeKey != null) {
                inFlightMutex.withLock { inFlightKeys.remove(dedupeKey) }
            }
        }
    }

    fun computeDelayMillis(attempt: Int, retryAfterMillis: Long? = null): Long {
        if (retryAfterMillis != null && retryAfterMillis > 0L) {
            return retryAfterMillis.coerceIn(MIN_RETRY_DELAY_MS, MAX_RETRY_AFTER_MS)
        }
        val safeAttempt = attempt.coerceIn(0, 6)
        val exponential = (config.baseDelayMillis * (1L shl safeAttempt))
            .coerceAtMost(config.maxDelayMillis)
        val boundedJitterRatio = config.jitterRatio.coerceIn(0.0, 0.5)
        val maxJitter = (exponential * boundedJitterRatio).toLong()
        val jitter = if (maxJitter > 0L) {
            (jitterSource().coerceIn(0.0, 1.0) * maxJitter).toLong()
        } else 0L
        return (exponential + jitter).coerceAtLeast(0L)
    }

    companion object {
        const val MIN_RETRY_DELAY_MS = 250L
        const val MAX_RETRY_AFTER_MS = 60_000L

        fun parseRetryAfterMillis(
            headerValue: String?,
            nowMillis: Long = System.currentTimeMillis()
        ): Long? {
            val raw = headerValue?.trim().orEmpty()
            if (raw.isEmpty()) return null
            raw.toLongOrNull()?.let { seconds ->
                if (seconds <= 0L) return MIN_RETRY_DELAY_MS
                return (seconds * 1000L).coerceIn(MIN_RETRY_DELAY_MS, MAX_RETRY_AFTER_MS)
            }
            return runCatching {
                val parsed = ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME)
                val diff = parsed.toInstant().toEpochMilli() - nowMillis
                if (diff <= 0L) MIN_RETRY_DELAY_MS
                else diff.coerceIn(MIN_RETRY_DELAY_MS, MAX_RETRY_AFTER_MS)
            }.getOrNull()
        }
    }
}
