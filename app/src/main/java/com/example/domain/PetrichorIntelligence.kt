package com.example.domain

import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.ExpenseSplitEntity
import com.example.data.local.SmsRecordEntity
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

object PetrichorIntelligence {
    data class EventCandidate(val title: String, val details: String, val startAt: Long?, val confidence: Float)

    fun eventCandidate(signal: CapturedNotificationEntity): EventCandidate? {
        val text = signal.contentText.trim()
        if (text.isBlank()) return null
        val lower = text.lowercase(Locale.ROOT)
        val meetingCue = listOf("meeting", "meet", "appointment", "interview", "deadline", "due", "submit", "submission", "call").any(lower::contains)
        if (!meetingCue) return null
        val calendar = Calendar.getInstance()
        val date = when {
            "day after tomorrow" in lower -> calendar.apply { add(Calendar.DAY_OF_YEAR, 2) }
            "tomorrow" in lower -> calendar.apply { add(Calendar.DAY_OF_YEAR, 1) }
            "today" in lower -> calendar
            else -> {
                val weekdays = listOf("sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday")
                val target = weekdays.indexOfFirst { Regex("\\b$it\\b").containsMatchIn(lower) }
                if (target < 0) null else calendar.apply {
                    val delta = (target - get(Calendar.DAY_OF_WEEK) + 7) % 7
                    add(Calendar.DAY_OF_YEAR, if (delta == 0) 7 else delta)
                }
            }
        }
        val time = Regex("\\b(1[0-2]|0?[1-9])(?::([0-5]\\d))?\\s*(am|pm)\\b").find(lower)
        if (date != null && time != null) {
            val hour12 = time.groupValues[1].toInt()
            val minute = time.groupValues[2].ifBlank { "0" }.toInt()
            val pm = time.groupValues[3] == "pm"
            date.set(Calendar.HOUR_OF_DAY, (hour12 % 12) + if (pm) 12 else 0)
            date.set(Calendar.MINUTE, minute)
            date.set(Calendar.SECOND, 0)
            date.set(Calendar.MILLISECOND, 0)
        } else if (date != null) {
            date.set(Calendar.HOUR_OF_DAY, 9); date.set(Calendar.MINUTE, 0)
            date.set(Calendar.SECOND, 0); date.set(Calendar.MILLISECOND, 0)
        }
        val start = date?.timeInMillis
        val confidence = when {
            start != null && time != null -> 0.92f
            start != null -> 0.72f
            else -> 0.48f
        }
        val title = when {
            "deadline" in lower || "due" in lower || "submit" in lower -> "Deadline / submission"
            "interview" in lower -> "Interview"
            "appointment" in lower -> "Appointment"
            "call" in lower -> "Call"
            else -> "Meeting"
        }
        return EventCandidate(title, text, start, confidence)
    }

    data class RecurringCandidate(
        val payee: String,
        val normalizedPayee: String,
        val amount: Double,
        val cadence: String,
        val count: Int,
        val lastPaidAt: Long,
        val nextExpectedAt: Long,
        val confidence: Float
    )

    fun recurringCandidates(records: List<SmsRecordEntity>): List<RecurringCandidate> {
        val eligible = records.filter {
            it.category == "TRANSACTION" && it.direction == "DEBIT" &&
                it.amount != null && it.amount > 0.0 && !it.merchant.isNullOrBlank()
        }
        return eligible.groupBy { normalize(it.merchant.orEmpty()) }
            .mapNotNull { (key, rows) ->
                val ordered = rows.sortedBy { it.timestamp }
                if (ordered.size < 3 || key.isBlank()) return@mapNotNull null
                val tail = ordered.takeLast(6)
                val gaps = tail.zipWithNext { a, b -> b.timestamp - a.timestamp }
                val avgGap = gaps.average()
                val cadence = when {
                    avgGap in 6.0 * DAY..8.0 * DAY -> "WEEKLY"
                    avgGap in 25.0 * DAY..35.0 * DAY -> "MONTHLY"
                    avgGap in 80.0 * DAY..100.0 * DAY -> "QUARTERLY"
                    avgGap in 350.0 * DAY..380.0 * DAY -> "YEARLY"
                    else -> return@mapNotNull null
                }
                val amounts = tail.mapNotNull { it.amount }
                val median = amounts.sorted()[amounts.size / 2]
                if (amounts.any { abs(it - median) / median.coerceAtLeast(1.0) > 0.20 }) return@mapNotNull null
                val regularity = 1f - ((gaps.map { abs(it - avgGap) }.average() / avgGap).toFloat().coerceIn(0f, 1f))
                val confidence = (0.62f + 0.3f * regularity + 0.02f * (tail.size - 3)).coerceAtMost(0.94f)
                val last = tail.last().timestamp
                RecurringCandidate(
                    payee = tail.last().merchant.orEmpty(),
                    normalizedPayee = key,
                    amount = median,
                    cadence = cadence,
                    count = tail.size,
                    lastPaidAt = last,
                    nextExpectedAt = last + avgGap.toLong(),
                    confidence = confidence
                )
            }
    }

    private fun normalize(value: String) = value.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    private const val DAY = 86_400_000.0
}
