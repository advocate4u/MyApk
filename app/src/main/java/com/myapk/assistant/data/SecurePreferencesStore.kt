package com.myapk.assistant.data
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.myapk.assistant.security.KeystoreAesGcm
import kotlinx.coroutines.flow.first
private val Context.myAssistSecureStore by preferencesDataStore(name = "myassist_secure_v1")
/** DataStore persists ciphertext only; encryption is applied before persistence. */
class SecurePreferencesStore(private val context: Context, private val crypto: KeystoreAesGcm = KeystoreAesGcm()) {
 private val payload = stringPreferencesKey("encrypted_payload")
 suspend fun write(value: String) { context.myAssistSecureStore.edit { it[payload] = crypto.encrypt(value) } }
 suspend fun readOrNull(): String? {
  val encrypted = context.myAssistSecureStore.data.first()[payload] ?: return null
  return try { crypto.decrypt(encrypted) } catch (error: Exception) {
   context.myAssistSecureStore.edit { it.remove(payload) }
   throw SecureStoreRecoveryRequiredException("Encrypted settings cannot be opened. Explicit reset/recovery is required.", error)
  }
 }
}
class SecureStoreRecoveryRequiredException(message: String, cause: Throwable) : Exception(message, cause)