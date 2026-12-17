package com.myapk.assistant.security

import android.content.ContentValues
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.security.MessageDigest

interface AuditLogPersistence {
    fun readAll(): List<AuditEntry>
    fun append(entry: AuditEntry)
}

/** SQLCipher-backed append-only audit history. The caller supplies an already-keyed DB. */
class SqlCipherAuditLogPersistence(private val database: SQLiteDatabase) : AuditLogPersistence {
    init {
        database.execSQL(
            "CREATE TABLE IF NOT EXISTS assistant_audit (" +
                "sequence INTEGER PRIMARY KEY, event TEXT NOT NULL, previous_hash TEXT NOT NULL, hash TEXT NOT NULL)"
        )
    }

    override fun readAll(): List<AuditEntry> {
        val result = mutableListOf<AuditEntry>()
        database.rawQuery(
            "SELECT sequence, event, previous_hash, hash FROM assistant_audit ORDER BY sequence",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += AuditEntry(
                    cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getString(3)
                )
            }
        }
        return result
    }

    override fun append(entry: AuditEntry) {
        database.execSQL(
            "INSERT INTO assistant_audit(sequence,event,previous_hash,hash) VALUES(?,?,?,?)",
            arrayOf(entry.sequence, entry.event, entry.previousHash, entry.hash)
        )
    }
}

data class AuditEntry(val sequence: Long, val event: String, val previousHash: String, val hash: String)

class AuditLog(private val persistence: AuditLogPersistence? = null) {
    private val entries = mutableListOf<AuditEntry>()

    init {
        persistence?.let { entries.addAll(it.readAll()) }
        require(AuditLogVerifier.verify(entries)) { "Stored audit log integrity check failed" }
    }

    @Synchronized fun append(event: String): AuditEntry {
        require(event.isNotBlank())
        check(AuditLogVerifier.verify(entries)) { "Audit history has been tampered with" }
        val previous = entries.lastOrNull()?.hash ?: GENESIS
        val sequence = entries.size.toLong() + 1
        val entry = AuditEntry(sequence, event, previous, digest("$sequence|$event|$previous"))
        persistence?.append(entry)
        entries.add(entry)
        return entry
    }

    @Synchronized fun snapshot(): List<AuditEntry> = entries.toList()
    @Synchronized fun isIntact(): Boolean = AuditLogVerifier.verify(entries)

    private fun digest(value: String) = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    companion object { const val GENESIS = "MYASSIST-AUDIT-GENESIS-v1" }
}

object AuditLogVerifier {
    fun verify(entries: List<AuditEntry>): Boolean {
        var previous = AuditLog.GENESIS
        entries.forEachIndexed { index, entry ->
            if (entry.sequence != index + 1L || entry.previousHash != previous) return false
            val canonical = entry.sequence.toString() + "|" + entry.event + "|" + previous
            val expected = MessageDigest.getInstance("SHA-256")
                .digest(canonical.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            if (entry.hash != expected) return false
            previous = entry.hash
        }
        return true
    }
}
