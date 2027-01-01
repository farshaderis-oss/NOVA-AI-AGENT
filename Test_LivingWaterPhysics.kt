package com.example.novaaiagent

import com.example.novaaiagent.ui.components.NovaWaterPhysics
import com.example.novaaiagent.ui.components.novaWaterScreenAxes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class Test_LivingWaterPhysics {
    @Test fun firstSensorSampleEstablishesGravityWithoutSpilling() {
        val engine = NovaWaterPhysics()
        engine.sensor(-3f, 0f, 9.35f, 1_000_000_000L, 0)
        var f = engine.advance(0.033f)
        repeat(75) { f = engine.advance(0.033f) }
        assertTrue(f.x > 0.10f && f.x < 0.3f)
        assertTrue(f.spillAge > 1f)
        assertEquals(0f, f.wave, 0.001f)
    }

    @Test fun slightMotionDoesNotOverflow() {
        val e = NovaWaterPhysics()
        e.sensor(0f, 0f, 9.81f, 1_000_000_000L, 0)
        e.sensor(-1.5f, 0.4f, 9.81f, 1_020_000_000L, 0)
        assertTrue(e.advance(0.033f).spillAge > 1f)
    }

    @Test fun strongShakeSpillsInInertialDirectionAndHasCooldown() {
        val e = NovaWaterPhysics()
        e.sensor(0f, 0f, 9.81f, 1_000_000_000L, 0)
        e.sensor(-15f, 0f, 9.81f, 1_020_000_000L, 0)
        val f = e.advance(0.033f)
        assertTrue(f.spillAge < 0.1f)
        assertTrue(f.spillX > 0.9f)
        assertTrue(f.strength > 0.5f)
        assertTrue(f.wave > 0.4f)
        repeat(8) { e.advance(0.033f) }
        e.sensor(16f, 0f, 9.81f, 1_040_000_000L, 0)
        val second = e.advance(0.033f)
        assertTrue(second.spillAge > 0.2f)
        assertTrue(second.spillX > 0.9f)
    }

    @Test fun stationaryWaterSettlesAndSpillExpires() {
        val e = NovaWaterPhysics()
        e.sensor(0f, 0f, 9.81f, 1_000_000_000L, 0)
        e.sensor(-14f, 0f, 9.81f, 1_020_000_000L, 0)
        var f = e.advance(0.033f)
        repeat(160) { i ->
            e.sensor(0f, 0f, 9.81f, 1_040_000_000L + i * 33_000_000L, 0)
            f = e.advance(0.033f)
        }
        assertTrue(abs(f.x) < 0.03f)
        assertTrue(abs(f.y) < 0.03f)
        assertTrue(f.wave < 0.02f)
        assertTrue(f.spillAge >= 1.9f)
    }

    @Test fun displayRotationTransformsWithoutChangingMagnitude() {
        assertEquals(2f to 3f, novaWaterScreenAxes(2f, 3f, 0))
        assertEquals(-3f to 2f, novaWaterScreenAxes(2f, 3f, 1))
        assertEquals(-2f to -3f, novaWaterScreenAxes(2f, 3f, 2))
        assertEquals(3f to -2f, novaWaterScreenAxes(2f, 3f, 3))
    }

    @Test fun invalidSamplesAndLongFrameCannotExplodeSimulation() {
        val e = NovaWaterPhysics()
        e.sensor(Float.NaN, Float.POSITIVE_INFINITY, 0f, 1L, 0)
        val still = e.advance(Float.NaN)
        assertEquals(0f, still.x, 0.001f)
        e.sensor(0f, 0f, 9.81f, 100_000_000L, 0)
        e.sensor(1000f, -1000f, 1000f, 120_000_000L, 0)
        repeat(200) {
            val f = e.advance(10f)
            assertTrue(f.x.isFinite() && f.y.isFinite())
            assertTrue(abs(f.x) <= 1f && abs(f.y) <= 1f)
            assertTrue(f.wave in 0f..1f)
        }
    }
}
