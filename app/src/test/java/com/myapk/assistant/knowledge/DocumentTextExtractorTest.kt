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

    @Test fun capsLargePlainTextWithoutReadingTheWholeFile() {
        val file = File.createTempFile("myassist-", ".txt")
        try {
            file.writeText("x".repeat(DocumentTextExtractor.MAX_CHARS + 10_000))
            assertEquals(DocumentTextExtractor.MAX_CHARS, DocumentTextExtractor.extract(file).length)
        } finally { file.delete() }
    }

    @Test fun rejectsOversizedUnselectedOfficeArchiveEntry() {
        val file = File.createTempFile("myassist-", ".docx")
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("word/document.xml"))
                zip.write("""<?xml version="1.0"?><document xmlns="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><body><p><r><t>safe text</t></r></p></body></document>""".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("word/media/ignored.bin"))
                zip.write(ByteArray(8 * 1024 * 1024 + 1))
                zip.closeEntry()
            }
            val error = runCatching { DocumentTextExtractor.extract(file) }.exceptionOrNull()
            assertTrue(error is IllegalArgumentException)
            assertTrue(error?.message.orEmpty().contains("safe extraction limit"))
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

    @Test fun extractsXlsxSharedAndInlineCellTextLocally() {
        val file = File.createTempFile("myassist-", ".xlsx")
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
                zip.write("""<?xml version="1.0"?><sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><si><t>RTI Act</t></si><si><t>Section 6</t></si></sst>""".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
                zip.write("""<?xml version="1.0"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData><row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row><row r="2"><c r="A2" t="inlineStr"><is><t>Hindi / English</t></is></c><c r="B2"><v>42</v></c></row></sheetData></worksheet>""".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("xl/worksheets/sheet2.xml"))
                zip.write("""<?xml version="1.0"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData><row r="1"><c r="A1" t="inlineStr"><is><t>Second worksheet</t></is></c></row></sheetData></worksheet>""".toByteArray())
                zip.closeEntry()
            }
            val extracted = DocumentTextExtractor.extract(file)
            assertTrue(extracted.contains("RTI Act"))
            assertTrue(extracted.contains("Section 6"))
            assertTrue(extracted.contains("Hindi / English"))
            assertTrue(extracted.contains("42"))
            assertTrue(extracted.contains("Second worksheet"))
        } finally { file.delete() }
    }

    @Test fun pdfExtractionIsHandledOutsidePureExtractor() {
        val file = File.createTempFile("myassist-", ".pdf")
        try {
            file.writeText("%PDF")
            try {
                DocumentTextExtractor.extract(file)
                throw AssertionError("PDF extraction should be reported unsupported.")
            } catch (expected: UnsupportedOperationException) {
                assertTrue(expected.message!!.contains("on-device OCR"))
            }
        } finally { file.delete() }
    }
}
