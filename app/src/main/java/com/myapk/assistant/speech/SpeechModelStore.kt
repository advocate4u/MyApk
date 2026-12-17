package com.myapk.assistant.speech

import android.content.Context
import android.net.Uri
import java.io.File
import java.security.MessageDigest

data class LocalSpeechModel(val file: File, val sha256: String, val bytes: Long)

class SpeechModelStore(context: Context) {
    private val modelDir = File(context.filesDir, "speech-models").apply { mkdirs() }
    private val modelFile = File(modelDir, "whisper-model.bin")
    private val metadataFile = File(modelDir, "whisper-model.sha256")

    fun current(): LocalSpeechModel? {
        if (!modelFile.isFile || modelFile.length() < MIN_MODEL_BYTES) return null
        val expected = metadataFile.takeIf { it.isFile }?.readText()?.trim() ?: return null
        val actual = sha256(modelFile)
        if (!actual.equals(expected, ignoreCase = true)) return null
        return LocalSpeechModel(modelFile, actual, modelFile.length())
    }

    fun import(context: Context, uri: Uri): LocalSpeechModel {
        val temporary = File(modelDir, "whisper-model.importing")
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        context.contentResolver.openInputStream(uri)?.use { input ->
            temporary.outputStream().buffered().use { output ->
                val buffer = ByteArray(1024 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_MODEL_BYTES) { "Model file is too large (maximum 2 GB)." }
                    digest.update(buffer, 0, count)
                    output.write(buffer, 0, count)
                }
            }
        } ?: throw IllegalArgumentException("Unable to read the selected model file.")
        val magic = ByteArray(4)
        temporary.inputStream().use { require(it.read(magic) == 4) { "The selected file is too small." } }
        require(magic.contentEquals(byteArrayOf(0x6c, 0x6d, 0x67, 0x67))) {
            "This does not look like a whisper.cpp GGML model. Choose an official ggml-*.bin model."
        }
        require(total >= MIN_MODEL_BYTES) { "The selected model file is incomplete." }
        if (modelFile.exists() && !modelFile.delete()) throw IllegalStateException("Unable to replace the old model.")
        if (!temporary.renameTo(modelFile)) throw IllegalStateException("Unable to finish importing the model.")
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        metadataFile.writeText(hash)
        return LocalSpeechModel(modelFile, hash, total)
    }

    fun delete() {
        modelFile.delete()
        metadataFile.delete()
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MIN_MODEL_BYTES = 10L * 1024 * 1024
        private const val MAX_MODEL_BYTES = 2L * 1024 * 1024 * 1024
    }
}
