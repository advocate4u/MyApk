package com.myapk.assistant.security
import android.content.Context
import com.myapk.assistant.data.EncryptedDatabase
import net.zetetic.database.sqlcipher.SQLiteDatabase
/** Opens the encrypted DB and exposes mandatory security policy and persistent audit services. */
class SecurityStore(context: Context) : AutoCloseable {
 private val database: SQLiteDatabase = EncryptedDatabase(context.applicationContext).open()
 val auditLog: AuditLog = AuditLog(SqlCipherAuditLogPersistence(database))
 val actionDispatcher: ActionDispatcher = ActionDispatcher(auditLog)
 override fun close() = database.close()
}
