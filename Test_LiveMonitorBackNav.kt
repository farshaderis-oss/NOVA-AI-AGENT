package com.example.novaaiagent

import com.example.novaaiagent.agent.AgentOrchestrator
import com.example.novaaiagent.domain.model.AgentActionEvent
import com.example.novaaiagent.domain.model.AgentActionKind
import com.example.novaaiagent.domain.model.LiveMonitorState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Test_LiveMonitorBackNav {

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
    fun visualPreviewRequiresActualContent() {
        assertFalse(LiveMonitorState(previewHtml = " ", previewImage = byteArrayOf()).hasVisualPreview)
        assertTrue(LiveMonitorState(previewHtml = "<p>report</p>").hasVisualPreview)
        assertTrue(LiveMonitorState(previewImage = byteArrayOf(1)).hasVisualPreview)
    }

    @Test
    fun compactOperationFeedUsesOnlyRecordedEventsNewestFirst() {
        val events = (1..5).map { number ->
            AgentActionEvent(
                id = "event-$number",
                kind = AgentActionKind.TOOL_CALL,
                titleFa = "عملیات $number",
                titleEn = "Operation $number"
            )
        }
        val state = LiveMonitorState(events = events)
        assertEquals(listOf("event-5", "event-4", "event-3"), state.recentOperations(3).map { it.id })
        assertEquals(events.size, state.events.size)
        assertTrue(state.recentOperations(0).isEmpty())
        assertTrue(LiveMonitorState().recentOperations(3).isEmpty())
    }

    @Test
    fun completedWebsiteCardsHaveDistinctPersistentMessageIds() {
        val summary = com.example.novaaiagent.agent.AgentEvent.RunReport("run-1", "chat-1", "summary", null, null, null)
        val first = summary.copy(url = "https://example.com", html = "<p>site</p>", siteStep = 1)
        val second = first.copy(url = "https://example.org", siteStep = 2)
        assertEquals("agent-report-run-1", summary.messageId)
        assertEquals("agent-report-run-1-site-1", first.messageId)
        assertEquals("agent-report-run-1-site-2", second.messageId)
    }
}
