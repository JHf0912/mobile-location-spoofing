package com.snake.mobilespoofing.ui.chat

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Extracts a short text preview from text-based document attachments (DOCX / XLSX) so the
 * assistant can read their body. `.md` / `.txt` stay on [AttachmentStore]'s plain UTF-8 reader and
 * PDF goes through [PdfPageRenderer] (rendered as page images), so neither is handled here.
 *
 * Everything is local: the file is read from app-private storage and never uploaded. The whole
 * extraction is defensive — a corrupt or empty document yields `null` instead of throwing, the
 * result is capped at [maxChars], and each XML entry is bounded by [MAX_XML_BYTES] so a zip bomb
 * cannot be expanded into memory.
 */
object DocumentTextExtractor {
    const val DEFAULT_MAX_CHARS = 8000

    /** Upper bound on one decompressed XML entry, guarding against a zip bomb. */
    const val MAX_XML_BYTES = 16L * 1024 * 1024

    private const val REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

    /** Returns up to [maxChars] characters of readable text, or null when nothing can be read. */
    fun extract(file: File, displayName: String, maxChars: Int = DEFAULT_MAX_CHARS): String? =
        runCatching {
            when (extensionOf(displayName)) {
                "docx" -> extractDocx(file, maxChars)
                "xlsx" -> extractXlsx(file, maxChars)
                else -> null
            }
        }.getOrNull()

    /** Lower-cased extension of [displayName], or "" when there is none. */
    internal fun extensionOf(displayName: String): String =
        displayName.substringAfterLast('.', "").trim().lowercase()

    /** DOCX body text: `word/document.xml` paragraphs, one per line. Pure JVM, no Android API. */
    internal fun extractDocx(file: File, maxChars: Int = DEFAULT_MAX_CHARS): String? = runCatching {
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("word/document.xml") ?: return@use null
            val root = parseZipXml(zip, entry) ?: return@use null
            val paragraphs = root.getElementsByTagNameNS("*", "p")
            val builder = StringBuilder()
            for (index in 0 until paragraphs.length) {
                if (builder.length >= maxChars) break
                val paragraph = paragraphs.item(index) as? Element ?: continue
                val before = builder.length
                appendRunText(paragraph, builder, maxChars)
                if (builder.length > before) builder.append('\n')
            }
            val result = builder.toString().trim()
            if (result.isEmpty()) null else result.take(maxChars)
        }
    }.getOrNull()

    /** XLSX body text: one line per non-empty row, formatted as "sheet<TAB>cell<TAB>cell...". */
    internal fun extractXlsx(file: File, maxChars: Int = DEFAULT_MAX_CHARS): String? = runCatching {
        ZipFile(file).use { zip ->
            val sharedStrings = readSharedStrings(zip)
            val sheets = readSheets(zip)
            val builder = StringBuilder()
            for (sheetIndex in sheets.indices) {
                if (builder.length >= maxChars) break
                val sheet = sheets[sheetIndex]
                // Resolve the sheet part from the workbook relationships; fall back to the
                // conventional sheetN.xml name when the relationship is missing.
                val entry = (sheet.path?.let { zip.getEntry(it) })
                    ?: zip.getEntry("xl/worksheets/sheet${sheetIndex + 1}.xml")
                    ?: continue
                val root = parseZipXml(zip, entry) ?: continue
                val rows = root.getElementsByTagNameNS("*", "row")
                for (rowIndex in 0 until rows.length) {
                    if (builder.length >= maxChars) break
                    val row = rows.item(rowIndex) as? Element ?: continue
                    val values = rowCellValues(row, sharedStrings)
                    if (values.isEmpty()) continue
                    builder.append(sheet.name)
                    values.forEach { builder.append('\t').append(it) }
                    builder.append('\n')
                }
            }
            val result = builder.toString().trim()
            if (result.isEmpty()) null else result.take(maxChars)
        }
    }.getOrNull()

    /** A worksheet: its display name plus the resolved (or fallback) zip path of its XML part. */
    private data class SheetRef(val name: String, val path: String?)

    /**
     * Reads `xl/workbook.xml` sheet names in document order, resolving each sheet's `r:id` to the
     * real worksheet part through `xl/_rels/workbook.xml.rels`. When the relationship is missing the
     * path stays null and the caller falls back to `sheetN.xml`.
     */
    private fun readSheets(zip: ZipFile): List<SheetRef> {
        val entry = zip.getEntry("xl/workbook.xml") ?: return emptyList()
        val root = parseZipXml(zip, entry) ?: return emptyList()
        val rels = readWorkbookRels(zip)
        val sheets = root.getElementsByTagNameNS("*", "sheet")
        return buildList {
            for (index in 0 until sheets.length) {
                val sheet = sheets.item(index) as? Element ?: continue
                val name = sheet.getAttribute("name").trim()
                if (name.isEmpty()) continue
                val relId = sheet.getAttributeNS(REL_NS, "id").trim()
                    .ifBlank { sheet.getAttribute("r:id").trim() }
                val target = rels[relId]
                val path = target?.let { resolveSheetPath(it) }
                add(SheetRef(name, path))
            }
        }
    }

    /** `r:id` -> `Target`, from `xl/_rels/workbook.xml.rels`. Empty when the rels file is absent. */
    private fun readWorkbookRels(zip: ZipFile): Map<String, String> {
        val entry = zip.getEntry("xl/_rels/workbook.xml.rels") ?: return emptyMap()
        val root = parseZipXml(zip, entry) ?: return emptyMap()
        val rels = root.getElementsByTagNameNS("*", "Relationship")
        return buildMap {
            for (index in 0 until rels.length) {
                val rel = rels.item(index) as? Element ?: continue
                val id = rel.getAttribute("Id").trim()
                val target = rel.getAttribute("Target").trim()
                if (id.isNotEmpty() && target.isNotEmpty()) put(id, target)
            }
        }
    }

    /** Turns a relationship Target into a zip entry path (relative to `xl/` unless absolute). */
    internal fun resolveSheetPath(target: String): String {
        val normalized = target.trim().replace('\\', '/')
        return when {
            normalized.startsWith("/") -> normalized.removePrefix("/")
            normalized.startsWith("xl/") -> normalized
            else -> "xl/$normalized"
        }
    }

    /** Recursively appends `w:t`, `w:tab`, `w:br`/`w:cr` content of one paragraph. */
    private fun appendRunText(node: Node, builder: StringBuilder, maxChars: Int) {
        if (builder.length >= maxChars) return
        when (node.localName) {
            "t" -> builder.append(node.textContent)
            "tab" -> builder.append('\t')
            "br", "cr" -> builder.append('\n')
        }
        val children = node.childNodes
        for (index in 0 until children.length) {
            if (builder.length >= maxChars) return
            appendRunText(children.item(index), builder, maxChars)
        }
    }

    /** Reads `xl/sharedStrings.xml` into an ordered list (index = `t="s"` cell value). */
    private fun readSharedStrings(zip: ZipFile): List<String> {
        val entry = zip.getEntry("xl/sharedStrings.xml") ?: return emptyList()
        val root = parseZipXml(zip, entry) ?: return emptyList()
        val items = root.getElementsByTagNameNS("*", "si")
        return buildList {
            for (index in 0 until items.length) {
                val si = items.item(index) as? Element ?: continue
                val texts = si.getElementsByTagNameNS("*", "t")
                val value = StringBuilder()
                for (textIndex in 0 until texts.length) {
                    value.append(texts.item(textIndex).textContent)
                }
                add(value.toString())
            }
        }
    }

    /** The tab-separated, non-empty values of one xlsx row (shared strings, inline, plain). */
    private fun rowCellValues(row: Element, sharedStrings: List<String>): List<String> {
        val cells = row.getElementsByTagNameNS("*", "c")
        return buildList {
            for (index in 0 until cells.length) {
                val cell = cells.item(index) as? Element ?: continue
                cellValue(cell, sharedStrings)?.let { add(it) }
            }
        }
    }

    private fun cellValue(cell: Element, sharedStrings: List<String>): String? {
        val type = cell.getAttribute("t").trim()
        return when (type) {
            "s" -> {
                val index = cell.firstChildByLocalName("v")?.textContent?.trim()?.toIntOrNull()
                index?.let { sharedStrings.getOrNull(it) }
            }
            "inlineStr" -> cell.firstChildByLocalName("is")?.textContent?.trim()
            else -> cell.firstChildByLocalName("v")?.textContent?.trim()
        }
    }

    private fun Element.firstChildByLocalName(localName: String): Element? {
        val children = childNodes
        for (index in 0 until children.length) {
            val child = children.item(index) as? Element ?: continue
            if (child.localName == localName) return child
        }
        return null
    }

    /** Parses one zip XML entry, refusing entries whose declared or streamed size exceeds the cap. */
    private fun parseZipXml(zip: ZipFile, entry: ZipEntry): Element? = runCatching {
        if (entry.size > MAX_XML_BYTES) return@runCatching null
        zip.getInputStream(entry).use { raw -> parseXml(LimitedInputStream(raw, MAX_XML_BYTES)) }
    }.getOrNull()

    /**
     * Namespace-aware DOM parse. External entities and doctype are disabled so a tampered document
     * cannot read arbitrary files; feature-setting failures are ignored for parsers that reject them.
     */
    private fun parseXml(stream: InputStream): Element? = runCatching {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { factory.isExpandEntityReferences = false }
        factory.newDocumentBuilder().parse(stream).documentElement
    }.getOrNull()

    /** An [InputStream] that throws [IOException] once more than [limit] bytes have been read. */
    private class LimitedInputStream(
        private val delegate: InputStream,
        private val limit: Long,
    ) : InputStream() {
        private var consumed = 0L

        override fun read(): Int {
            val value = delegate.read()
            if (value >= 0) {
                consumed++
                if (consumed > limit) throw IOException("XML entry exceeds $limit bytes")
            }
            return value
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = delegate.read(b, off, len)
            if (count > 0) {
                consumed += count
                if (consumed > limit) throw IOException("XML entry exceeds $limit bytes")
            }
            return count
        }

        override fun close() = delegate.close()
    }
}
