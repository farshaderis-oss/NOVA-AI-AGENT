package com.example.novaaiagent

import com.example.novaaiagent.core.ai.AiRequest
import com.example.novaaiagent.core.ai.AiResponse
import com.example.novaaiagent.core.ai.AiResult
import com.example.novaaiagent.core.ai.AiUsage
import com.example.novaaiagent.core.ai.AnthropicApiProvider
import com.example.novaaiagent.core.ai.CredentialRedactor
import com.example.novaaiagent.core.ai.GeminiApiProvider
import com.example.novaaiagent.core.ai.OpenAiCompatibleProvider
import com.example.novaaiagent.core.ai.ProviderConnectionStatus
import com.example.novaaiagent.core.ai.ProviderError
import com.example.novaaiagent.core.ai.ProviderErrorClassifier
import com.example.novaaiagent.core.ai.ProviderRegistry
import com.example.novaaiagent.core.ai.RetryConfig
import com.example.novaaiagent.core.ai.SmartRetryEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class Test_Phase10ReliabilitySecurity {

    @Test
    fun http401And403ClassifyAsAuthenticationAndDoNotRetry() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(401).setBody("{\"error\":{\"message\":\"invalid key\"}}"))
        server.enqueue(MockResponse().setResponseCode(403).setBody("{\"error\":{\"message\":\"forbidden\"}}"))
        server.start()
        try {
            val recordedDelays = mutableListOf<Long>()
            val retryEngine = SmartRetryEngine(
                config = RetryConfig(maxRetries = 3, baseDelayMillis = 100),
                delayFn = { recordedDelays.add(it) }
            )
            val provider = OpenAiCompatibleProvider(
                baseUrlProvider = { server.url("/v1").toString().trimEnd('/') },
                retryEngine = retryEngine
            )
            val req = AiRequest(model = "test-model", systemInstruction = "", history = emptyList(), userPrompt = "hi")

            val res401 = provider.sendMessage("sk-test-secret-123456", req) as AiResult.Failure
            assertTrue(res401.error is ProviderError.Authentication)
            assertEquals(ProviderConnectionStatus.AUTH_FAILED, res401.error?.toConnectionStatus())
            assertFalse(res401.retryable)

            val res403 = provider.sendMessage("sk-test-secret-123456", req) as AiResult.Failure
            assertTrue(res403.error is ProviderError.Authentication)
            assertFalse(res403.retryable)

            assertEquals(2, server.requestCount)
            assertTrue(recordedDelays.isEmpty())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun http429HonorsRetryAfterHeaderAndRetries() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "2").setBody("{}"))
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"choices\":[{\"message\":{\"content\":\"recovered\"}}]}")
        )
        server.start()
        try {
            val recordedDelays = mutableListOf<Long>()
            val retryEngine = SmartRetryEngine(
                config = RetryConfig(maxRetries = 2, baseDelayMillis = 100),
                delayFn = { recordedDelays.add(it) },
                jitterSource = { 0.0 }
            )
            val provider = OpenAiCompatibleProvider(
                baseUrlProvider = { server.url("/v1").toString().trimEnd('/') },
                retryEngine = retryEngine
            )
            val result = provider.sendMessage(
                "sk-test-key-abcdef",
                AiRequest(model = "m1", systemInstruction = "", history = emptyList(), userPrompt = "ping")
            )
            assertTrue(result is AiResult.Success)
            assertEquals("recovered", (result as AiResult.Success).data.text)
            assertEquals(2, server.requestCount)
            assertEquals(listOf(2000L), recordedDelays)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun http500And503ExhaustFiniteRetriesAndReportServerUnavailable() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setResponseCode(503))
        server.start()
        try {
            val recordedDelays = mutableListOf<Long>()
            val retryEngine = SmartRetryEngine(
                config = RetryConfig(maxRetries = 2, baseDelayMillis = 200, maxDelayMillis = 1000),
                delayFn = { recordedDelays.add(it) },
                jitterSource = { 0.0 }
            )
            val provider = OpenAiCompatibleProvider(
                baseUrlProvider = { server.url("/v1").toString().trimEnd('/') },
                retryEngine = retryEngine
            )
            val result = provider.sendMessage(
                "",
                AiRequest(model = "m1", systemInstruction = "", history = emptyList(), userPrompt = "ping")
            ) as AiResult.Failure

            assertTrue(result.error is ProviderError.Server)
            assertEquals(503, result.code)
            assertEquals(ProviderConnectionStatus.SERVER_UNAVAILABLE, result.error?.toConnectionStatus())
            assertEquals(3, server.requestCount)
            assertEquals(listOf(200L, 400L), recordedDelays)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun timeoutAndNetworkExceptionsClassifyDistinctly() {
        val connTimeout = ProviderErrorClassifier.fromException(
            SocketTimeoutException("failed to connect to api.example.com"),
            "gemini"
        )
        assertTrue(connTimeout is ProviderError.ConnectionTimeout)
        assertTrue(connTimeout.retryable)

        val readTimeout = ProviderErrorClassifier.fromException(
            SocketTimeoutException("Read timed out"),
            "gemini"
        )
        assertTrue(readTimeout is ProviderError.RequestTimeout)
        assertTrue(readTimeout.retryable)

        val netErr = ProviderErrorClassifier.fromException(
            IOException("No route"),
            "openrouter"
        )
        assertTrue(netErr is ProviderError.NetworkUnavailable)
        assertEquals(ProviderConnectionStatus.NETWORK_UNAVAILABLE, netErr.toConnectionStatus())
    }

    @Test
    fun malformedJsonAndEmptyResponseFailWithoutRetry() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody("not-json-at-all"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("{\"choices\":[{\"message\":{\"content\":\"   \"}}]}"))
        server.start()
        try {
            val recordedDelays = mutableListOf<Long>()
            val retryEngine = SmartRetryEngine(
                config = RetryConfig(maxRetries = 3),
                delayFn = { recordedDelays.add(it) }
            )
            val provider = OpenAiCompatibleProvider(
                baseUrlProvider = { server.url("/v1").toString().trimEnd('/') },
                retryEngine = retryEngine
            )
            val req = AiRequest(model = "m1", systemInstruction = "", history = emptyList(), userPrompt = "ping")

            val malformed = provider.sendMessage("", req) as AiResult.Failure
            assertTrue(malformed.error is ProviderError.InvalidResponse)
            assertFalse(malformed.retryable)

            val empty = provider.sendMessage("", req) as AiResult.Failure
            assertTrue(empty.error is ProviderError.EmptyResponse)
            assertFalse(empty.retryable)

            assertEquals(2, server.requestCount)
            assertTrue(recordedDelays.isEmpty())
        } finally {
            server.shutdown()
        }
    }

    @Test(expected = CancellationException::class)
    fun coroutineCancellationIsRethrownImmediately() = runBlocking {
        val retryEngine = SmartRetryEngine(config = RetryConfig(maxRetries = 3))
        retryEngine.execute<AiResponse>(providerId = "gemini") {
            throw CancellationException("user cancelled")
        }
        Unit
    }

    @Test
    fun credentialRedactorStripsSecretsHeadersAndQueryParams() {
        val secret = "sk-ant-api03-SUPERSECRETKEY123456789"
        val raw = "Failed calling https://api.test/v1?key=AIzaSySecretKey1234567890abcdef with Authorization: Bearer $secret"
        val redacted = CredentialRedactor.redact(raw, submittedKey = secret)
        assertFalse(redacted.contains(secret))
        assertFalse(redacted.contains("AIzaSySecretKey1234567890abcdef"))
        assertTrue(redacted.contains("[REDACTED]"))
    }

    @Test
    fun anthropicErrorRedactsEchoedApiKey() = runBlocking {
        val secret = "sk-ant-api03-ECHOEDSECRET999999"
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("{\"error\":{\"message\":\"Invalid key $secret provided\"}}")
        )
        server.start()
        try {
            val provider = AnthropicApiProvider(
                baseUrlProvider = { server.url("/v1").toString().trimEnd('/') },
                retryEngine = SmartRetryEngine(config = RetryConfig(maxRetries = 0))
            )
            val result = provider.sendMessage(
                secret,
                AiRequest(model = "claude-3-5-sonnet-20241022", systemInstruction = "", history = emptyList(), userPrompt = "ping")
            ) as AiResult.Failure

            assertFalse(result.messageEn.contains(secret))
            assertFalse(result.messageFa.contains(secret))
            assertTrue(result.messageEn.contains("[REDACTED]"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun geminiUsesHeaderAuthWithoutExposingKeyInUrl() = runBlocking {
        val secret = "AIzaSyTestHeaderAuthKey1234567890"
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"OK\"}]}}]}")
        )
        server.start()
        try {
            val provider = GeminiApiProvider(
                baseUrl = server.url("/v1beta/models").toString().trimEnd('/'),
                retryEngine = SmartRetryEngine(config = RetryConfig(maxRetries = 0))
            )
            val result = provider.sendMessage(
                secret,
                AiRequest(model = "gemini-2.5-flash", systemInstruction = "", history = emptyList(), userPrompt = "ping")
            )
            assertTrue(result is AiResult.Success)
            val recorded = server.takeRequest()
            assertEquals(secret, recorded.getHeader("x-goog-api-key"))
            assertFalse(recorded.path.orEmpty().contains(secret))
            assertFalse(recorded.path.orEmpty().contains("key="))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun providerRegistryDoesNotSilentlyFallbackForUnknownProvider() {
        val registry = ProviderRegistry(
            listOf(
                OpenAiCompatibleProvider(baseUrlProvider = { "http://127.0.0.1:11434/v1" }, id = "local_openai")
            )
        )
        assertNull(registry.get("nonexistent_provider"))
        assertNull(registry.get("anthropic"))
        assertEquals("local_openai", registry.get("local_openai")?.id)
    }

    @Test
    fun retryAfterParserHandlesInvalidAndValidSeconds() {
        assertNull(SmartRetryEngine.parseRetryAfterMillis(null))
        assertNull(SmartRetryEngine.parseRetryAfterMillis("invalid"))
        assertEquals(3000L, SmartRetryEngine.parseRetryAfterMillis("3"))
        assertEquals(60_000L, SmartRetryEngine.parseRetryAfterMillis("999"))
    }
}
