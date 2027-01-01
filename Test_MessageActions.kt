package com.example.novaaiagent

import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.domain.model.ChatMessage
import com.example.novaaiagent.domain.model.MessageFeedback
import com.example.novaaiagent.domain.model.MessageReportReason
import com.example.novaaiagent.domain.model.ReplyQuote
import com.example.novaaiagent.feature.chat.MessageActionLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Test_MessageActions {
    @Test fun selectedTextCopiesOnlyTheChosenPartIncludingRtlAndWhitespace() {
        val text = "سلام دنیا\nNOVA"
        assertEquals("دنیا", MessageActionLogic.selectedText(text, 5, 9))
        assertEquals("دنیا", MessageActionLogic.selectedText(text, 9, 5))
        assertEquals(" دنیا\n", MessageActionLogic.selectedText(text, 4, 10))
        assertEquals("NOVA", MessageActionLogic.selectedText(text, 10, 14))
    }

    @Test fun selectedTextDoesNotCopyAllWhenSelectionIsEmptyOrInvalid() {
        assertNull(MessageActionLogic.selectedText("سلام", 2, 2))
        assertNull(MessageActionLogic.selectedText("سلام", -1, 2))
        assertNull(MessageActionLogic.selectedText("سلام", 0, 5))
        assertNull(MessageActionLogic.selectedText("", 0, 0))
    }

    @Test fun feedbackTogglesAndClearsCleanly() {
        assertEquals("UP", MessageActionLogic.toggleFeedback(null, "UP"))
        assertNull(MessageActionLogic.toggleFeedback("UP", "UP"))
        assertEquals("DOWN", MessageActionLogic.toggleFeedback("UP", "DOWN"))
        assertNull(MessageActionLogic.toggleFeedback("DOWN", "DOWN"))
        assertEquals("UP", MessageActionLogic.toggleFeedback("DOWN", "UP"))
    }
    @Test(expected = IllegalArgumentException::class)
    fun feedbackRejectsUnknownValue() {
        MessageActionLogic.toggleFeedback(null, "INVALID")
    }
    @Test fun replyPreviewCollapsesWhitespaceAndTruncates() {
        assertEquals("سلام دنیا", MessageActionLogic.buildReplyPreview("  سلام\n\n  دنیا  "))
        val preview = MessageActionLogic.buildReplyPreview("a".repeat(200), maxChars = 40)
        assertTrue(preview.length <= 40)
        assertTrue(preview.endsWith("…"))
    }
    @Test fun promptWithReplyIncludesQuoteContext() {
        val quote = ReplyQuote("a-1", "نتیجه بررسی آماده است", "نتیجه بررسی آماده است", false)
        val formatted = MessageActionLogic.formatPromptWithReply("بیشتر توضیح بده", quote)
        assertTrue(formatted.contains("assistant"))
        assertTrue(formatted.contains("نتیجه بررسی آماده است"))
        assertTrue(formatted.endsWith("بیشتر توضیح بده"))
        assertEquals("فقط یک پیام", MessageActionLogic.formatPromptWithReply("فقط یک پیام", null))
    }
    @Test fun reportValidationAndSanitizationWork() {
        assertTrue(MessageActionLogic.isValidReport("inaccurate", ""))
        assertFalse(MessageActionLogic.isValidReport("", "note"))
        assertFalse(MessageActionLogic.isValidReport("other", "   "))
        assertTrue(MessageActionLogic.isValidReport("other", "مشکل ترجمه"))
        val oversized = "x".repeat(MessageActionLogic.MAX_REPORT_NOTE_LENGTH + 120)
        assertEquals(MessageActionLogic.MAX_REPORT_NOTE_LENGTH, MessageActionLogic.sanitizeReportNote(oversized).length)
    }
    @Test fun ttsCleanupStripsMarkdownFencesAndCapsLength() {
        val cleaned = MessageActionLogic.prepareTtsText("## عنوان\n**سلام** `code`\n```kt\nval x = 1\n```\nدنیا")
        assertFalse(cleaned.contains("```"))
        assertFalse(cleaned.contains("**"))
        assertTrue(cleaned.contains("عنوان"))
        assertTrue(cleaned.contains("سلام"))
        assertTrue(cleaned.contains("دنیا"))
        assertTrue(MessageActionLogic.prepareTtsText("a".repeat(2000), maxChars = 120).length <= 120)
    }
    @Test fun stateHolderSupportsFeedbackAndReplyLifecycleWithoutDatabase() {
        val holder = NovaStateHolder()
        val sample = holder.messages.value.first()
        holder.startReplyToMessage(sample)
        assertEquals(sample.id, holder.replyTarget.value?.messageId)
        holder.clearReplyTarget()
        assertNull(holder.replyTarget.value)
        holder.startReplyToMessage(sample)
        holder.selectConversation("new-test-conversation")
        assertNull(holder.replyTarget.value)
        holder.setMessageFeedback(sample.id, MessageFeedback.UP)
        assertEquals("UP", holder.messages.value.firstOrNull { it.id == sample.id }?.feedback)
        holder.setMessageFeedback(sample.id, MessageFeedback.UP)
        assertNull(holder.messages.value.firstOrNull { it.id == sample.id }?.feedback)
        holder.setMessageFeedback(sample.id, MessageFeedback.DOWN)
        assertEquals("DOWN", holder.messages.value.firstOrNull { it.id == sample.id }?.feedback)
        assertEquals(4, MessageReportReason.entries.size)
    }
}
