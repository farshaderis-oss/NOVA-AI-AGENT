package com.example.novaaiagent.agent

import com.example.novaaiagent.domain.model.RiskLevel

enum class PolicyDecision {
    ALLOW,
    REQUIRE_APPROVAL,
    REQUIRE_CRITICAL_CONFIRMATION
}

object RiskPolicyEngine {
    fun evaluate(
        riskLevel: RiskLevel,
        requireApprovalForRisky: Boolean = true
    ): PolicyDecision {
        return when (riskLevel) {
            RiskLevel.LOW -> PolicyDecision.ALLOW
            RiskLevel.MEDIUM -> PolicyDecision.ALLOW
            RiskLevel.HIGH -> if (requireApprovalForRisky) {
                PolicyDecision.REQUIRE_APPROVAL
            } else {
                PolicyDecision.ALLOW
            }
            RiskLevel.CRITICAL -> PolicyDecision.REQUIRE_CRITICAL_CONFIRMATION
        }
    }

    fun requiresUserApproval(
        riskLevel: RiskLevel,
        requireApprovalForRisky: Boolean = true
    ): Boolean {
        return evaluate(riskLevel, requireApprovalForRisky) != PolicyDecision.ALLOW
    }
}
