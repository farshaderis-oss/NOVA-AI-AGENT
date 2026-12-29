package com.example.novaaiagent

import com.example.novaaiagent.agent.CircuitBreaker
import com.example.novaaiagent.agent.CircuitState
import com.example.novaaiagent.agent.RecoveryCoordinator
import com.example.novaaiagent.agent.RecoveryOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Test_RecoveryCoordinator {

    @Test
    fun retriesBoundedAndVerifiesOutcome() = runTest {
        var calls = 0
        val outcome = RecoveryCoordinator.executeIdempotent(
            stepId = "fetch_status",
            baseDelayMillis = 0L,
            verifier = { it == "ok" }
        ) {
            calls++
            if (calls < 3) "partial" else "ok"
        }
        assertTrue(outcome is RecoveryOutcome.Verified)
        assertEquals(3, (outcome as RecoveryOutcome.Verified).attempts)
    }

    @Test
    fun preventsLoopsAndOpensCircuitBreaker() = runTest {
        val visited = mutableSetOf("step-1")
        val loop = RecoveryCoordinator.executeIdempotent(
            stepId = "step-1",
            visitedSteps = visited,
            baseDelayMillis = 0L
        ) { "ok" }
        assertEquals(RecoveryOutcome.Failed("LOOP_DETECTED", 0), loop)

        var now = 1000L
        val breaker = CircuitBreaker(failureThreshold = 2, openDurationMillis = 5000L, clock = { now })
        breaker.recordFailure()
        breaker.recordFailure()
        assertEquals(CircuitState.OPEN, breaker.state())
        assertFalse(breaker.allowRequest())

        val blocked = RecoveryCoordinator.executeIdempotent("step-2", circuitBreaker = breaker, baseDelayMillis = 0L) { "ok" }
        assertEquals(RecoveryOutcome.Failed("CIRCUIT_OPEN", 0), blocked)

        now += 6000L
        assertEquals(CircuitState.HALF_OPEN, breaker.state())
        assertTrue(breaker.allowRequest())
        breaker.recordSuccess()
        assertEquals(CircuitState.CLOSED, breaker.state())
    }

    @Test
    fun rethrowsCancellationExceptionImmediately() = runTest {
        var caught = false
        try {
            RecoveryCoordinator.executeIdempotent("cancel-step", baseDelayMillis = 0L) {
                throw CancellationException("stop")
            }
        } catch (_: CancellationException) {
            caught = true
        }
        assertTrue(caught)
    }
}
