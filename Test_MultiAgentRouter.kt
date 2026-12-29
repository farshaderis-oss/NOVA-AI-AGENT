package com.example.novaaiagent

import com.example.novaaiagent.agent.AgentCandidate
import com.example.novaaiagent.agent.MultiAgentRouter
import com.example.novaaiagent.agent.RouteResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Test_MultiAgentRouter {
    @Test
    fun blocksSilentLocalToCloudFallbackForPrivateData() {
        val candidates = listOf(
            AgentCandidate("local_core", isLocalOnly = true, capabilities = setOf("text"), healthy = false, priority = 1),
            AgentCandidate("cloud_gemini", isLocalOnly = false, capabilities = setOf("text"), healthy = true, priority = 2)
        )
        val blocked = MultiAgentRouter.select(candidates, "text", preferredId = "local_core", containsPrivateData = true)
        assertEquals(RouteResult.Unavailable("NO_HEALTHY_LOCAL_AGENT_FOR_PRIVATE_DATA"), blocked)

        val allowed = MultiAgentRouter.select(candidates, "text", preferredId = "local_core", containsPrivateData = false)
        assertTrue(allowed is RouteResult.Selected)
        val selected = allowed as RouteResult.Selected
        assertEquals("cloud_gemini", selected.candidate.id)
        assertTrue(selected.fallbackUsed)
    }
}
