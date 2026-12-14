package com.example.domain

import com.example.data.local.RecurringPaymentEntity
import com.example.data.local.SmsRecordEntity
import kotlin.math.abs

object RecurringPaymentDetector {
    fun detect(records: List<SmsRecordEntity>): List<RecurringPaymentEntity> {
        val transactions = records.filter {
            it.category == "TRANSACTION" && it.direction == "DEBIT" && (it.amount ?: 0.0) > 0.0
        }
        return transactions.groupBy { (it.merchant?.takeIf(String::isNotBlank) ?: it.address).trim().lowercase() }
            .mapNotNull { (key, rows) ->
                if (key.isBlank()) return@mapNotNull null
                val ordered = rows.sortedBy { it.timestamp }
                if (ordered.size < 2) return@mapNotNull null
                val recent = ordered.takeLast(6)
                val gaps = recent.zipWithNext { a, b -> b.timestamp - a.timestamp }
                val averageGap = gaps.average().toLong()
                val cadence = when {
                    averageGap in 6L * DAY..8L * DAY -> "WEEKLY"
                    averageGap in 25L * DAY..35L * DAY -> "MONTHLY"
                    averageGap in 80L * DAY..100L * DAY -> "QUARTERLY"
                    averageGap in 350L * DAY..380L * DAY -> "YEARLY"
                    else -> return@mapNotNull null
                }
                val amounts = recent.mapNotNull { it.amount }
                if (amounts.size < 2) return@mapNotNull null
                val mean = amounts.average()
                val deviation = amounts.map { abs(it - mean) / mean }.average()
                if (deviation > 0.18) return@mapNotNull null
                val last = recent.last()
                val payee = last.merchant?.takeIf(String::isNotBlank) ?: last.address
                val confidence = (0.65f + (recent.size.coerceAtMost(5) - 2) * 0.07f - deviation.toFloat()).coerceIn(0.4f, 0.96f)
                RecurringPaymentEntity(
                    id = "recurring:$key",
                    payee = payee,
                    normalizedPayee = key,
                    typicalAmount = mean,
                    cadence = cadence,
                    occurrenceCount = recent.size,
                    lastPaidAt = last.timestamp,
                    nextExpectedAt = last.timestamp + averageGap,
                    confidence = confidence
                )
            }
    }
    private const val DAY = 86_400_000L
}
