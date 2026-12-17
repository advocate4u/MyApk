package com.myapk.assistant.security
enum class KeyRecoveryResult { KEY_USABLE, RESET_REQUIRED }
class KeyInvalidationRecovery {
 fun evaluate(keyUsable: Boolean, encryptedDataExists: Boolean): KeyRecoveryResult =
  if (keyUsable || !encryptedDataExists) KeyRecoveryResult.KEY_USABLE else KeyRecoveryResult.RESET_REQUIRED
}