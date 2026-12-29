package com.example.novaaiagent.agent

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
