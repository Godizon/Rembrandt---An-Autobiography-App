package com.example.domain

import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.DailyDigestEntity
import com.example.data.local.EmailGenre
import com.example.data.local.ExpenseSplitEntity
import com.example.data.local.GmailMessageEntity
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.MemoryType
import com.example.data.local.NotificationCategory
import com.example.data.local.SmsCategory
import com.example.data.local.SmsRecordEntity
import com.example.data.local.TransactionDirection
import com.example.data.local.formatTimeShort
import java.util.Locale
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Fast, 100% local industrial-standard extractive summarizer using:
 * 1. Domain entity clustering (Conversations, Gmail, Spending & Splits, Places & Notes)
 * 2. TF-IDF weighted sentence vectors + TextRank graph centrality to surface top highlights.
 */
object LocalJournalSummarizer {

    private val stopWords = setOf(
        "a", "an", "the", "is", "are", "was", "were", "be", "been", "being", "to", "of",
        "and", "or", "but", "in", "on", "at", "for", "with", "from", "by", "about", "as",
        "into", "like", "through", "after", "over", "between", "out", "against", "during",
        "without", "before", "under", "around", "among", "i", "me", "my", "we", "our",
        "you", "your", "he", "she", "it", "they", "them", "this", "that", "these", "those",
        "have", "has", "had", "do", "does", "did", "will", "would", "can", "could", "should",
        "just", "now", "then", "than", "so", "very", "too", "also", "re", "fwd", "sent",
        "message", "messages", "new", "unread", "notification"
    )

    private val actionKeywords = setOf(
        "invoice", "receipt", "meeting", "deadline", "schedule", "tomorrow", "today",
        "urgent", "flight", "ticket", "appointment", "doctor", "payment", "due",
        "confirm", "order", "delivered", "otp", "interview", "call", "reply"
    )

    fun summarizeDay(
        dayKey: String,
        notifications: List<CapturedNotificationEntity>,
        memories: List<MemoryEntryEntity>,
        expenses: List<ExpenseSplitEntity>,
        smsRecords: List<SmsRecordEntity> = emptyList(),
        gmailMessages: List<GmailMessageEntity> = emptyList()
    ): DailyDigestEntity {
        val messageNotifs = notifications.filter { it.category == NotificationCategory.MESSAGE.name && !it.isSpamOrPromo }
        val emailNotifs = notifications.filter { it.category == NotificationCategory.EMAIL.name && !it.isSpamOrPromo }
        val upiNotifs = notifications.filter { it.category == NotificationCategory.UPI.name && !it.isSpamOrPromo }
        val generalNotifs = notifications.filter { it.category == NotificationCategory.GENERAL.name && !it.isSpamOrPromo }

        val userNotes = memories.filter {
            it.type == MemoryType.NOTE.name ||
                it.type == MemoryType.VOICE.name ||
                it.type == MemoryType.PHOTO.name ||
                it.type == MemoryType.PLACE_EVENT.name
        }

        // 1. Conversations cluster
        val conversationsSummary = if (messageNotifs.isEmpty()) {
            "No messaging notifications captured for this day."
        } else {
            val bySender = messageNotifs.groupBy { it.senderOrTitle.trim().ifBlank { "Unknown" } }
            val topSenders = bySender.entries
                .sortedByDescending { it.value.size }
                .take(5)
                .joinToString("; ") { (sender, items) ->
                    val pending = items.any { !it.isReplied }
                    val statusTag = if (pending) " (reply pending)" else ""
                    "$sender ×${items.size}$statusTag"
                }
            val unrepliedCount = messageNotifs.count { !it.isReplied }
            val prefix = "${messageNotifs.size} messages across ${bySender.size} contacts"
            val tail = if (unrepliedCount > 0) " — $unrepliedCount awaiting reply." else " — all caught up."
            "$prefix: $topSenders$tail"
        }

        // 2. Gmail cluster (combines synced Gmail messages + Gmail notifications)
        val nonSpamEmails = gmailMessages.filter {
            it.genre != EmailGenre.SPAM.name
        }
        val gmailSummary = when {
            nonSpamEmails.isNotEmpty() -> {
                val byGenre = nonSpamEmails.groupBy {
                    EmailGenre.entries.firstOrNull { g -> g.name == it.genre }?.label ?: "Updates"
                }
                val genreSummary = byGenre.entries
                    .sortedByDescending { it.value.size }
                    .take(4)
                    .joinToString(", ") { "${it.key} (${it.value.size})" }
                val senders = nonSpamEmails.map { it.senderName }.distinct().take(3).joinToString(", ")
                "${nonSpamEmails.size} categorized Gmail emails ($genreSummary) from $senders."
            }
            emailNotifs.isNotEmpty() -> {
                val grouped = emailNotifs.groupBy { it.senderOrTitle.trim().ifBlank { "Gmail" } }
                val urgentCount = emailNotifs.count { item ->
                    val lower = "${item.senderOrTitle} ${item.contentText}".lowercase(Locale.ROOT)
                    actionKeywords.any { lower.contains(it) }
                }
                val previewList = emailNotifs.take(4).joinToString(" • ") { email ->
                    "${email.senderOrTitle}: ${email.contentText.take(65)}"
                }
                val urgentNote = if (urgentCount > 0) " ($urgentCount flagged actionable)" else ""
                "${emailNotifs.size} Gmail emails from ${grouped.size} senders$urgentNote. $previewList"
            }
            else -> "No Gmail threads recorded today."
        }

        // 3. Spending & splits cluster (expenses + UPI + non-promo/spam SMS debits)
        val smsDebits = smsRecords.filter {
            it.category == SmsCategory.TRANSACTION.name &&
                it.direction == TransactionDirection.DEBIT.name &&
                it.amount != null
        }
        val totalExpense = when {
            expenses.isNotEmpty() -> expenses.sumOf { it.totalAmount }
            upiNotifs.isNotEmpty() -> upiNotifs.mapNotNull { it.amount }.sum()
            else -> smsDebits.mapNotNull { it.amount }.sum()
        }
        val spendingSummary = when {
            expenses.isNotEmpty() -> {
                val splitCount = expenses.count { it.splitMode != "NONE" && it.peopleCount > 1 }
                val merchants = expenses.map { it.merchant }.distinct().take(4).joinToString(", ")
                val splitNote = if (splitCount > 0) " ($splitCount split with others)" else ""
                "₹${formatMoney(totalExpense)} across ${expenses.size} payments$splitNote at $merchants."
            }
            upiNotifs.isNotEmpty() -> {
                val merchants = upiNotifs.mapNotNull { it.merchantOrPayee }.distinct().take(4).joinToString(", ")
                "₹${formatMoney(totalExpense)} across ${upiNotifs.size} UPI payments ($merchants)."
            }
            else -> "No UPI payments or expenses logged."
        }

        // 4. Places & personal notes cluster
        val places = (memories.mapNotNull { it.placeName } +
            userNotes.mapNotNull { it.placeName })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val placesNotesSummary = if (userNotes.isEmpty() && places.isEmpty()) {
            "No voice memos, photos, or location notes saved yet."
        } else {
            val voiceCount = userNotes.count { it.type == MemoryType.VOICE.name }
            val photoCount = userNotes.count { it.type == MemoryType.PHOTO.name }
            val placeText = if (places.isNotEmpty()) "Places: ${places.take(5).joinToString(", ")}. " else ""
            val countsText = buildList {
                val notesOnly = userNotes.count { it.type == MemoryType.NOTE.name }
                if (notesOnly > 0) add("$notesOnly notes")
                if (voiceCount > 0) add("$voiceCount voice memos")
                if (photoCount > 0) add("$photoCount photos")
            }.joinToString(", ")
            "$placeText${if (countsText.isNotBlank()) "Captured $countsText." else ""}".trim()
        }

        // 5. TextRank + TF-IDF Extractive Key Takeaways
        val candidateDocs = buildCandidateSentences(notifications, userNotes, generalNotifs)
        val topSentences = rankWithTextRank(candidateDocs, topK = 4)
        val takeaways = if (topSentences.isEmpty()) {
            "Quiet day so far. Capture a quick note or enable Notification Access to build your evening story."
        } else {
            topSentences.joinToString("\n") { "• $it" }
        }

        // 6. Editorial Headline & Narrative
        val headlineParts = buildList {
            if (messageNotifs.isNotEmpty()) add("${messageNotifs.size} msgs")
            if (emailNotifs.isNotEmpty()) add("${emailNotifs.size} emails")
            if (totalExpense > 0.0) add("₹${formatMoney(totalExpense)} spent")
            if (userNotes.isNotEmpty()) add("${userNotes.size} memories")
            if (places.isNotEmpty()) add("${places.size} places")
        }
        val headline = if (headlineParts.isEmpty()) {
            "A calm, unhurried day"
        } else {
            headlineParts.joinToString(" · ")
        }

        val narrative = buildString {
            if (notifications.isEmpty() && memories.isEmpty() && expenses.isEmpty()) {
                append("Nothing logged for this day yet. As notifications arrive or you save notes, voice memos, and expenses, Rembrandt weaves them into an offline daily journal.")
            } else {
                if (messageNotifs.isNotEmpty() || emailNotifs.isNotEmpty()) {
                    append("You received ${messageNotifs.size} chat messages and ${emailNotifs.size} Gmail updates. ")
                }
                if (totalExpense > 0.0) {
                    append("Total recorded spend reached ₹${formatMoney(totalExpense)}. ")
                }
                if (places.isNotEmpty()) {
                    append("Your trail included ${places.take(3).joinToString(", ")}. ")
                }
                if (userNotes.isNotEmpty()) {
                    append("You captured ${userNotes.size} personal memories along the way.")
                }
            }
        }.trim()

        return DailyDigestEntity(
            dayKey = dayKey,
            headline = headline,
            narrative = narrative,
            conversationsSummary = conversationsSummary,
            gmailSummary = gmailSummary,
            spendingSummary = spendingSummary,
            placesNotesSummary = placesNotesSummary,
            keyTakeaways = takeaways,
            notificationCount = notifications.size,
            generatedAt = System.currentTimeMillis()
        )
    }

    private data class ScoredCandidate(
        val display: String,
        val tokens: List<String>,
        val priorityBoost: Double
    )

    private fun buildCandidateSentences(
        notifications: List<CapturedNotificationEntity>,
        userNotes: List<MemoryEntryEntity>,
        generalNotifs: List<CapturedNotificationEntity>
    ): List<ScoredCandidate> {
        val candidates = mutableListOf<ScoredCandidate>()
        userNotes.forEach { entry ->
            val raw = listOf(entry.title, entry.body, entry.placeName?.let { "at $it" })
                .filterNotNull()
                .filter { it.isNotBlank() }
                .joinToString(" — ")
            val tokens = tokenize(raw)
            if (tokens.isNotEmpty()) {
                candidates.add(
                    ScoredCandidate(
                        display = "[${formatTimeShort(entry.createdAt)}] $raw",
                        tokens = tokens,
                        priorityBoost = 1.45
                    )
                )
            }
        }
        val importantNotifs = notifications.filter {
            it.category == NotificationCategory.EMAIL.name ||
                it.category == NotificationCategory.MESSAGE.name ||
                it.category == NotificationCategory.UPI.name
        } + generalNotifs.take(10)

        importantNotifs.distinctBy { "${it.senderOrTitle}:${it.contentText.take(40)}" }
            .forEach { notif ->
                val raw = "${notif.appLabel} (${notif.senderOrTitle}): ${notif.contentText.take(120)}"
                val tokens = tokenize(raw)
                if (tokens.size >= 2) {
                    val hasAction = tokens.any { it in actionKeywords }
                    val boost = when {
                        notif.category == NotificationCategory.EMAIL.name && hasAction -> 1.35
                        notif.category == NotificationCategory.UPI.name -> 1.25
                        !notif.isReplied -> 1.2
                        else -> 1.0
                    }
                    candidates.add(
                        ScoredCandidate(
                            display = "[${formatTimeShort(notif.timestamp)}] $raw",
                            tokens = tokens,
                            priorityBoost = boost
                        )
                    )
                }
            }
        return candidates.take(60)
    }

    private fun rankWithTextRank(candidates: List<ScoredCandidate>, topK: Int): List<String> {
        if (candidates.isEmpty()) return emptyList()
        if (candidates.size <= topK) return candidates.map { it.display }

        val n = candidates.size
        // Build IDF map
        val docFreq = mutableMapOf<String, Int>()
        candidates.forEach { c ->
            c.tokens.toSet().forEach { tok -> docFreq[tok] = (docFreq[tok] ?: 0) + 1 }
        }
        val vectors = candidates.map { c ->
            val tf = c.tokens.groupingBy { it }.eachCount()
            tf.mapValues { (tok, count) ->
                val idf = ln((n + 1.0) / ((docFreq[tok] ?: 1) + 1.0)) + 1.0
                count * idf
            }
        }

        // Similarity matrix for TextRank
        val sim = Array(n) { DoubleArray(n) }
        val rowSums = DoubleArray(n)
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val s = cosineSim(vectors[i], vectors[j])
                sim[i][j] = s
                sim[j][i] = s
                rowSums[i] += s
                rowSums[j] += s
            }
        }

        val damping = 0.85
        var scores = DoubleArray(n) { candidates[it].priorityBoost }
        repeat(12) {
            val next = DoubleArray(n)
            for (i in 0 until n) {
                var sum = 0.0
                for (j in 0 until n) {
                    if (i != j && rowSums[j] > 0.0) {
                        sum += (sim[j][i] / rowSums[j]) * scores[j]
                    }
                }
                next[i] = ((1.0 - damping) * candidates[i].priorityBoost) + damping * sum
            }
            scores = next
        }

        return candidates.indices
            .sortedByDescending { scores[it] }
            .take(topK)
            .sorted()
            .map { candidates[it].display }
    }

    private fun cosineSim(a: Map<String, Double>, b: Map<String, Double>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        a.forEach { (k, v) ->
            normA += v * v
            b[k]?.let { bv -> dot += v * bv }
        }
        b.values.forEach { v -> normB += v * v }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom == 0.0) 0.0 else dot / denom
    }

    private fun tokenize(text: String): List<String> {
        return text.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9₹]+"))
            .filter { it.length >= 2 && it !in stopWords }
    }

    fun formatMoney(amount: Double): String {
        return if (amount % 1.0 == 0.0) {
            String.format(Locale.getDefault(), "%.0f", amount)
        } else {
            String.format(Locale.getDefault(), "%.2f", amount)
        }
    }

    fun calculateMonthlyExpenseTotal(
        monthPrefix: String,
        smsRecords: List<SmsRecordEntity>,
        expenses: List<ExpenseSplitEntity>
    ): Double {
        val loggedTotal = expenses
            .filter { it.dayKey.startsWith(monthPrefix) }
            .sumOf { it.totalAmount }
        val unimportedSmsDebits = smsRecords
            .filter {
                it.dayKey.startsWith(monthPrefix) &&
                    it.category == SmsCategory.TRANSACTION.name &&
                    it.direction == TransactionDirection.DEBIT.name &&
                    !it.importedToExpense &&
                    it.amount != null
            }
            .sumOf { it.amount ?: 0.0 }
        return loggedTotal + unimportedSmsDebits
    }
}
