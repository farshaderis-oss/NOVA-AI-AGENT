package com.example.novaaiagent

import com.example.novaaiagent.core.ai.ProviderCatalog
import com.example.novaaiagent.core.ai.AiRequest
import com.example.novaaiagent.core.ai.AiMessage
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
                assertTrue(reply.contains("Qwen 2.5 0.5B"))
                if (!diagnostic.isNullOrBlank()) assertTrue(reply.startsWith(diagnostic + "\n\n"))
                else assertFalse(reply.startsWith("\n"))
            }
        }
        assertFalse(LocalInferenceProvider.hasSetupNotice("A normal generated response"))
        assertFalse(LocalInferenceProvider.hasSetupNotice("سلام!"))
    }

    @Test
    fun localPromptIsConciseAndKeepsCurrentQuestion() {
        val setup = LocalInferenceProvider.basicReply(null, true)
        val request = AiRequest("local", "فارسی", listOf(
            AiMessage(true, "old"), AiMessage(false, setup),
            AiMessage(true, "recent"), AiMessage(false, "جواب قبلی")
        ), "چرا اینترنت کند است؟")
        val prompt = LocalInferenceProvider.buildOfflinePrompt(request, true)
        assertTrue(prompt.contains("روان، ساده و کوتاه"))
        assertTrue(prompt.endsWith(request.userPrompt))
        assertFalse(prompt.contains(setup))
        assertFalse(prompt.contains("old"))
    }

    @Test
    fun repeatedOrEmptyResponseGetsClearFallback() {
        val sentence = "اینترنت دستگاه در حال بررسی است"
        assertTrue(LocalInferenceProvider.readableReply("$sentence. $sentence. $sentence.", true).contains("پاسخ روشنی"))
        assertTrue(LocalInferenceProvider.readableReply("", true).contains("پاسخ روشنی"))
        assertEquals("سلام! خوبی؟", LocalInferenceProvider.readableReply("سلام! خوبی؟", true))
    }

    @Test
    fun existingSavedProviderPreferenceIsPreserved() {
        val saved = NovaSettingsState(aiProvider = "gemini", selectedModel = "gemini-2.5-flash")
        assertEquals("gemini", saved.aiProvider)
        assertEquals("gemini-2.5-flash", saved.selectedModel)
    }
}
