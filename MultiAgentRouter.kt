package com.example.novaaiagent.agent

import com.example.novaaiagent.core.ai.AiRequest
import com.example.novaaiagent.core.ai.AiResponse
import com.example.novaaiagent.core.ai.AiResult
import com.example.novaaiagent.core.ai.LocalInferenceProvider
import com.example.novaaiagent.core.ai.ProviderSensitiveDataRedactor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

data class AgentCandidate(
    val id: String,
    val isLocalOnly: Boolean,
    val capabilities: Set<String>,
    val healthy: Boolean = true,
    val priority: Int = 100
)

sealed class RouteResult {
    data class Selected(val candidate: AgentCandidate, val fallbackUsed: Boolean) : RouteResult()
    data class Unavailable(val reasonCode: String) : RouteResult()
}

/**
 * Capability-based multi-agent router with strict privacy invariant:
 * never silently routes private data from local-only execution to a cloud agent.
 */
object MultiAgentRouter {
    fun select(
        candidates: List<AgentCandidate>,
        requiredCapability: String,
        preferredId: String? = null,
        containsPrivateData: Boolean = false
    ): RouteResult {
        val eligible = candidates
            .filter { it.healthy && requiredCapability in it.capabilities }
            .filter { !containsPrivateData || it.isLocalOnly }
            .sortedBy { it.priority }

        if (eligible.isEmpty()) {
            return if (containsPrivateData) {
                RouteResult.Unavailable("NO_HEALTHY_LOCAL_AGENT_FOR_PRIVATE_DATA")
            } else {
                RouteResult.Unavailable("NO_CAPABLE_HEALTHY_AGENT")
            }
        }

        val preferred = preferredId?.let { id -> eligible.firstOrNull { it.id == id } }
        return if (preferred != null) {
            RouteResult.Selected(preferred, fallbackUsed = false)
        } else {
            RouteResult.Selected(eligible.first(), fallbackUsed = preferredId != null)
        }
    }
}


/** A registered endpoint. Credentials remain inside the caller's generate function. */
data class AgentTextTarget(
    val id: String,
    val model: String,
    val onDevice: Boolean,
    val generate: suspend (AiRequest) -> AiResult<AiResponse>
)

data class AgentTextExecution(
    val result: AiResult<AiResponse>,
    val providerId: String,
    val attemptedProviders: List<String>
)

/** Sequential, bounded generation only. Generated text cannot execute tools. */
object IntelligentAgentEngine {
    fun permitsOnlineHandoff(raw: String): Boolean =
        raw.startsWith("با اجازه آنلاین:") || raw.startsWith("Allow online: ", ignoreCase = true)

    fun handoffPrompt(raw: String): String =
        if (permitsOnlineHandoff(raw)) raw.substringAfter(':').trim() else raw

    private fun safeForHandoff(prompt: String): Boolean =
        prompt.isNotBlank() && prompt.length <= 4000 &&
            ProviderSensitiveDataRedactor.redact(prompt) == prompt &&
            !Regex("""(?i)(?:password|passwd|api[ _-]?key|secret|private key|رمز عبور|گذرواژه|کلید خصوصی|کلید api|شماره کارت|کد ملی)""").containsMatchIn(prompt) &&
            !RiskPolicyEngine.containsPolicyOverrideAttempt(prompt)

    private fun usable(reply: AiResponse): Boolean {
        val text = reply.text.trim()
        if (text.isEmpty() || reply.model.isBlank() || LocalInferenceProvider.hasSetupNotice(text) ||
            text.startsWith("نتوانستم پاسخ روشنی") || text.startsWith("I couldn't produce a clear answer")) return false
        val sentences = text.split(Regex("[.!?؟\\n]+")).map { it.trim() }.filter { it.length >= 12 }
        return sentences.groupingBy { it }.eachCount().values.none { it >= 3 }
    }

    suspend fun execute(
        primary: AgentTextTarget,
        fallback: AgentTextTarget?,
        request: AiRequest,
        allowOnlineHandoff: Boolean = false,
        onAttempt: (String, String) -> Unit = { _, _ -> },
        timeoutMillis: Long = 90_000L
    ): AgentTextExecution {
        val alternate = fallback?.takeIf { it.id != primary.id &&
            (it.onDevice || (primary.onDevice && allowOnlineHandoff && safeForHandoff(request.userPrompt) && request.imageBase64 == null)) }
        val attempted = mutableListOf<String>()
        var retained: AgentTextExecution? = null
        for (target in listOfNotNull(primary, alternate)) {
            attempted += target.id
            onAttempt(target.id, target.model)
            // Never transfer conversation history or attachments to a new external endpoint.
            val scoped = request.copy(model = target.model).let {
                if (target.id != primary.id && !target.onDevice) it.copy(history = emptyList(), imageBase64 = null) else it
            }
            val raw = try {
                withTimeoutOrNull(timeoutMillis.coerceAtLeast(1L)) { target.generate(scoped) }
                    ?: AiResult.Failure(504, "مهلت پاسخ ایجنت پایان یافت.", "Agent response timed out.")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                AiResult.Failure(500, "اجرای ایجنت ناموفق بود.", "Agent execution failed.")
            }
            val result = if (raw is AiResult.Success) {
                if (usable(raw.data)) return AgentTextExecution(
                    AiResult.Success(raw.data.copy(failoverAttempts = raw.data.failoverAttempts + attempted.size - 1)),
                    target.id, attempted.toList())
                if (LocalInferenceProvider.hasSetupNotice(raw.data.text)) raw
                else AiResult.Failure(502, "پاسخ قابل استفاده‌ای دریافت نشد.", "No usable response received.")
            } else raw
            if (retained == null || result is AiResult.Success) retained = AgentTextExecution(result, target.id, attempted.toList())
        }
        return requireNotNull(retained).copy(attemptedProviders = attempted.toList())
    }
}
