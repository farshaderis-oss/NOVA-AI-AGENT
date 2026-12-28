package com.example.novaaiagent

import com.example.novaaiagent.core.ai.AiMessage
import com.example.novaaiagent.core.ai.AiRequest
import com.example.novaaiagent.core.ai.AiResult
import com.example.novaaiagent.core.ai.AnthropicApiProvider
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

    @Test fun missingKeyFailsBeforeNetworkCall() = runBlocking {
        val provider = AnthropicApiProvider(baseUrlProvider = { "https://api.anthropic.com" })
        val result = provider.sendMessage(" ", AiRequest("claude-test", "", listOf(AiMessage(true, "x")), "hello"))
        assertTrue(result is AiResult.Failure)
        assertEquals(401, (result as AiResult.Failure).code)
    }
}
