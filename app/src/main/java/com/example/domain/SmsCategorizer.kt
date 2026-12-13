package com.example.domain

import com.example.data.local.SmsCategory
import com.example.data.local.SmsRecordEntity
import com.example.data.local.TransactionDirection
import com.example.data.local.currentDayKey
import java.util.Locale

object SmsCategorizer {

    private val otpRegex = Regex(
        """\b(?:otp|one[- ]time password|verification code|security code|auth code|passcode|login code|pin is)\b""",
        RegexOption.IGNORE_CASE
    )

    private val promoKeywordRegex = Regex(
        """\b(?:%\s*off|flat\s+\d+%?|upto\s+\d+%|discount|coupon|promo\s*code|use\s*code|voucher|cashback|sale|shop\s*now|limited\s*(?:period|time)|exclusive\s*offer|pre-?approved|apply\s*now|claim\s*(?:now|your)|unsubscribe|opt\s*out|deal\s*of|mega\s*sale|rewards?\s*points?\s*expir)\b""",
        RegexOption.IGNORE_CASE
    )

    private val deliveryRegex = Regex(
        """\b(?:out for delivery|dispatched|shipped|arriving today|order\s*(?:confirmed|delivered)|tracking\s*(?:id|no)|awb|waybill|courier|package\s*will\s*arrive|picked up by)\b""",
        RegexOption.IGNORE_CASE
    )

    private val debitRegex = Regex(
        """\b(?:debited|spent|paid|withdrawn|charged|purchase(?:d)?|sent|deducted|txn\s*of|payment\s*of|auto[- ]?debit|emi\s*paid)\b""",
        RegexOption.IGNORE_CASE
    )

    private val creditRegex = Regex(
        """\b(?:credited|received|deposited|refund(?:ed)?|cashback\s*credited|reversed|salary\s*credited)\b""",
        RegexOption.IGNORE_CASE
    )

    private val bankingSignalRegex = Regex(
        """\b(?:a/c|acct|account|upi|imps|neft|rtgs|atm|card|vpa|avl\s*bal|avbl\s*bal|available\s*balance|utr|ref\s*no)\b""",
        RegexOption.IGNORE_CASE
    )

    private val amountRegex = Regex(
        """(?:₹|rs\.?|inr)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    private val trailingAmountRegex = Regex(
        """([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(?:inr|rs\.?|₹)""",
        RegexOption.IGNORE_CASE
    )

    private val accountMaskRegex = Regex(
        """(?:a/c|acct|account|card)\s*(?:no\.?|ending|xx+|\*+)?\s*([xX*]*\d{3,4})|(?:xx|\*\*)(\d{3,4})\b""",
        RegexOption.IGNORE_CASE
    )

    private val merchantRegex = Regex(
        """(?:at|to|towards|for|info[:\s]+|vpa\s+|merchant\s+)\s*([A-Za-z0-9@._&' -]{2,36})(?=\s+(?:on|via|using|ref|utr|avl|avbl|bal|date|not|\(|$)|[.,]|$)""",
        RegexOption.IGNORE_CASE
    )

    private val percentOfferRegex = Regex(
        """((?:flat|up\s*to|upto)?\s*\d{1,2}%\s*off|₹\s*\d[\d,]*\s*off|rs\.?\s*\d[\d,]*\s*off|\d+%\s*cashback)""",
        RegexOption.IGNORE_CASE
    )

    fun classify(
        address: String,
        body: String,
        timestamp: Long
    ): SmsRecordEntity {
        val cleanAddress = address.trim().ifBlank { "Unknown" }
        val cleanBody = body.trim()
        val id = "${cleanAddress}_${timestamp}_${cleanBody.hashCode()}"
        val dayKey = currentDayKey(timestamp)

        // 1. OTP classification first (avoid treating OTP alerts with amounts as transactions)
        val hasOtp = otpRegex.containsMatchIn(cleanBody)
        val hasDebit = debitRegex.containsMatchIn(cleanBody)
        val hasCredit = creditRegex.containsMatchIn(cleanBody)
        val hasBankingSignal = bankingSignalRegex.containsMatchIn(cleanBody)
        val amount = extractAmount(cleanBody)

        if (hasOtp && !hasDebit && !hasCredit) {
            return SmsRecordEntity(
                id = id,
                address = cleanAddress,
                body = cleanBody,
                category = SmsCategory.OTP.name,
                merchant = cleanSenderLabel(cleanAddress),
                timestamp = timestamp,
                dayKey = dayKey
            )
        }

        // 2. Financial Transaction classification
        val isTransaction = (hasDebit || hasCredit) && (amount != null || hasBankingSignal)
        if (isTransaction && !(promoKeywordRegex.containsMatchIn(cleanBody) && !hasBankingSignal)) {
            val direction = when {
                hasDebit && !hasCredit -> TransactionDirection.DEBIT
                hasCredit && !hasDebit -> TransactionDirection.CREDIT
                hasDebit -> TransactionDirection.DEBIT
                else -> TransactionDirection.UNKNOWN
            }
            val paymentMode = detectPaymentMode(cleanBody)
            val accountMask = extractAccountMask(cleanBody)
            val merchant = extractMerchant(cleanBody, cleanAddress)
            return SmsRecordEntity(
                id = id,
                address = cleanAddress,
                body = cleanBody,
                category = SmsCategory.TRANSACTION.name,
                direction = direction.name,
                amount = amount,
                merchant = merchant,
                paymentMode = paymentMode,
                accountMask = accountMask,
                timestamp = timestamp,
                dayKey = dayKey
            )
        }

        // 3. Promotion classification
        val isPromoAddress = cleanAddress.endsWith("-P", ignoreCase = true)
        if (promoKeywordRegex.containsMatchIn(cleanBody) || (isPromoAddress && !deliveryRegex.containsMatchIn(cleanBody))) {
            val promoTag = extractPromoTag(cleanBody)
            return SmsRecordEntity(
                id = id,
                address = cleanAddress,
                body = cleanBody,
                category = SmsCategory.PROMOTION.name,
                merchant = cleanSenderLabel(cleanAddress),
                promoTag = promoTag,
                amount = amount,
                timestamp = timestamp,
                dayKey = dayKey
            )
        }

        // 4. Delivery / Order alert
        if (deliveryRegex.containsMatchIn(cleanBody)) {
            return SmsRecordEntity(
                id = id,
                address = cleanAddress,
                body = cleanBody,
                category = SmsCategory.DELIVERY.name,
                merchant = cleanSenderLabel(cleanAddress),
                amount = amount,
                timestamp = timestamp,
                dayKey = dayKey
            )
        }

        // 5. Fallback
        return SmsRecordEntity(
            id = id,
            address = cleanAddress,
            body = cleanBody,
            category = SmsCategory.OTHER.name,
            merchant = cleanSenderLabel(cleanAddress),
            timestamp = timestamp,
            dayKey = dayKey
        )
    }

    private fun extractAmount(text: String): Double? {
        val m1 = amountRegex.find(text)?.groupValues?.getOrNull(1)
        val raw = m1 ?: trailingAmountRegex.find(text)?.groupValues?.getOrNull(1)
        return raw?.replace(",", "")?.toDoubleOrNull()?.takeIf { it > 0.0 }
    }

    private fun detectPaymentMode(text: String): String {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            lower.contains("upi") || lower.contains("vpa") || lower.contains("@") -> "UPI"
            lower.contains("credit card") || lower.contains("debit card") || lower.contains("card") -> "Card"
            lower.contains("imps") -> "IMPS"
            lower.contains("neft") -> "NEFT"
            lower.contains("rtgs") -> "RTGS"
            lower.contains("atm") -> "ATM"
            else -> "Bank"
        }
    }

    private fun extractAccountMask(text: String): String? {
        val match = accountMaskRegex.find(text) ?: return null
        val g1 = match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }
        val g2 = match.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }
        val digits = (g1 ?: g2)?.takeLast(4) ?: return null
        return "XX$digits"
    }

    private fun extractMerchant(text: String, address: String): String {
        val candidate = merchantRegex.find(text)?.groupValues?.getOrNull(1)?.trim()
            ?.replace(Regex("""^(?:mr|ms|a/c|account)\s+""", RegexOption.IGNORE_CASE), "")
            ?.trim()
        if (!candidate.isNullOrBlank() && candidate.length >= 2 && !candidate.all { it.isDigit() }) {
            return candidate.take(36)
        }
        return cleanSenderLabel(address)
    }

    private fun extractPromoTag(text: String): String {
        percentOfferRegex.find(text)?.groupValues?.getOrNull(1)?.trim()?.let {
            return it.uppercase(Locale.getDefault())
        }
        val lower = text.lowercase(Locale.ROOT)
        return when {
            lower.contains("cashback") -> "Cashback"
            lower.contains("voucher") || lower.contains("coupon") -> "Coupon / Voucher"
            lower.contains("loan") || lower.contains("pre-approved") -> "Credit / Loan Offer"
            lower.contains("sale") -> "Sale"
            else -> "Promo"
        }
    }

    fun cleanSenderLabel(address: String): String {
        val trimmed = address.trim()
        // Strip Indian DLT 2-char prefix like VM-HDFCBK-S or AD-SWIGGY-P
        val dltRegex = Regex("""^[A-Z]{2}-([A-Za-z0-9]+)(?:-[A-Z])?$""")
        val match = dltRegex.find(trimmed)
        if (match != null) {
            return match.groupValues[1]
        }
        return trimmed
    }
}
