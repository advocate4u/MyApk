package com.myapk.assistant.security
import org.junit.Assert.assertEquals
import org.junit.Test
class KeyInvalidationRecoveryTest {
 private val policy = KeyInvalidationRecovery()
 @Test fun validKeyKeepsData() = assertEquals(KeyRecoveryResult.KEY_USABLE, policy.evaluate(true, true))
 @Test fun invalidatedKeyWithCiphertextRequiresReset() = assertEquals(KeyRecoveryResult.RESET_REQUIRED, policy.evaluate(false, true))
 @Test fun noCiphertextNeedsNoReset() = assertEquals(KeyRecoveryResult.KEY_USABLE, policy.evaluate(false, false))
}