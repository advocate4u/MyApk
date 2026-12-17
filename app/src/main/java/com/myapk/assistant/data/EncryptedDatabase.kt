package com.myapk.assistant.data
import android.content.Context
import android.util.Base64
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.File
import java.security.SecureRandom
import com.myapk.assistant.security.KeystoreAesGcm
/** SQLCipher database; its random passphrase is wrapped by Android Keystore AES-GCM. */
class EncryptedDatabase(context: Context, private val crypto: KeystoreAesGcm = KeystoreAesGcm()) {
 private val databaseFile = File(context.noBackupFilesDir, "myassist-v1.db")
 fun open(): SQLiteDatabase {
  SQLiteDatabase.loadLibs(context)
  return SQLiteDatabase.openOrCreateDatabase(databaseFile, databasePassphrase(), null)
 }
 private fun databasePassphrase(): ByteArray {
  val wrappedFile = File(databaseFile.parentFile, "myassist-db-key.enc")
  if (wrappedFile.exists()) return crypto.decrypt(wrappedFile.readText()).toByteArray(Charsets.UTF_8)
  val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
  val raw = Base64.encodeToString(bytes, Base64.NO_WRAP)
  wrappedFile.writeText(crypto.encrypt(raw))
  return raw.toByteArray(Charsets.UTF_8)
 }
}