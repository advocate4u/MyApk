package com.myapk.assistant.knowledge

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeTextCacheTest {
    @Test
    fun repeatedReadUsesCachedExtraction() {
        val file = File.createTempFile("myassist-cache", ".txt").apply { writeText("source") }
        try {
            val cache = KnowledgeTextCache()
            var loads = 0
            val first = cache.getOrLoad(file) { loads++; "extracted text" }
            val second = cache.getOrLoad(file) { loads++; "different text" }
            assertEquals("extracted text", first)
            assertEquals(first, second)
            assertEquals(1, loads)
            assertEquals(1, cache.cachedEntryCount())
        } finally {
            file.delete()
        }
    }

    @Test
    fun changedFileInvalidatesPreviousExtraction() {
        val file = File.createTempFile("myassist-cache", ".txt").apply { writeText("one") }
        try {
            val cache = KnowledgeTextCache()
            cache.getOrLoad(file) { "first" }
            file.writeText("two-two")
            file.setLastModified(file.lastModified() + 2_000)
            val updated = cache.getOrLoad(file) { "second" }
            assertEquals("second", updated)
            assertEquals(1, cache.cachedEntryCount())
            assertEquals("second".length, cache.cachedCharacterCount())
        } finally {
            file.delete()
        }
    }

    @Test
    fun cacheEvictsLeastRecentlyUsedEntriesWithinBounds() {
        val first = File.createTempFile("myassist-first", ".txt")
        val second = File.createTempFile("myassist-second", ".txt")
        try {
            val cache = KnowledgeTextCache(maxEntries = 1, maxCharacters = 20)
            cache.getOrLoad(first) { "first" }
            cache.getOrLoad(second) { "second" }
            assertEquals(1, cache.cachedEntryCount())
            assertEquals("second".length, cache.cachedCharacterCount())
            assertFalse(cache.cachedCharacterCount() > 20)
        } finally {
            first.delete()
            second.delete()
        }
    }

    @Test
    fun oversizedTextIsReturnedButNotRetained() {
        val file = File.createTempFile("myassist-large", ".txt")
        try {
            val cache = KnowledgeTextCache(maxCharacters = 3)
            val result = cache.getOrLoad(file) { "too large" }
            assertEquals("too large", result)
            assertTrue(cache.cachedEntryCount() == 0)
            assertEquals(0, cache.cachedCharacterCount())
        } finally {
            file.delete()
        }
    }
}
