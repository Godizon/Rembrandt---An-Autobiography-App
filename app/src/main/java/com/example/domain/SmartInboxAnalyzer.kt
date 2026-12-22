package com.example.domain

import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.MessageInsightEntity
import com.example.data.local.SmartInboxCategory
import java.util.Calendar
import java.util.Locale

/**
 * Fast, deterministic first-pass triage for notification-derived messages.
 * It deliberately creates suggestions, not autonomous sends or calendar events.
 */
object SmartInboxAnalyzer {
    private val commitmentPattern = Regex(
        """\b(?:i(?:'|’)ll|i will|we(?:'|’)ll|we will|will)\s+(?:send|share|email|call|contact|check|confirm|finish|complete|prepare|submit|get back|update|forward)\b[^.!?]{0,100}""",
        RegexOption.IGNORE_CASE
    )
    private val requestPattern = Regex(
        """\b(?:can you|could you|please|kindly|need you to|please send|please share|let me know|confirm|review|submit|complete)\b""",
        RegexOption.IGNORE_CASE
    )
    private val importantLaterPattern = Regex(
        """\b(?:for your reference|keep in mind|when you get a chance|no rush|next week|upcoming|for later|important to remember)\b""",
        RegexOption.IGNORE_CASE
    )
    private val urgentPattern = Regex(
        """\b(?:urgent|asap|today|tonight|deadline|due|by tomorrow|immediately)\b""",
        RegexOption.IGNORE_CASE
    )

    fun analyze(message: CapturedNotificationEntity): MessageInsightEntity {
        val text = message.contentText.replace(Regex("\\s+"), " ").trim()
        val commitment = commitmentPattern.find(text)?.value?.trim()
        val dueAt = parseDueDate(text, message.timestamp)
        val isRequest = requestPattern.containsMatchIn(text)
        val isQuestion = text.contains("?") || Regex(
            """\b(?:what|when|where|why|how|which|who)\b""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(text)
        val category = when {
            commitment != null -> SmartInboxCategory.WAITING_FOR_SOMEONE
            isRequest -> SmartInboxCategory.ACTION_REQUIRED
            isQuestion -> SmartInboxCategory.NEEDS_REPLY
            urgentPattern.containsMatchIn(text) -> SmartInboxCategory.ACTION_REQUIRED
            importantLaterPattern.containsMatchIn(text) -> SmartInboxCategory.IMPORTANT_LATER
            else -> SmartInboxCategory.INFORMATIONAL
        }
        val senderKey = message.senderOrTitle.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), " ").trim()
        val conversationKey = "${message.packageName.lowercase(Locale.ROOT)}:${senderKey.ifBlank { "unknown" }}"
        val confidence = when {
            commitment != null -> 0.82f
            isRequest -> 0.78f
            isQuestion -> 0.68f
            urgentPattern.containsMatchIn(text) -> 0.72f
            importantLaterPattern.containsMatchIn(text) -> 0.62f
            else -> 0.55f
        }
        return MessageInsightEntity(
            sourceNotificationId = message.id,
            conversationKey = conversationKey,
            sender = message.senderOrTitle,
            appLabel = message.appLabel,
            category = category.name,
            summary = text.take(220),
            commitmentText = commitment,
            dueAt = dueAt,
            confidence = confidence,
            sourceTimestamp = message.timestamp
        )
    }

    private fun parseDueDate(text: String, referenceTime: Long): Long? {
        val hasTomorrow = Regex("""\btomorrow\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)
        val hasToday = Regex("""\btoday|tonight\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)
        if (!hasToday && !hasTomorrow) return null
        val time = Regex("""\b(\d{1,2})(?::(\d{2}))?\s*(am|pm)\b""", RegexOption.IGNORE_CASE).find(text)
        var hour = 0
        var minute = 0
        if (time != null) {
            hour = time.groupValues[1].toIntOrNull() ?: return null
            minute = time.groupValues[2].ifBlank { "0" }.toIntOrNull() ?: return null
            if (hour !in 1..12 || minute !in 0..59) return null
            if (time.groupValues[3].equals("pm", true) && hour != 12) hour += 12
            if (time.groupValues[3].equals("am", true) && hour == 12) hour = 0
        }
        return Calendar.getInstance().apply {
            timeInMillis = referenceTime
            if (hasTomorrow) add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
