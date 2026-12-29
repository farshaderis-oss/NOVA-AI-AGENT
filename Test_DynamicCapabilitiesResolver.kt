package com.example.novaaiagent

import com.example.novaaiagent.core.ai.CapabilityState
import com.example.novaaiagent.core.ai.DynamicCapabilitiesResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Test_DynamicCapabilitiesResolver {
    @Test
    fun enforcesOfflineVoicePrivacyAndHonestUnknowns() {
        val offline = DynamicCapabilitiesResolver.resolve("local_mediapipe", "nova-core-basic", true, false, true, true)
        assertEquals(CapabilityState.SUPPORTED, offline.text)
        assertEquals(CapabilityState.UNSUPPORTED, offline.dictation)
        assertEquals(CapabilityState.UNSUPPORTED, offline.liveVoice)
        assertEquals(CapabilityState.UNSUPPORTED, offline.visionInput)
        assertTrue(offline.localOfflineOnly)

        val unknownModel = DynamicCapabilitiesResolver.resolve("groq", "custom-model-x", true, true, true, true)
        assertEquals(CapabilityState.UNKNOWN, unknownModel.visionInput)

        val gemini = DynamicCapabilitiesResolver.resolve("gemini", "gemini-2.5-flash", true, true, true, true)
        assertEquals(CapabilityState.SUPPORTED, gemini.liveVoice)
        assertEquals(CapabilityState.SUPPORTED, gemini.visionInput)
    }
}
