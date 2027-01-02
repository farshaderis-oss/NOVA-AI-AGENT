package com.example.novaaiagent.core.security

import com.example.novaaiagent.core.ai.ProviderSensitiveDataRedactor
import com.example.novaaiagent.domain.model.RiskLevel
import java.util.concurrent.atomic.AtomicBoolean

enum class GuardDecision {
    ALLOW,
    REQUIRE_APPROVAL,
    DENY
}

data class SecurityAuditEntry(
    val timestampMillis: Long,
    val actionId: String,
    val riskLevel: RiskLevel?,
    val decision: GuardDecision,
    val detail: String
)

/**
 * Independent default-deny security gate with emergency stop and bounded,
 * redacted audit log. Unknown actions are always denied.
 */
class SecurityGuard(
    private val allowlist: Map<String, RiskLevel>,
    private val maxAuditEntries: Int = 100,
    initialEmergencyStopped: Boolean = false,
    private val persistEmergencyStopped: (Boolean) -> Boolean = { true }
) {
    private val emergencyStopped = AtomicBoolean(initialEmergencyStopped)
    private val auditLog = ArrayDeque<SecurityAuditEntry>()

    @Synchronized
    fun triggerEmergencyStop() {
        emergencyStopped.set(true)
        val saved = runCatching { persistEmergencyStopped(true) }.getOrDefault(false)
        record("emergency_stop", RiskLevel.CRITICAL, GuardDecision.DENY,
            if (saved) "Kill switch activated" else "Kill switch activated; persistence failed")
    }

    @Synchronized
    fun resetEmergencyStop() {
        // Stay stopped if the durable state cannot be changed.
        if (!runCatching { persistEmergencyStopped(false) }.getOrDefault(false)) {
            record("emergency_stop_reset", RiskLevel.CRITICAL, GuardDecision.DENY, "Kill switch reset persistence failed")
            return
        }
        emergencyStopped.set(false)
        record("emergency_stop_reset", RiskLevel.CRITICAL, GuardDecision.ALLOW, "Kill switch reset")
    }

    fun isEmergencyStopped(): Boolean = emergencyStopped.get()

    fun evaluateAction(
        actionId: String,
        contextDetail: String = "",
        requireApprovalForRisky: Boolean = true
    ): GuardDecision {
        if (emergencyStopped.get()) {
            record(actionId, allowlist[actionId], GuardDecision.DENY, "Blocked by emergency stop")
            return GuardDecision.DENY
        }
        val risk = allowlist[actionId]
        if (risk == null) {
            record(actionId, null, GuardDecision.DENY, "Unknown action denied by default")
            return GuardDecision.DENY
        }
        val decision = when (risk) {
            RiskLevel.LOW -> GuardDecision.ALLOW
            RiskLevel.MEDIUM -> if (requireApprovalForRisky) GuardDecision.REQUIRE_APPROVAL else GuardDecision.ALLOW
            RiskLevel.HIGH, RiskLevel.CRITICAL -> GuardDecision.REQUIRE_APPROVAL
        }
        record(actionId, risk, decision, contextDetail)
        return decision
    }

    @Synchronized
    fun snapshotAudit(): List<SecurityAuditEntry> = auditLog.toList()

    @Synchronized
    private fun record(actionId: String, risk: RiskLevel?, decision: GuardDecision, detail: String) {
        if (auditLog.size >= maxAuditEntries) auditLog.removeFirst()
        auditLog.addLast(
            SecurityAuditEntry(
                timestampMillis = System.currentTimeMillis(),
                actionId = actionId.take(64),
                riskLevel = risk,
                decision = decision,
                detail = ProviderSensitiveDataRedactor.redact(detail).take(200)
            )
        )
    }
}

enum class EmergencyCommand {
    STOP, RESET;
    companion object {
        fun parse(raw: String): EmergencyCommand? = when (raw.trim().lowercase().replace('‌', ' ')) {
            "توقف اضطراری نوا", "emergency stop nova" -> STOP
            "لغو توقف اضطراری نوا", "resume nova after emergency stop" -> RESET
            else -> null
        }
    }
}
