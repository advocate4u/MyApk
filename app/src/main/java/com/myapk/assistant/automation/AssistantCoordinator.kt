package com.myapk.assistant.automation

/**
 * Single local understanding boundary used by every assistant entry point.
 *
 * This intentionally does not claim general conversational understanding: only commands
 * explicitly supported by LocalCommandRouter can proceed to the action review stage.
 */
sealed interface AssistantUnderstanding {
    data class Ready(val request: ParsedAssistantCommand) : AssistantUnderstanding
    data class NeedsDetails(val prompt: String) : AssistantUnderstanding
    data object Unsupported : AssistantUnderstanding
    data object InvalidInput : AssistantUnderstanding
}

object AssistantCoordinator {
    fun understand(input: String): AssistantUnderstanding {
        val normalized = input.trim()
        if (normalized.isEmpty() || normalized.length > 1000) {
            return AssistantUnderstanding.InvalidInput
        }

        val parsed = LocalCommandRouter.parse(normalized)
            ?: return AssistantUnderstanding.Unsupported

        return when (val command = parsed.command) {
            is AssistantCommand.OpenDialer ->
                if (command.phoneNumber.isNullOrBlank() && command.contactName.isNullOrBlank()) {
                    AssistantUnderstanding.NeedsDetails("Who would you like to call? Say a saved contact's name.")
                } else AssistantUnderstanding.Ready(parsed)

            is AssistantCommand.ComposeSms ->
                if (command.phoneNumber.isNullOrBlank() && command.contactName.isNullOrBlank()) {
                    AssistantUnderstanding.NeedsDetails("Who should receive the message? Say a saved contact's name.")
                } else AssistantUnderstanding.Ready(parsed)

            is AssistantCommand.SetAlarm -> AssistantUnderstanding.Ready(parsed)
            is AssistantCommand.OpenSecretary ->
                if (command.instruction.isBlank()) AssistantUnderstanding.NeedsDetails("What should I add to your schedule?")
                else AssistantUnderstanding.Ready(parsed)
            is AssistantCommand.OpenPhoneControl ->
                if (command.instruction.isBlank()) AssistantUnderstanding.NeedsDetails("Which phone setting should I open?")
                else AssistantUnderstanding.Ready(parsed)
            AssistantCommand.OpenCalendar,
            AssistantCommand.OpenWifiSettings,
            AssistantCommand.OpenBluetoothSettings,
            AssistantCommand.OpenInternetSettings -> AssistantUnderstanding.Ready(parsed)
        }
    }
}
