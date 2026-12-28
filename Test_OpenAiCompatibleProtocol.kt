package com.example.novaaiagent

import com.example.novaaiagent.core.ai.AiRequest
import com.example.novaaiagent.core.ai.AiResult
import com.example.novaaiagent.core.ai.OpenAiCompatibleProvider
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test

class Test_OpenAiCompatibleProtocol {
    @Test fun sendsChatCompletionsPayloadAndBearerCredential() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"choices":[{"message":{"content":"local response"}}],"usage":{"prompt_tokens":2,"completion_tokens":3,"total_tokens":5}}"""))
        server.start()
        try {
            val provider = OpenAiCompatibleProvider(baseUrlProvider = { server.url("/v1").toString().trimEnd('/') })
            val result = provider.sendMessage("local-secret", AiRequest("local-model", "system", emptyList(), "hello"))
            assertTrue(result is AiResult.Success)
            assertEquals("local response", (result as AiResult.Success).data.text)
            val request = server.takeRequest()
            assertEquals("/v1/chat/completions", request.path)
            assertEquals("Bearer local-secret", request.getHeader("Authorization"))
            val body = request.body.readUtf8()
            assertTrue(body.contains("local-model"))
            assertTrue(body.contains("system"))
        } finally { server.shutdown() }
    }
}
