package com.example.novaaiagent

import com.example.novaaiagent.agent.AgentOrchestrator
import com.example.novaaiagent.domain.model.AgentActionEvent
import com.example.novaaiagent.domain.model.AgentActionKind
import com.example.novaaiagent.domain.model.LiveMonitorState
import com.example.novaaiagent.ui.components.miniMonitorPresentation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Test_LiveMonitorBackNav {

    @Test
    fun onlyRetrievedHttpsPreviewsCanOpen() {
        val monitor = LiveMonitorState(activeUrl = "https://example.org/page")
        assertNull(com.example.novaaiagent.ui.components.verifiedPreviewUrl(monitor))
        val ready = monitor.copy(previewHtml = "<p>OK</p>")
        assertEquals(monitor.activeUrl, com.example.novaaiagent.ui.components.verifiedPreviewUrl(ready))
        assertNull(com.example.novaaiagent.ui.components.verifiedPreviewUrl(ready.copy(activeUrl = "file:///tmp/index")))
    }

    @Test
    fun extractsHttpsUrlOnly() {
        assertEquals(
            "https://github.com/farshaderis-oss/NOVA-AI-AGENT",
            AgentOrchestrator.extractHttpsUrl("بررسی کن https://github.com/farshaderis-oss/NOVA-AI-AGENT")
        )
        assertNull(AgentOrchestrator.extractHttpsUrl("http://insecure.example.com"))
        assertNull(AgentOrchestrator.extractHttpsUrl("بدون لینک"))
    }

    @Test
    fun liveMonitorDefaultsAreCollapsedAndHidden() {
        val state = LiveMonitorState()
        assertFalse(state.isVisible)
        assertFalse(state.isExpanded)
        assertEquals(AgentActionKind.THINKING, state.activeKind)
        assertTrue(state.events.isEmpty())
    }

    @Test
    fun liveMonitorEventPreservesMetadata() {
        val event = AgentActionEvent(
            id = "e1",
            kind = AgentActionKind.BROWSING,
            titleFa = "بررسی صفحه",
            titleEn = "Browsing page",
            detail = "Loading README",
            url = "https://openrouter.ai/models",
            timestampLabel = "12:00:00"
        )
        assertEquals(AgentActionKind.BROWSING, event.kind)
        assertEquals("https://openrouter.ai/models", event.url)
    }

    @Test
    fun miniMonitorRemainsAvailableWhileIdleAndAfterCompletion() {
        for (monitor in listOf(
            LiveMonitorState(),
            LiveMonitorState(isVisible = true, activeKind = AgentActionKind.COMPLETED)
        )) {
            val view = miniMonitorPresentation(monitor, previewRequested = true, keyboardVisible = false)
            assertTrue(view.showHandle)
            assertTrue(view.showPreview)
        }
    }

    @Test
    fun keyboardShrinksPreviewRatherThanHidingIt() {
        val monitor = LiveMonitorState()
        val normal = miniMonitorPresentation(monitor, previewRequested = true, keyboardVisible = false)
        val keyboard = miniMonitorPresentation(monitor, previewRequested = true, keyboardVisible = true)
        assertTrue(keyboard.showPreview)
        assertTrue(keyboard.showHandle)
        assertTrue(keyboard.previewHeightDp < normal.previewHeightDp)
    }

    @Test
    fun collapsedMonitorKeepsReopenHandleAndFullScreenHidesMiniOverlay() {
        val collapsed = miniMonitorPresentation(LiveMonitorState(), previewRequested = false, keyboardVisible = true)
        assertTrue(collapsed.showHandle)
        assertFalse(collapsed.showPreview)
        val full = miniMonitorPresentation(LiveMonitorState(isExpanded = true), previewRequested = true, keyboardVisible = false)
        assertFalse(full.showHandle)
        assertFalse(full.showPreview)
    }
}
