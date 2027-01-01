package com.example.novaaiagent

import com.example.novaaiagent.agent.AgentCandidate
import com.example.novaaiagent.agent.MultiAgentRouter
import com.example.novaaiagent.agent.RouteResult
import com.example.novaaiagent.agent.AgentTextTarget
import com.example.novaaiagent.agent.IntelligentAgentEngine
import com.example.novaaiagent.core.ai.AiMessage
import com.example.novaaiagent.core.ai.AiRequest
import com.example.novaaiagent.core.ai.AiResponse
import com.example.novaaiagent.core.ai.AiResult
import com.example.novaaiagent.core.ai.AiUsage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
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

    private val request = AiRequest("requested", "Answer clearly", listOf(AiMessage(true, "private history")), "explain Kotlin")
    private fun success(model: String) = AiResult.Success(AiResponse("Valid answer", model, AiUsage()))

    @Test fun onlineFailureFallsBackToLoadedLocalOnce() = runTest {
        var calls = 0
        val cloud = AgentTextTarget("cloud", "remote", false) {
            calls++
            AiResult.Failure(503, "خطا", "unavailable")
        }
        val local = AgentTextTarget("local_mediapipe", "loaded", true) {
            calls++
            assertEquals("loaded", it.model)
            success("loaded")
        }
        val report = IntelligentAgentEngine.execute(cloud, local, request)
        assertEquals(listOf("cloud", "local_mediapipe"), report.attemptedProviders)
        assertEquals("local_mediapipe", report.providerId)
        assertEquals(1, (report.result as AiResult.Success<AiResponse>).data.failoverAttempts)
        assertEquals(2, calls)
    }

    @Test fun offlineHandoffRequiresConsentAndNeverTransfersHistory() = runTest {
        var cloudCalls = 0
        val local = AgentTextTarget("local", "loaded", true) { AiResult.Failure(500, "خطا", "failed") }
        val cloud = AgentTextTarget("cloud", "remote", false) {
            cloudCalls++
            assertTrue(it.history.isEmpty())
            assertEquals("explain Kotlin", it.userPrompt)
            success("remote")
        }
        IntelligentAgentEngine.execute(local, cloud, request)
        IntelligentAgentEngine.execute(local, cloud, request.copy(userPrompt = "password: private"), allowOnlineHandoff = true)
        assertEquals(0, cloudCalls)
        val result = IntelligentAgentEngine.execute(local, cloud, request, allowOnlineHandoff = true)
        assertEquals("cloud", result.providerId)
        assertEquals(1, cloudCalls)
    }

    @Test fun blankReplyAndSameEndpointDoNotLoop() = runTest {
        var calls = 0
        val target = AgentTextTarget("same", "model", true) {
            calls++
            AiResult.Success(AiResponse("", "model", AiUsage()))
        }
        val result = IntelligentAgentEngine.execute(target, target, request)
        assertTrue(result.result is AiResult.Failure)
        assertEquals(1, calls)
    }

    @Test fun cancellationPreventsAnyFallback() = runTest {
        var calls = 0
        val target = AgentTextTarget("primary", "model", false) { throw CancellationException("cancelled") }
        val fallback = AgentTextTarget("fallback", "model", true) { calls++; success("model") }
        try {
            IntelligentAgentEngine.execute(target, fallback, request)
            throw AssertionError("Cancellation was swallowed")
        } catch (_: CancellationException) { }
        assertEquals(0, calls)
    }
}
