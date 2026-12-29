package com.example.novaaiagent

import com.example.novaaiagent.platform.localai.AdaptiveResourcePolicy
import com.example.novaaiagent.platform.localai.ResourcePressure
import com.example.novaaiagent.platform.localai.ResourceProfile
import com.example.novaaiagent.platform.localai.ResourceSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Test_AdaptiveResourcePolicy {

    @Test
    fun selectsLiteProfileUnderLowRamOrThermalOrBattery() {
        val lowRam = ResourceSnapshot(600L, 4096L, 80, false, "Normal", false)
        val b1 = AdaptiveResourcePolicy.evaluate(lowRam)
        assertEquals(ResourceProfile.LITE, b1.profile)
        assertEquals(ResourcePressure.CRITICAL, b1.pressure)
        assertFalse(b1.allowHeavyOfflineModel)
        assertTrue(b1.shouldUnloadIdleModel)

        val severeThermal = ResourceSnapshot(3000L, 8192L, 90, true, "Severe", false)
        assertEquals(ResourceProfile.LITE, AdaptiveResourcePolicy.evaluate(severeThermal).profile)

        val lowBattery = ResourceSnapshot(3000L, 8192L, 10, false, "Normal", false)
        assertEquals(ResourceProfile.LITE, AdaptiveResourcePolicy.evaluate(lowBattery).profile)
    }

    @Test
    fun selectsBalancedAndPerformanceProfilesProperly() {
        val balanced = ResourceSnapshot(1500L, 8192L, 50, false, "Normal", true)
        val bb = AdaptiveResourcePolicy.evaluate(balanced)
        assertEquals(ResourceProfile.BALANCED, bb.profile)
        assertEquals(2, bb.maxConcurrentOps)

        val perf = ResourceSnapshot(4000L, 8192L, 85, true, "Normal", true)
        val bp = AdaptiveResourcePolicy.evaluate(perf)
        assertEquals(ResourceProfile.PERFORMANCE, bp.profile)
        assertTrue(bp.allowHeavyOfflineModel)
        assertFalse(bp.shouldUnloadIdleModel)
    }

    @Test
    fun boundsContextFromTailWithinBudget() {
        val budget = AdaptiveResourcePolicy.evaluate(
            ResourceSnapshot(600L, 4096L, 50, false, "Normal", false)
        )
        val longText = "a".repeat(budget.maxContextChars + 100) + "END"
        val bounded = AdaptiveResourcePolicy.boundContext(longText, budget)
        assertEquals(budget.maxContextChars, bounded.length)
        assertTrue(bounded.endsWith("END"))
    }
}
