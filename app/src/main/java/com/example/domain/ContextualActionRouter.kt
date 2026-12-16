package com.example.domain

import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.GmailMessageEntity
import java.util.Locale

enum class ContextualActionKind {
    DRAFT_REPLY,
    TRACK_COMMITMENT,
    REVIEW_FOLLOW_UP
}

data class ContextualActionSuggestion(
    val kind: ContextualActionKind,
    val label: String,
    val explanation: String,
    val prompt: String
)

/** Turns captured conversation text into reviewable suggestions; never performs an action. */
object ContextualActionRouter {
    private val replyCue = Regex(
        """\b(?:could you|can you|would you|please|let me know|are you free|what do you think|do you have)\b""",
        RegexOption.IGNORE_CASE
    )
    private val commitmentCue = Regex(
        """\b(?:i'll|i will|we'll|we will|will send|will share|will call|will get back|follow up|i can send|i can share)\b""",
        RegexOption.IGNORE_CASE
    )
    private val timeCue = Regex(
        """\b(?:today|tomorrow|tonight|this evening|this morning|by monday|by tuesday|by wednesday|by thursday|by friday|by saturday|by sunday|deadline|due on|at \d{1,2}(?::\d{2})?\s*(?:am|pm))\b""",
        RegexOption.IGNORE_CASE
    )
    private val requestedActionCue = Regex(
        """\b(?:please review|please approve|review requested|approval required|action required|response requested|confirm your)\b""",
        RegexOption.IGNORE_CASE
    )

    fun suggest(notification: CapturedNotificationEntity): ContextualActionSuggestion? =
        suggest(notification.senderOrTitle, notification.contentText)

    fun suggest(email: GmailMessageEntity): ContextualActionSuggestion? {
        if (email.genre != "WORK_ACTION" && email.priorityLabel != "Actionable") return null
        val text = listOf(email.subject, email.bodyText, email.snippet)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(". ")
        return suggest(email.senderName.ifBlank { email.senderEmail }, text)
    }

    private fun suggest(senderText: String, rawText: String): ContextualActionSuggestion? {
        val text = rawText.trim()
        if (text.length < 8) return null
        val sender = senderText.trim().ifBlank { "this conversation" }
        val normalized = text.lowercase(Locale.ROOT)

        return when {
            commitmentCue.containsMatchIn(text) -> ContextualActionSuggestion(
                kind = ContextualActionKind.TRACK_COMMITMENT,
                label = "Track commitment",
                explanation = "This message may contain a promise or a follow-up.",
                prompt = "Review this possible commitment from $sender: \"$text\". Identify what was promised, by whom, and any stated deadline. Do not create a reminder or save anything yet."
            )
            timeCue.containsMatchIn(text) && listOf("meet", "meeting", "call", "appointment", "submit", "deadline", "due").any(normalized::contains) -> ContextualActionSuggestion(
                kind = ContextualActionKind.REVIEW_FOLLOW_UP,
                label = "Review follow-up",
                explanation = "This message mentions a time-sensitive event or task.",
                prompt = "Review this possible time-sensitive follow-up from $sender: \"$text\". Extract the task and any explicit date/time, and ask me before creating an event or reminder."
            )
            replyCue.containsMatchIn(text) && (text.endsWith("?") || normalized.contains("please review") || normalized.contains("please approve")) -> ContextualActionSuggestion(
                kind = ContextualActionKind.DRAFT_REPLY,
                label = "Draft a reply",
                explanation = "This message appears to ask you for a response.",
                prompt = "Help me draft a reply to $sender based on this message: \"$text\". Show me a draft only; do not send it."
            )
            requestedActionCue.containsMatchIn(text) -> ContextualActionSuggestion(
                kind = ContextualActionKind.REVIEW_FOLLOW_UP,
                label = "Review requested action",
                explanation = "This email appears to request a review, approval or confirmation.",
                prompt = "Review this requested action from $sender: \"$text\". Summarise exactly what is requested and any deadline. Ask me before taking action."
            )
            else -> null
        }
    }
}
