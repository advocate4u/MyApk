package com.myapk.assistant.data
import android.content.Context
import android.util.Base64
import com.myapk.assistant.security.KeystoreAesGcm
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.File
import java.security.SecureRandom

/** SQLCipher database; its random passphrase is wrapped by Android Keystore AES-GCM. */
class EncryptedDatabase(context: Context, private val crypto: KeystoreAesGcm = KeystoreAesGcm()) {
 private val databaseFile = File(context.noBackupFilesDir, "myassist-v1.db")
 fun open(): SQLiteDatabase {
  System.loadLibrary("sqlcipher")
  databaseFile.parentFile?.mkdirs()
  val database = SQLiteDatabase.openOrCreateDatabase(databaseFile, databasePassphrase(), null, null, null)
  try { migrate(database); return database } catch (error: Exception) { database.close(); throw error }
 }
 private fun migrate(database: SQLiteDatabase) {
  val version = database.version
  require(version <= DATABASE_VERSION) { "Database version $version is newer than supported version $DATABASE_VERSION" }
  if (version == DATABASE_VERSION) return
  database.beginTransaction()
  try {
   if (version < 1) {
    database.execSQL("CREATE TABLE IF NOT EXISTS assistant_audit (sequence INTEGER PRIMARY KEY, event TEXT NOT NULL, previous_hash TEXT NOT NULL, hash TEXT NOT NULL)")
    database.execSQL("CREATE TABLE IF NOT EXISTS assistant_metadata (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
   }
   database.version = DATABASE_VERSION
   database.setTransactionSuccessful()
  } finally { database.endTransaction() }
 }
 private fun databasePassphrase(): ByteArray {
  val wrappedFile = File(databaseFile.parentFile, "myassist-db-key.enc")
  if (wrappedFile.exists()) return crypto.decrypt(wrappedFile.readText(Charsets.UTF_8)).toByteArray(Charsets.UTF_8)
  val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
  val raw = Base64.encodeToString(bytes, Base64.NO_WRAP)
  val temporary = File(wrappedFile.parentFile, wrappedFile.name + ".tmp")
  temporary.writeText(crypto.encrypt(raw), Charsets.UTF_8)
  if (!temporary.renameTo(wrappedFile)) { temporary.delete(); throw IllegalStateException("Unable to persist encrypted database key") }
  return raw.toByteArray(Charsets.UTF_8)
 }
 companion object { private const val DATABASE_VERSION = 1 }
}
