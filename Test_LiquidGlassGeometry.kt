package com.example.novaaiagent

import com.example.novaaiagent.ui.components.novaGlassPanelMaxHeight
import com.example.novaaiagent.feature.chat.novaDrawerSettle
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

    @Test fun drawerInitiallyRestsAtFifteenPercentAndExpandsInward() {
        assertEquals(0.15f, novaDrawerSettle(0.15f), 0.001f)
        assertEquals(0.15f, novaDrawerSettle(0.32f), 0.001f)
        assertEquals(0.72f, novaDrawerSettle(0.5f), 0.001f)
        assertEquals(0.72f, novaDrawerSettle(0.72f), 0.001f)
    }

    @Test fun drawerCollapsesAndClosesWhenDraggedOutward() {
        assertEquals(0.15f, novaDrawerSettle(0.2f), 0.001f)
        assertEquals(0f, novaDrawerSettle(0.03f), 0.001f)
        assertEquals(0f, novaDrawerSettle(0f), 0.001f)
    }
}
