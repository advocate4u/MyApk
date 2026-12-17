package com.myapk.assistant.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocumentTextExtractorTest {
    @Test fun extractsPlainTextLocally() {
        val file = File.createTempFile("myassist-", ".txt")
        try {
            file.writeText("RTI Act\nSection 6")
            assertEquals("RTI Act\nSection 6", DocumentTextExtractor.extract(file))
        } finally { file.delete() }
    }

    @Test fun extractsDocxParagraphTextLocally() {
        val file = File.createTempFile("myassist-", ".docx")
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("word/document.xml"))
                zip.write("""<?xml version="1.0"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>Right to Information</w:t></w:r></w:p><w:p><w:r><w:t>Section 6</w:t></w:r></w:p></w:body></w:document>""".toByteArray())
                zip.closeEntry()
            }
            val extracted = DocumentTextExtractor.extract(file)
            assertTrue(extracted.contains("Right to Information"))
            assertTrue(extracted.contains("Section 6"))
        } finally { file.delete() }
    }

    @Test fun pdfExtractionIsClearlyNotClaimedAsAvailable() {
        val file = File.createTempFile("myassist-", ".pdf")
        try {
            file.writeText("%PDF")
            try {
                DocumentTextExtractor.extract(file)
                throw AssertionError("PDF extraction should be reported unsupported.")
            } catch (expected: UnsupportedOperationException) {
                assertTrue(expected.message!!.contains("not enabled"))
            }
        } finally { file.delete() }
    }
}
