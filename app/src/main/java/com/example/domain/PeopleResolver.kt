package com.example.domain

import com.example.data.local.KnownPersonEntity
import java.util.Locale
import kotlin.math.min

data class DeviceContact(
    val lookupKey: String,
    val displayName: String,
    val phoneOrHandle: String = ""
)

sealed class NameResolution {
    abstract val query: String

    data class Known(
        override val query: String,
        val person: KnownPersonEntity,
        val matchedViaNickname: Boolean
    ) : NameResolution()

    data class ContactCandidates(
        override val query: String,
        val candidates: List<DeviceContact>
    ) : NameResolution()

    data class Unknown(
        override val query: String
    ) : NameResolution()
}

object PeopleResolver {

    private val participantSplitRegex = Regex("""[,&+]+|\s+\band\b\s+""", RegexOption.IGNORE_CASE)
    private val atMentionRegex = Regex("""@([A-Za-z][A-Za-z0-9._'-]{1,28})""")
    private val relationalProperNameRegex = Regex(
        """\b(?:with|met|called|messaged|texted|paid|from|to|for|saw|asked|told|reminded)\s+([A-Z][a-z]{1,20}(?:\s+[A-Z][a-z]{1,20})?)"""
    )
    private val midSentenceCapitalizedRegex = Regex("""(?<!^)(?<![.!?]\s)\b([A-Z][a-z]{2,18})\b""")

    private val nonPersonWords = setOf(
        "me", "myself", "i", "today", "tomorrow", "yesterday", "morning", "evening", "night",
        "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday",
        "january", "february", "march", "april", "may", "june", "july", "august",
        "september", "october", "november", "december",
        "google", "gpay", "phonepe", "paytm", "bhim", "whatsapp", "gmail", "telegram", "slack",
        "upi", "coffee", "lunch", "dinner", "breakfast", "metro", "office", "home", "bank",
        "bill", "receipt", "invoice", "note", "voice", "photo", "store", "market", "india"
    )

    fun extractParticipantNames(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val seen = mutableSetOf<String>()
        return raw.split(participantSplitRegex)
            .map { it.trim().removePrefix("@").trim() }
            .filter { token ->
                token.length >= 2 &&
                    token.lowercase(Locale.ROOT) !in setOf("me", "myself", "self") &&
                    !token.all { c -> c.isDigit() }
            }
            .filter { seen.add(it.lowercase(Locale.ROOT)) }
    }

    fun extractMentionedNames(
        text: String,
        knownPeople: List<KnownPersonEntity> = emptyList(),
        contacts: List<DeviceContact> = emptyList()
    ): List<String> {
        if (text.isBlank()) return emptyList()
        val results = mutableListOf<String>()
        val seen = mutableSetOf<String>()

        fun addCandidate(raw: String) {
            val clean = raw.trim().trimEnd('.', ',', '!', '?', ':', ';')
            val lower = clean.lowercase(Locale.ROOT)
            if (clean.length >= 2 && lower !in nonPersonWords && seen.add(lower)) {
                results.add(clean)
            }
        }

        // 1. Explicit @mentions
        atMentionRegex.findAll(text).forEach { m ->
            addCandidate(m.groupValues[1])
        }

        // 2. Proper names following relational cues ("with Bunty", "paid Rohan Sharma")
        relationalProperNameRegex.findAll(text).forEach { m ->
            addCandidate(m.groupValues[1])
        }

        // 3. Lowercase or exact matches against known nicknames & device contact first names
        val words = text.split(Regex("""[^A-Za-z0-9._'-]+""")).filter { it.length >= 2 }
        val knownTokens = knownPeople.flatMap { p ->
            listOf(p.displayName.lowercase(Locale.ROOT)) +
                p.displayName.lowercase(Locale.ROOT).split(' ') +
                p.nicknameList().map { it.lowercase(Locale.ROOT) }
        }.toSet()
        val contactFirstNames = contacts.flatMap { c ->
            c.displayName.lowercase(Locale.ROOT).split(' ')
        }.filter { it.length >= 3 }.toSet()

        words.forEach { w ->
            val lower = w.lowercase(Locale.ROOT)
            if (lower !in nonPersonWords && (lower in knownTokens || lower in contactFirstNames)) {
                addCandidate(w)
            }
        }

        // 4. Mid-sentence capitalized words not in common-word stoplist
        midSentenceCapitalizedRegex.findAll(text).forEach { m ->
            addCandidate(m.groupValues[1])
        }

        return results.take(8)
    }

    fun resolveName(
        query: String,
        contacts: List<DeviceContact>,
        knownPeople: List<KnownPersonEntity>,
        skipContactsForQueries: Set<String> = emptySet()
    ): NameResolution {
        val clean = query.trim().removePrefix("@").trim()
        val lower = clean.lowercase(Locale.ROOT)
        if (clean.isBlank()) return NameResolution.Unknown(query)

        // 1. Check Saved Known People & Nicknames first (exact match on displayName, first name if unique, or any nickname)
        knownPeople.firstOrNull { person ->
            person.nicknameList().any { it.equals(clean, ignoreCase = true) }
        }?.let { matched ->
            return NameResolution.Known(query = clean, person = matched, matchedViaNickname = true)
        }

        knownPeople.firstOrNull { person ->
            person.displayName.equals(clean, ignoreCase = true)
        }?.let { matched ->
            return NameResolution.Known(query = clean, person = matched, matchedViaNickname = false)
        }

        // 2. Search Device Contacts
        if (lower !in skipContactsForQueries) {
            val candidates = searchContacts(clean, contacts)
            if (candidates.isNotEmpty()) {
                return NameResolution.ContactCandidates(query = clean, candidates = candidates)
            }
        }

        // 3. Unknown — ask the user who this is or if it is a nickname
        return NameResolution.Unknown(query = clean)
    }

    fun searchContacts(query: String, contacts: List<DeviceContact>, limit: Int = 5): List<DeviceContact> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.length < 2 || contacts.isEmpty()) return emptyList()

        return contacts.mapNotNull { contact ->
            val score = scoreContactMatch(q, contact.displayName)
            if (score > 0) contact to score else null
        }
            .sortedWith(compareByDescending<Pair<DeviceContact, Int>> { it.second }.thenBy { it.first.displayName })
            .take(limit)
            .map { it.first }
    }

    private fun scoreContactMatch(queryLower: String, displayName: String): Int {
        val nameLower = displayName.trim().lowercase(Locale.ROOT)
        if (nameLower.isBlank()) return 0
        if (nameLower == queryLower) return 100

        val words = nameLower.split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (words.any { it == queryLower }) return 90
        if (words.any { it.startsWith(queryLower) }) return 75
        if (queryLower.length >= 3 && nameLower.contains(queryLower)) return 55
        if (queryLower.length >= 4 && words.any { it.length >= 4 && levenshtein(queryLower, it) <= 1 }) {
            return 40
        }
        return 0
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }
}
