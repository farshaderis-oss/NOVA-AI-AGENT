package com.example.novaaiagent.core.ai

/**
 * Redacts API keys, auth headers, and sensitive tokens from error text,
 * URLs, and exception messages before they reach UI or diagnostic surfaces.
 */
object CredentialRedactor {
    private const val REDACTED = "[REDACTED]"

    private val authHeaderRegex = Regex(
        pattern = "(?i)(authorization\\s*[:=]\\s*bearer\\s+|x-api-key\\s*[:=]\\s*|x-goog-api-key\\s*[:=]\\s*)([^\\s,;\"']+)"
    )
    private val querySecretRegex = Regex(
        pattern = "(?i)([?&](?:key|api_key|apikey|token|access_token)=)([^&\\s\"']+)"
    )
    private val knownTokenRegex = Regex(
        pattern = "(sk-or-v1-[A-Za-z0-9_-]{8,}|sk-ant-[A-Za-z0-9_-]{8,}|sk-[A-Za-z0-9_-]{12,}|AIza[0-9A-Za-z_-]{16,}|gsk_[A-Za-z0-9_-]{12,}|xai-[A-Za-z0-9_-]{12,})"
    )

    fun redact(input: String?, submittedKey: String? = null): String {
        if (input.isNullOrBlank()) return ""
        var sanitized = input
        val cleanKey = submittedKey?.trim().orEmpty()
        if (cleanKey.length >= 6) {
            sanitized = sanitized.replace(cleanKey, REDACTED)
        }
        sanitized = authHeaderRegex.replace(sanitized) { match ->
            match.groupValues[1] + REDACTED
        }
        sanitized = querySecretRegex.replace(sanitized) { match ->
            match.groupValues[1] + REDACTED
        }
        sanitized = knownTokenRegex.replace(sanitized, REDACTED)
        return sanitized
    }

    fun safeSummary(raw: String?, submittedKey: String? = null, maxLength: Int = 160): String {
        val redacted = redact(raw, submittedKey).replace(Regex("\\s+"), " ").trim()
        return if (redacted.length > maxLength) redacted.take(maxLength) + "…" else redacted
    }

    fun safeErrorMessage(throwable: Throwable?, submittedKey: String? = null): String {
        return safeSummary(throwable?.message, submittedKey)
    }
}
