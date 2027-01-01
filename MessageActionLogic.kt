package com.example.novaaiagent.feature.chat

import com.example.novaaiagent.domain.model.ReplyQuote

/** Pure Kotlin logic for chat message long-press actions. */
object MessageActionLogic {
    const val FEEDBACK_UP = "UP"
    const val FEEDBACK_DOWN = "DOWN"
    const val MAX_REPORT_NOTE_LENGTH = 500

    fun toggleFeedback(current: String?, tapped: String): String? {
        val normalized = tapped.uppercase()
        require(normalized == FEEDBACK_UP || normalized == FEEDBACK_DOWN) {
            "Unsupported feedback value: $tapped"
        }
        return if (current?.uppercase() == normalized) null else normalized
    }

    fun buildReplyPreview(text: String, maxChars: Int = 110): String {
        val limit = maxChars.coerceAtLeast(10)
        val collapsed = text.replace(Regex("\\s+"), " ").trim()
        return if (collapsed.length <= limit) collapsed else collapsed.take(limit - 1).trimEnd() + "…"
    }

    fun formatPromptWithReply(userPrompt: String, reply: ReplyQuote?): String {
        val cleanPrompt = userPrompt.trim()
        if (reply == null) return cleanPrompt
        val quote = buildReplyPreview(reply.fullText, maxChars = 280)
        if (quote.isEmpty()) return cleanPrompt
        val author = if (reply.isUser) "user" else "assistant"
        return "[Replying to previous $author message: \"$quote\"]\n\n$cleanPrompt"
    }

    /** Copy exactly the chosen range; reversed RTL ranges are valid, invalid or empty ones are not. */
    fun selectedText(text: String, start: Int, end: Int): String? {
        if (start !in 0..text.length || end !in 0..text.length || start == end) return null
        return text.substring(minOf(start, end), maxOf(start, end))
    }

    fun sanitizeReportNote(note: String): String =
        note.replace("\r\n", "\n").trim().take(MAX_REPORT_NOTE_LENGTH)

    fun isValidReport(reasonId: String, note: String): Boolean {
        val cleanReason = reasonId.trim()
        if (cleanReason.isEmpty()) return false
        return if (cleanReason == "other") sanitizeReportNote(note).isNotEmpty() else true
    }

    fun prepareTtsText(rawText: String, maxChars: Int = 1200): String {
        val cleaned = rawText
            .replace(Regex("```[\\s\\S]*?```"), " ")
            .replace(Regex("[#*_`>|]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (cleaned.length <= maxChars) cleaned else cleaned.take(maxChars).trimEnd()
    }
}
