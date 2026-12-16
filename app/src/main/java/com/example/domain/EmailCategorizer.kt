package com.example.domain

import com.example.data.local.EmailGenre
import com.example.data.local.GmailMessageEntity
import com.example.data.local.currentDayKey
import java.util.Locale

data class ParsedEmailSender(
    val name: String,
    val email: String,
    val domain: String
)

object EmailCategorizer {

    private val emailAddressRegex = Regex("""([A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,})""")

    private val financeDomains = setOf(
        "hdfcbank.net", "hdfcbank.com", "icicibank.com", "sbi.co.in", "axisbank.com",
        "kotak.com", "razorpay.com", "zerodha.com", "groww.in", "paytm.com",
        "phonepe.com", "cred.club", "stripe.com", "paypal.com", "nsdl.co.in", "cdslindia.com"
    )

    private val shoppingDomains = setOf(
        "amazon.in", "amazon.com", "flipkart.com", "myntra.com", "nykaa.com",
        "swiggy.in", "zomato.com", "blinkit.com", "zeptonow.com", "uber.com",
        "olacabs.com", "bigbasket.com", "ajio.com", "meesho.com", "apple.com"
    )

    private val travelDomains = setOf(
        "goindigo.in", "airindia.com", "makemytrip.com", "goibibo.com", "irctc.co.in",
        "airbnb.com", "booking.com", "agoda.com", "cleartrip.com", "vistara.com",
        "akasaair.com", "redbus.in"
    )

    private val workDomains = setOf(
        "github.com", "gitlab.com", "atlassian.com", "slack.com", "linear.app",
        "notion.so", "figma.com", "asana.com", "zoom.us", "calendly.com",
        "docs.google.com", "drive.google.com"
    )

    private val newsletterDomains = setOf(
        "substack.com", "medium.com", "beehiiv.com", "convertkit.com", "ghost.io",
        "morningbrew.com", "finshots.in", "tldrnewsletter.com", "mailchimp.com"
    )

    private val socialDomains = setOf(
        "linkedin.com", "instagram.com", "facebookmail.com", "twitter.com", "x.com",
        "youtube.com", "redditmail.com", "discord.com", "pinterest.com"
    )

    private val financeKeywords = Regex(
        """\b(?:statement|invoice|receipt|payment|transaction|debited|credited|bill\s*due|tax|gst|itr|salary|payslip|mutual\s*fund|sip|emi|balance|upi|refund)\b""",
        RegexOption.IGNORE_CASE
    )

    private val shoppingKeywords = Regex(
        """\b(?:order\s*(?:confirmed|shipped|delivered)|out\s*for\s*delivery|tracking|dispatch(?:ed)?|your\s*package|return\s*request|cart|food\s*order)\b""",
        RegexOption.IGNORE_CASE
    )

    private val travelKeywords = Regex(
        """\b(?:flight|pnr|boarding\s*pass|itinerary|check-?in|hotel\s*booking|reservation|train\s*ticket|cab\s*ride|trip\s*confirmed)\b""",
        RegexOption.IGNORE_CASE
    )

    private val workKeywords = Regex(
        """\b(?:meeting|calendar|invite|interview|deadline|pull\s*request|issue|ticket|sprint|proposal|contract|urgent|action\s*required|follow\s*up|review\s*requested)\b""",
        RegexOption.IGNORE_CASE
    )

    private val promoKeywords = Regex(
        """\b(?:%\s*off|sale|flash\s*deal|coupon|promo\s*code|limited\s*offer|exclusive\s*deal|shop\s*now|upgrade\s*now|save\s*\d+%|flat\s*discount)\b""",
        RegexOption.IGNORE_CASE
    )

    private val newsletterKeywords = Regex(
        """\b(?:newsletter|weekly\s*digest|daily\s*brief|edition\s*#?\d+|issue\s*#?\d+|curated|read\s*in\s*browser|top\s*stories)\b""",
        RegexOption.IGNORE_CASE
    )

    fun parseSender(rawFrom: String): ParsedEmailSender {
        val cleaned = rawFrom.trim().ifBlank { "Unknown Sender" }
        val emailMatch = emailAddressRegex.find(cleaned)
        val email = emailMatch?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT).orEmpty()
        val domain = email.substringAfter('@', "").lowercase(Locale.ROOT)

        val displayPart = if (emailMatch != null) {
            cleaned.substringBefore("<")
                .replace(email, "")
                .replace("\"", "")
                .replace("<", "")
                .replace(">", "")
                .trim()
        } else {
            cleaned
        }

        val name = displayPart.ifBlank {
            email.substringBefore('@').replace('.', ' ').replace('_', ' ')
                .split(' ')
                .filter { it.isNotBlank() }
                .joinToString(" ") { part ->
                    part.replaceFirstChar { c -> if (c.isLowerCase()) c.titlecase(Locale.getDefault()) else c.toString() }
                }
                .ifBlank { "Gmail Sender" }
        }
        return ParsedEmailSender(
            name = name,
            email = email.ifBlank { name.lowercase(Locale.ROOT).replace(" ", "") },
            domain = domain.ifBlank { "gmail" }
        )
    }

    fun classify(
        id: String,
        rawFrom: String,
        subject: String,
        snippet: String,
        bodyText: String = "",
        labelIds: List<String> = emptyList(),
        hasListUnsubscribe: Boolean = false,
        timestamp: Long = System.currentTimeMillis(),
        sourceType: String = "API",
        threadId: String? = null
    ): GmailMessageEntity {
        val sender = parseSender(rawFrom)
        val combined = "$subject $snippet ${bodyText.take(600)}".trim()
        val domain = sender.domain

        val genre = determineGenre(
            domain = domain,
            email = sender.email,
            combined = combined,
            labelIds = labelIds,
            hasListUnsubscribe = hasListUnsubscribe
        )

        val priorityLabel = when (genre) {
            EmailGenre.WORK_ACTION -> if (combined.contains("urgent", ignoreCase = true) ||
                combined.contains("action", ignoreCase = true) ||
                combined.contains("deadline", ignoreCase = true)
            ) "Urgent / Action" else "Actionable"
            EmailGenre.FINANCE_BILLS -> "Receipt / Statement"
            EmailGenre.TRAVEL_BOOKINGS -> "Itinerary"
            EmailGenre.SHOPPING_ORDERS -> "Order Update"
            EmailGenre.NEWSLETTERS -> "Digest"
            EmailGenre.PROMOTIONS -> "Promo"
            EmailGenre.SOCIAL_UPDATES -> "FYI"
            EmailGenre.SPAM -> "Spam"
        }

        val cleanSnippet = snippet.trim().ifBlank { bodyText.trim().take(180) }
        return GmailMessageEntity(
            id = id,
            senderName = sender.name,
            senderEmail = sender.email,
            senderDomain = sender.domain,
            subject = subject.trim().ifBlank { "(No Subject)" },
            snippet = cleanSnippet,
            bodyText = bodyText.trim().ifBlank { cleanSnippet },
            genre = genre.name,
            priorityLabel = priorityLabel,
            isUnread = "UNREAD" in labelIds,
            sourceType = sourceType,
            timestamp = timestamp,
            dayKey = currentDayKey(timestamp),
            threadId = threadId
        )
    }

    private fun determineGenre(
        domain: String,
        email: String,
        combined: String,
        labelIds: List<String>,
        hasListUnsubscribe: Boolean
    ): EmailGenre {
        if ("SPAM" in labelIds) {
            return EmailGenre.SPAM
        }
        // 1. High-precision domain checks combined with intent
        if (matchesDomain(domain, travelDomains) || travelKeywords.containsMatchIn(combined)) {
            if (!promoKeywords.containsMatchIn(combined)) {
                return EmailGenre.TRAVEL_BOOKINGS
            }
        }
        if (matchesDomain(domain, financeDomains) || financeKeywords.containsMatchIn(combined)) {
            if (!promoKeywords.containsMatchIn(combined)) {
                return EmailGenre.FINANCE_BILLS
            }
        }
        if (matchesDomain(domain, shoppingDomains) && shoppingKeywords.containsMatchIn(combined)) {
            return EmailGenre.SHOPPING_ORDERS
        }
        if (shoppingKeywords.containsMatchIn(combined)) {
            return EmailGenre.SHOPPING_ORDERS
        }
        if (matchesDomain(domain, workDomains) || workKeywords.containsMatchIn(combined)) {
            return EmailGenre.WORK_ACTION
        }
        if (matchesDomain(domain, newsletterDomains) || newsletterKeywords.containsMatchIn(combined)) {
            return EmailGenre.NEWSLETTERS
        }
        if ("CATEGORY_PROMOTIONS" in labelIds || promoKeywords.containsMatchIn(combined)) {
            return EmailGenre.PROMOTIONS
        }
        if (matchesDomain(domain, socialDomains) || "CATEGORY_SOCIAL" in labelIds) {
            return EmailGenre.SOCIAL_UPDATES
        }
        if (hasListUnsubscribe) {
            return if (email.contains("newsletter") || email.contains("digest")) {
                EmailGenre.NEWSLETTERS
            } else {
                EmailGenre.PROMOTIONS
            }
        }
        if (matchesDomain(domain, shoppingDomains)) {
            return EmailGenre.PROMOTIONS
        }
        if ("CATEGORY_UPDATES" in labelIds) {
            return EmailGenre.SOCIAL_UPDATES
        }
        // Personal / non-bulk sender defaults to Work & Action if direct
        return if (!email.contains("noreply") && !email.contains("no-reply")) {
            EmailGenre.WORK_ACTION
        } else {
            EmailGenre.SOCIAL_UPDATES
        }
    }

    private fun matchesDomain(domain: String, targets: Set<String>): Boolean {
        if (domain.isBlank()) return false
        return targets.any { target -> domain == target || domain.endsWith(".$target") }
    }
}
