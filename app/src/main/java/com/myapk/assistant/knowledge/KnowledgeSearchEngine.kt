package com.myapk.assistant.knowledge

import java.util.Locale

data class KnowledgePassage(
    val sourceName: String,
    val pageNumber: Int?,
    val text: String
)

data class KnowledgeSearchResult(
    val passage: KnowledgePassage,
    val score: Double
)

/**
 * Small deterministic lexical retrieval engine for local knowledge files.
 * It returns source passages rather than inventing answers or paraphrasing law.
 */
object KnowledgeSearchEngine {
    private const val CHUNK_LIMIT = 1_000
    private const val OVERLAP = 140
    private val tokenPattern = Regex("[\\p{L}\\p{N}]{2,}")

    fun passages(sourceName: String, extractedText: String): List<KnowledgePassage> {
        if (extractedText.isBlank()) return emptyList()
        val pages = Regex("(?m)^--- Page (\\d+) ---\\s*$")
        val matches = pages.findAll(extractedText).toList()
        if (matches.isEmpty()) {
            return chunk(sourceName, null, extractedText)
        }
        val result = mutableListOf<KnowledgePassage>()
        var cursor = 0
        for (match in matches) {
            if (match.range.first > cursor) {
                val preamble = extractedText.substring(cursor, match.range.first).trim()
                if (preamble.isNotBlank()) result += chunk(sourceName, null, preamble)
            }
            val page = match.groupValues[1].toIntOrNull()
            val start = match.range.last + 1
            val next = matches.firstOrNull { it.range.first > match.range.first }?.range?.first
                ?: extractedText.length
            val body = extractedText.substring(start, next).trim()
            if (body.isNotBlank()) result += chunk(sourceName, page, body)
            cursor = next
        }
        return result
    }

    fun search(query: String, passages: List<KnowledgePassage>, limit: Int = 5): List<KnowledgeSearchResult> {
        val terms = tokens(query).toSet()
        if (terms.isEmpty() || passages.isEmpty() || limit <= 0) return emptyList()
        val documentTokens = passages.map { tokens(it.text) }
        val documentFrequency = terms.associateWith { term ->
            documentTokens.count { term in it }
        }
        return passages.indices.mapNotNull { index ->
            val words = documentTokens[index]
            if (words.isEmpty()) return@mapNotNull null
            val counts = words.groupingBy { it }.eachCount()
            val score = terms.sumOf { term ->
                val frequency = counts[term] ?: 0
                if (frequency == 0) 0.0 else {
                    val idf = kotlin.math.ln(1.0 + (passages.size - (documentFrequency[term] ?: 0) + 0.5) /
                        ((documentFrequency[term] ?: 0) + 0.5))
                    val normalizedTf = frequency * 2.2 / (frequency + 1.2 * (0.25 + 0.75 * words.size / 180.0))
                    idf * normalizedTf
                }
            }
            if (score <= 0.0) null else KnowledgeSearchResult(passages[index], score)
        }.sortedByDescending { it.score }.take(limit)
    }

    private fun chunk(source: String, page: Int?, value: String): List<KnowledgePassage> {
        val normalized = value.replace(Regex("[ \\t]+"), " ").trim()
        if (normalized.isEmpty()) return emptyList()
        val result = mutableListOf<KnowledgePassage>()
        var start = 0
        while (start < normalized.length) {
            var end = (start + CHUNK_LIMIT).coerceAtMost(normalized.length)
            if (end < normalized.length) {
                val boundary = normalized.lastIndexOfAny(charArrayOf('.', '।', '\n', ';'), end)
                if (boundary > start + CHUNK_LIMIT / 2) end = boundary + 1
            }
            val text = normalized.substring(start, end).trim()
            if (text.isNotBlank()) result += KnowledgePassage(source, page, text)
            if (end >= normalized.length) break
            start = (end - OVERLAP).coerceAtLeast(start + 1)
        }
        return result
    }

    private fun tokens(value: String): List<String> =
        tokenPattern.findAll(value.lowercase(Locale.ROOT)).map { it.value }.toList()
}
