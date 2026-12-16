package com.example.domain

import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.GmailMessageEntity
import com.example.data.local.SmsRecordEntity
import java.util.Locale

enum class SmartInboxCategory(val label: String) {
    NEEDS_MY_REPLY("Needs my reply"),
    ACTION_REQUIRED("Action required"),
    INFORMATIONAL("Informational"),
    WAITING_FOR_SOMEONE("Waiting for someone"),
    IMPORTANT_NOT_URGENT("Important but not urgent")
}

data class SmartInboxConversation(
    val key: String,
    val sender: String,
    val preview: String,
    val timestamp: Long,
    val category: SmartInboxCategory,
    val messageCount: Int,
    val sources: List<String>,
    val commitments: List<String>,
    val notificationIds: List<String> = emptyList(),
    val messageExcerpts: List<String> = emptyList()
)

object SmartInboxClassifier {
    private val directAsk = Regex(
        """\b(can you|could you|would you|please (?:send|share|confirm|review|check|reply|let me know)|let me know|what do you think|are you able to)\b|\?\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val actionCue = Regex(
        """\b(action required|please (?:complete|submit|upload|sign|pay|approve|review)|you need to|your action|deadline|due by|submit by|respond by|confirm by)\b""",
        RegexOption.IGNORE_CASE
    )
    private val importantCue = Regex(
        """\b(important|priority|when you get a chance|before (?:the end of|next)|don't forget|do not forget|keep in mind|follow[- ]?up)\b""",
        RegexOption.IGNORE_CASE
    )
    private val commitmentPatterns = listOf(
        Regex("""\b(?:i'?ll|i will|we'?ll|we will|i promise to|i can)\s+[^.!?]{2,100}""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:i have to|i need to|we need to|i must)\s+[^.!?]{2,100}""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:by (?:tomorrow|today|monday|tuesday|wednesday|thursday|friday|saturday|sunday|\d{1,2}(?:st|nd|rd|th)?))[^.!?]{0,80}""", RegexOption.IGNORE_CASE)
    )

    fun classify(message: CapturedNotificationEntity): SmartInboxCategory {
        if (message.isReplied) return SmartInboxCategory.WAITING_FOR_SOMEONE
        val text = message.contentText.trim()
        if (directAsk.containsMatchIn(text)) return SmartInboxCategory.NEEDS_MY_REPLY
        if (actionCue.containsMatchIn(text)) return SmartInboxCategory.ACTION_REQUIRED
        if (importantCue.containsMatchIn(text)) return SmartInboxCategory.IMPORTANT_NOT_URGENT
        return SmartInboxCategory.INFORMATIONAL
    }

    fun classify(sms: SmsRecordEntity): SmartInboxCategory {
        val text = sms.body.trim()
        if (directAsk.containsMatchIn(text)) return SmartInboxCategory.NEEDS_MY_REPLY
        if (actionCue.containsMatchIn(text)) return SmartInboxCategory.ACTION_REQUIRED
        if (importantCue.containsMatchIn(text)) return SmartInboxCategory.IMPORTANT_NOT_URGENT
        return SmartInboxCategory.INFORMATIONAL
    }

    fun classify(email: GmailMessageEntity): SmartInboxCategory {
        val text = "${email.subject} ${email.snippet} ${email.bodyText.take(500)}"
        if (directAsk.containsMatchIn(text)) return SmartInboxCategory.NEEDS_MY_REPLY
        if (actionCue.containsMatchIn(text) || email.genre == "WORK_ACTION" ||
            email.priorityLabel.contains("action", ignoreCase = true) ||
            email.priorityLabel.contains("urgent", ignoreCase = true)
        ) return SmartInboxCategory.ACTION_REQUIRED
        if (importantCue.containsMatchIn(text)) return SmartInboxCategory.IMPORTANT_NOT_URGENT
        return SmartInboxCategory.INFORMATIONAL
    }

    fun conversations(
        notifications: List<CapturedNotificationEntity>,
        emails: List<GmailMessageEntity>,
        smsRecords: List<SmsRecordEntity> = emptyList()
    ): List<SmartInboxConversation> {
        data class Entry(
            val sender: String,
            val text: String,
            val timestamp: Long,
            val source: String,
            val category: SmartInboxCategory,
            val groupKey: String,
            val notificationId: String? = null
        )

        val entries = buildList {
            notifications.filter { (it.category == "MESSAGE" || it.category == "EMAIL") && !it.isSpamOrPromo && !it.wasSwipedAway && (it.snoozedUntil == null || it.snoozedUntil <= System.currentTimeMillis()) }.filterNot { isSystemStatusNotification(it.contentText, it.senderOrTitle, it.appLabel) }.forEach {
                add(Entry(
                    sender = it.senderOrTitle.ifBlank { it.appLabel.ifBlank { "Unknown sender" } },
                    text = it.contentText,
                    timestamp = it.timestamp,
                    source = it.appLabel.ifBlank { displaySourceLabel(it.packageName) },
                    category = classify(it),
                    groupKey = "notification:" + it.packageName + ":" + it.senderOrTitle.trim().lowercase(Locale.ROOT),
                    notificationId = it.id
                ))
            }
            emails.filter { it.genre != "SPAM" && it.genre != "PROMOTIONS" }.forEach {
                add(Entry(
                    sender = it.senderName.ifBlank { it.senderEmail },
                    text = listOf(it.subject, it.snippet).filter(String::isNotBlank).joinToString(" · "),
                    timestamp = it.timestamp,
                    source = if (it.subject.trimStart().startsWith("Chat", ignoreCase = true) && it.subject.contains("•")) "Google Chat" else "Gmail",
                    category = classify(it),
                    groupKey = (if (it.subject.trimStart().startsWith("Chat", ignoreCase = true) && it.subject.contains("•")) "google-chat:" else "gmail-thread:") +
                        (it.threadId?.takeIf(String::isNotBlank) ?: it.id)
                ))
            }
            smsRecords.filter { it.category != "SPAM" && it.category != "PROMOTION" && it.category != "OTP" }.forEach {
                add(Entry(
                    sender = it.merchant?.takeIf(String::isNotBlank) ?: it.address,
                    text = it.body,
                    timestamp = it.timestamp,
                    source = "SMS",
                    category = classify(it),
                    groupKey = "sms:" + it.address.trim().lowercase(Locale.ROOT)
                ))
            }
        }

        val rank = mapOf(
            SmartInboxCategory.NEEDS_MY_REPLY to 5,
            SmartInboxCategory.ACTION_REQUIRED to 4,
            SmartInboxCategory.WAITING_FOR_SOMEONE to 3,
            SmartInboxCategory.IMPORTANT_NOT_URGENT to 2,
            SmartInboxCategory.INFORMATIONAL to 1
        )

        val uniqueEntries = entries.distinctBy { entry ->
            val normalizedText = entry.text.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
            "${entry.groupKey}|$normalizedText"
        }

        return uniqueEntries.groupBy { it.groupKey }.map { (key, rows) ->
            val latest = rows.maxByOrNull { it.timestamp }!!
            val category = rows.maxByOrNull { rank[it.category] ?: 0 }!!.category
            val allText = rows.sortedByDescending { it.timestamp }.map { it.text }
            SmartInboxConversation(
                key = key,
                sender = latest.sender,
                preview = latest.text,
                timestamp = latest.timestamp,
                category = category,
                messageCount = rows.size,
                sources = rows.map { it.source }.filter(String::isNotBlank).distinct(),
                commitments = allText.flatMap(::extractCommitments).distinct().take(3),
                notificationIds = rows.mapNotNull { it.notificationId }.distinct(),
                messageExcerpts = allText.filter(String::isNotBlank).distinct().take(8)
            )
        }.sortedWith(
            compareByDescending<SmartInboxConversation> { rank[it.category] ?: 0 }
                .thenByDescending { it.timestamp }
        )
    }


    private fun displaySourceLabel(packageName: String): String {
        val value = packageName.lowercase(Locale.ROOT)
        return when {
            "whatsapp" in value -> "WhatsApp"
            "telegram" in value -> "Telegram"
            "instagram" in value -> "Instagram"
            "facebook" in value -> "Facebook"
            "com.google.android.gm" in value -> "Gmail"
            "messaging" in value -> "Messages"
            "microsoft.teams" in value -> "Teams"
            "slack" in value -> "Slack"
            packageName.isBlank() -> "Other app"
            else -> packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }.ifBlank { "Other app" }
        }
    }

    private fun isSystemStatusNotification(text: String, sender: String, app: String): Boolean {
        val value = "$sender $text".lowercase(Locale.ROOT)
        val systemPhrases = listOf(
            "checking for new messages", "is doing work in the background",
            "checking for messages", "syncing messages", "syncing mail"
        )
        return systemPhrases.any(value::contains) ||
            (app.equals("Android System", true) && text.length < 100)
    }

    fun extractCommitments(text: String): List<String> =
        commitmentPatterns.flatMap { pattern ->
            pattern.findAll(text).map { it.value.trim().trimEnd(',', ';', ':') }.toList()
        }.distinct().take(5)
}
