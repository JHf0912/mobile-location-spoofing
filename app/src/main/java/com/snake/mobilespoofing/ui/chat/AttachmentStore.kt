package com.snake.mobilespoofing.ui.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * File-side operations for chat attachments.
 *
 * Imports are copied into `filesDir/chat_attachments/<uuid>.<ext>` so the chat history stays
 * readable after the picker's temporary URI permission expires. Camera shots go into
 * `cacheDir/camera/<uuid>.jpg` and are handed to the camera app through our FileProvider.
 */
class AttachmentStore(private val context: Context) {

    private val resolver get() = context.contentResolver

    /** Creates an empty camera target file plus the content URI the camera app writes to. */
    fun createCameraTemp(): Pair<File, Uri> {
        val dir = File(context.cacheDir, CAMERA_DIR)
        if (!dir.exists() && !dir.mkdirs()) throw IOException("无法创建相机缓存目录")
        val file = File(dir, "${UUID.randomUUID()}.jpg")
        return try {
            file to FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }

    /**
     * Copies the content behind [uri] into app-private storage and reads its metadata.
     * Throws [IllegalArgumentException] with a user-facing message when the file is over 20 MB.
     */
    suspend fun importUri(uri: Uri, kind: ChatAttachmentKind): ChatAttachment = withContext(Dispatchers.IO) {
        var displayName = ""
        var querySize: Long? = null
        resolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                    displayName = cursor.getString(nameIndex).orEmpty()
                }
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) querySize = cursor.getLong(sizeIndex)
            }
        }
        if (displayName.isBlank()) {
            displayName = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "附件"
        }
        if (querySize != null && querySize > ChatAttachmentPolicy.MAX_BYTES) {
            throw IllegalArgumentException("单文件≤20MB")
        }
        val mime = resolver.getType(uri).orEmpty().ifBlank { mimeFromName(displayName) }
        val extension = extensionFor(displayName, mime)
        val dir = File(context.filesDir, ATTACHMENT_DIR)
        if (!dir.exists() && !dir.mkdirs()) throw IOException("无法创建附件目录")
        val destination = File(dir, UUID.randomUUID().toString() + extension)
        try {
            val stream = resolver.openInputStream(uri) ?: throw IOException("无法读取所选文件")
            copyWithLimit(stream, destination)
            val size = destination.length()
            // textPreview: UTF-8 for text-like files (md/txt), OOXML body text for docx/xlsx, and
            // a short marker for PDF (its pages are rendered to images at send time). A parse
            // failure just leaves textPreview null — the attachment is still kept.
            val preview = when {
                ChatAttachmentPolicy.isTextLike(displayName, mime) -> readTextPreview(destination)
                ChatAttachmentPolicy.isPdf(displayName, mime) -> pdfMarker(destination)
                ChatAttachmentPolicy.isDocumentLike(displayName, mime) ->
                    DocumentTextExtractor.extract(destination, displayName, TEXT_PREVIEW_CHARS)
                else -> null
            }
            ChatAttachment(
                id = UUID.randomUUID().toString(),
                kind = kind,
                path = destination.absolutePath,
                displayName = displayName,
                mime = mime,
                sizeBytes = size,
                textPreview = preview,
            )
        } catch (e: Exception) {
            destination.delete()
            throw e
        }
    }

    /**
     * Encodes image attachments and PDF pages as `data:image/jpeg;base64,...` URLs for the
     * multimodal request. IMAGE attachments are downsampled to at most ~1600 px on the longer edge;
     * a PDF is rendered page-by-page into one URL per page. Missing, corrupt or undecodable inputs
     * are skipped rather than failing the whole send.
     */
    suspend fun imageDataUrls(attachments: List<ChatAttachment>): List<String> = withContext(Dispatchers.IO) {
        attachments.flatMap { attachment ->
            when {
                attachment.kind == ChatAttachmentKind.IMAGE && isOwnedAttachmentPath(attachment.path) ->
                    listOfNotNull(runCatching { encodeImageDataUrl(attachment.path) }.getOrNull())

                attachment.kind == ChatAttachmentKind.FILE &&
                    ChatAttachmentPolicy.isPdf(attachment.displayName, attachment.mime) &&
                    isOwnedAttachmentPath(attachment.path) ->
                    PdfPageRenderer.renderDataUrls(File(attachment.path))

                else -> emptyList()
            }
        }
    }

    /** A small (~256 px) bitmap for the composer strip and the message bubble, or null. */
    suspend fun thumbnail(att: ChatAttachment): ImageBitmap? = withContext(Dispatchers.IO) {
        if (att.kind != ChatAttachmentKind.IMAGE) return@withContext null
        if (!isOwnedAttachmentPath(att.path)) return@withContext null
        try {
            val file = File(att.path)
            if (!file.isFile) return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(att.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSizeFor(maxOf(bounds.outWidth, bounds.outHeight), THUMBNAIL_MAX_EDGE)
            }
            BitmapFactory.decodeFile(att.path, options)?.asImageBitmap()
        } catch (e: Exception) {
            null
        }
    }

    /** Best-effort delete of the app-private copy behind [att]. */
    fun delete(att: ChatAttachment) {
        if (!isOwnedAttachmentPath(att.path)) return
        runCatching { File(att.path).delete() }
    }

    /** True only when [path] (after resolving links) is inside filesDir/chat_attachments. */
    private fun isOwnedAttachmentPath(path: String): Boolean =
        isAttachmentPathUnder(File(context.filesDir, ATTACHMENT_DIR), path)

    private fun encodeImageDataUrl(path: String): String? {
        if (!isOwnedAttachmentPath(path)) return null
        val file = File(path)
        if (!file.isFile) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(maxOf(bounds.outWidth, bounds.outHeight), IMAGE_MAX_EDGE)
        }
        val bitmap = BitmapFactory.decodeFile(path, options) ?: return null
        return try {
            val out = ByteArrayOutputStream()
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)) return null
            "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } finally {
            bitmap.recycle()
        }
    }

    private fun copyWithLimit(source: InputStream, destination: File) {
        var total = 0L
        val buffer = ByteArray(8 * 1024)
        source.use { input ->
            destination.outputStream().use { output ->
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > ChatAttachmentPolicy.MAX_BYTES) throw IllegalArgumentException("单文件≤20MB")
                    output.write(buffer, 0, read)
                }
            }
        }
    }

    /** The first [TEXT_PREVIEW_CHARS] characters of [file] decoded as UTF-8. */
    private fun readTextPreview(file: File): String? = runCatching {
        file.inputStream().bufferedReader(Charsets.UTF_8).use { reader ->
            val buffer = CharArray(TEXT_PREVIEW_CHARS)
            var count = 0
            while (count < buffer.size) {
                val read = reader.read(buffer, count, buffer.size - count)
                if (read < 0) break
                count += read
            }
            if (count <= 0) null else String(buffer, 0, count)
        }
    }.getOrNull()

    /**
     * A short descriptive marker for a PDF instead of its body text: the pages are sent as images
     * at send time, so duplicating the text here would only waste tokens. Null when unreadable.
     */
    private fun pdfMarker(file: File): String? {
        val pages = PdfPageRenderer.pageCount(file)
        return if (pages > 0) "PDF 文档，共 $pages 页（正文按页转为图片）" else null
    }

    private fun extensionFor(displayName: String, mime: String): String {
        val fromName = displayName.substringAfterLast('.', "").trim().lowercase()
        if (fromName.length in 1..8 && fromName.all { it.isLetterOrDigit() }) return ".$fromName"
        val fromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime).orEmpty()
        return if (fromMime.isNotBlank()) ".$fromMime" else ""
    }

    private fun mimeFromName(displayName: String): String {
        val extension = displayName.substringAfterLast('.', "").trim().lowercase()
        if (extension.isEmpty()) return ""
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension).orEmpty()
    }

    private fun sampleSizeFor(maxEdge: Int, targetEdge: Int): Int {
        var sample = 1
        while (maxEdge / sample > targetEdge) sample *= 2
        return sample
    }

    private companion object {
        const val CAMERA_DIR = "camera"
        const val ATTACHMENT_DIR = "chat_attachments"
        const val TEXT_PREVIEW_CHARS = 8000
        const val IMAGE_MAX_EDGE = 1600
        const val THUMBNAIL_MAX_EDGE = 256
    }
}

/**
 * True only when [path] resolves (canonical path, links followed) to a file strictly inside
 * [rootDir]. Attachment paths come from mutable JSON, so a tampered history row must never make
 * the app read an arbitrary file.
 */
internal fun isAttachmentPathUnder(rootDir: File, path: String): Boolean = try {
    val root = rootDir.canonicalPath
    val candidate = File(path).canonicalPath
    candidate.startsWith(root + File.separator)
} catch (e: Exception) {
    false
}
