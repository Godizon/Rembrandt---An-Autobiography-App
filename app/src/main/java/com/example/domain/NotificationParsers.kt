package com.example.domain

import com.example.data.local.AppFilter
import com.example.data.local.ContactWatchRuleEntity
import com.example.data.local.KnownPersonEntity
import com.example.data.local.NotificationCategory
import java.util.Locale

data class ParsedNotification(
    val category: NotificationCategory,
    val appLabel: String,
    val senderOrTitle: String,
    val contentText: String,
    val amount: Double? = null,
    val merchantOrPayee: String? = null,
    val isGroup: Boolean = false,
    val groupName: String? = null,
    val memberSenders: List<String> = emptyList()
)

object NotificationParsers {

    val upiPackages = mapOf(
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.phonepe.app" to "PhonePe",
        "net.one97.paytm" to "Paytm",
        "in.org.npci.upiapp" to "BHIM UPI",
        "com.dreamplug.androidapp" to "CRED",
        "in.amazon.mShop.android.shopping" to "Amazon Pay",
        "com.whatsapp" to "WhatsApp Pay",
        "money.super.payments" to "super.money"
    )

    private val messagingPackages = mapOf(
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp Business",
        "com.google.android.apps.messaging" to "Messages",
        "com.samsung.android.messaging" to "Messages",
        "org.telegram.messenger" to "Telegram",
        "com.Slack" to "Slack"
    )

    private val gmailPackages = setOf("com.google.android.gm")

    private val ignoredSystemPackages = setOf(
        "android",
        "com.android.systemui",
        "com.android.vending",
        "com.google.android.gms",
        "com.google.android.providers.downloads"
    )

    private val otpRegex = Regex(
        """\b(?:otp|one[- ]time password|verification code|security code|cvv|pin is)\b""",
        RegexOption.IGNORE_CASE
    )

    private val promoNoiseRegex = Regex(
        """\b(?:flat \d+% off|limited time offer|spin & win|cashback unlocked|subscribe now)\b""",
        RegexOption.IGNORE_CASE
    )

    private val upiDebitTriggerRegex = Regex(
        """\b(?:paid|sent|debited|payment successful|transferred|you paid|money sent)\b""",
        RegexOption.IGNORE_CASE
    )

    private val amountRegex = Regex(
        """(?:₹|rs\.?|inr)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    private val payeeRegex = Regex(
        """(?:to|at|for)\s+([A-Za-z0-9 &._'-]{2,40})(?:\s+via|\s+using|\s+on|\s+ref|$|\.)""",
        RegexOption.IGNORE_CASE
    )

    fun isIgnoredPackage(packageName: String, ownPackageName: String): Boolean {
        return packageName == ownPackageName || packageName in ignoredSystemPackages
    }

    fun isOtpOrNoise(title: String, body: String, filterOtps: Boolean): Boolean {
        val combined = "$title $body"
        if (filterOtps && otpRegex.containsMatchIn(combined)) return true
        if (promoNoiseRegex.containsMatchIn(combined)) return true
        return false
    }

    fun parse(
        packageName: String,
        title: String,
        body: String,
        monitorWhatsApp: Boolean,
        monitorGmail: Boolean,
        monitorMessages: Boolean,
        monitorUpi: Boolean,
        conversationTitle: String = "",
        isGroupConversation: Boolean = false,
        styleSenders: List<String> = emptyList()
    ): ParsedNotification? {
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        if (cleanTitle.isBlank() && cleanBody.isBlank()) return null

        val combined = "$cleanTitle $cleanBody"

        // 1. Check UPI payment first (since WhatsApp Pay or Amazon Pay can be payment notifications)
        if (monitorUpi && (packageName in upiPackages || combined.contains("UPI", ignoreCase = true))) {
            if (upiDebitTriggerRegex.containsMatchIn(combined)) {
                val amountMatch = amountRegex.find(combined)
                val parsedAmount = amountMatch?.groupValues?.getOrNull(1)
                    ?.replace(",", "")
                    ?.toDoubleOrNull()
                if (parsedAmount != null && parsedAmount > 0.0) {
                    val payee = payeeRegex.find(combined)?.groupValues?.getOrNull(1)?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?: cleanTitle.ifBlank { "UPI Merchant" }
                    val appLabel = upiPackages[packageName] ?: "UPI"
                    return ParsedNotification(
                        category = NotificationCategory.UPI,
                        appLabel = appLabel,
                        senderOrTitle = payee,
                        contentText = cleanBody.ifBlank { cleanTitle },
                        amount = parsedAmount,
                        merchantOrPayee = payee
                    )
                }
            }
        }

        // 2. Check Gmail
        if (packageName in gmailPackages) {
            if (!monitorGmail) return null
            return ParsedNotification(
                category = NotificationCategory.EMAIL,
                appLabel = "Gmail",
                senderOrTitle = cleanTitle.ifBlank { "Gmail" },
                contentText = cleanBody
            )
        }

        // 3. Check Messaging apps (supports 1:1 chats and Group chats via MessagingStyle or WhatsApp title patterns)
        val msgAppLabel = messagingPackages[packageName]
        if (msgAppLabel != null) {
            val isWhatsApp = packageName == "com.whatsapp" || packageName == "com.whatsapp.w4b"
            if (isWhatsApp && !monitorWhatsApp) return null
            if (!isWhatsApp && !monitorMessages) return null

            val cleanConvTitle = cleanMessagingSender(conversationTitle)
            val strippedTitle = cleanMessagingSender(cleanTitle)
            val cleanStyleSenders = styleSenders.map { cleanMessagingSender(it) }
                .filter { it.isNotBlank() }
                .distinct()

            var detectedGroup: String? = null
            val detectedMembers = linkedSetOf<String>()
            detectedMembers.addAll(cleanStyleSenders)

            // Pattern A: Android MessagingStyle provides EXTRA_CONVERSATION_TITLE (group name)
            if (cleanConvTitle.isNotBlank() &&
                (isGroupConversation || !cleanConvTitle.equals(strippedTitle, ignoreCase = true))
            ) {
                detectedGroup = cleanConvTitle
            }

            // Pattern B: WhatsApp classic group title: "Group Name: Sender Name" or "Sender @ Group Name"
            if (strippedTitle.contains(": ")) {
                val left = strippedTitle.substringBefore(": ").trim()
                val right = strippedTitle.substringAfter(": ").trim()
                if (left.isNotBlank() && right.isNotBlank()) {
                    if (detectedGroup == null) detectedGroup = left
                    detectedMembers.add(right)
                }
            } else if (strippedTitle.contains(" @ ")) {
                val left = strippedTitle.substringBefore(" @ ").trim()
                val right = strippedTitle.substringAfter(" @ ").trim()
                if (left.isNotBlank() && right.isNotBlank()) {
                    detectedMembers.add(left)
                    if (detectedGroup == null) detectedGroup = right
                }
            }

            // Pattern C: Body lines prefixed with "Sender: message text" (common in WhatsApp groups)
            if (isGroupConversation || detectedGroup != null) {
                cleanBody.lineSequence().forEach { line ->
                    val colonIdx = line.indexOf(": ")
                    if (colonIdx in 1..40) {
                        val prefix = line.substring(0, colonIdx).trim()
                        if (prefix.isNotBlank() && !prefix.startsWith("http", ignoreCase = true)) {
                            detectedMembers.add(prefix)
                        }
                    }
                }
            } else if (strippedTitle.isNotBlank()) {
                // Even if EXTRA_IS_GROUP_CONVERSATION wasn't set, mark as group only when a style sender differs from the chat title
                val hasDistinctSender = cleanStyleSenders.any { !it.equals(strippedTitle, ignoreCase = true) }
                if (hasDistinctSender && cleanBody.indexOf(": ") in 1..40) {
                    detectedGroup = strippedTitle
                }
            }

            if (isGroupConversation && detectedGroup == null && strippedTitle.isNotBlank()) {
                detectedGroup = strippedTitle
            }

            val isGroup = isGroupConversation || detectedGroup != null
            val primaryMember = detectedMembers.firstOrNull {
                !it.equals(detectedGroup, ignoreCase = true)
            }

            val displayTitle = when {
                isGroup && detectedGroup != null && primaryMember != null ->
                    "$primaryMember · $detectedGroup"
                isGroup && detectedGroup != null ->
                    detectedGroup
                else ->
                    strippedTitle.ifBlank { msgAppLabel }
            }

            return ParsedNotification(
                category = NotificationCategory.MESSAGE,
                appLabel = msgAppLabel,
                senderOrTitle = displayTitle,
                contentText = cleanBody,
                isGroup = isGroup,
                groupName = detectedGroup,
                memberSenders = detectedMembers.toList()
            )
        }

        // 4. General noteworthy notifications for evening journal
        val fallbackLabel = packageName.substringAfterLast('.').replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
        }
        return ParsedNotification(
            category = NotificationCategory.GENERAL,
            appLabel = fallbackLabel,
            senderOrTitle = cleanTitle.ifBlank { fallbackLabel },
            contentText = cleanBody
        )
    }

    data class SummaryChatLine(
        val sender: String,
        val message: String
    )

    private val summaryMoreRegex = Regex("""^\+?\d+\s+(?:more\s+)?messages?.*$""", RegexOption.IGNORE_CASE)

    fun parseSummaryLines(lines: List<String>): List<SummaryChatLine> {
        val separatorRegex = Regex("""[:：\u00A0]\s*""")
        return lines.mapNotNull { raw ->
            val line = raw.trim()
            if (line.isBlank() || summaryMoreRegex.matches(line)) return@mapNotNull null
            val match = separatorRegex.find(line) ?: return@mapNotNull null
            val colonIdx = match.range.first
            if (colonIdx !in 1..60) return@mapNotNull null
            val sender = cleanMessagingSender(line.substring(0, colonIdx))
            val msg = line.substring(match.range.last + 1).trim()
            if (sender.isBlank() || msg.isBlank()) return@mapNotNull null
            SummaryChatLine(sender = sender, message = msg)
        }
    }

    fun cleanMessagingSender(rawTitle: String): String {
        // Strip WhatsApp multi-message counter suffix like "Rohan Sharma (3 messages)"
        return rawTitle
            .replace(Regex("""\s*\(\d+\s+messages?\)\s*$""", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    fun normalizePhoneDigits(value: String): String {
        val digits = value.filter { it.isDigit() }
        return if (digits.length > 10) digits.takeLast(10) else digits
    }

    fun matchesWatchRule(
        rule: ContactWatchRuleEntity,
        packageName: String,
        senderOrTitle: String,
        contentText: String,
        knownPeople: List<KnownPersonEntity> = emptyList(),
        groupName: String? = null,
        extraSenders: List<String> = emptyList()
    ): Boolean {
        if (!rule.isEnabled) return false
        val filter = AppFilter.entries.firstOrNull { it.name == rule.appFilter } ?: AppFilter.ALL
        if (packageName !in filter.packageNames) return false
        val query = rule.contactName.trim().lowercase(Locale.ROOT)
        if (query.isBlank()) return false

        // Build all terms representing the watched person/group (rule text + linked KnownPerson displayName, nicknames, phone)
        val candidateTerms = linkedSetOf(query)
        val candidatePhones = linkedSetOf<String>()
        val queryDigits = normalizePhoneDigits(query)
        if (queryDigits.length >= 7) {
            candidatePhones.add(queryDigits)
        }

        knownPeople.forEach { person ->
            val personDigits = normalizePhoneDigits(person.phoneOrHandle)
            val matchesRule = person.displayName.equals(query, ignoreCase = true) ||
                person.nicknameList().any { it.equals(query, ignoreCase = true) } ||
                (person.phoneOrHandle.isNotBlank() && person.phoneOrHandle.equals(query, ignoreCase = true)) ||
                (queryDigits.length >= 7 && personDigits == queryDigits)
            if (matchesRule) {
                candidateTerms.add(person.displayName.lowercase(Locale.ROOT))
                person.nicknameList().forEach { candidateTerms.add(it.lowercase(Locale.ROOT)) }
                if (person.phoneOrHandle.isNotBlank()) {
                    candidateTerms.add(person.phoneOrHandle.lowercase(Locale.ROOT))
                    if (personDigits.length >= 7) {
                        candidatePhones.add(personDigits)
                    }
                }
            }
        }

        val senderVariants = buildList {
            add(cleanMessagingSender(senderOrTitle))
            if (!groupName.isNullOrBlank()) add(cleanMessagingSender(groupName))
            extraSenders.forEach { add(cleanMessagingSender(it)) }
        }.filter { it.isNotBlank() }.map { it.lowercase(Locale.ROOT) }

        val bodyLower = contentText.lowercase(Locale.ROOT)

        // Check phone-number match across sender/member variants (e.g. unsaved "+91 98765 43210" in WhatsApp)
        if (candidatePhones.isNotEmpty()) {
            val senderDigits = senderVariants.map { normalizePhoneDigits(it) }.filter { it.length >= 7 }
            if (candidatePhones.any { phone -> senderDigits.any { it == phone } }) {
                return true
            }
        }

        val allSenderWords = senderVariants
            .flatMap { it.split(Regex("""[\s:(),@·]+""")) }
            .filter { it.isNotBlank() }

        return candidateTerms.any { term ->
            if (term.length <= 3) {
                // Short names/nicknames require exact word match to avoid false positives (e.g. "Al" matching "Alice")
                allSenderWords.any { it == term } || Regex("""\b${Regex.escape(term)}\b""").containsMatchIn(bodyLower)
            } else {
                senderVariants.any { variant ->
                    variant == term || variant.contains(term)
                } || allSenderWords.any { it == term } || bodyLower.contains(term)
            }
        }
    }
}
