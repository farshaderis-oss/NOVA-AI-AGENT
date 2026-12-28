package com.example.novaaiagent

import com.example.novaaiagent.core.ai.FallbackChainManager
import com.example.novaaiagent.core.ai.FallbackModelEntry
import com.example.novaaiagent.core.ai.OpenRouterProvider
import com.example.novaaiagent.core.ai.AiResult
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Test_OpenRouterFailover {

    @Test
    fun discoversOpenRouterModelsWithBearerAuthentication() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody(
            """{"data":[{"id":"z/model"},{"id":"a/model"},{"id":"a/model"}]}"""
        ))
        server.start()
        try {
            val provider = OpenRouterProvider(
                client = OkHttpClient(),
                modelsEndpoint = server.url("/api/v1/models").toString()
            )
            val result = provider.fetchModels("openrouter-test-key")
            assertTrue(result is AiResult.Success)
            assertEquals(listOf("a/model", "z/model"), (result as AiResult.Success).data)
            val request = server.takeRequest()
            assertEquals("/api/v1/models", request.path)
            assertEquals("Bearer openrouter-test-key", request.getHeader("Authorization"))
        } finally { server.shutdown() }
    }

    @Test
    fun rotatesOnRetryableHttpCodesOnly() {
        assertTrue(OpenRouterProvider.shouldRotateToNextModel(429))
        assertTrue(OpenRouterProvider.shouldRotateToNextModel(402))
        assertTrue(OpenRouterProvider.shouldRotateToNextModel(404))
        assertTrue(OpenRouterProvider.shouldRotateToNextModel(502))
        assertTrue(OpenRouterProvider.shouldRotateToNextModel(503))
        assertTrue(OpenRouterProvider.shouldRotateToNextModel(504))
        assertTrue(OpenRouterProvider.shouldRotateToNextModel(null))

        assertFalse(OpenRouterProvider.shouldRotateToNextModel(401))
        assertFalse(OpenRouterProvider.shouldRotateToNextModel(400))
    }

    @Test
    fun disabledPreferredModelIsNotReintroducedIntoFailoverChain() {
        val manager = FallbackChainManager(
            listOf(
                FallbackModelEntry("m1", "Model 1", enabled = false),
                FallbackModelEntry("m2", "Model 2", enabled = true)
            )
        )
        assertEquals(
            listOf("m2"),
            manager.getAvailableCandidates(preferredModel = "m1")
        )
    }

    @Test
    fun allDisabledModelsDoNotSilentlyReenableDefaultModel() {
        val manager = FallbackChainManager(
            listOf(
                FallbackModelEntry("m1", "Model 1", enabled = false),
                FallbackModelEntry("m2", "Model 2", enabled = false)
            )
        )
        assertTrue(manager.getAvailableCandidates().isEmpty())
    }

    @Test
    fun cooldownSkipsFailedModelUntilExpired() {
        val manager = FallbackChainManager(
            listOf(
                FallbackModelEntry("m1", "Model 1"),
                FallbackModelEntry("m2", "Model 2"),
                FallbackModelEntry("m3", "Model 3")
            )
        )
        val t0 = 10_000L
        manager.markFailed("m1", 429, "rate limited", nowMillis = t0)
        val duringCooldown = manager.getAvailableCandidates(nowMillis = t0 + 10_000L)
        assertFalse(duringCooldown.contains("m1"))
        assertEquals("m2", duringCooldown.first())

        val afterCooldown = manager.getAvailableCandidates(nowMillis = t0 + FallbackChainManager.COOLDOWN_RATE_LIMIT_MS + 1L)
        assertEquals("m1", afterCooldown.first())
    }

    @Test
    fun creditErrorUsesLongerCooldownThanRateLimit() {
        assertTrue(FallbackChainManager.COOLDOWN_CREDITS_MS > FallbackChainManager.COOLDOWN_RATE_LIMIT_MS)
        assertTrue(FallbackChainManager.COOLDOWN_RATE_LIMIT_MS > FallbackChainManager.COOLDOWN_PROVIDER_DOWN_MS)
    }

    @Test
    fun reorderToggleAndResetCooldownWorkCleanly() {
        val manager = FallbackChainManager(
            listOf(
                FallbackModelEntry("a", "A"),
                FallbackModelEntry("b", "B"),
                FallbackModelEntry("c", "C")
            )
        )
        manager.moveUp("b")
        assertEquals(listOf("b", "a", "c"), manager.entries.value.map { it.id })

        manager.moveDown("b")
        assertEquals(listOf("a", "b", "c"), manager.entries.value.map { it.id })

        manager.toggleEnabled("a")
        assertEquals(listOf("b", "c"), manager.getAvailableCandidates())

        manager.markFailed("b", 503, "down", nowMillis = 1_000L)
        assertEquals(listOf("c"), manager.getAvailableCandidates(nowMillis = 2_000L))

        manager.resetCooldowns()
        assertEquals(listOf("b", "c"), manager.getAvailableCandidates(nowMillis = 2_000L))
    }

    @Test
    fun replaceWithLiveFreeModelsPrioritizesOpenRouterFree() {
        val manager = FallbackChainManager(listOf(FallbackModelEntry("old:free", "Old")))
        manager.replaceWithLiveFreeModels(
            listOf("google/gemma-4-26b-a4b-it:free", "openrouter/free", "nvidia/nemotron-3.5-lightning:free")
        )
        val ids = manager.entries.value.map { it.id }
        assertEquals("openrouter/free", ids.first())
        assertEquals(3, ids.size)
    }
}
