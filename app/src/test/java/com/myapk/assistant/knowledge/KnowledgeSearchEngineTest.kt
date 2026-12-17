package com.myapk.assistant.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeSearchEngineTest {
    @Test fun searchReturnsRelevantSourcePassageFirst() {
        val passages = listOf(
            KnowledgePassage("RTI Act.txt", null, "The Right to Information Act provides access to public records."),
            KnowledgePassage("Notes.txt", null, "A different document about road safety and traffic rules.")
        )
        val results = KnowledgeSearchEngine.search("right to information public records", passages)
        assertEquals("RTI Act.txt", results.first().passage.sourceName)
    }

    @Test fun preservesPdfPageNumbersFromOcrMarkers() {
        val passages = KnowledgeSearchEngine.passages(
            "scan.pdf",
            "--- Page 1 ---\nFirst page content\n--- Page 2 ---\nSecond page content"
        )
        assertEquals(listOf(1, 2), passages.map { it.pageNumber })
    }

    @Test fun emptyOrPunctuationOnlyQueryReturnsNoResults() {
        val passages = listOf(KnowledgePassage("law.txt", null, "Section 6 access to records"))
        assertTrue(KnowledgeSearchEngine.search("!!!", passages).isEmpty())
        assertTrue(KnowledgeSearchEngine.search("section", emptyList()).isEmpty())
    }
}
