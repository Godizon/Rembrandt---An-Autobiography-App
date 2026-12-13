package com.example.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class ProactiveMessageCandidate(
    val eventTitle: String,
    val messageText: String,
    val reminderAtMillis: Long?,
    val reason: String
)

object ProactiveMessageDetector {
    private val cues = Regex(
        """\b(meet|meeting|appointment|call|interview|deadline|due|submit|submission|remind|tomorrow|today|tonight|on \w+day|at \d{1,2}(?::\d{2})?\s*(?:am|pm)?)\b""",
        RegexOption.IGNORE_CASE
    )

    fun detect(text: String, now: Long = System.currentTimeMillis()): ProactiveMessageCandidate? {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.length < 8 || !cues.containsMatchIn(clean)) return null
        val hasEvent = Regex(
            """\b(meet|meeting|appointment|interview|deadline|due|submit|submission|call|schedule|remind)\b""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(clean)
        if (!hasEvent) return null
        val reminderAt = parseExplicitTime(clean, now)
        val title = clean.take(140).let { if (it.length == 140) "$it…" else it }
        val reason = when {
            Regex("""\b(deadline|due|submit|submission)\b""", RegexOption.IGNORE_CASE).containsMatchIn(clean) -> "Possible deadline"
            else -> "Possible meeting or appointment"
        }
        return ProactiveMessageCandidate(title, clean, reminderAt, reason)
    }

    private fun parseExplicitTime(text: String, now: Long): Long? {
        val timeMatch = Regex("""\b(\d{1,2})(?::(\d{2}))?\s*(am|pm)\b""", RegexOption.IGNORE_CASE).find(text)
            ?: return null
        var hour = timeMatch.groupValues[1].toIntOrNull() ?: return null
        val minute = timeMatch.groupValues[2].ifBlank { "0" }.toIntOrNull() ?: return null
        if (hour !in 1..12 || minute !in 0..59) return null
        val meridiem = timeMatch.groupValues[3].lowercase(Locale.ROOT)
        if (meridiem == "pm" && hour != 12) hour += 12
        if (meridiem == "am" && hour == 12) hour = 0
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        when {
            Regex("""\btomorrow\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> cal.add(Calendar.DAY_OF_YEAR, 1)
            Regex("""\btoday\b|\btonight\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> Unit
            else -> return null
        }
        cal.set(Calendar.HOUR_OF_DAY, hour)
        cal.set(Calendar.MINUTE, minute)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis.takeIf { it > now + 60_000L }
    }
}
