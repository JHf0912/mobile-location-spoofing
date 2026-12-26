package com.snake.mobilespoofing.ui.chat

import org.json.JSONArray
import org.json.JSONObject

/** What a chat attachment is: an image we can send to a multimodal model, or a file. */
enum class ChatAttachmentKind { IMAGE, FILE }

/**
 * One attachment attached to a chat message (or pending in the composer).
 *
 * [path] is an app-private absolute path (a copy created by
 * [AttachmentStore.importUri]). [textPreview] is the extracted body text (up to 8000 chars) for
 * text-like files (`.md`/`.txt`) and text documents (`.docx`/`.xlsx`); for a PDF it is a short
 * descriptive marker only (the pages are sent as images instead). It is appended to the prompt by
 * [ChatPrompts.buildUserMessage].
 */
data class ChatAttachment(
    val id: String,
    val kind: ChatAttachmentKind,
    val path: String,
    val displayName: String,
    val mime: String,
    val sizeBytes: Long,
    val textPreview: String? = null,
)

/** Limits shared by the composer, the store and the ViewModel. Pure, unit-tested. */
object ChatAttachmentPolicy {
    const val MAX_COUNT = 5
    const val MAX_BYTES = 20L * 1024 * 1024

    /** Returns a user-facing (Chinese) reason when [candidate] may not be added, else null. */
    fun validateAdd(existing: List<ChatAttachment>, candidate: ChatAttachment): String? {
        if (existing.size >= MAX_COUNT) return "最多5个附件"
        if (candidate.sizeBytes > MAX_BYTES) return "单文件≤20MB"
        return null
    }

    private val TEXT_MIME_TYPES = setOf(
        "application/json",
        "application/xml",
        "application/javascript",
        "application/x-javascript",
        "application/x-yaml",
        "application/yaml",
        "application/toml",
        "application/sql",
    )

    private val TEXT_EXTENSIONS = setOf(
        "txt", "text", "md", "markdown", "csv", "tsv", "json", "jsonl", "xml",
        "yaml", "yml", "log", "ini", "conf", "cfg", "properties", "toml",
        "kt", "kts", "java", "py", "js", "jsx", "ts", "tsx", "html", "htm",
        "css", "sh", "bat", "sql",
    )

    private val DOCUMENT_EXTENSIONS = setOf("docx", "xlsx")

    private val DOCUMENT_MIME_TYPES = setOf(
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    )

    private val PDF_EXTENSIONS = setOf("pdf")
    private const val PDF_MIME_TYPE = "application/pdf"

    /** True when a file should be read as UTF-8 text and previewed in the prompt. */
    fun isTextLike(name: String, mime: String): Boolean {
        val normalizedMime = mime.substringBefore(';').trim().lowercase()
        if (normalizedMime.startsWith("text/")) return true
        if (normalizedMime in TEXT_MIME_TYPES) return true
        val extension = name.substringAfterLast('.', "").trim().lowercase()
        return extension.isNotEmpty() && extension in TEXT_EXTENSIONS
    }

    /** True when a file should be parsed as a text document (DOCX / XLSX) for its body text. */
    fun isDocumentLike(name: String, mime: String): Boolean {
        val normalizedMime = mime.substringBefore(';').trim().lowercase()
        if (normalizedMime in DOCUMENT_MIME_TYPES) return true
        val extension = name.substringAfterLast('.', "").trim().lowercase()
        return extension.isNotEmpty() && extension in DOCUMENT_EXTENSIONS
    }

    /** True when a file is a PDF (rendered to page images rather than extracted as text). */
    fun isPdf(name: String, mime: String): Boolean {
        val normalizedMime = mime.substringBefore(';').trim().lowercase()
        if (normalizedMime == PDF_MIME_TYPE) return true
        val extension = name.substringAfterLast('.', "").trim().lowercase()
        return extension in PDF_EXTENSIONS
    }
}

/**
 * JSON (de)serialisation for the `chat_messages.attachments_json` column.
 *
 * Anything unreadable (null, blank, not a JSON array, missing fields, unknown kind) decodes to an
 * empty list — a corrupt column must never crash the chat list.
 */
object ChatAttachmentCodec {
    fun encode(attachments: List<ChatAttachment>): String {
        val array = JSONArray()
        attachments.forEach { attachment ->
            val obj = JSONObject()
                .put("id", attachment.id)
                .put("kind", attachment.kind.name)
                .put("path", attachment.path)
                .put("displayName", attachment.displayName)
                .put("mime", attachment.mime)
                .put("sizeBytes", attachment.sizeBytes)
            attachment.textPreview?.let { obj.put("textPreview", it) }
            array.put(obj)
        }
        return array.toString()
    }

    fun decode(raw: String?): List<ChatAttachment> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val obj = array.getJSONObject(index)
                    add(
                        ChatAttachment(
                            id = obj.getString("id"),
                            kind = ChatAttachmentKind.valueOf(obj.getString("kind")),
                            path = obj.getString("path"),
                            displayName = obj.getString("displayName"),
                            mime = obj.optString("mime", ""),
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            textPreview = if (obj.isNull("textPreview")) null else obj.optString("textPreview"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

/** Compact human-readable byte count for the file chips, e.g. "1.2 MB". */
internal fun formatAttachmentSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(java.util.Locale.US, "%.1f KB", kb)
    return String.format(java.util.Locale.US, "%.1f MB", kb / 1024.0)
}
