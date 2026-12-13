package com.example.domain

/**
 * Explicit, local-first action intents accepted from Petrichor chat.
 * Only clear memory-capture language is converted into a write.
 */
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
