package com.example.novaaiagent.agent

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

enum class CircuitState {
    CLOSED,
    OPEN,
    HALF_OPEN
}

/**
 * Lightweight thread-safe circuit breaker to stop cascading retries against
 * failing providers or tools.
 */
class CircuitBreaker(
    private val failureThreshold: Int = 3,
    private val openDurationMillis: Long = 30_000L,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private var consecutiveFailures = 0
    private var openedAtMillis = 0L
    private var currentState = CircuitState.CLOSED

    @Synchronized
    fun state(): CircuitState {
        if (currentState == CircuitState.OPEN && (clock() - openedAtMillis) >= openDurationMillis) {
            currentState = CircuitState.HALF_OPEN
        }
        return currentState
    }

    @Synchronized
    fun allowRequest(): Boolean = state() != CircuitState.OPEN

    @Synchronized
    fun recordSuccess() {
        consecutiveFailures = 0
        openedAtMillis = 0L
        currentState = CircuitState.CLOSED
    }

    @Synchronized
    fun recordFailure() {
        consecutiveFailures++
        if (currentState == CircuitState.HALF_OPEN || consecutiveFailures >= failureThreshold) {
            currentState = CircuitState.OPEN
            openedAtMillis = clock()
        }
    }
}

sealed class RecoveryOutcome<out T> {
    data class Verified<T>(val value: T, val attempts: Int) : RecoveryOutcome<T>()
    data class Failed(val errorCode: String, val attempts: Int) : RecoveryOutcome<Nothing>()
}

/**
 * Bounded retry and verification coordinator for idempotent operations.
 * Always rethrows [CancellationException] and prevents infinite retry loops.
 */
object RecoveryCoordinator {
    const val MAX_RETRIES = 3

    suspend fun <T> executeIdempotent(
        stepId: String,
        circuitBreaker: CircuitBreaker? = null,
        maxAttempts: Int = MAX_RETRIES,
        baseDelayMillis: Long = 200L,
        visitedSteps: MutableSet<String>? = null,
        verifier: (T) -> Boolean = { true },
        block: suspend (attempt: Int) -> T
    ): RecoveryOutcome<T> {
        if (visitedSteps != null && !visitedSteps.add(stepId)) {
            return RecoveryOutcome.Failed("LOOP_DETECTED", 0)
        }
        if (circuitBreaker != null && !circuitBreaker.allowRequest()) {
            return RecoveryOutcome.Failed("CIRCUIT_OPEN", 0)
        }
        val capped = maxAttempts.coerceIn(1, MAX_RETRIES)
        var attempt = 1
        while (true) {
            try {
                val value = block(attempt)
                if (verifier(value)) {
                    circuitBreaker?.recordSuccess()
                    return RecoveryOutcome.Verified(value, attempt)
                }
                circuitBreaker?.recordFailure()
                if (attempt >= capped) return RecoveryOutcome.Failed("VERIFICATION_FAILED", attempt)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                circuitBreaker?.recordFailure()
                if (attempt >= capped) return RecoveryOutcome.Failed("EXECUTION_FAILED", attempt)
            }
            if (baseDelayMillis > 0L) {
                delay(baseDelayMillis * (1L shl (attempt - 1)).coerceAtMost(8L))
            }
            attempt++
        }
    }
}
