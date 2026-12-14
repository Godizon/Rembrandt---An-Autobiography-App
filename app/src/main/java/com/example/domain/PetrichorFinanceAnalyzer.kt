package com.example.domain

import com.example.data.local.RecurringPaymentEntity
import com.example.data.local.SmsRecordEntity
import java.util.Locale
import kotlin.math.abs

/**
 * Conservative recurring-payment inference from transaction SMS.
 * It only proposes candidates; it never marks them confirmed automatically.
 */
object PetrichorFinanceAnalyzer {
    fun detectRecurringPayments(records: List<SmsRecordEntity>): List<RecurringPaymentEntity> {
        val debits = records.filter {
            it.category == "TRANSACTION" &&
                it.direction == "DEBIT" &&
                it.amount != null && it.amount > 0.0 &&
                !it.merchant.isNullOrBlank()
        }
        return debits.groupBy { normalize(it.merchant.orEmpty()) }
            .mapNotNull { (key, rows) ->
                val ordered = rows.sortedBy { it.timestamp }
                if (key.isBlank() || ordered.size < 3) return@mapNotNull null
                val amounts = ordered.mapNotNull { it.amount }
                val median = amounts.sorted()[amounts.size / 2]
                val consistentAmounts = amounts.count { abs(it - median) <= maxOf(5.0, median * 0.12) }
                if (consistentAmounts < 3) return@mapNotNull null
                val gaps = ordered.zipWithNext { a, b -> (b.timestamp - a.timestamp) / 86_400_000.0 }
                    .filter { it in 5.0..100.0 }
                if (gaps.size < 2) return@mapNotNull null
                val avg = gaps.average()
                val cadence = when {
                    avg in 6.0..9.0 -> "WEEKLY"
                    avg in 12.0..17.0 -> "FORTNIGHTLY"
                    avg in 25.0..35.0 -> "MONTHLY"
                    avg in 80.0..100.0 -> "QUARTERLY"
                    else -> return@mapNotNull null
                }
                val last = ordered.last()
                val confidence = (0.45f + (consistentAmounts / ordered.size.toFloat()) * 0.25f +
                    (if (gaps.size >= 3) 0.15f else 0.05f)).coerceAtMost(0.9f)
                RecurringPaymentEntity(
                    id = "recurring:$key",
                    payee = last.merchant.orEmpty(),
                    normalizedPayee = key,
                    typicalAmount = median,
                    cadence = cadence,
                    occurrenceCount = ordered.size,
                    lastPaidAt = last.timestamp,
                    nextExpectedAt = last.timestamp + (avg * 86_400_000.0).toLong(),
                    confidence = confidence,
                    isConfirmed = false
                )
            }
    }

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9 ]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
}
