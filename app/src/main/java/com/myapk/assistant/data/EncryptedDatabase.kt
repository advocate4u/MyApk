package com.myapk.assistant.data

import android.content.Context
import android.util.Base64
import com.myapk.assistant.security.KeystoreAesGcm
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.File
import java.security.SecureRandom

/** SQLCipher database; its random passphrase is wrapped by Android Keystore AES-GCM. */
class EncryptedDatabase(
    context: Context,
    private val crypto: KeystoreAesGcm = KeystoreAesGcm()
) {
    private val databaseFile = File(context.noBackupFilesDir, "myassist-v1.db")

    fun open(): SQLiteDatabase {
        System.loadLibrary("sqlcipher")
        databaseFile.parentFile?.mkdirs()
        return SQLiteDatabase.openOrCreateDatabase(
            databaseFile,
            databasePassphrase(),
            null,
            null,
            null
        )
    }

    private fun databasePassphrase(): ByteArray {
        val wrappedFile = File(databaseFile.parentFile, "myassist-db-key.enc")
        if (wrappedFile.exists()) {
            // Preserve the wrapped key on Keystore invalidation; never overwrite it with a new key.
            return crypto.decrypt(wrappedFile.readText(Charsets.UTF_8)).toByteArray(Charsets.UTF_8)
        }
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val raw = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val wrapped = crypto.encrypt(raw)
        val temporary = File(wrappedFile.parentFile, wrappedFile.name + ".tmp")
        temporary.writeText(wrapped, Charsets.UTF_8)
        if (!temporary.renameTo(wrappedFile)) {
            temporary.delete()
            throw IllegalStateException("Unable to persist encrypted database key")
        }
        return raw.toByteArray(Charsets.UTF_8)
    }
}
