package com.example.novaaiagent.core.ai

import kotlinx.coroutines.CancellationException
import org.json.JSONException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

enum class ProviderConnectionStatus(
    val labelFa: String,
    val labelEn: String,
    val isError: Boolean,
    val isRetryable: Boolean
) {
    NOT_CONFIGURED("تنظیم‌نشده", "Not configured", isError = false, isRetryable = false),
    CONNECTING("در حال اتصال…", "Connecting…", isError = false, isRetryable = false),
    CONNECTED("متصل", "Connected", isError = false, isRetryable = false),
    AUTH_FAILED("خطای احراز هویت", "Authentication failed", isError = true, isRetryable = false),
    RATE_LIMITED("محدودیت نرخ", "Rate limited", isError = true, isRetryable = true),
    NETWORK_UNAVAILABLE("شبکه در دسترس نیست", "Network unavailable", isError = true, isRetryable = true),
    SERVER_UNAVAILABLE("سرور در دسترس نیست", "Server unavailable", isError = true, isRetryable = true),
    UNKNOWN_ERROR("خطای نامشخص", "Unknown error", isError = true, isRetryable = true)
}

sealed class ProviderError(
    open val providerId: String,
    open val httpCode: Int?,
    open val retryable: Boolean,
    open val retryAfterMillis: Long?,
    open val messageFa: String,
    open val messageEn: String
) {
    data class Authentication(
        override val providerId: String,
        override val httpCode: Int?,
        override val messageFa: String,
        override val messageEn: String
    ) : ProviderError(providerId, httpCode, retryable = false, retryAfterMillis = null, messageFa, messageEn)

    data class RateLimit(
        override val providerId: String,
        override val httpCode: Int? = 429,
        override val retryAfterMillis: Long? = null,
        override val messageFa: String,
        override val messageEn: String
    ) : ProviderError(providerId, httpCode, retryable = true, retryAfterMillis = retryAfterMillis, messageFa, messageEn)

    data class Server(
        override val providerId: String,
        override val httpCode: Int,
        override val messageFa: String,
        override val messageEn: String
    ) : ProviderError(providerId, httpCode, retryable = true, retryAfterMillis = null, messageFa, messageEn)

    data class NetworkUnavailable(
        override val providerId: String,
        override val messageFa: String,
        override val messageEn: String
    ) : ProviderError(providerId, httpCode = null, retryable = true, retryAfterMillis = null, messageFa, messageEn)

    data class ConnectionTimeout(
        override val providerId: String,
        override val messageFa: String,
        override val messageEn: String
    ) : ProviderError(providerId, httpCode = null, retryable = true, retryAfterMillis = null, messageFa, messageEn)

    data class RequestTimeout(
        override val providerId: String,
        override val messageFa: String,
        override val messageEn: String
    ) : ProviderError(providerId, httpCode = null, retryable = true, retryAfterMillis = null, messageFa, messageEn)

    data class InvalidResponse(
        override val providerId: String,
        override val httpCode: Int?,
        override val messageFa: String,
        override val messageEn: String
    ) : ProviderError(providerId, httpCode, retryable = false, retryAfterMillis = null, messageFa, messageEn)

    data class EmptyResponse(
        override val providerId: String,
        override val httpCode: Int?,
        override val messageFa: String,
        override val messageEn: String
    ) : ProviderError(providerId, httpCode, retryable = false, retryAfterMillis = null, messageFa, messageEn)

    data class InvalidConfiguration(
        override val providerId: String,
        override val httpCode: Int? = null,
        override val messageFa: String,
        override val messageEn: String
    ) : ProviderError(providerId, httpCode, retryable = false, retryAfterMillis = null, messageFa, messageEn)

    data class Unknown(
        override val providerId: String,
        override val httpCode: Int? = null,
        override val messageFa: String,
        override val messageEn: String
    ) : ProviderError(providerId, httpCode, retryable = false, retryAfterMillis = null, messageFa, messageEn)

    fun toAiFailure(): AiResult.Failure = AiResult.Failure(
        code = httpCode,
        messageFa = messageFa,
        messageEn = messageEn,
        error = this,
        retryable = retryable,
        retryAfterMillis = retryAfterMillis
    )

    fun toConnectionStatus(): ProviderConnectionStatus = when (this) {
        is Authentication -> ProviderConnectionStatus.AUTH_FAILED
        is RateLimit -> ProviderConnectionStatus.RATE_LIMITED
        is NetworkUnavailable -> ProviderConnectionStatus.NETWORK_UNAVAILABLE
        is ConnectionTimeout, is RequestTimeout, is Server -> ProviderConnectionStatus.SERVER_UNAVAILABLE
        is InvalidConfiguration -> ProviderConnectionStatus.NOT_CONFIGURED
        is InvalidResponse, is EmptyResponse, is Unknown -> ProviderConnectionStatus.UNKNOWN_ERROR
    }
}

object ProviderErrorClassifier {
    fun missingApiKey(providerId: String): ProviderError.Authentication = ProviderError.Authentication(
        providerId = providerId,
        httpCode = 401,
        messageFa = "کلید API برای $providerId وارد نشده است. آن را در بخش ارائه‌دهندگان ذخیره کنید.",
        messageEn = "API key for $providerId is missing. Please save it in Providers."
    )

    fun invalidConfiguration(
        providerId: String,
        messageFa: String,
        messageEn: String,
        httpCode: Int? = null
    ): ProviderError.InvalidConfiguration = ProviderError.InvalidConfiguration(
        providerId = providerId,
        httpCode = httpCode,
        messageFa = messageFa,
        messageEn = messageEn
    )

    fun emptyResponse(providerId: String, httpCode: Int? = null): ProviderError.EmptyResponse = ProviderError.EmptyResponse(
        providerId = providerId,
        httpCode = httpCode,
        messageFa = "پاسخ متنی معتبری از مدل ($providerId) دریافت نشد.",
        messageEn = "Model ($providerId) returned an empty response."
    )

    fun fromHttpStatus(
        code: Int,
        providerId: String,
        retryAfterHeader: String? = null,
        rawDetail: String? = null,
        submittedKey: String? = null
    ): ProviderError {
        val safeDetail = CredentialRedactor.safeSummary(rawDetail, submittedKey)
        val suffix = if (safeDetail.isNotBlank()) ": $safeDetail" else ""
        return when (code) {
            401, 403 -> ProviderError.Authentication(
                providerId = providerId,
                httpCode = code,
                messageFa = "کلید API نامعتبر است یا دسترسی به $providerId مجاز نیست ($code).$suffix",
                messageEn = "Authentication failed or access denied for $providerId ($code).$suffix"
            )
            429 -> {
                val retryAfterMs = SmartRetryEngine.parseRetryAfterMillis(retryAfterHeader)
                val waitHintFa = retryAfterMs?.let { " لطفاً حدود ${(it / 1000L).coerceAtLeast(1)} ثانیه صبر کنید." }.orEmpty()
                val waitHintEn = retryAfterMs?.let { " Please wait about ${(it / 1000L).coerceAtLeast(1)}s." }.orEmpty()
                ProviderError.RateLimit(
                    providerId = providerId,
                    httpCode = 429,
                    retryAfterMillis = retryAfterMs,
                    messageFa = "محدودیت نرخ یا سهمیه $providerId پر شده است (429).$waitHintFa",
                    messageEn = "Rate limit or quota exceeded for $providerId (429).$waitHintEn"
                )
            }
            in 500..599 -> ProviderError.Server(
                providerId = providerId,
                httpCode = code,
                messageFa = "سرور $providerId با خطای داخلی مواجه شد ($code). لطفاً کمی بعد دوباره تلاش کنید.",
                messageEn = "Server error from $providerId ($code). Please retry shortly."
            )
            400 -> ProviderError.InvalidConfiguration(
                providerId = providerId,
                httpCode = 400,
                messageFa = "درخواست نامعتبر به $providerId (400). مدل یا تنظیمات را بررسی کنید.$suffix",
                messageEn = "Bad request to $providerId (400). Check model or configuration.$suffix"
            )
            404 -> ProviderError.InvalidConfiguration(
                providerId = providerId,
                httpCode = 404,
                messageFa = "مدل یا نشانی Endpoint برای $providerId پیدا نشد (404).",
                messageEn = "Model or endpoint not found for $providerId (404)."
            )
            else -> ProviderError.Unknown(
                providerId = providerId,
                httpCode = code,
                messageFa = "خطای غیرمنتظره HTTP $code از $providerId.$suffix",
                messageEn = "Unexpected HTTP $code error from $providerId.$suffix"
            )
        }
    }

    fun fromException(
        throwable: Throwable,
        providerId: String,
        submittedKey: String? = null
    ): ProviderError {
        if (throwable is CancellationException) throw throwable
        return when (throwable) {
            is SocketTimeoutException -> {
                val msg = throwable.message.orEmpty().lowercase()
                if (msg.contains("connect")) {
                    ProviderError.ConnectionTimeout(
                        providerId = providerId,
                        messageFa = "مهلت زمانی برقراری اتصال با $providerId به پایان رسید. شبکه را بررسی کنید.",
                        messageEn = "Connection timed out contacting $providerId. Check your network."
                    )
                } else {
                    ProviderError.RequestTimeout(
                        providerId = providerId,
                        messageFa = "مهلت زمانی انتظار برای پاسخ از $providerId به پایان رسید.",
                        messageEn = "Request timed out waiting for response from $providerId."
                    )
                }
            }
            is UnknownHostException, is ConnectException, is NoRouteToHostException, is IOException ->
                ProviderError.NetworkUnavailable(
                    providerId = providerId,
                    messageFa = "شبکه یا سرور $providerId در دسترس نیست. اتصال اینترنت را بررسی کنید.",
                    messageEn = "Network or server unavailable for $providerId. Check your connection."
                )
            is JSONException -> ProviderError.InvalidResponse(
                providerId = providerId,
                httpCode = null,
                messageFa = "پاسخ دریافتی از $providerId ساختار JSON معتبری ندارد.",
                messageEn = "Malformed JSON response received from $providerId."
            )
            else -> {
                val safeMsg = CredentialRedactor.safeErrorMessage(throwable, submittedKey)
                val suffix = if (safeMsg.isNotBlank()) ": $safeMsg" else ""
                ProviderError.Unknown(
                    providerId = providerId,
                    httpCode = null,
                    messageFa = "خطای نامشخص هنگام ارتباط با $providerId$suffix",
                    messageEn = "Unknown error communicating with $providerId$suffix"
                )
            }
        }
    }
}
