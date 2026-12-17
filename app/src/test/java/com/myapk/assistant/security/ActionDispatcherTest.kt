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
}
