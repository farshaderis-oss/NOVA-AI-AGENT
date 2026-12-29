package com.example.novaaiagent

import com.example.novaaiagent.core.ai.ProviderCatalog
import com.example.novaaiagent.domain.model.NovaSettingsState
import org.junit.Assert.assertEquals
import org.junit.Test

class Test_DefaultGemma3Model {
    @Test
    fun freshInstallDefaultsToLocalGemma3OneB() {
        val defaults = NovaSettingsState()
        assertEquals("local_mediapipe", defaults.aiProvider)
        assertEquals("gemma3-1b-it-mediapipe", defaults.selectedModel)
        assertEquals("gemma3-1b-it-mediapipe", ProviderCatalog.findById("local_mediapipe")?.defaultModel)
    }

    @Test
    fun existingSavedProviderPreferenceIsPreserved() {
        val saved = NovaSettingsState(aiProvider = "gemini", selectedModel = "gemini-2.5-flash")
        assertEquals("gemini", saved.aiProvider)
        assertEquals("gemini-2.5-flash", saved.selectedModel)
    }
}
