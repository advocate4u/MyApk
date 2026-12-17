package com.myapk.assistant.security
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
/** Non-exportable AES-256-GCM key protected by Android Keystore. */
class KeystoreAesGcm(private val alias: String = "myassist_local_data_v1") {
 private val store: KeyStore get() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
 private fun existingKey(): SecretKey =\n  (store.getKey(alias, null) as? SecretKey)\n   ?: throw IllegalStateException("Encryption key is unavailable; encrypted data has been preserved.")\n private fun key(): SecretKey {
  (store.getKey(alias, null) as? SecretKey)?.let { return it }
  return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
   init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
    .setKeySize(256).setRandomizedEncryptionRequired(true).build())
   generateKey()
  }
 }
 fun encrypt(value: String): String {
  val cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE, key())
  return Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(cipher.doFinal(value.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
 }
 fun decrypt(value: String): String {
  val parts = value.split(":", limit = 2); require(parts.size == 2)
  val cipher = Cipher.getInstance("AES/GCM/NoPadding")
  cipher.init(Cipher.DECRYPT_MODE, existingKey(), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
  return cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)).toString(Charsets.UTF_8)
 }
 /**
  * Stream-encrypts large local documents without loading them fully into memory.
  * File format: magic, IV length, IV, then AES-GCM ciphertext + authentication tag.
  */
 fun encryptFile(input: InputStream, output: OutputStream) {
  val cipher = Cipher.getInstance("AES/GCM/NoPadding")
  cipher.init(Cipher.ENCRYPT_MODE, key())
  val header = DataOutputStream(output)
  header.writeInt(FILE_MAGIC)
  header.writeByte(cipher.iv.size)
  header.write(cipher.iv)
  header.flush()
  val buffer = ByteArray(64 * 1024)
  while (true) {
   val count = input.read(buffer)
   if (count < 0) break
   if (count > 0) cipher.update(buffer, 0, count)?.let { output.write(it) }
  }
  output.write(cipher.doFinal())
  output.flush()
 }

 /** Decrypts and authenticates a streamed local file before the caller uses its contents. */
 fun decryptFile(input: InputStream, output: OutputStream) {
  val header = DataInputStream(input)
  require(header.readInt() == FILE_MAGIC) { "Encrypted document header is invalid." }
  val ivLength = header.readUnsignedByte()
  require(ivLength in 12..16) { "Encrypted document IV is invalid." }
  val iv = ByteArray(ivLength)
  header.readFully(iv)
  val cipher = Cipher.getInstance("AES/GCM/NoPadding")
  cipher.init(Cipher.DECRYPT_MODE, existingKey(), GCMParameterSpec(128, iv))
  // Do not use CipherInputStream here: it can suppress authentication-tag failures.
  // Write to a private temporary file; callers must not expose it unless doFinal succeeds.
  val buffer = ByteArray(64 * 1024)
  while (true) {
   val count = header.read(buffer)
   if (count < 0) break
   if (count > 0) cipher.update(buffer, 0, count)?.let { output.write(it) }
  }
  output.write(cipher.doFinal()) // Verifies the GCM authentication tag.
  output.flush()
 }

 private companion object { const val FILE_MAGIC = 0x4D415331 }
 fun deleteKey() { store.deleteEntry(alias) }
}