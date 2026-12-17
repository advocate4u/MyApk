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

    companion object {
        const val ENCRYPTED_SUFFIX = ".enc"
        const val DEFAULT_MAX_BYTES = 100L * 1024 * 1024
    }
}
