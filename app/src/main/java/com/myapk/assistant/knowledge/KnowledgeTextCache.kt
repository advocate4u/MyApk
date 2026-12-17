package com.myapk.assistant.knowledge

import java.io.File
import java.util.LinkedHashMap

/**
 * Bounded, process-local cache of extracted document text.
 *
 * Plaintext is kept only in memory: encrypted source files remain encrypted at rest,
 * and no extracted text is written to disk. A file size/mtime change invalidates its entry.
 */
class KnowledgeTextCache(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val maxCharacters: Int = DEFAULT_MAX_CHARACTERS
) {
    private data class Key(val path: String, val length: Long, val modified: Long)

    private val entries = LinkedHashMap<Key, String>(16, 0.75f, true)
    private var characterCount = 0

    init {
        require(maxEntries > 0) { "Cache entry limit must be positive." }
        require(maxCharacters > 0) { "Cache character limit must be positive." }
    }

    @Synchronized
    fun getOrLoad(file: File, loader: () -> String): String {
        require(file.isFile) { "Knowledge document does not exist." }
        val path = file.canonicalPath
        // Remove older versions of this same path before looking up the current version.
        val staleKeys = entries.keys.filter { it.path == path &&
            (it.length != file.length() || it.modified != file.lastModified()) }
        staleKeys.forEach(::remove)
        val key = Key(path, file.length(), file.lastModified())
        entries[key]?.let { return it }

        val value = loader()
        if (value.length <= maxCharacters) {
            entries[key] = value
            characterCount += value.length
            trimToBounds()
        }
        return value
    }

    @Synchronized
    fun invalidate(file: File) {
        val path = runCatching { file.canonicalPath }.getOrNull() ?: return
        entries.keys.filter { it.path == path }.forEach(::remove)
    }

    @Synchronized
    fun clear() {
        entries.clear()
        characterCount = 0
    }

    @Synchronized
    fun cachedEntryCount(): Int = entries.size

    @Synchronized
    fun cachedCharacterCount(): Int = characterCount

    private fun trimToBounds() {
        val iterator = entries.entries.iterator()
        while ((entries.size > maxEntries || characterCount > maxCharacters) && iterator.hasNext()) {
            val entry = iterator.next()
            characterCount -= entry.value.length
            iterator.remove()
        }
    }

    private fun remove(key: Key) {
        entries.remove(key)?.let { characterCount -= it.length }
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 12
        const val DEFAULT_MAX_CHARACTERS = 1_000_000
    }
}
