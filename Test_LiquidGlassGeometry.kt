package com.example.novaaiagent

import com.example.novaaiagent.ui.components.novaGlassPanelMaxHeight
import org.junit.Assert.assertEquals
import org.junit.Test

class Test_LiquidGlassGeometry {
    @Test fun panelRemainsBetweenHeaderAndComposer() {
        val height = novaGlassPanelMaxHeight(700f, 76f, 575f, 12f)
        assertEquals(487f, height, 0.01f)
    }

    @Test fun keyboardAndAttachmentsShrinkPanelInsteadOfCoveringComposer() {
        assertEquals(92f, novaGlassPanelMaxHeight(360f, 40f, 144f, 12f), 0.01f)
    }

    @Test fun veryShortViewportNeverProducesNegativeHeight() {
        assertEquals(0f, novaGlassPanelMaxHeight(80f, 12f, 18f, 12f), 0.01f)
    }

    @Test fun firstFrameUsesBoundedSafeAreaBeforeComposerMeasurement() {
        assertEquals(420f, novaGlassPanelMaxHeight(600f, 70f, Float.POSITIVE_INFINITY, 12f), 0.01f)
    }
}
