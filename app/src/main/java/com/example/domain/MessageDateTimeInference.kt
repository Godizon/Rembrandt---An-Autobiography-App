package com.example.domain

import java.util.Calendar
import java.util.Locale

data class InferredMessageMoment(
    val timestampMillis: Long,
    val dateWasFound: Boolean,
    val timeWasFound: Boolean,
    val matchedPhrase: String
)

object MessageDateTimeInference {
    private val timeRegex = Regex("""\b(\d{1,2})(?::(\d{2}))?\s*(a\.?m\.?|p\.?m\.?)\b""", RegexOption.IGNORE_CASE)
    private val numericDateRegex = Regex("""\b(\d{1,2})[/-](\d{1,2})(?:[/-](\d{2,4}))?\b""")

    fun infer(message: String, nowMillis: Long = System.currentTimeMillis()): InferredMessageMoment? {
        val text = message.lowercase(Locale.ROOT)
        val base = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val date = (base.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        var dateFound = false
        var timeFound = false
        var matched = ""

        when {
            Regex("\\btomorrow\\b").containsMatchIn(text) -> { date.add(Calendar.DAY_OF_YEAR, 1); dateFound = true; matched = "tomorrow" }
            Regex("\\bday after tomorrow\\b").containsMatchIn(text) -> { date.add(Calendar.DAY_OF_YEAR, 2); dateFound = true; matched = "day after tomorrow" }
            Regex("\\btoday\\b").containsMatchIn(text) -> { dateFound = true; matched = "today" }
            Regex("\\btonight\\b").containsMatchIn(text) -> { dateFound = true; date.set(Calendar.HOUR_OF_DAY, 20); timeFound = true; matched = "tonight" }
            Regex("\\bthis evening\\b|\\bevening\\b").containsMatchIn(text) -> { dateFound = true; date.set(Calendar.HOUR_OF_DAY, 18); timeFound = true; matched = "this evening" }
            Regex("\\bthis afternoon\\b|\\bafternoon\\b").containsMatchIn(text) -> { dateFound = true; date.set(Calendar.HOUR_OF_DAY, 14); timeFound = true; matched = "this afternoon" }
            Regex("\\bthis morning\\b|\\bmorning\\b").containsMatchIn(text) -> { dateFound = true; date.set(Calendar.HOUR_OF_DAY, 9); timeFound = true; matched = "this morning" }
        }

        val weekdays = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
        weekdays.firstOrNull { Regex("\\b(?:next\\s+)?$it\\b").containsMatchIn(text) }?.let { dayName ->
            val target = weekdays.indexOf(dayName) + 2
            val current = date.get(Calendar.DAY_OF_WEEK)
            val delta = (target - current + 7) % 7
            date.add(Calendar.DAY_OF_YEAR, if (delta == 0 || text.contains("next $dayName")) delta + if (delta == 0) 7 else 0 else delta)
            dateFound = true
            matched = if (text.contains("next $dayName")) "next $dayName" else dayName
        }

        numericDateRegex.find(text)?.let { match ->
            val day = match.groupValues[1].toIntOrNull()
            val month = match.groupValues[2].toIntOrNull()
            val yearRaw = match.groupValues[3]
            if (day != null && month != null && day in 1..31 && month in 1..12) {
                val year = yearRaw.toIntOrNull()?.let { if (it < 100) 2000 + it else it } ?: date.get(Calendar.YEAR)
                date.set(year, month - 1, day)
                if (yearRaw.isBlank() && date.timeInMillis < nowMillis) date.add(Calendar.YEAR, 1)
                dateFound = true
                matched = match.value
            }
        }

        timeRegex.find(text)?.let { match ->
            var hour = match.groupValues[1].toIntOrNull() ?: return@let
            val minute = match.groupValues[2].toIntOrNull() ?: 0
            val meridiem = match.groupValues[3].replace(".", "").lowercase(Locale.ROOT)
            if (hour in 1..12 && minute in 0..59) {
                if (meridiem == "pm" && hour != 12) hour += 12
                if (meridiem == "am" && hour == 12) hour = 0
                date.set(Calendar.HOUR_OF_DAY, hour)
                date.set(Calendar.MINUTE, minute)
                timeFound = true
                matched = listOf(matched, match.value).filter { it.isNotBlank() }.joinToString(" · ")
            }
        }

        if (!dateFound && !timeFound) return null
        if (!dateFound && timeFound && date.timeInMillis <= nowMillis) date.add(Calendar.DAY_OF_YEAR, 1)
        if (date.timeInMillis <= nowMillis && dateFound && !timeFound) date.add(Calendar.DAY_OF_YEAR, 1)
        return InferredMessageMoment(date.timeInMillis, dateFound, timeFound, matched)
    }
}
