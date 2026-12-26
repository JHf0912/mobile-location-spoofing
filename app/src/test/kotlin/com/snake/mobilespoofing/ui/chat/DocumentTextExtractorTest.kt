package com.snake.mobilespoofing.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pure-JVM tests for the OOXML zip readers (DOCX / XLSX). PDF page rendering uses Android's
 * `PdfRenderer`, so it is exercised on-device rather than here.
 */
class DocumentTextExtractorTest {

    private fun writeZip(entries: Map<String, String>): File {
        val file = File.createTempFile("doc", ".zip")
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return file
    }

    private fun docxXml(body: String) =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">" +
            "<w:body>$body</w:body></w:document>"

    @Test
    fun `docx extraction reads paragraph text tabs and breaks`() {
        val body =
            "<w:p><w:r><w:t>Hello</w:t></w:r></w:p>" +
                "<w:p><w:r><w:t>World</w:t><w:tab/><w:t>Tabbed</w:t></w:r></w:p>" +
                "<w:p><w:r><w:t>Line1</w:t><w:br/><w:t>Line2</w:t></w:r></w:p>"
        val file = writeZip(mapOf("word/document.xml" to docxXml(body)))

        assertEquals("Hello\nWorld\tTabbed\nLine1\nLine2", DocumentTextExtractor.extractDocx(file))
    }

    @Test
    fun `xlsx extraction reads sheet name shared strings inline and numeric cells`() {
        val workbook = "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
            "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
            "<sheets><sheet name=\"Sheet1\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>"
        val shared = "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
            "<si><t>Name</t></si><si><t>City</t></si></sst>"
        val sheet1 = "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
            "<sheetData>" +
            "<row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c><c r=\"B1\" t=\"s\"><v>1</v></c></row>" +
            "<row r=\"2\"><c r=\"A2\" t=\"s\"><v>0</v></c>" +
            "<c r=\"B2\" t=\"inlineStr\"><is><t>Nanjing</t></is></c>" +
            "<c r=\"C2\"><v>42</v></c></row>" +
            "</sheetData></worksheet>"
        val file = writeZip(
            mapOf(
                "xl/workbook.xml" to workbook,
                "xl/sharedStrings.xml" to shared,
                "xl/worksheets/sheet1.xml" to sheet1,
            ),
        )

        assertEquals(
            "Sheet1\tName\tCity\nSheet1\tName\tNanjing\t42",
            DocumentTextExtractor.extractXlsx(file),
        )
    }

    @Test
    fun `extraction is truncated at maxChars`() {
        val body = "<w:p><w:r><w:t>${"a".repeat(2000)}</w:t></w:r></w:p>"
        val file = writeZip(mapOf("word/document.xml" to docxXml(body)))

        val text = DocumentTextExtractor.extractDocx(file, maxChars = 100)

        assertNotNull(text)
        assertEquals(100, text!!.length)
        assertEquals("a".repeat(100), text)
    }

    @Test
    fun `corrupt or non document files return null without throwing`() {
        val garbage = File.createTempFile("bad", ".bin")
        garbage.writeBytes("not a zip at all".toByteArray())

        assertNull(DocumentTextExtractor.extractDocx(garbage))
        assertNull(DocumentTextExtractor.extractXlsx(garbage))

        val zipWithoutDocument = writeZip(mapOf("random.txt" to "hello"))
        assertNull(DocumentTextExtractor.extractDocx(zipWithoutDocument))
        assertNull(DocumentTextExtractor.extractXlsx(zipWithoutDocument))
    }

    @Test
    fun `extensionOf lowercases and is empty without a dot`() {
        assertEquals("docx", DocumentTextExtractor.extensionOf("Report.Final.DOCX"))
        assertEquals("pdf", DocumentTextExtractor.extensionOf("a.pdf"))
        assertEquals("", DocumentTextExtractor.extensionOf("noextension"))
    }

    @Test
    fun `xlsx resolves worksheet parts through workbook rels (custom names and absolute target)`() {
        val workbook = "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
            "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
            "<sheets>" +
            "<sheet name=\"First\" sheetId=\"1\" r:id=\"rId1\"/>" +
            "<sheet name=\"Second\" sheetId=\"2\" r:id=\"rId2\"/>" +
            "</sheets></workbook>"
        val rels = "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"worksheet\" Target=\"worksheets/data1.xml\"/>" +
            "<Relationship Id=\"rId2\" Type=\"worksheet\" Target=\"/xl/worksheets/custom2.xml\"/>" +
            "</Relationships>"
        val sheet1 = "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
            "<sheetData><row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>Alpha</t></is></c></row>" +
            "</sheetData></worksheet>"
        val sheet2 = "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
            "<sheetData><row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>Beta</t></is></c></row>" +
            "</sheetData></worksheet>"
        val file = writeZip(
            mapOf(
                "xl/workbook.xml" to workbook,
                "xl/_rels/workbook.xml.rels" to rels,
                "xl/worksheets/data1.xml" to sheet1,
                "xl/worksheets/custom2.xml" to sheet2,
            ),
        )

        assertEquals("First\tAlpha\nSecond\tBeta", DocumentTextExtractor.extractXlsx(file))
    }

    @Test
    fun `resolveSheetPath normalizes relative and absolute relationship targets`() {
        assertEquals("xl/worksheets/sheet1.xml", DocumentTextExtractor.resolveSheetPath("worksheets/sheet1.xml"))
        assertEquals("xl/worksheets/sheet1.xml", DocumentTextExtractor.resolveSheetPath("/xl/worksheets/sheet1.xml"))
        assertEquals("xl/worksheets/sheet1.xml", DocumentTextExtractor.resolveSheetPath("xl/worksheets/sheet1.xml"))
    }

    @Test
    fun `xml entry over the size cap returns null instead of inflating`() {
        val file = File.createTempFile("big", ".zip")
        val chunk = "<w:p><w:r><w:t>${"a".repeat(1024 * 1024)}</w:t></w:r></w:p>".toByteArray(Charsets.UTF_8)
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("word/document.xml"))
            var written = 0L
            while (written <= DocumentTextExtractor.MAX_XML_BYTES + chunk.size) {
                zip.write(chunk)
                written += chunk.size
            }
            zip.closeEntry()
        }

        assertNull(DocumentTextExtractor.extractDocx(file))
    }
}
