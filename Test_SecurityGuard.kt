package com.example.novaaiagent

import com.example.novaaiagent.core.ai.ProviderSensitiveDataRedactor
import com.example.novaaiagent.core.security.GuardDecision
import com.example.novaaiagent.core.security.SecurityGuard
import com.example.novaaiagent.domain.model.RiskLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Test_SecurityGuard {

    @Test
    fun redactsStandaloneProviderTokenPrefixes() {
        val sample = "err sk-abcDEF1234567890 AIzaSyD12345678901234567890 nvapi-1234567890abcdef gsk_1234567890abcdef"
        val clean = ProviderSensitiveDataRedactor.redact(sample)
        assertFalse(clean.contains("sk-abcDEF"))
        assertFalse(clean.contains("AIzaSyD"))
        assertFalse(clean.contains("nvapi-1234"))
        assertFalse(clean.contains("gsk_1234"))
        assertTrue(clean.contains("[REDACTED]"))
    }

    @Test
    fun deniesUnknownActionsAndHonorsEmergencyStop() {
        val guard = SecurityGuard(
            mapOf(
                "battery" to RiskLevel.LOW,
                "delete_memory" to RiskLevel.HIGH
            )
        )
        assertEquals(GuardDecision.DENY, guard.evaluateAction("exec_shell"))
        assertEquals(GuardDecision.ALLOW, guard.evaluateAction("battery"))
        assertEquals(GuardDecision.REQUIRE_APPROVAL, guard.evaluateAction("delete_memory"))

        guard.triggerEmergencyStop()
        assertTrue(guard.isEmergencyStopped())
        assertEquals(GuardDecision.DENY, guard.evaluateAction("battery"))
        assertTrue(guard.snapshotAudit().isNotEmpty())
    }
}
