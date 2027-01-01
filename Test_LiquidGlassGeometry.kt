package com.example.novaaiagent

import com.example.novaaiagent.ui.components.novaGlassPanelMaxHeight
import com.example.novaaiagent.feature.chat.novaDrawerSettle
import com.example.novaaiagent.feature.chat.novaHomeMenuForSwipe
import com.example.novaaiagent.feature.chat.NovaHomeMenu
import com.example.novaaiagent.feature.chat.novaDrawerFilterConversations
import com.example.novaaiagent.feature.chat.NovaConversationFilter
import com.example.novaaiagent.domain.model.ConversationSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import com.example.novaaiagent.feature.chat.novaChatMessageOnRight
import org.junit.Test

class Test_LiquidGlassGeometry {
    @Test fun physicalHomeSwipeOpensOppositeEdgeMenu() {
        assertEquals(NovaHomeMenu.RIGHT, novaHomeMenuForSwipe(-56f, 56f))
        assertEquals(NovaHomeMenu.LEFT, novaHomeMenuForSwipe(56f, 56f))
        assertEquals(NovaHomeMenu.RIGHT, novaHomeMenuForSwipe(-120f, 56f))
        assertEquals(NovaHomeMenu.LEFT, novaHomeMenuForSwipe(120f, 56f))
    }

    @Test fun shortOrInvalidHomeSwipeDoesNotOpenMenu() {
        assertNull(novaHomeMenuForSwipe(0f, 56f))
        assertNull(novaHomeMenuForSwipe(-55f, 56f))
        assertNull(novaHomeMenuForSwipe(55f, 56f))
        assertNull(novaHomeMenuForSwipe(Float.NaN, 56f))
        assertNull(novaHomeMenuForSwipe(120f, 0f))
    }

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
    @Test fun drawerSearchMatchesTitlesAndPreviewsAndFiltersRealConversations() {
        val records = listOf(ConversationSummary("1", "Zebra", "شبکه", "today"), ConversationSummary("2", "Alpha", "", "today"))
        assertEquals(listOf("1"), novaDrawerFilterConversations(records, "شبکه", NovaConversationFilter.RECENT).map { it.id })
        assertEquals(listOf("2"), novaDrawerFilterConversations(records, "ALPHA", NovaConversationFilter.RECENT).map { it.id })
        assertEquals(listOf("2", "1"), novaDrawerFilterConversations(records, "", NovaConversationFilter.ALPHABETICAL).map { it.id })
        assertEquals(listOf("1"), novaDrawerFilterConversations(records, "", NovaConversationFilter.WITH_PREVIEW).map { it.id })
    }
    @Test fun drawerSearchIncludesFullMessageMatchesWithoutInventingConversations() {
        val records = listOf(
            ConversationSummary("1", "عنوان اول", "آخرین پیام", "today"),
            ConversationSummary("2", "عنوان دوم", "شبکه", "today"),
            ConversationSummary("3", "عنوان سوم", "", "today")
        )
        assertEquals(listOf("1", "2"), novaDrawerFilterConversations(
            records, "شبکه", NovaConversationFilter.RECENT, setOf("1", "deleted")
        ).map { it.id })
        assertEquals(emptyList<String>(), novaDrawerFilterConversations(
            records, "ناموجود", NovaConversationFilter.RECENT
        ).map { it.id })
    }
    @Test fun chatBubblesReversePhysicalSidesWithAppLanguage() {
        assertEquals(true, novaChatMessageOnRight(isFa = true, isUser = true))
        assertEquals(false, novaChatMessageOnRight(isFa = true, isUser = false))
        assertEquals(false, novaChatMessageOnRight(isFa = false, isUser = true))
        assertEquals(true, novaChatMessageOnRight(isFa = false, isUser = false))
    }
}
