package com.myapk.assistant.security

enum class ActionDispatchResult {
    EXECUTED, CONFIRMATION_REQUIRED, BLOCKED_UNTRUSTED_ORIGIN, CANCELLED
}

/** Mandatory policy gate: document text and model output can never invoke the executor. */
class ActionDispatcher(private val auditLog: AuditLog) {
    fun dispatch(
        action: ProposedAction,
        risk: ActionRisk,
        userConfirmed: Boolean = false,
        execute: () -> Unit
    ): ActionDispatchResult {
        if (!PromptInjectionFirewall.mayDispatch(action)) {
            auditLog.append("ACTION_BLOCKED_UNTRUSTED_ORIGIN:${safeName(action.name)}")
            return ActionDispatchResult.BLOCKED_UNTRUSTED_ORIGIN
        }
        if (ConfirmationEngine.decision(risk) == ApprovalDecision.REQUIRE_CONFIRMATION && !userConfirmed) {
            auditLog.append("ACTION_CONFIRMATION_REQUIRED:${safeName(action.name)}")
            return ActionDispatchResult.CONFIRMATION_REQUIRED
        }
        if (risk == ActionRisk.SENSITIVE || risk == ActionRisk.DESTRUCTIVE) {
            auditLog.append("ACTION_USER_CONFIRMED:${safeName(action.name)}")
        }
        try {
            execute()
        } catch (error: Exception) {
            auditLog.append("ACTION_FAILED:${safeName(action.name)}")
            throw error
        }
        auditLog.append("ACTION_EXECUTED:${safeName(action.name)}")
        return ActionDispatchResult.EXECUTED
    }

    private fun safeName(name: String): String =
        name.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(64).ifBlank { "UNNAMED" }
}
