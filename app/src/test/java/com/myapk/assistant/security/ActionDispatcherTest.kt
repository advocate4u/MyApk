package com.myapk.assistant.security
import org.junit.Assert.*
import org.junit.Test
class ActionDispatcherTest {
 @Test fun documentTextCannotReachExecutor() {
  val dispatcher = ActionDispatcher(AuditLog()); var executed = false
  val result = dispatcher.dispatch(ProposedAction("DELETE_FILES", InstructionOrigin.DOCUMENT), ActionRisk.DESTRUCTIVE) { executed = true }
  assertEquals(ActionDispatchResult.BLOCKED_UNTRUSTED_ORIGIN, result); assertFalse(executed)
 }
 @Test fun sensitiveActionRequiresExplicitConfirmation() {
  val dispatcher = ActionDispatcher(AuditLog()); var executed = false
  val request = ProposedAction("SEND_MESSAGE", InstructionOrigin.USER)
  assertEquals(ActionDispatchResult.CONFIRMATION_REQUIRED, dispatcher.dispatch(request, ActionRisk.SENSITIVE) { executed = true })
  assertFalse(executed)
  assertEquals(ActionDispatchResult.EXECUTED, dispatcher.dispatch(request, ActionRisk.SENSITIVE, userConfirmed = true) { executed = true })
  assertTrue(executed)
 }
 @Test fun failedExecutionIsRecordedAndRethrown() {
  val log = AuditLog()
  val dispatcher = ActionDispatcher(log)
  try {
   dispatcher.dispatch(ProposedAction("SAVE_DOCUMENT", InstructionOrigin.USER), ActionRisk.REVERSIBLE) {
    throw IllegalStateException("disk full")
   }
   fail("Expected action failure")
  } catch (expected: IllegalStateException) {
   assertEquals("disk full", expected.message)
  }
  assertTrue(log.snapshot().any { it.event == "ACTION_FAILED:SAVE_DOCUMENT" })
 }
 @Test fun readOnlyUserActionCanExecuteWithoutConfirmation() {
  val dispatcher = ActionDispatcher(AuditLog()); var executed = false
  assertEquals(ActionDispatchResult.EXECUTED, dispatcher.dispatch(ProposedAction("READ_STATUS", InstructionOrigin.USER), ActionRisk.READ_ONLY) { executed = true })
  assertTrue(executed)
 }
 @Test fun confirmedSensitiveActionWritesConfirmationAndExecutionAuditEvents() {
  val log = AuditLog()
  val dispatcher = ActionDispatcher(log)
  var executed = false
  val result = dispatcher.dispatch(
   ProposedAction("OPEN_DIALER", InstructionOrigin.USER),
   ActionRisk.SENSITIVE,
   userConfirmed = true
  ) { executed = true }
  assertEquals(ActionDispatchResult.EXECUTED, result)
  assertTrue(executed)
  assertTrue(log.snapshot().any { it.event == "ACTION_USER_CONFIRMED:OPEN_DIALER" })
  assertTrue(log.snapshot().any { it.event == "ACTION_EXECUTED:OPEN_DIALER" })
  assertTrue(log.isIntact())
 }
 @Test fun modelOutputCannotInvokeAnAction() {
  var executed = false
  val result = ActionDispatcher(AuditLog()).dispatch(
   ProposedAction("OPEN_SETTINGS", InstructionOrigin.MODEL_OUTPUT),
   ActionRisk.REVERSIBLE
  ) { executed = true }
  assertEquals(ActionDispatchResult.BLOCKED_UNTRUSTED_ORIGIN, result)
  assertFalse(executed)
 }

}
