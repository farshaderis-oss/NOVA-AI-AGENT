package com.example.novaaiagent.agent

import com.example.novaaiagent.core.ai.ProviderSensitiveDataRedactor

data class LearningCandidate(
    val title: String,
    val content: String,
    val confidence: Float,
    val createdAtMillis: Long,
    val ttlMillis: Long = DEFAULT_TTL_MILLIS
) {
    companion object {
        const val DEFAULT_TTL_MILLIS: Long = 30L * 24L * 60L * 60L * 1000L
    }
}

sealed class LearningDecision {
    data class Accept(
        val sanitizedTitle: String,
        val sanitizedContent: String,
        val replacesTitle: String? = null
    ) : LearningDecision()

    data class Reject(val reasonCode: String) : LearningDecision()
}

/**
 * Pure policy gate for controlled memory/learning updates reusing the existing
 * Room `memories` table (no destructive schema changes). Enforces feature toggle,
 * confidence threshold, redaction, duplicate prevention, TTL expiry, and
 * explicit contradiction replacement.
 */
object ControlledLearningPolicy {
    const val MIN_CONFIDENCE = 0.65f
    const val MAX_TITLE_LENGTH = 80
    const val MAX_CONTENT_LENGTH = 1_200

    fun evaluate(
        candidate: LearningCandidate,
        existingEntries: List<LearningCandidate>,
        learningEnabled: Boolean,
        nowMillis: Long
    ): LearningDecision {
        if (!learningEnabled) return LearningDecision.Reject("LEARNING_DISABLED")
        if (candidate.confidence < MIN_CONFIDENCE) return LearningDecision.Reject("LOW_CONFIDENCE")
        if (isExpired(candidate, nowMillis)) return LearningDecision.Reject("EXPIRED")

        val safeTitle = ProviderSensitiveDataRedactor.redact(candidate.title.trim()).take(MAX_TITLE_LENGTH)
        val safeContent = ProviderSensitiveDataRedactor.redact(candidate.content.trim()).take(MAX_CONTENT_LENGTH)
        if (safeTitle.isBlank() || safeContent.isBlank()) return LearningDecision.Reject("EMPTY_CONTENT")

        val activeExisting = existingEntries.filterNot { isExpired(it, nowMillis) }
        val duplicate = activeExisting.any {
            it.title.trim().equals(safeTitle, ignoreCase = true) &&
                it.content.trim().equals(safeContent, ignoreCase = true)
        }
        if (duplicate) return LearningDecision.Reject("DUPLICATE")

        val sameTitle = activeExisting.firstOrNull { it.title.trim().equals(safeTitle, ignoreCase = true) }
        if (sameTitle != null) {
            return if (candidate.confidence >= sameTitle.confidence) {
                LearningDecision.Accept(safeTitle, safeContent, replacesTitle = sameTitle.title)
            } else {
                LearningDecision.Reject("CONTRADICTION_LOWER_CONFIDENCE")
            }
        }
        return LearningDecision.Accept(safeTitle, safeContent)
    }

    fun isExpired(entry: LearningCandidate, nowMillis: Long): Boolean {
        return entry.ttlMillis > 0L && (nowMillis - entry.createdAtMillis) > entry.ttlMillis
    }

    fun filterExpired(entries: List<LearningCandidate>, nowMillis: Long): List<LearningCandidate> {
        return entries.filterNot { isExpired(it, nowMillis) }
    }
}
