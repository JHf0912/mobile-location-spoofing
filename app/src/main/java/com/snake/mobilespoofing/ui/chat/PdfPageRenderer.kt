package com.snake.mobilespoofing.ui.chat

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.ceil

/**
 * Renders a locally-stored PDF into one `data:image/jpeg;base64,...` URL per page using Android's
 * native [PdfRenderer]. This is how the assistant reads a PDF: each page becomes an image part in
 * the multimodal request (the LLM gateway accepts text+image, not a raw PDF file).
 *
 * Defensive by design: a corrupt or unreadable PDF returns an empty result instead of throwing, and
 * every page render is independent so one bad page cannot abort the rest. To protect memory and the
 * request body from a pathological document, rendering is gated by [MAX_PAGES] and
 * [MAX_TOTAL_DATA_URL_CHARS]: exceeding either throws a user-visible [IllegalArgumentException]
 * rather than silently truncating or risking an OOM. Ordinary PDFs still send every page.
 */
object PdfPageRenderer {
    const val MAX_LONG_EDGE = 1600
    const val JPEG_QUALITY = 80

    /** Hard cap on rendered pages so a huge document cannot exhaust memory. */
    const val MAX_PAGES = 60

    /** Hard cap on the summed length of all encoded data URLs (~24M base64 chars). */
    const val MAX_TOTAL_DATA_URL_CHARS = 24 * 1024 * 1024

    /** Number of pages, or 0 when the file cannot be opened as a PDF. */
    fun pageCount(file: File): Int = runCatching {
        openRenderer(file).use { it.pageCount }
    }.getOrDefault(0)

    /** The user-facing error when a PDF is too large to send. Pure, unit-testable. */
    fun tooLargeMessage(pageCount: Int): String =
        "PDF 页数过多（$pageCount 页）或体积过大，请拆分后再发"

    /** True when [pageCount] exceeds [maxPages]; pure, unit-testable. */
    fun exceedsPageLimit(pageCount: Int, maxPages: Int = MAX_PAGES): Boolean = pageCount > maxPages

    /** True when the accumulated data URL length exceeds [maxTotalChars]; pure, unit-testable. */
    fun exceedsCharLimit(totalChars: Long, maxTotalChars: Long = MAX_TOTAL_DATA_URL_CHARS.toLong()): Boolean =
        totalChars > maxTotalChars

    /**
     * Renders every page as a white-background JPEG (long edge = [maxLongEdge], up-scaling included)
     * and returns the encoded data URLs, in page order. Throws [IllegalArgumentException] when the
     * document has more than [maxPages] pages or the encoded payload exceeds [maxTotalChars]. A
     * corrupt/unreadable PDF returns an empty list; a single failed page is skipped.
     */
    fun renderDataUrls(
        file: File,
        maxLongEdge: Int = MAX_LONG_EDGE,
        jpegQuality: Int = JPEG_QUALITY,
        maxPages: Int = MAX_PAGES,
        maxTotalChars: Long = MAX_TOTAL_DATA_URL_CHARS.toLong(),
    ): List<String> {
        val renderer = runCatching { openRenderer(file) }.getOrNull() ?: return emptyList()
        renderer.use {
            val pages = it.pageCount
            if (exceedsPageLimit(pages, maxPages)) throw IllegalArgumentException(tooLargeMessage(pages))
            val urls = ArrayList<String>(pages)
            var total = 0L
            for (index in 0 until pages) {
                val url = renderPage(it, index, maxLongEdge, jpegQuality) ?: continue
                total += url.length
                if (exceedsCharLimit(total, maxTotalChars)) {
                    throw IllegalArgumentException(tooLargeMessage(pages))
                }
                urls.add(url)
            }
            return urls
        }
    }

    private fun renderPage(
        renderer: PdfRenderer,
        index: Int,
        maxLongEdge: Int,
        jpegQuality: Int,
    ): String? = runCatching {
        renderer.openPage(index).use { page ->
            // PdfRenderer reports page size in 72 dpi points (A4 ≈ 595x842). Always scale the long
            // edge to maxLongEdge — including UP-scaling — so small Chinese text stays legible for
            // the LLM; only a non-positive target falls back to 1f.
            val longEdge = maxOf(1, maxOf(page.width, page.height))
            val scale = if (maxLongEdge > 0) {
                maxLongEdge.toFloat() / longEdge
            } else {
                1f
            }
            // ceil so the scaled bitmap never clips an edge.
            val width = maxOf(1, ceil(page.width * scale).toInt())
            val height = maxOf(1, ceil(page.height * scale).toInt())
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(Color.WHITE)
                val matrix = Matrix().apply { setScale(scale, scale) }
                page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                encodeJpeg(bitmap, jpegQuality)
            } finally {
                bitmap.recycle()
            }
        }
    }.getOrNull()

    private fun openRenderer(file: File): PdfRenderer {
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return try {
            PdfRenderer(descriptor)
        } catch (e: Exception) {
            descriptor.close()
            throw e
        }
    }

    private fun encodeJpeg(bitmap: Bitmap, quality: Int): String? {
        val out = ByteArrayOutputStream()
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) return null
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
