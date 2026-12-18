package com.myapk.assistant.automation

/**
 * Deterministic, offline command classification. This class never executes Android actions.
 * The caller must show the parsed proposal and route it through ActionDispatcher before
 * handing control to an Android system app. Unknown or ambiguous speech is rejected.
 */
sealed interface AssistantCommand {
    data class OpenDialer(val phoneNumber: String?, val contactName: String? = null) : AssistantCommand
    data class ComposeSms(val phoneNumber: String?, val message: String?, val contactName: String? = null) : AssistantCommand
    data object OpenCalendar : AssistantCommand
    data class OpenSecretary(val instruction: String) : AssistantCommand
    data class OpenPhoneControl(val instruction: String) : AssistantCommand
    data class SetAlarm(val hour: Int, val minute: Int, val label: String?) : AssistantCommand
    data object OpenWifiSettings : AssistantCommand
    data object OpenBluetoothSettings : AssistantCommand
    data object OpenInternetSettings : AssistantCommand
}

enum class CommandRisk { REVERSIBLE, SENSITIVE }

data class ParsedAssistantCommand(
    val command: AssistantCommand,
    val risk: CommandRisk,
    val requiresUserReview: Boolean = true
)

object LocalCommandRouter {
    private val phonePattern = Regex("""(?<!\w)(?:\+?\d[\d -]{7,}\d)(?!\w)""")
    private val alarmPattern = Regex("""(?:set\s+(?:an?\s+)?)?(?:alarm|wake me|अलार्म|जगा(?:ना| देना)?)\s*(?:at|for|को|बजे)?\s*(\d{1,2}):(\d{2})\s*(am|pm)?""", RegexOption.IGNORE_CASE)

    private fun extractContactName(raw: String, number: String?, message: String?): String? {
        if (number != null) return null
        var candidate = raw.trim()
        candidate = candidate.replace(
            Regex("""(?i)^(please\s+)?(send\s+)?(a\s+)?(text\s+message|text|sms|message|call|phone|dial)\s+(to\s+)?"""),
            ""
        )
        candidate = candidate.replace(Regex("""(?i)\s+(saying|message|मैसेज)\s*[:,-]?.*$"""), "")
        candidate = candidate.replace(Regex("""^मुझे\s+"""), "")
        candidate = candidate.replace(
            Regex("""^(कॉल|फोन|मैसेज|संदेश)\s*(करो|करना|भेजो)?\s*(को)?\s*"""),
            ""
        )
        candidate = candidate.replace(Regex("""\s+(कॉल|फोन|मैसेज)?\s*(करो|करना|भेजो)$"""), "")
        candidate = candidate.replace(Regex("""\s+को$"""), "")
        candidate = candidate.trim().trim(',', '.', ' ')
        return candidate.takeIf { it.isNotBlank() && it.length <= 80 && it != raw.trim() }
    }

    fun parse(input: String): ParsedAssistantCommand? {
        val raw = input.trim()
        if (raw.isEmpty() || raw.length > 1000) return null
        val text = raw.lowercase(java.util.Locale.ROOT)
        val number = phonePattern.find(raw)?.value?.replace(" ", "")?.replace("-", "")

        if (text.matches(Regex(""".*\b(open|show|launch)\s+(calendar|कैलेंडर)\b.*""")) ||
            text.contains("कैलेंडर खोल")) {
            return ParsedAssistantCommand(AssistantCommand.OpenCalendar, CommandRisk.REVERSIBLE)
        }
        // Explicit "open settings" requests should use their dedicated Android panel.
        // Toggle/device-management instructions continue to open MyAssist's control dashboard.
        if (text.matches(Regex(""".*\\b(open|show|launch)\\s+(?:the\\s+)?wi-?fi\\s+settings\\b.*""")) ||
            text.matches(Regex(""".*\\bwi-?fi\\s+settings\\b.*"""))) {
            return ParsedAssistantCommand(AssistantCommand.OpenWifiSettings, CommandRisk.REVERSIBLE)
        }
        if (text.matches(Regex(""".*\\b(open|show|launch)\\s+(?:the\\s+)?bluetooth\\s+settings\\b.*""")) ||
            text.matches(Regex(""".*\\bbluetooth\\s+settings\\b.*"""))) {
            return ParsedAssistantCommand(AssistantCommand.OpenBluetoothSettings, CommandRisk.REVERSIBLE)
        }
        if (text.matches(Regex(""".*\\b(open|show|launch)\\s+(?:the\\s+)?(?:mobile\\s+data|internet|wireless)\\s+settings\\b.*""")) ||
            text.matches(Regex(""".*\\b(?:mobile\\s+data|internet)\\s+settings\\b.*"""))) {
            return ParsedAssistantCommand(AssistantCommand.OpenInternetSettings, CommandRisk.REVERSIBLE)
        }
        if (text.contains("phone control") || text.contains("control center") ||
            text.contains("torch") || text.contains("flashlight") || text.contains("hotspot") ||
            text.contains("airplane mode") || text.contains("brightness") || text.contains("volume") ||
            text.contains("location settings") || text.contains("do not disturb") ||
            text.contains("battery saver") || text.contains("bluetooth") || text.contains("wi-fi") ||
            text.contains("connect device") || text.contains("connect to device") || text.contains("paired device") ||
            text.contains("new device") || text.contains("pair ") ||
            text.contains("wifi") || text.contains("mobile data") || text.contains("internet settings") ||
            text.contains("पेयर") || text.contains("डिवाइस जोड़") || text.contains("टॉर्च") ||
            text.contains("फ्लैशलाइट") || text.contains("हॉटस्पॉट") || text.contains("ब्राइटनेस") ||
            text.contains("वॉल्यूम") || text.contains("ब्लूटूथ") || text.contains("वाईफाई") ||
            text.contains("वाई फाई") || text.contains("मोबाइल डेटा") || text.contains("डेटा चालू") ||
            text.contains("डेटा बंद") || text.contains("एयरप्लेन") || text.contains("लोकेशन") ||
            text.contains("बैटरी सेवर") || text.contains("परेशान न करें")) {
            return ParsedAssistantCommand(AssistantCommand.OpenPhoneControl(raw), CommandRisk.REVERSIBLE)
        }
        if (text.contains("secretary") || text.contains("सेक्रेटरी") || text.contains("personal assistant") ||
            text.contains("schedule meeting") || text.contains("create meeting") ||
            text.contains("set reminder") || text.contains("create reminder") ||
            text.contains("याद दिलाओ") || text.contains("मीटिंग") || text.contains("रिमाइंडर")) {
            return ParsedAssistantCommand(AssistantCommand.OpenSecretary(raw), CommandRisk.REVERSIBLE)
        }
        alarmPattern.find(raw)?.let { match ->
            val hour = match.groupValues[1].toIntOrNull() ?: return null
            val minute = match.groupValues[2].toIntOrNull() ?: return null
            val meridiem = match.groupValues.getOrNull(3).orEmpty().lowercase(java.util.Locale.ROOT)
            val normalizedHour = when (meridiem) {
                "am" -> if (hour in 1..12) hour % 12 else return null
                "pm" -> if (hour in 1..12) (hour % 12) + 12 else return null
                else -> hour
            }
            if (normalizedHour !in 0..23 || minute !in 0..59) return null
            return ParsedAssistantCommand(
                AssistantCommand.SetAlarm(normalizedHour, minute, null),
                CommandRisk.SENSITIVE
            )
        }

        if (text == "sms" || text == "send sms" || text == "send a text" || text == "text" ||
            text.contains("sms") || text.contains("text message") || text.contains("message") ||
            text.startsWith("text ") || text.startsWith("send text ") || text.startsWith("send sms ") ||
            text.startsWith("sms ") || text.contains("संदेश") || text.contains("मैसेज")) {
            val message = Regex("""(?i)(?:saying|message|मैसेज)\s*[:,-]?\s*(.+)$""")
                .find(raw)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
            val recipient = extractContactName(raw, number, message)
            return ParsedAssistantCommand(
                AssistantCommand.ComposeSms(number, message, recipient),
                CommandRisk.SENSITIVE
            )
        }
        if (text == "call" || text == "phone" || text.contains("call ") || text.startsWith("dial ") ||
            text.contains("कॉल करो") || text.contains("फोन करो") || text.startsWith("call ") || text.startsWith("phone ")) {
            val recipient = extractContactName(raw, number, null)
            return ParsedAssistantCommand(AssistantCommand.OpenDialer(number, recipient), CommandRisk.SENSITIVE)
        }
        return null
    }
}
