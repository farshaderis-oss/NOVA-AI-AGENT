package com.example.novaaiagent

import com.example.novaaiagent.core.ai.GeminiApiProvider
import com.example.novaaiagent.core.ai.ProviderRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NovaStage3UnitTest {

    @Test
    fun providerRegistryRegistersGemini() {
        val registry = ProviderRegistry(listOf(GeminiApiProvider()))
        val provider = registry.get("gemini")
        assertNotNull(provider)
        assertTrue(provider!!.supportedModels.contains("gemini-2.5-flash"))
        assertEquals("gemini", registry.defaultProvider()?.id)
    }

    @Test
    fun httpErrorsMapToPersianAndEnglishMessages() {
        listOf(400, 401, 403, 429, 500, 503).forEach { code ->
            val err = GeminiApiProvider.mapHttpError(code)
            assertEquals(code, err.code)
            assertTrue(err.messageFa.isNotBlank())
            assertTrue(err.messageEn.isNotBlank())
        }
    }

    @Test
    fun tokenEstimatorReturnsPositiveCountForText() {
        assertEquals(0, GeminiApiProvider.estimateTokens(""))
        assertTrue(GeminiApiProvider.estimateTokens("Hello NOVA AI Agent") >= 4)
    }
}
