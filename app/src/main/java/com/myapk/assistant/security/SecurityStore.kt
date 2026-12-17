package com.myapk.assistant.security

import android.content.Context
import com.myapk.assistant.data.EncryptedDatabase

/** Shared construction point ensures production audit events use the encrypted SQLCipher store. */
class SecurityStore(context: Context) {
    private val database = EncryptedDatabase(context.applicationContext).open()
    val auditLog: AuditLog = AuditLog(SqlCipherAuditLogPersistence(database))
}
