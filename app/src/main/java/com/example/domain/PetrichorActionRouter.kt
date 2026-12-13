package com.example.domain

import org.json.JSONObject

sealed interface PetrichorActionIntent {
    data class CaptureMemory(val title: String, val body: String) : PetrichorActionIntent
}

object PetrichorActionRouter {
    private val capturePrefixes = listOf(
        Regex("""^\s*remember(?:\s+that)?\s*[:,]?\s*""", RegexOption.IGNORE_CASE),
        Regex("""^\s*save\s+(?:this|that)\s+(?:as\s+)?(?:a\s+)?memory\s*[:,]?\s*""", RegexOption.IGNORE_CASE),
        Regex("""^\s*(?:add|save)\s+(?:this|that)\s+to\s+(?:my\s+)?memories\s*[:,]?\s*""", RegexOption.IGNORE_CASE),
        Regex("""^\s*make\s+a\s+note(?:\s+that)?\s*[:,]?\s*""", RegexOption.IGNORE_CASE)
    )

    fun buildClassificationPrompt(userText: String): String = """
        You are Petrichor's action-intent classifier inside a private Android journal app.
        Decide whether the user's message explicitly asks the app to save information as a personal memory or note.
        Return ONLY one JSON object, with no markdown or explanation.
        For an explicit save-memory request, return:
        {"action":"capture_memory","title":"short title","body":"the information to remember"}
        For every other request, including questions, reminders, commands, or ambiguous statements, return:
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
            if (!json.optString("action").equals("capture_memory", ignoreCase = true)) return null
            val body = json.optString("body").trim()
            if (body.isBlank()) return null
            val title = json.optString("title").trim().ifBlank {
                body.lineSequence().first().take(72)
            }.take(72)
            PetrichorActionIntent.CaptureMemory(title, body)
        }.getOrNull()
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
