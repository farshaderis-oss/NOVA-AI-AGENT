package com.example.novaaiagent

import com.example.novaaiagent.core.ai.AiRequest
import com.example.novaaiagent.core.ai.CatalogOpenAiCompatibleProvider
import com.example.novaaiagent.core.ai.AiResult
import com.example.novaaiagent.core.ai.OpenAiCompatibleProvider
import com.example.novaaiagent.core.ai.ProviderRegistry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test

class Test_OpenAiCompatibleProtocol {
    @Test fun summaryRequiresExplicitGeminiEvenWhenAnotherProviderIsFirst() {
        val local = OpenAiCompatibleProvider(baseUrlProvider = { "http://127.0.0.1:11434/v1" })
        val gemini = com.example.novaaiagent.core.ai.GeminiApiProvider()
        val registry = ProviderRegistry(listOf(local, gemini))
        assertEquals("gemini", registry.geminiForSummary("gemini")?.id)
        assertNull(registry.geminiForSummary("local_openai"))
        assertNull(registry.geminiForSummary(null))
        assertNull(ProviderRegistry(listOf(local)).geminiForSummary("gemini"))
    }

    @Test fun discoveryPreviewKeepsActiveServerIndependent() = runBlocking {
        MockWebServer().use { active ->
            MockWebServer().use { preview ->
                active.enqueue(MockResponse().setBody("""{"data":[{"id":"active"}]}"""))
                preview.enqueue(MockResponse().setBody("""{"data":[{"id":"preview"}]}"""))
                val saved = OpenAiCompatibleProvider(baseUrlProvider = { active.url("/v1").toString() })
                val draft = OpenAiCompatibleProvider.discoveryPreview(preview.url("/draft").toString())
                assertEquals(listOf("preview"), (draft.fetchModels("") as AiResult.Success).data)
                assertEquals(0, active.requestCount)
                assertEquals(listOf("active"), (saved.fetchModels("") as AiResult.Success).data)
                assertEquals("/draft/models", preview.takeRequest().path)
                assertEquals("/v1/models", active.takeRequest().path)
            }
        }
    }

    @Test fun invalidEndpointsFailBeforeNetworkAccess() = runBlocking {
        for (invalid in listOf("https://", "ftp://example.com", "https://user@example.com", "https://example.com/?key=example", "http://localhost/#frag")) {
            val provider = OpenAiCompatibleProvider(baseUrlProvider = { invalid })
            assertEquals(400, (provider.fetchModels("") as AiResult.Failure).code)
            assertEquals(400, (provider.sendMessage("", AiRequest("model", "", emptyList(), "test")) as AiResult.Failure).code)
        }
    }

    @Test fun unknownProviderDoesNotSilentlyFallbackToLocalServer() {
        val local = OpenAiCompatibleProvider(baseUrlProvider = { "http://127.0.0.1:11434/v1" })
        val registry = ProviderRegistry(listOf(local))

        assertEquals(local.id, registry.get("local_openai")?.id)
        assertNull(registry.get("deepseek"))
        assertNull(registry.get("provider-that-does-not-exist"))
    }

    @Test fun catalogProvidersAreExplicitlyRegisteredWithTheirOwnIds() {
        val deepSeek = CatalogOpenAiCompatibleProvider(
            id = "deepseek",
            displayName = "DeepSeek",
            supportedModels = listOf("deepseek-chat"),
            baseUrlProvider = { "https://api.deepseek.com/v1" }
        )
        val groq = CatalogOpenAiCompatibleProvider(
            id = "groq",
            displayName = "Groq",
            supportedModels = listOf("llama-3.3-70b-versatile"),
            baseUrlProvider = { "https://api.groq.com/openai/v1" }
        )
        val registry = ProviderRegistry(listOf(deepSeek, groq))

        assertEquals(deepSeek.id, registry.get("deepseek")?.id)
        assertEquals(groq.id, registry.get("groq")?.id)
        assertEquals("deepseek-chat", registry.get("deepseek")?.supportedModels?.single())
        assertNull(registry.get("not-registered"))
    }

    @Test fun fetchesLiveModelsFromOpenAiCompatibleEndpoint() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"object":"list","data":[{"id":"model-z"},{"id":"model-a"},{"id":"model-a"}]}"""
            )
        )
        server.start()
        try {
            val provider = CatalogOpenAiCompatibleProvider(
                id = "test-provider",
                displayName = "Test Provider",
                supportedModels = listOf("fallback-model"),
                baseUrlProvider = { server.url("/v1").toString().trimEnd('/') }
            )
            val result = provider.fetchModels("test-secret")
            assertTrue(result is AiResult.Success)
            assertEquals(listOf("model-a", "model-z"), (result as AiResult.Success).data)
            val request = server.takeRequest()
            assertEquals("/v1/models", request.path)
            assertEquals("Bearer test-secret", request.getHeader("Authorization"))
        } finally {
            server.shutdown()
        }
    }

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
