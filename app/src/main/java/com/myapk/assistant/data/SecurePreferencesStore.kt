package com.myapk.assistant.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.myapk.assistant.security.KeystoreAesGcm
import kotlinx.coroutines.flow.first

private val Context.myAssistSecureStore by preferencesDataStore(name = "myassist_secure_v1")

/** DataStore persists ciphertext only; AES-GCM is applied before values reach disk. */
class SecurePreferencesStore(
    private val context: Context,
    private val crypto: KeystoreAesGcm = KeystoreAesGcm()
) {
    private val payload = stringPreferencesKey("encrypted_payload")

    suspend fun write(value: String) {
        context.myAssistSecureStore.edit { it[payload] = crypto.encrypt(value) }
    }

    suspend fun resetAfterUserConfirmation() {
        context.myAssistSecureStore.edit { it.remove(payload) }
        crypto.deleteKey()
    }

    suspend fun readOrNull(): String? {
        val encrypted = context.myAssistSecureStore.data.first()[payload] ?: return null
        return try {
            crypto.decrypt(encrypted)
        } catch (error: Exception) {
            // Never delete unreadable ciphertext: preserve it for explicit recovery/reset.
            throw SecureStoreRecoveryRequiredException(
                "Encrypted settings cannot be opened. Explicit recovery/reset is required.",
                error
            )
        }
    }
}

class SecureStoreRecoveryRequiredException(message: String, cause: Throwable) : Exception(message, cause)
