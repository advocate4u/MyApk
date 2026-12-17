package com.myapk.assistant.knowledge

import java.io.File
import java.io.FileInputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/** Offline extraction for plain text and DOCX. PDF/OCR remain explicitly unsupported. */
object DocumentTextExtractor {
    const val MAX_CHARS = 500_000

    fun extract(file: File): String {
        require(file.isFile && file.length() > 0) { "Document is missing or empty." }
        val name = file.name.lowercase()
        val value = when {
            name.endsWith(".txt") || name.endsWith(".md") || name.endsWith(".csv") ->
                file.inputStream().bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            name.endsWith(".docx") -> extractDocx(file)
            name.endsWith(".pdf") -> throw UnsupportedOperationException(
                "PDF text extraction is not enabled yet. The file is safely stored locally."
            )
            name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".webp") ->
                throw UnsupportedOperationException("Offline image OCR is not enabled yet. The image is safely stored locally.")
            else -> throw UnsupportedOperationException("This file type is not supported for text extraction yet.")
        }
        return value.replace("\u0000", "").take(MAX_CHARS).trim()
    }

    private fun extractDocx(file: File): String {
        val xml = ZipInputStream(FileInputStream(file)).use { zip ->
            var value: String? = null
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == "word/document.xml") {
                    value = zip.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                    break
                }
            }
            value ?: throw IllegalArgumentException("DOCX is missing word/document.xml.")
        }
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        factory.isXIncludeAware = false
        factory.isExpandEntityReferences = false
        val doc = factory.newDocumentBuilder().parse(org.xml.sax.InputSource(xml.reader()))
        val nodes = doc.getElementsByTagName("w:t")
        return buildString {
            for (i in 0 until nodes.length) {
                append(nodes.item(i).textContent).append(' ')
                if (length >= MAX_CHARS) break
            }
        }
    }
}
