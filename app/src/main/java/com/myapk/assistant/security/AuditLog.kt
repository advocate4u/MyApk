package com.myapk.assistant.security
import java.security.MessageDigest
data class AuditEntry(val sequence: Long, val event: String, val previousHash: String, val hash: String)
class AuditLog {
 private val entries = mutableListOf<AuditEntry>()
 @Synchronized fun append(event: String): AuditEntry {
  require(event.isNotBlank())
  val previous = entries.lastOrNull()?.hash ?: GENESIS
  val sequence = entries.size.toLong() + 1
  return AuditEntry(sequence, event, previous, digest("$sequence|$event|$previous")).also(entries::add)
 }
 @Synchronized fun snapshot(): List<AuditEntry> = entries.toList()
 @Synchronized fun isIntact(): Boolean = AuditLogVerifier.verify(entries)
 private fun digest(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
 companion object { const val GENESIS = "MYASSIST-AUDIT-GENESIS-v1" }
}
object AuditLogVerifier {
 fun verify(entries: List<AuditEntry>): Boolean {
  var previous = AuditLog.GENESIS
  entries.forEachIndexed { index, entry ->
   if (entry.sequence != index + 1L || entry.previousHash != previous) return false
   val canonical = entry.sequence.toString() + "|" + entry.event + "|" + previous
   val expected = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
   if (entry.hash != expected) return false
   previous = entry.hash
  }
  return true
 }
}