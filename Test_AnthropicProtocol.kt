package com.example.novaaiagent

import com.example.novaaiagent.core.ai.AiMessage
import com.example.novaaiagent.core.ai.AiRequest
import com.example.novaaiagent.core.ai.AiResult
import com.example.novaaiagent.core.ai.AnthropicApiProvider
import com.example.novaaiagent.core.ai.GeminiApiProvider
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test

class Test_AnthropicProtocol {
    @Test fun usesMessagesEndpointAndAnthropicHeaders() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"content":[{"type":"text","text":"Hello from Claude"}],"usage":{"input_tokens":4,"output_tokens":3}}"""))
        server.start()
        try {
            val provider = AnthropicApiProvider(baseUrlProvider = { server.url("/").toString().trimEnd('/') })
            val result = provider.sendMessage("test-key", AiRequest("claude-test", "", emptyList(), "hello"))
            assertTrue(result is AiResult.Success)
            val request = server.takeRequest()
            assertEquals("/messages", request.path)
            assertEquals("test-key", request.getHeader("x-api-key"))
            assertNotNull(request.getHeader("anthropic-version"))
            assertTrue(request.body.readUtf8().contains("\"max_tokens\""))
        } finally { server.shutdown() }
    }

    @Test fun discoversAnthropicModelsUsingNativeAuthAndPaginationContract() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody(
            """{"data":[{"id":"claude-3-7-sonnet"},{"id":"claude-3-5-haiku"}],"has_more":false,"last_id":"claude-3-5-haiku"}"""
        ))
        server.start()
        try {
            val provider = AnthropicApiProvider(
                baseUrlProvider = { server.url("/v1").toString().trimEnd('/') }
            )
            val result = provider.fetchModels("anthropic-test-key")
            assertTrue(result is AiResult.Success)
            assertEquals(listOf("claude-3-5-haiku", "claude-3-7-sonnet"), (result as AiResult.Success).data)
            val request = server.takeRequest()
            assertEquals("/v1/models?limit=100", request.path)
            assertEquals("anthropic-test-key", request.getHeader("x-api-key"))
            assertEquals("2023-06-01", request.getHeader("anthropic-version"))
        } finally { server.shutdown() }
    }

    @Test fun discoversGeminiModelsAndFiltersUnsupportedMethods() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody(
            """{"models":[{"name":"models/gemini-2.5-flash","supportedGenerationMethods":["generateContent"]},{"name":"models/embedding-001","supportedGenerationMethods":["embedContent"]}]}"""
        ))
        server.start()
        try {
            val provider = GeminiApiProvider(modelsEndpoint = server.url("/v1beta/models").toString())
            val result = provider.fetchModels("gemini-test-key")
            assertTrue(result is AiResult.Success)
            assertEquals(listOf("gemini-2.5-flash"), (result as AiResult.Success).data)
            val request = server.takeRequest()
            assertTrue(request.path!!.contains("key=gemini-test-key"))
            assertTrue(request.path!!.contains("pageSize=100"))
        } finally { server.shutdown() }
    }

    @Test fun missingKeyFailsBeforeNetworkCall() = runBlocking {
        val provider = AnthropicApiProvider(baseUrlProvider = { "https://api.anthropic.com" })
        val result = provider.sendMessage(" ", AiRequest("claude-test", "", listOf(AiMessage(true, "x")), "hello"))
        assertTrue(result is AiResult.Failure)
        assertEquals(401, (result as AiResult.Failure).code)
    }
}
