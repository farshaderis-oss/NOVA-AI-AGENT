package com.example.novaaiagent

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.example.novaaiagent.ui.components.novaAgentFooterMaxHeight
import com.example.novaaiagent.domain.model.NovaAppearanceStyle
import com.example.novaaiagent.ui.components.novaAgentPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Test_NovaAgentSurfaces {
    @Test fun actionFooterLeavesFormSpaceOnShortAndKeyboardReducedScreens() {
        for (height in listOf(0, 120, 200, 320, 480, 800, 1200)) {
            val limit = novaAgentFooterMaxHeight(height.dp)
            assertTrue(limit >= 0.dp)
            assertTrue(limit <= height.dp * 0.45f)
            assertTrue(limit <= 180.dp)
        }
        assertEquals(90.dp, novaAgentFooterMaxHeight(200.dp))
        assertEquals(180.dp, novaAgentFooterMaxHeight(800.dp))
    }

    @Test fun allFourCombinationsRetainOpaqueModalBackingAndReadableText() {
        NovaAppearanceStyle.entries.forEach { style ->
            listOf(false, true).forEach { dark ->
                val p = novaAgentPalette(style, dark)
                assertEquals(1f, p.base.alpha, 0f)
                assertEquals(1f, p.field.alpha, 0f)
                for (bg in listOf(p.base, p.field)) {
                    val bgLum = bg.luminance()
                    val outlineLum = p.outline.luminance()
                    assertTrue("Outline contrast for $style dark=$dark", (maxOf(bgLum, outlineLum) + 0.05f) / (minOf(bgLum, outlineLum) + 0.05f) >= 3f)
                    for (fg in listOf(p.ink, p.muted, p.accent, p.success)) {
                        val a = bg.luminance()
                        val b = fg.luminance()
                        assertTrue("Contrast for $style dark=$dark", (maxOf(a,b) + 0.05f) / (minOf(a,b) + 0.05f) >= 4.5f)
                    }
                }
            }
        }
    }

    @Test fun classicAndWaterRemainDistinctInBothColorModes() {
        listOf(false, true).forEach { dark ->
            assertNotEquals(novaAgentPalette(NovaAppearanceStyle.CLASSIC_GLASS, dark).base,
                novaAgentPalette(NovaAppearanceStyle.LIVING_WATER, dark).base)
        }
        NovaAppearanceStyle.entries.forEach { style ->
            assertNotEquals(novaAgentPalette(style, false).base, novaAgentPalette(style, true).base)
        }
    }
}
