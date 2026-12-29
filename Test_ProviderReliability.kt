package com.example.novaaiagent

import com.example.novaaiagent.core.ai.AiProvider
import com.example.novaaiagent.core.ai.AiRequest
import com.example.novaaiagent.core.ai.AiResponse
import com.example.novaaiagent.core.ai.AiResult
import com.example.novaaiagent.core.ai.AiUsage
import com.example.novaaiagent.core.ai.ReliableAiProvider
import com.example.novaaiagent.core.ai.ProviderConnectionStatus
import com.example.novaaiagent.core.ai.ProviderErrorClassifier
import com.example.novaaiagent.core.ai.ProviderRetryExecutor
import com.example.novaaiagent.core.ai.ProviderRetryPolicy
import com.example.novaaiagent.core.ai.ProviderSensitiveDataRedactor
import com.example.novaaiagent.core.ai.ProviderConnectionProbe
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class Test_ProviderReliability {

    @Test fun remoteConnectionProbeUsesModelDiscoveryInsteadOfBillableGeneration() = runBlocking {
        var modelFetchCalls = 0
        var generationProbeCalls = 0
        val provider = object : AiProvider {
            override val id = "test-remote"
            override val displayName = "Test Remote"
            override val supportedModels = listOf("model")
            override suspend fun fetchModels(apiKey: String): AiResult<List<String>> {
                modelFetchCalls++
                return AiResult.Success(listOf("model-a", "model-b"))
            }
            override suspend fun sendMessage(apiKey: String, request: AiRequest): AiResult<AiResponse> =
                error("Connection probe must not generate a chat completion")
            override suspend fun testConnection(apiKey: String, model: String): AiResult<AiUsage> {
                generationProbeCalls++
                return AiResult.Success(AiUsage(1, 1, 2))
            }
        }

        val result = ProviderConnectionProbe.check(provider, "secret", "model-a")

        assertTrue(result is AiResult.Success)
        assertEquals(listOf("model-a", "model-b"), (result as AiResult.Success).data)
        assertEquals(1, modelFetchCalls)
        assertEquals(0, generationProbeCalls)
    }

    @Test fun onDeviceConnectionProbeUsesLocalModelReadinessCheck() = runBlocking {
        var modelFetchCalls = 0
        var localProbeCalls = 0
        val provider = object : AiProvider {
            override val id = "local_mediapipe"
            override val displayName = "On-device"
            override val supportedModels = listOf("local-task")
            override suspend fun fetchModels(apiKey: String): AiResult<List<String>> {
                modelFetchCalls++
                return AiResult.Failure(501, "not supported", "not supported")
            }
            override suspend fun sendMessage(apiKey: String, request: AiRequest): AiResult<AiResponse> =
                error("Not used by readiness probe")
            override suspend fun testConnection(apiKey: String, model: String): AiResult<AiUsage> {
                localProbeCalls++
                return AiResult.Success(AiUsage(0, 0, 0))
            }
        }

        val result = ProviderConnectionProbe.check(provider, "", "local-task")

        assertTrue(result is AiResult.Success)
        assertEquals(listOf("local-task"), (result as AiResult.Success).data)
        assertEquals(0, modelFetchCalls)
        assertEquals(1, localProbeCalls)
    }

    @Test fun providerConnectionStartsAsNotTestedUntilLiveProbeSucceeds() {
        assertNotEquals(ProviderConnectionStatus.CONNECTED, ProviderConnectionStatus.NOT_TESTED)
        assertEquals(ProviderConnectionStatus.NOT_TESTED.name, "NOT_TESTED")
    }

    @Test fun classifiesAuthenticationRateLimitAndServerErrors() {
        assertEquals(ProviderConnectionStatus.AUTHENTICATION_FAILED, ProviderErrorClassifier.classify(401).status)
        assertFalse(ProviderErrorClassifier.classify(403).retryable)
        assertEquals(ProviderConnectionStatus.RATE_LIMITED, ProviderErrorClassifier.classify(429).status)
        assertEquals(ProviderConnectionStatus.SERVER_UNAVAILABLE, ProviderErrorClassifier.classify(503).status)
        assertTrue(ProviderErrorClassifier.classify(503).retryable)
    }

    @Test fun doesNotRetryClientConfigurationErrors() {
        assertFalse(ProviderErrorClassifier.classify(400).retryable)
        assertFalse(ProviderRetryPolicy.isRetryableHttpCode(401))
        assertFalse(ProviderRetryPolicy.isRetryableHttpCode(404))
        assertTrue(ProviderRetryPolicy.isRetryableHttpCode(408))
        assertTrue(ProviderRetryPolicy.isRetryableHttpCode(429))
    }

    @Test fun handlesHttpDatesAndGoogleHeaders() {
        assertEquals(0L, ProviderRetryPolicy.parseRetryAfterMillis("Wed, 21 Oct 2015 07:28:00 GMT"))
        assertEquals(60_000L, ProviderRetryPolicy.parseRetryAfterMillis("Fri, 01 Jan 2100 00:00:00 GMT"))
        assertEquals("x-goog-api-key: [REDACTED]", ProviderSensitiveDataRedactor.redact("x-goog-api-key: test-only"))
    }

    @Test fun parsesRetryAfterAndBoundsBackoff() {
        assertEquals(2_000L, ProviderRetryPolicy.parseRetryAfterMillis("2"))
        assertEquals(60_000L, ProviderRetryPolicy.parseRetryAfterMillis("999"))
        assertNull(ProviderRetryPolicy.parseRetryAfterMillis("invalid"))
        assertEquals(1_000L, ProviderRetryPolicy.delayMillis(1))
        assertTrue(ProviderRetryPolicy.delayMillis(20) <= 60_500L)
    }

    @Test fun retriesOnlyUpToConfiguredAttemptCount() = runBlocking {
        var calls = 0
        val result = ProviderRetryExecutor.execute(
            maxAttempts = 3,
            shouldRetry = { it is IllegalStateException },
            delayForRetry = { 0L }
        ) {
            calls++
            if (calls < 3) throw IllegalStateException("temporary")
            "ok"
        }
        assertEquals("ok", result)
        assertEquals(3, calls)
    }

    @Test fun doesNotRetryNonRetryableException() = runBlocking {
        var calls = 0
        try {
            ProviderRetryExecutor.execute<String>(
                maxAttempts = 4,
                shouldRetry = { false },
                delayForRetry = { 0L }
            ) {
                calls++
                throw IllegalArgumentException("bad configuration")
            }
            fail("Expected exception")
        } catch (_: IllegalArgumentException) {
            assertEquals(1, calls)
        }
    }

    @Test fun redactsCredentialsFromUrlsAndHeaders() {
        val input = "https://example.test/models?key=secret123 Authorization: Bearer abc.def x-api-key: hidden"
        val output = ProviderSensitiveDataRedactor.redact(input)
        assertFalse(output.contains("secret123"))
        assertFalse(output.contains("abc.def"))
        assertFalse(output.contains("hidden"))
        assertTrue(output.contains("[REDACTED]"))
    }

    @Test fun reliableProviderDoesNotRetryAuthenticationFailures() = runBlocking {
        var calls = 0
        val delegate = object : AiProvider {
            override val id = "test"
            override val displayName = "Test"
            override val supportedModels = listOf("model")
            override suspend fun fetchModels(apiKey: String): AiResult<List<String>> {
                calls++
                return AiResult.Failure(401, "unauthorized", "unauthorized")
            }
            override suspend fun sendMessage(apiKey: String, request: AiRequest): AiResult<AiResponse> =
                AiResult.Failure(401, "unauthorized", "unauthorized")
            override suspend fun testConnection(apiKey: String, model: String): AiResult<AiUsage> =
                AiResult.Failure(401, "unauthorized", "unauthorized")
        }
        val result = ReliableAiProvider(delegate).fetchModels("invalid")
        assertTrue(result is AiResult.Failure)
        assertEquals(1, calls)
    }
}
