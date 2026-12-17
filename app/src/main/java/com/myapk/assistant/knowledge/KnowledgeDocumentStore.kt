package com.myapk.assistant.knowledge

import android.content.Context
import android.net.Uri
import com.myapk.assistant.security.KeystoreAesGcm
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/** App-private, streaming AES-GCM storage for imported Knowledge Studio documents. */
class KnowledgeDocumentStore(context: Context) {
    private val appContext = context.applicationContext
    private val crypto = KeystoreAesGcm("myassist_knowledge_files_v1")

    init {
        // Remove plaintext remnants left if Android terminated a previous extraction mid-task.
        appContext.cacheDir.listFiles { file -> file.name.startsWith("myassist-doc-") }
            ?.forEach { it.delete() }
    }

    fun importFromUri(uri: Uri, destination: File, maxBytes: Long = DEFAULT_MAX_BYTES): Long {
        require(maxBytes > 0) { "Import size limit must be positive." }
        require(!destination.exists()) { "A document with this internal name already exists; nothing was overwritten." }
        destination.parentFile?.mkdirs()
        val temporary = File(destination.parentFile, destination.name + ".partial")
        var copied = 0L
        try {
            val input = appContext.contentResolver.openInputStream(uri)
                ?: throw IllegalArgumentException("Cannot read the selected document.")
            input.use { source ->
                val limited = object : java.io.FilterInputStream(source) {
                    override fun read(): Int {
                        val value = super.read()
                        if (value >= 0 && ++copied > maxBytes) {
                            throw IllegalArgumentException("File exceeds the ${maxBytes / (1024 * 1024)} MB import limit.")
                        }
                        return value
                    }

                    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                        val count = super.read(buffer, offset, length)
                        if (count > 0) {
                            copied += count
                            if (copied > maxBytes) {
                                throw IllegalArgumentException("File exceeds the ${maxBytes / (1024 * 1024)} MB import limit.")
                            }
                        }
                        return count
                    }
                }
                FileOutputStream(temporary).use { output -> crypto.encryptFile(limited, output) }
            }
            require(copied > 0) { "Selected document is empty." }
            if (!temporary.renameTo(destination)) {
                throw IllegalStateException("Could not finalize encrypted document import.")
            }
            return copied
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    /** Runs a block against a short-lived plaintext cache file and deletes it afterward. */
    fun <T> withDecryptedFile(encryptedFile: File, block: (File) -> T): T {
        require(encryptedFile.isFile && encryptedFile.length() > 0) { "Encrypted document is missing." }
        val originalName = encryptedFile.name.removeSuffix(".enc")
        val extension = originalName.substringAfterLast('.', "").takeIf { it.isNotBlank() }
        val suffix = extension?.let { ".$it" } ?: ".tmp"
        val temporary = File.createTempFile("myassist-doc-", suffix, appContext.cacheDir)
        try {
            FileInputStream(encryptedFile).use { input ->
                FileOutputStream(temporary).use { output -> crypto.decryptFile(input, output) }
            }
            return block(temporary)
        } finally {
            temporary.delete()
        }
    }


    /**
     * Creates and authenticates an encrypted copy of a legacy plaintext document.
     * The source is never deleted here; the caller must obtain explicit user consent
     * before removing it after this method succeeds.
     */
    fun encryptLegacyCopy(source: File, destination: File, maxBytes: Long = DEFAULT_MAX_BYTES): Long {
        require(source.isFile && source.length() > 0) { "Legacy document is missing or empty." }
        require(source.length() <= maxBytes) { "Legacy document exceeds the \${maxBytes / (1024 * 1024)} MB migration limit." }
        require(!source.name.endsWith(ENCRYPTED_SUFFIX)) { "Document is already encrypted." }
        require(!destination.exists()) { "Encrypted destination already exists; nothing was overwritten." }
        destination.parentFile?.mkdirs()
        val temporary = File(destination.parentFile, destination.name + ".partial")
        val sourceDigest = java.security.MessageDigest.getInstance("SHA-256")
        val verifiedDigest = java.security.MessageDigest.getInstance("SHA-256")
        try {
            FileInputStream(source).use { raw ->
                val digestInput = java.security.DigestInputStream(raw, sourceDigest)
                FileOutputStream(temporary).use { output -> crypto.encryptFile(digestInput, output) }
            }
            val digestOutput = object : java.io.OutputStream() {
                override fun write(value: Int) { verifiedDigest.update(value.toByte()) }
                override fun write(buffer: ByteArray, offset: Int, length: Int) {
                    verifiedDigest.update(buffer, offset, length)
                }
            }
            FileInputStream(temporary).use { input -> crypto.decryptFile(input, digestOutput) }
            require(sourceDigest.digest().contentEquals(verifiedDigest.digest())) {
                "Encrypted copy verification failed. The original document has been preserved."
            }
            val copied = source.length()
            if (!temporary.renameTo(destination)) {
                throw IllegalStateException("Could not finalize encrypted document migration.")
            }
            return copied
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    companion object {
        const val ENCRYPTED_SUFFIX = ".enc"
        const val DEFAULT_MAX_BYTES = 100L * 1024 * 1024
    }
}
