package com.example.novaaiagent

import com.example.novaaiagent.core.ai.ProviderCatalog
import com.example.novaaiagent.core.ai.LocalInferenceProvider
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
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
    fun everyBasicReplyIncludesSetupNoticeWithoutLosingLocalResults() {
        for (isFa in listOf(true, false)) {
            for (diagnostic in listOf(null, "", "سلام!", "Battery 80%", "Local command failed")) {
                val reply = LocalInferenceProvider.basicReply(diagnostic, isFa)
                assertTrue(LocalInferenceProvider.hasSetupNotice(reply))
                assertTrue(reply.contains("Gemma 3 1B IT"))
                assertTrue(reply.contains(".task"))
                if (!diagnostic.isNullOrBlank()) assertTrue(reply.startsWith(diagnostic + "\n\n"))
                else assertFalse(reply.startsWith("\n"))
            }
        }
        assertFalse(LocalInferenceProvider.hasSetupNotice("A normal generated response"))
        assertFalse(LocalInferenceProvider.hasSetupNotice("سلام!"))
    }

    @Test
    fun existingSavedProviderPreferenceIsPreserved() {
        val saved = NovaSettingsState(aiProvider = "gemini", selectedModel = "gemini-2.5-flash")
        assertEquals("gemini", saved.aiProvider)
        assertEquals("gemini-2.5-flash", saved.selectedModel)
    }
}
