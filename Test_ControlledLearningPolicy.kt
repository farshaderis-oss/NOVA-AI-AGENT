package com.example.novaaiagent

import com.example.novaaiagent.agent.ControlledLearningPolicy
import com.example.novaaiagent.agent.LearningCandidate
import com.example.novaaiagent.agent.LearningDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Test_ControlledLearningPolicy {
    private val now = 1_700_000_000_000L

    @Test
    fun enforcesDisableToggleConfidenceAndRedaction() {
        val base = LearningCandidate("API Pref", "Bearer secretToken123", 0.9f, now)
        assertEquals(
            LearningDecision.Reject("LEARNING_DISABLED"),
            ControlledLearningPolicy.evaluate(base, emptyList(), learningEnabled = false, nowMillis = now)
        )
        assertEquals(
            LearningDecision.Reject("LOW_CONFIDENCE"),
            ControlledLearningPolicy.evaluate(base.copy(confidence = 0.4f), emptyList(), true, now)
        )
        val accepted = ControlledLearningPolicy.evaluate(base, emptyList(), true, now) as LearningDecision.Accept
        assertFalse(accepted.sanitizedContent.contains("secretToken123"))
        assertTrue(accepted.sanitizedContent.contains("[REDACTED]"))
    }

    @Test
    fun preventsDuplicatesAndHandlesContradictionsByConfidence() {
        val existing = listOf(LearningCandidate("Theme", "Light", 0.8f, now))
        val dup = LearningCandidate("theme", "light", 0.9f, now)
        assertEquals(LearningDecision.Reject("DUPLICATE"), ControlledLearningPolicy.evaluate(dup, existing, true, now))

        val weaker = LearningCandidate("Theme", "Dark", 0.7f, now)
        assertEquals(
            LearningDecision.Reject("CONTRADICTION_LOWER_CONFIDENCE"),
            ControlledLearningPolicy.evaluate(weaker, existing, true, now)
        )

        val stronger = LearningCandidate("Theme", "Dark", 0.9f, now)
        val replaced = ControlledLearningPolicy.evaluate(stronger, existing, true, now) as LearningDecision.Accept
        assertEquals("Theme", replaced.replacesTitle)
    }

    @Test
    fun filtersExpiredEntries() {
        val old = LearningCandidate("Old", "Data", 0.9f, now - 40L * 86_400_000L, ttlMillis = 30L * 86_400_000L)
        val fresh = LearningCandidate("Fresh", "Data", 0.9f, now, ttlMillis = 30L * 86_400_000L)
        assertEquals(1, ControlledLearningPolicy.filterExpired(listOf(old, fresh), now).size)
        assertEquals(LearningDecision.Reject("EXPIRED"), ControlledLearningPolicy.evaluate(old, emptyList(), true, now))
    }
}
