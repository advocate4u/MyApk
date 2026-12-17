package com.myapk.assistant.security

import android.content.Context
import com.myapk.assistant.data.EncryptedDatabase
import net.zetetic.database.sqlcipher.SQLiteDatabase

/** Opens the app's encrypted DB and supplies its durable, hash-verified audit log. */
class SecurityStore(context: Context) : AutoCloseable {
    private val database: SQLiteDatabase = EncryptedDatabase(context.applicationContext).open()
    val auditLog: AuditLog = AuditLog(SqlCipherAuditLogPersistence(database))
    override fun close() = database.close()
}
