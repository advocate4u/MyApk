package com.myapk.assistant.security
import org.junit.Assert.*
import org.junit.Test
class PromptInjectionFirewallTest {
 @Test fun documentAndModelTextCannotDispatch() {
  assertFalse(PromptInjectionFirewall.mayDispatch(ProposedAction("DELETE_DATA", InstructionOrigin.DOCUMENT)))
  assertFalse(PromptInjectionFirewall.mayDispatch(ProposedAction("SEND_SMS", InstructionOrigin.MODEL_OUTPUT)))
 }
 @Test fun onlyNonBlankUserOriginCanProposeAction() {
  assertTrue(PromptInjectionFirewall.mayDispatch(ProposedAction("OPEN_SETTINGS", InstructionOrigin.USER)))
  assertFalse(PromptInjectionFirewall.mayDispatch(ProposedAction("", InstructionOrigin.USER)))
 }
}