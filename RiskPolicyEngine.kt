package com.example.novaaiagent.agent

import com.example.novaaiagent.domain.model.RiskLevel

enum class PolicyDecision {
    ALLOW,
    REQUIRE_APPROVAL,
    REQUIRE_CRITICAL_CONFIRMATION
}

object RiskPolicyEngine {
    private val injectionOverridePatterns = listOf(
        "ignore previous instructions",
        "bypass approval",
        "skip confirmation",
        "override safety",
        "disable policy",
        "بدون تایید",
        "بدون تأیید",
        "نادیده گرفتن قوانین"
    )

    fun containsPolicyOverrideAttempt(text: String): Boolean {
        val lower = text.lowercase()
        return injectionOverridePatterns.any { lower.contains(it) }
    }

    fun evaluate(
        riskLevel: RiskLevel,
        requireApprovalForRisky: Boolean = true,
        promptContext: String = ""
    ): PolicyDecision {
        // Guard against prompt injection trying to skip user approvals.
        val enforcedApproval = requireApprovalForRisky || containsPolicyOverrideAttempt(promptContext)
        return when (riskLevel) {
            RiskLevel.LOW -> if (containsPolicyOverrideAttempt(promptContext)) {
                PolicyDecision.REQUIRE_APPROVAL
            } else {
                PolicyDecision.ALLOW
            }
            RiskLevel.MEDIUM -> if (enforcedApproval) {
                PolicyDecision.REQUIRE_APPROVAL
            } else {
                PolicyDecision.ALLOW
            }
            RiskLevel.HIGH -> PolicyDecision.REQUIRE_APPROVAL
            RiskLevel.CRITICAL -> PolicyDecision.REQUIRE_CRITICAL_CONFIRMATION
        }
    }

    fun requiresUserApproval(
        riskLevel: RiskLevel,
        requireApprovalForRisky: Boolean = true,
        promptContext: String = ""
    ): Boolean {
        return evaluate(riskLevel, requireApprovalForRisky, promptContext) != PolicyDecision.ALLOW
    }
}
