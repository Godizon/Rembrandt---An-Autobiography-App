package com.example.domain

import org.json.JSONObject

sealed interface PetrichorActionIntent {
    data class CaptureMemory(val title: String, val body: String) : PetrichorActionIntent
    data class CreateReminder(val title: String, val triggerAtMillis: Long) : PetrichorActionIntent
    data class NeedsClarification(val question: String) : PetrichorActionIntent
}

object PetrichorActionRouter {
    private val capturePrefixes = listOf(
        Regex("""^\s*remember(?:\s+that)?\s*[:,]?\s*""", RegexOption.IGNORE_CASE),
        Regex("""^\s*save\s+(?:this|that)\s+(?:as\s+)?(?:a\s+)?memory\s*[:,]?\s*""", RegexOption.IGNORE_CASE),
        Regex("""^\s*(?:add|save)\s+(?:this|that)\s+to\s+(?:my\s+)?memories\s*[:,]?\s*""", RegexOption.IGNORE_CASE),
        Regex("""^\s*make\s+a\s+note(?:\s+that)?\s*[:,]?\s*""", RegexOption.IGNORE_CASE)
    )

    fun buildClassificationPrompt(userText: String, nowMillis: Long = System.currentTimeMillis(), timeZone: String = java.util.TimeZone.getDefault().id): String = """
        You are Petrichor's action-intent classifier inside a private Android journal app.
        Decide whether the user's message explicitly asks the app to save a memory/note or create a time-based reminder.
        Current epoch milliseconds: $nowMillis
        User device time zone: $timeZone
        For an explicit reminder request with a clearly resolvable future date AND time, return:
        {"action":"create_reminder","title":"short reminder text","triggerAtMillis":${nowMillis + 3_600_000L}}
        Convert the requested local date/time into epoch milliseconds using the supplied device time zone.
        Do not guess missing or vague times such as tomorrow morning, later, or next week. For those return:
        {"action":"needs_clarification","question":"Ask one concise question for the missing date or time"}.
        Return ONLY one JSON object, with no markdown or explanation.
        For an explicit save-memory request, return:
        {"action":"capture_memory","title":"short title","body":"the information to remember"}
        For every other request, including questions, non-reminder commands, or ambiguous statements, return:
        {"action":"chat"}
        Never infer that a fact should be saved merely because the user stated it.
        Do not invent or rewrite facts. Preserve the user's meaning.
        User message: ${JSONObject.quote(userText)}
    """.trimIndent()

    fun parseModelDecision(raw: String): PetrichorActionIntent? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching {
            val json = JSONObject(raw.substring(start, end + 1))
            when (json.optString("action").lowercase()) {
                "create_reminder" -> {
                    val title = json.optString("title").trim()
                    val triggerAt = json.optLong("triggerAtMillis", 0L)
                    val now = System.currentTimeMillis()
                    if (title.isBlank() || triggerAt <= now + 30_000L || triggerAt > now + 366L * 24 * 60 * 60 * 1000) return null
                    return PetrichorActionIntent.CreateReminder(title, triggerAt)
                }
                "needs_clarification" -> {
                    val question = json.optString("question").trim()
                    if (question.isBlank()) return null
                    return PetrichorActionIntent.NeedsClarification(question)
                }
                "capture_memory" -> Unit
                else -> return null
            }
            val body = json.optString("body").trim()
            if (body.isBlank()) return null
            val title = json.optString("title").trim().ifBlank {
                body.lineSequence().first().take(72)
            }.take(72)
            PetrichorActionIntent.CaptureMemory(title, body)
        }.getOrNull()
    }

    fun mayBeActionRequest(rawText: String): Boolean {
        val text = rawText.trim()
        if (text.isBlank()) return false
        val explicitActionPatterns = listOf(
            Regex("""^(please\\s+)?(remember|save|store|keep)\\b""", RegexOption.IGNORE_CASE),
            Regex("""^(please\\s+)?(add|put)\\b.*\\b(memories|memory|notes|note)\\b""", RegexOption.IGNORE_CASE),
            Regex("""^(please\\s+)?(make|create|set|schedule)\\b.*\\b(reminder|remind)\\b""", RegexOption.IGNORE_CASE),
            Regex("""^remind\\s+me\\b""", RegexOption.IGNORE_CASE)
        )
        return explicitActionPatterns.any { it.containsMatchIn(text) }
    }

    fun parse(rawText: String): PetrichorActionIntent? {
        val input = rawText.trim()
        if (input.isBlank()) return null
        val prefix = capturePrefixes.firstOrNull { it.containsMatchIn(input) } ?: return null
        val body = prefix.replaceFirst(input, "").trim().trimEnd('.', '!', '?', ' ')
        if (body.isBlank()) return null
        val title = body.lineSequence().first().take(72).trim()
            .trimEnd(',', ':', ';').ifBlank { "Memory from Petrichor" }
        return PetrichorActionIntent.CaptureMemory(title = title, body = body)
    }
}
