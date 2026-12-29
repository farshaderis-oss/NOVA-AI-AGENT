package com.example.novaaiagent

import com.example.novaaiagent.core.ai.AiRequest
import com.example.novaaiagent.core.ai.AiMessage
import com.example.novaaiagent.core.ai.withOfflineResponseProfile
import com.example.novaaiagent.core.ai.withCloudResponseProfile
import com.example.novaaiagent.domain.model.NovaSettingsState
import com.example.novaaiagent.domain.model.AgentRolePreset
import com.example.novaaiagent.domain.model.OfflineResponseProfile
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

    @Test fun offlineProfilesLimitContextAndNeverTruncateCurrentPrompt() {
        val history = (1..12).map { AiMessage(it % 2 == 0, "x".repeat(200)) }
        val original = AiRequest("local", "system", history, "current prompt")
        val low = original.withOfflineResponseProfile(OfflineResponseProfile.VERY_LOW, false, true)
        val high = original.withOfflineResponseProfile(OfflineResponseProfile.VERY_HIGH, false, true)
        assertTrue(low.history.sumOf { it.text.length } <= 250)
        assertTrue(high.history.sumOf { it.text.length } > low.history.sumOf { it.text.length })
        assertEquals(original.userPrompt, low.userPrompt)
        assertNull(high.maxOutputTokens)
        assertEquals(OfflineResponseProfile.MEDIUM, OfflineResponseProfile.fromId("unknown"))
        assertTrue(OfflineResponseProfile.appliesTo("local_mediapipe"))
        assertTrue(OfflineResponseProfile.appliesTo("ollama"))
        assertFalse(OfflineResponseProfile.appliesTo("ollama_cloud"))
        assertFalse(OfflineResponseProfile.appliesTo("openrouter"))
    }

    @Test fun localServerReceivesSelectedOutputBudget() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"ok"}}]}"""))
            val provider = OpenAiCompatibleProvider(baseUrlProvider = { server.url("/v1").toString() })
            val request = AiRequest("local", "", emptyList(), "test")
                .withOfflineResponseProfile(OfflineResponseProfile.HIGH, false, false)
            assertTrue(provider.sendMessage("", request) is AiResult.Success)
            val payload = org.json.JSONObject(server.takeRequest().body.readUtf8())
            assertEquals(1024, payload.getInt("max_tokens"))
            assertTrue(payload.getJSONArray("messages").getJSONObject(0).getString("content").contains("More detailed analysis"))
        }
    }

    @Test fun profilesAreIndependentForEachModelAndRole() {
        val chat = NovaSettingsState(aiProvider = "local_mediapipe", selectedModel = "model-a")
            .withResponseProfile(OfflineResponseProfile.LOW, "/local/model-a.task")
        val code = chat.copy(activeRole = AgentRolePreset.CODING)
            .withResponseProfile(OfflineResponseProfile.HIGH, "/local/model-a.task")
        val script = code.copy(activeRole = AgentRolePreset.SCRIPTING)
            .withResponseProfile(OfflineResponseProfile.VERY_HIGH, "/local/model-a.task")
        val other = script.copy(activeRole = AgentRolePreset.ALL_MODELS)
            .withResponseProfile(OfflineResponseProfile.VERY_LOW, "/local/model-b.task")
        assertEquals(OfflineResponseProfile.LOW, other.responseProfileFor("/local/model-a.task"))
        assertEquals(OfflineResponseProfile.HIGH, other.copy(activeRole = AgentRolePreset.CODING).responseProfileFor("/local/model-a.task"))
        assertEquals(OfflineResponseProfile.VERY_HIGH, other.copy(activeRole = AgentRolePreset.SCRIPTING).responseProfileFor("/local/model-a.task"))
        assertEquals(OfflineResponseProfile.VERY_LOW, other.responseProfileFor("/local/model-b.task"))
        assertEquals(OfflineResponseProfile.MEDIUM, other.copy(aiProvider = "gemini").responseProfileFor("/local/model-a.task"))
    }

    @Test fun cloudProfilesDoNotSendUnsupportedOutputLimits() {
        val request = AiRequest("cloud", "system", (1..25).map { AiMessage(true, "$it") }, "current request")
        val low = request.withCloudResponseProfile(OfflineResponseProfile.VERY_LOW, false, false)
        val high = request.withCloudResponseProfile(OfflineResponseProfile.VERY_HIGH, false, true)
        assertNull(low.maxOutputTokens)
        assertEquals(4096, high.maxOutputTokens)
        assertEquals(4, low.history.size)
        assertEquals(20, high.history.size)
        assertEquals("current request", high.userPrompt)
    }
}
