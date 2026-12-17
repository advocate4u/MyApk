package com.myapk.assistant.security
enum class ActionRisk { READ_ONLY, REVERSIBLE, SENSITIVE, DESTRUCTIVE }
enum class ApprovalDecision { ALLOW, REQUIRE_CONFIRMATION }
object ConfirmationEngine {
 fun decision(risk: ActionRisk): ApprovalDecision = when (risk) {
  ActionRisk.READ_ONLY, ActionRisk.REVERSIBLE -> ApprovalDecision.ALLOW
  ActionRisk.SENSITIVE, ActionRisk.DESTRUCTIVE -> ApprovalDecision.REQUIRE_CONFIRMATION
 }
}