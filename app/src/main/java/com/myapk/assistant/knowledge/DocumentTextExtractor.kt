package com.myapk.assistant.knowledge

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource

/** Bounded offline extraction for TXT/MD/CSV, DOCX and XLSX. PDF/image OCR is handled separately. */
object DocumentTextExtractor {
    const val MAX_CHARS = 500_000
    private const val MAX_ZIP_ENTRY_BYTES = 8 * 1024 * 1024
    private const val MAX_ZIP_TOTAL_BYTES = 32 * 1024 * 1024
    private const val MAX_ZIP_ENTRIES = 2_048

    fun extract(file: File): String {
        require(file.isFile && file.length() > 0) { "Document is missing or empty." }
        val name = file.name.lowercase()
        val value = when {
            name.endsWith(".txt") || name.endsWith(".md") || name.endsWith(".csv") ->
                readBoundedText(file)
            name.endsWith(".docx") -> extractDocx(file)
            name.endsWith(".xlsx") -> extractXlsx(file)
            name.endsWith(".pdf") -> throw UnsupportedOperationException("PDF extraction is handled by the on-device OCR processor.")
            name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".webp") ->
                throw UnsupportedOperationException("Image extraction is handled by the on-device OCR processor.")
            else -> throw UnsupportedOperationException("This file type is not supported for text extraction yet.")
        }
        return value.replace("\u0000", "").take(MAX_CHARS).trim()
    }

    private fun readBoundedText(file: File): String =
        file.inputStream().bufferedReader(StandardCharsets.UTF_8).use { reader ->
            val output = StringBuilder()
            val buffer = CharArray(8192)
            while (output.length < MAX_CHARS) {
                val count = reader.read(buffer, 0, minOf(buffer.size, MAX_CHARS - output.length))
                if (count < 0) break
                output.append(buffer, 0, count)
            }
            output.toString()
        }

    private fun extractDocx(file: File): String {
        val xml = readOfficeEntries(file)["word/document.xml"]
            ?: throw IllegalArgumentException("DOCX is missing word/document.xml.")
        val doc = parseXml(xml)
        val nodes = doc.getElementsByTagNameNS("*", "t")
        return buildString {
            for (i in 0 until nodes.length) {
                append(nodes.item(i).textContent).append(' ')
                if (length >= MAX_CHARS) break
            }
        }
    }

    private fun extractXlsx(file: File): String {
        val entries = readOfficeEntries(file)
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { xml ->
            val doc = parseXml(xml)
            val items = doc.getElementsByTagNameNS("*", "si")
            buildList {
                for (i in 0 until items.length) {
                    val textNodes = (items.item(i) as org.w3c.dom.Element).getElementsByTagNameNS("*", "t")
                    add(buildString {
                        for (j in 0 until textNodes.length) append(textNodes.item(j).textContent)
                    })
                }
            }
        }.orEmpty()

        val sheets = entries.keys
            .filter { it.matches(Regex("xl/worksheets/sheet[0-9]+\\.xml")) }
            .sortedBy { it.substringAfter("sheet").substringBefore(".").toIntOrNull() ?: Int.MAX_VALUE }
        require(sheets.isNotEmpty()) { "XLSX contains no readable worksheets." }

        return buildString {
            sheets.forEachIndexed { sheetIndex, path ->
                val doc = parseXml(entries.getValue(path))
                val rows = doc.getElementsByTagNameNS("*", "row")
                for (rowIndex in 0 until rows.length) {
                    val row = rows.item(rowIndex) as org.w3c.dom.Element
                    val cells = row.getElementsByTagNameNS("*", "c")
                    val values = ArrayList<String>(cells.length)
                    for (cellIndex in 0 until cells.length) {
                        val cell = cells.item(cellIndex) as org.w3c.dom.Element
                        val type = cell.getAttribute("t")
                        val valueNode = cell.getElementsByTagNameNS("*", "v").item(0)
                        val value = when (type) {
                            "s" -> valueNode?.textContent?.toIntOrNull()?.let(sharedStrings::getOrNull).orEmpty()
                            "inlineStr" -> {
                                val textNodes = cell.getElementsByTagNameNS("*", "t")
                                buildString { for (i in 0 until textNodes.length) append(textNodes.item(i).textContent) }
                            }
                            else -> valueNode?.textContent.orEmpty()
                        }
                        values += value
                    }
                    if (values.any { it.isNotBlank() }) {
                        if (sheetIndex > 0 && rowIndex == 0) append("\n[Worksheet ${sheetIndex + 1}]\n")
                        append(values.joinToString("\t")).append('\n')
                    }
                    if (length >= MAX_CHARS) return@buildString
                }
            }
        }
    }

    private fun readOfficeEntries(file: File): Map<String, String> {
        val entries = LinkedHashMap<String, String>()
        var totalBytes = 0
        var entryCount = 0
        ZipInputStream(FileInputStream(file)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entryCount++
                require(entryCount <= MAX_ZIP_ENTRIES) { "Office document contains too many archive entries." }
                val shouldKeep = !entry.isDirectory && (
                    entry.name == "word/document.xml" ||
                    entry.name == "xl/sharedStrings.xml" ||
                    entry.name.matches(Regex("xl/worksheets/sheet[0-9]+\\.xml"))
                )
                val output = if (shouldKeep) ByteArrayOutputStream() else null
                val buffer = ByteArray(8192)
                var entryBytes = 0
                while (true) {
                    val count = zip.read(buffer)
                    if (count < 0) break
                    entryBytes += count
                    totalBytes += count
                    require(entryBytes <= MAX_ZIP_ENTRY_BYTES && totalBytes <= MAX_ZIP_TOTAL_BYTES) {
                        "Office document expands beyond the safe extraction limit."
                    }
                    output?.write(buffer, 0, count)
                }
                if (output != null) entries[entry.name] = output.toString(StandardCharsets.UTF_8.name())
                zip.closeEntry()
            }
        }
        return entries
    }

    private fun parseXml(xml: String): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
            isXIncludeAware = false
            isExpandEntityReferences = false
        }
        return factory.newDocumentBuilder().parse(InputSource(xml.reader()))
    }
}
