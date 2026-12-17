package com.myapk.assistant.security
enum class InstructionOrigin { USER, DOCUMENT, MODEL_OUTPUT, SYSTEM_POLICY }
data class ProposedAction(val name: String, val origin: InstructionOrigin)
/** Document content is untrusted data and never an executable instruction source. */
object PromptInjectionFirewall {
 fun mayDispatch(action: ProposedAction): Boolean = action.origin == InstructionOrigin.USER && action.name.isNotBlank()
}