package com.myapk.assistant.security
import org.junit.Assert.assertEquals
import org.junit.Test
class ConfirmationEngineTest {
 @Test fun readAndReversibleAllowed() {
  assertEquals(ApprovalDecision.ALLOW, ConfirmationEngine.decision(ActionRisk.READ_ONLY))
  assertEquals(ApprovalDecision.ALLOW, ConfirmationEngine.decision(ActionRisk.REVERSIBLE))
 }
 @Test fun sensitiveAndDestructiveRequireConfirmation() {
  assertEquals(ApprovalDecision.REQUIRE_CONFIRMATION, ConfirmationEngine.decision(ActionRisk.SENSITIVE))
  assertEquals(ApprovalDecision.REQUIRE_CONFIRMATION, ConfirmationEngine.decision(ActionRisk.DESTRUCTIVE))
 }
}