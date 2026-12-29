package com.example.novaaiagent

import com.example.novaaiagent.core.ai.ProcessingPowerMode
import com.example.novaaiagent.core.ai.ProcessingPowerPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class Test_ProcessingPowerPolicy {
    @Test
    fun isolatesPowerModePerProviderAndModel() {
        val policy = ProcessingPowerPolicy()
        assertEquals(ProcessingPowerMode.AUTO, policy.getMode("gemini", "gemini-2.5-flash"))

        policy.setMode("gemini", "gemini-2.5-flash", ProcessingPowerMode.HIGH)
        policy.setMode("local_mediapipe", "nova-core-basic", ProcessingPowerMode.LOW)

        assertEquals(1_024, policy.maxTokensFor("gemini", "gemini-2.5-flash", 512))
        assertEquals(256, policy.maxTokensFor("local_mediapipe", "nova-core-basic", 512))
        assertEquals(512, policy.maxTokensFor("openrouter", "openrouter/free", 512))
    }
}
