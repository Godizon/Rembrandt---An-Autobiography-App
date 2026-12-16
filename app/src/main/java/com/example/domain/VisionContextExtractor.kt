package com.example.domain

/**
 * Turns a raw OCR frame into a compact, deterministic description of the visible screen.
 * It never invents content: every extracted line is copied from OCR output.
 */
data class VisionScreenContext(
    val screenType: String,
    val heading: String?,
    val sections: List<VisionTextSection>,
    val keyDetails: List<String>,
    val cleanedText: String
)

data class VisionTextSection(
    val title: String,
    val lines: List<String>
)

object VisionContextExtractor {
    private val chromePatterns = listOf(
        Regex("""^\d{1,2}:\d{2}$"""),
        Regex("""^(?:\d{1,3}%|\d+(?:\.\d+)?\s*(?:KB/s|MB/s))$""", RegexOption.IGNORE_CASE),
        Regex("""^(?:5G\+?|LTE|4G|Wi-?Fi|VoLTE|VoNR|Bluetooth)$""", RegexOption.IGNORE_CASE),
        Regex("""^(?:battery|signal|notifications?)$""", RegexOption.IGNORE_CASE),
        Regex("""^(?:home|back|recent apps|overview)$""", RegexOption.IGNORE_CASE)
    )

    private val dateOrTime = Regex(
        """\b(?:today|tomorrow|yesterday|\d{1,2}[/-]\d{1,2}(?:[/-]\d{2,4})?|\d{1,2}:\d{2}\s*(?:am|pm)?|(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\s+\d{1,2})\b""",
        RegexOption.IGNORE_CASE
    )
    private val money = Regex("""(?:₹|\$|€|£)\s?\d[\d,]*(?:\.\d{1,2})?""")
    private val emailAddress = Regex("""\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}\b""", RegexOption.IGNORE_CASE)
    private val url = Regex("""\b(?:https?://|www\.)\S+""", RegexOption.IGNORE_CASE)

    fun extract(rawText: String): VisionScreenContext {
        val lines = rawText
            .replace("\r", "\n")
            .lineSequence()
            .map { it.replace(Regex("""\s+"""), " ").trim() }
            .filter { it.isNotBlank() }
            .filterNot { line -> chromePatterns.any { it.matches(line) } }
            .fold(mutableListOf<String>()) { result, line ->
                if (result.lastOrNull()?.equals(line, ignoreCase = true) != true) result.add(line)
                result
            }
            .take(100)

        val cleaned = lines.joinToString("\n")
        val screenType = classify(cleaned)
        val heading = lines.firstOrNull()?.takeIf { it.length in 3..100 }
        val sections = mutableListOf<VisionTextSection>()
        var currentTitle = "Visible content"
        var currentLines = mutableListOf<String>()

        fun flush() {
            if (currentLines.isNotEmpty()) {
                sections += VisionTextSection(currentTitle, currentLines.toList())
                currentLines = mutableListOf()
            }
        }

        lines.drop(if (heading == null) 0 else 1).forEach { line ->
            val isHeading = line.length <= 48 &&
                !line.endsWith(".") &&
                !line.endsWith("?") &&
                !line.endsWith("!") &&
                (line == line.uppercase() || line.endsWith(":") || line.length <= 24)
            if (isHeading && currentLines.isNotEmpty()) {
                flush()
                currentTitle = line.trimEnd(':')
            } else if (isHeading && currentLines.isEmpty()) {
                currentTitle = line.trimEnd(':')
            } else {
                currentLines += line
            }
        }
        flush()
        if (sections.isEmpty() && lines.isNotEmpty()) {
            sections += VisionTextSection("Visible content", lines.drop(1).ifEmpty { lines }.take(12))
        }

        val details = buildList<String> {
            lines.forEach { line ->
                listOf(money, emailAddress, url, dateOrTime).forEach { pattern ->
                    pattern.findAll(line).forEach { match ->
                        val value = match.value.trim().trimEnd('.', ',', ';')
                        if (value.isNotBlank() && none { it.equals(value, ignoreCase = true) }) add(value)
                    }
                }
            }
        }.take(12)

        return VisionScreenContext(
            screenType = screenType,
            heading = heading,
            sections = sections.take(8),
            keyDetails = details,
            cleanedText = cleaned.take(6000)
        )
    }

    private fun classify(text: String): String {
        val value = text.lowercase()
        return when {
            listOf("inbox", "from:", "to:", "subject:", "unsubscribe").count { it in value } >= 2 -> "Email"
            listOf("reply", "message", "chat", "typing").count { it in value } >= 2 -> "Conversation"
            listOf("cart", "checkout", "order", "payment").count { it in value } >= 2 -> "Shopping or payment"
            listOf("settings", "permissions", "display", "sound").count { it in value } >= 2 -> "Settings"
            listOf("http://", "https://", "www.", "search").count { it in value } >= 2 -> "Web page"
            else -> "Screen"
        }
    }
}
