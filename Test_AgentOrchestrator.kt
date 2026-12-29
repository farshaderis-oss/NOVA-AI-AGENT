package com.example.novaaiagent

import com.example.novaaiagent.agent.AgentOrchestrator
import com.example.novaaiagent.agent.PolicyDecision
import com.example.novaaiagent.agent.ResultValidator
import com.example.novaaiagent.agent.RiskPolicyEngine
import com.example.novaaiagent.agent.ToolContract
import com.example.novaaiagent.agent.ToolInput
import com.example.novaaiagent.agent.ToolOutput
import com.example.novaaiagent.agent.ToolRegistry
import com.example.novaaiagent.core.ai.AiRequest
import com.example.novaaiagent.core.ai.AiResult
import com.example.novaaiagent.core.ai.GeminiApiProvider
import com.example.novaaiagent.core.security.SecurityGuard
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.domain.model.AgentLifecycleState
import com.example.novaaiagent.domain.model.RiskLevel
import com.example.novaaiagent.domain.model.ToolCategory
import com.example.novaaiagent.platform.media.ScreenCapturePolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Test_AgentOrchestrator {

    private class FakeTool(
        override val id: String,
        override val category: ToolCategory,
        override val riskLevel: RiskLevel,
        private val fail: Boolean = false
    ) : ToolContract {
        override val name = id
        override val description = "Fake tool for unit test"
        override val inputSchema = emptyMap<String, String>()
        override val outputSchema = emptyMap<String, String>()
        override val requiredPermissions = emptyList<String>()
        override val timeoutMs = 2000L
        override val supportsCancel = true
        var calls = 0
            private set
        override suspend fun execute(input: ToolInput): ToolOutput {
            calls++
            if (fail) throw IllegalStateException("simulated failure")
            return ToolOutput(id, true, "موفق", "OK")
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun securityGuardDeniesWithoutExecutingTool() = runTest {
        val tool = FakeTool("sys_battery_status", ToolCategory.SYSTEM, RiskLevel.LOW)
        val guard = SecurityGuard(mapOf(tool.id to tool.riskLevel))
        guard.triggerEmergencyStop()
        val orchestrator = AgentOrchestrator(this, ToolRegistry(listOf(tool)), securityGuard = guard)
        orchestrator.startTask("battery", AppLanguage.EN, "offline")
        advanceUntilIdle()
        assertEquals(0, tool.calls)
        assertEquals(AgentLifecycleState.FAILED, orchestrator.state.value.lifecycle)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun guardApprovalIsEnforcedEvenWhenToolReportsLowRisk() = runTest {
        val tool = FakeTool("sys_battery_status", ToolCategory.SYSTEM, RiskLevel.LOW)
        val guard = SecurityGuard(mapOf(tool.id to RiskLevel.HIGH))
        val orchestrator = AgentOrchestrator(this, ToolRegistry(listOf(tool)), securityGuard = guard)
        orchestrator.startTask("battery", AppLanguage.EN, "offline")
        runCurrent()
        assertEquals(AgentLifecycleState.WAITING_APPROVAL, orchestrator.state.value.lifecycle)
        assertEquals(0, tool.calls)
        orchestrator.approvePending()
        advanceUntilIdle()
        assertEquals(1, tool.calls)
        assertEquals(AgentLifecycleState.COMPLETED, orchestrator.state.value.lifecycle)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun repeatedToolExceptionsOpenCircuitAcrossRuns() = runTest {
        val tool = FakeTool("sys_battery_status", ToolCategory.SYSTEM, RiskLevel.LOW, fail = true)
        val orchestrator = AgentOrchestrator(this, ToolRegistry(listOf(tool)))
        repeat(4) {
            orchestrator.startTask("battery", AppLanguage.EN, "offline")
            advanceUntilIdle()
            assertEquals(AgentLifecycleState.FAILED, orchestrator.state.value.lifecycle)
        }
        assertEquals(3, tool.calls)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun disabledToolIsNotExecutedEvenWhenApprovalPolicyAllowsIt() = runTest {
        val tool = FakeTool("sys_battery_status", ToolCategory.SYSTEM, RiskLevel.LOW)
        val orchestrator = AgentOrchestrator(this, ToolRegistry(listOf(tool)), isToolEnabled = { false })
        orchestrator.startTask("battery", AppLanguage.EN, "offline")
        advanceUntilIdle()
        assertEquals(0, tool.calls)
        assertEquals(AgentLifecycleState.FAILED, orchestrator.state.value.lifecycle)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun disablingToolWhileAwaitingApprovalPreventsExecution() = runTest {
        val tool = FakeTool("sys_battery_status", ToolCategory.SYSTEM, RiskLevel.HIGH)
        var enabled = true
        val orchestrator = AgentOrchestrator(this, ToolRegistry(listOf(tool)), isToolEnabled = { enabled })
        orchestrator.startTask("battery", AppLanguage.EN, "offline")
        runCurrent()
        assertEquals(AgentLifecycleState.WAITING_APPROVAL, orchestrator.state.value.lifecycle)
        enabled = false
        orchestrator.approvePending()
        advanceUntilIdle()
        assertEquals(0, tool.calls)
        assertEquals(AgentLifecycleState.FAILED, orchestrator.state.value.lifecycle)
    }

    @Test
    fun lifecycleContainsAllTenRequiredStates() {
        val expected = setOf(
            "IDLE", "PLANNING", "WAITING_APPROVAL", "RUNNING",
            "WAITING_USER", "PAUSED", "RETRYING", "COMPLETED",
            "FAILED", "CANCELLED"
        )
        val actual = AgentLifecycleState.entries.map { it.name }.toSet()
        assertEquals(expected, actual)
    }

    @Test
    fun intentRecognitionMapsBatteryAndMemoryAndWeb() {
        val registry = ToolRegistry(
            listOf(
                FakeTool("sys_battery_status", ToolCategory.SYSTEM, RiskLevel.LOW),
                FakeTool("memory_search", ToolCategory.MEMORY, RiskLevel.LOW),
                FakeTool("web_fetch_preview", ToolCategory.WEB, RiskLevel.MEDIUM)
            )
        )
        val orchestrator = AgentOrchestrator(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            toolRegistry = registry
        )

        val batteryTools = orchestrator.selectToolsForIntent("وضعیت باتری گوشی چقدر است؟")
        assertTrue(batteryTools.any { it.id == "sys_battery_status" })

        val webTools = orchestrator.selectToolsForIntent("Open https://example.com")
        assertTrue(webTools.any { it.id == "web_fetch_preview" })

        val memTools = orchestrator.selectToolsForIntent("Search my memory for notes")
        assertTrue(memTools.any { it.id == "memory_search" })
    }

    @Test
    fun geminiProviderReturns401FailureWhenApiKeyMissing() = runTest {
        val provider = GeminiApiProvider()
        val result = provider.sendMessage(
            apiKey = "   ",
            request = AiRequest(
                model = "gemini-2.5-flash",
                systemInstruction = "",
                history = emptyList(),
                userPrompt = "Hello"
            )
        )
        assertTrue(result is AiResult.Failure)
        assertEquals(401, (result as AiResult.Failure).code)
    }

    @Test
    fun riskPolicyAndResultValidatorAndScreenPolicyHold() {
        assertEquals(PolicyDecision.REQUIRE_APPROVAL, RiskPolicyEngine.evaluate(RiskLevel.HIGH, true))
        assertEquals(PolicyDecision.REQUIRE_CRITICAL_CONFIRMATION, RiskPolicyEngine.evaluate(RiskLevel.CRITICAL, false))
        val bad = ResultValidator.validate(
            FakeTool("a", ToolCategory.SYSTEM, RiskLevel.LOW),
            ToolOutput("b", true, "x", "x")
        )
        assertFalse(bad.success)
        assertTrue(ScreenCapturePolicy.REQUIRES_PER_SESSION_CONSENT)
        assertFalse(ScreenCapturePolicy.ML_KIT_SUPPORTS_PERSIAN_OCR)
    }
}
