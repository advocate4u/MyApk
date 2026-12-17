package com.myapk.assistant

/**
 * Small deterministic parser for secretary voice commands. It extracts only a title,
 * an explicitly spoken relative day and a clock time; it never creates an event.
 * The user still reviews the fields and confirms creation in the calendar app.
 */
data class ParsedSecretaryInstruction(
    val title: String,
    val dayOffset: Int?,
    val hourOfDay: Int?,
    val minute: Int?
)

object SecretaryInstructionParser {
    private val clock24 = Regex("""(?i)\b(?:at\s+)?(\d{1,2}):(\d{2})\s*(am|pm)?\b""")
    private val clock12 = Regex("""(?i)\bat\s+(\d{1,2})\s*(am|pm)\b""")
    private val hindiClock = Regex("""(?:(सुबह|दोपहर|शाम|रात)\s*)?(\d{1,2})(?::(\d{2}))?\s*(सुबह|दोपहर|शाम|रात)?\s*बजे""")

    fun parse(input: String): ParsedSecretaryInstruction {
        var title = input.trim()
        var dayOffset: Int? = null
        if (Regex("""(?i)(?<![\\p{L}\\p{N}])(tomorrow|कल)(?![\\p{L}\\p{N}])""").containsMatchIn(title)) dayOffset = 1
        else if (Regex("""(?i)(?<![\\p{L}\\p{N}])(today|आज)(?![\\p{L}\\p{N}])""").containsMatchIn(title)) dayOffset = 0

        var hour: Int? = null
        var minute: Int? = null
        val match24 = clock24.find(title)
        val match12 = if (match24 == null) clock12.find(title) else null
        val matchHindi = if (match24 == null && match12 == null) hindiClock.find(title) else null
        when {
            match24 != null -> {
                val rawHour = match24.groupValues[1].toIntOrNull()
                val rawMinute = match24.groupValues[2].toIntOrNull()
                val meridiem = match24.groupValues[3].lowercase()
                if (rawHour != null && rawMinute != null && rawMinute in 0..59) {
                    val normalized = when (meridiem) {
                        "am" -> if (rawHour in 1..12) rawHour % 12 else -1
                        "pm" -> if (rawHour in 1..12) rawHour % 12 + 12 else -1
                        else -> rawHour
                    }
                    if (normalized in 0..23) { hour = normalized; minute = rawMinute }
                }
                title = title.replaceRange(match24.range, " ")
            }
            match12 != null -> {
                val rawHour = match12.groupValues[1].toIntOrNull()
                if (rawHour != null && rawHour in 1..12) {
                    hour = if (match12.groupValues[2].equals("pm", true)) rawHour % 12 + 12 else rawHour % 12
                    minute = 0
                }
                title = title.replaceRange(match12.range, " ")
            }
            matchHindi != null -> {
                val rawHour = matchHindi.groupValues[2].toIntOrNull()
                val rawMinute = matchHindi.groupValues[3].toIntOrNull() ?: 0
                val period = matchHindi.groupValues[4].ifBlank { matchHindi.groupValues[1] }
                if (rawHour != null && rawMinute in 0..59) {
                    val normalized = when (period) {
                        "सुबह" -> if (rawHour in 1..12) rawHour % 12 else -1
                        "दोपहर", "शाम", "रात" -> if (rawHour in 1..12) rawHour % 12 + 12 else -1
                        else -> rawHour
                    }
                    if (normalized in 0..23) { hour = normalized; minute = rawMinute }
                }
                title = title.replaceRange(matchHindi.range, " ")
            }
        }

        title = title.replace(Regex("""(?i)(?<![\\p{L}\\p{N}])(tomorrow|today|कल|आज)(?![\\p{L}\\p{N}])"""), " ")
        title = title.replace(
            Regex("""(?i)^\s*(please\s+)?(remind\s+me\s+to|remind\s+me|set\s+(?:a\s+)?reminder\s+(?:to|for)?|create\s+(?:a\s+)?reminder\s+(?:to|for)?|schedule\s+(?:a\s+)?meeting(?:\s+with)?|create\s+(?:a\s+)?meeting(?:\s+with)?)\s*"""),
            ""
        )
        title = title.replace(Regex("""^\s*(मुझे\s+)?(याद\s+दिलाओ|रिमाइंडर\s+(?:सेट\s+करो|लगाओ))\s*"""), "")
        title = title.replace(Regex("""[\s,;:.-]+$"""), "").trim()
        if (title.isBlank()) title = input.trim()
        return ParsedSecretaryInstruction(title.take(160), dayOffset, hour, minute)
    }
}
