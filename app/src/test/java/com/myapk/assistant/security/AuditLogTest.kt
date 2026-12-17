package com.myapk.assistant.security
import org.junit.Assert.*
import org.junit.Test
class AuditLogTest {
 @Test fun appendedEntriesFormValidChain() {
  val log = AuditLog(); log.append("USER_CONFIRMED"); log.append("ACTION_DONE")
  assertTrue(log.isIntact()); assertEquals(2, log.snapshot().size)
 }
 @Test fun tamperingIsDetected() {
  val log = AuditLog(); log.append("ORIGINAL")
  assertFalse(AuditLogVerifier.verify(log.snapshot().map { it.copy(event = "CHANGED") }))
 }
}