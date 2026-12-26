package com.snake.mobilespoofing.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM tests for the size/page gates in [PdfPageRenderer]. Actual rendering needs Android's
 * `PdfRenderer`, so only the limit logic is covered here.
 */
class PdfPageRendererLimitsTest {

    @Test
    fun `page limit trips only above the maximum`() {
        assertFalse(PdfPageRenderer.exceedsPageLimit(PdfPageRenderer.MAX_PAGES))
        assertFalse(PdfPageRenderer.exceedsPageLimit(1))
        assertTrue(PdfPageRenderer.exceedsPageLimit(PdfPageRenderer.MAX_PAGES + 1))
        assertTrue(PdfPageRenderer.exceedsPageLimit(200, maxPages = 60))
        assertEquals(60, PdfPageRenderer.MAX_PAGES)
    }

    @Test
    fun `character limit trips only above the maximum`() {
        val cap = PdfPageRenderer.MAX_TOTAL_DATA_URL_CHARS.toLong()
        assertFalse(PdfPageRenderer.exceedsCharLimit(cap))
        assertTrue(PdfPageRenderer.exceedsCharLimit(cap + 1))
        assertTrue(PdfPageRenderer.exceedsCharLimit(100, maxTotalChars = 50))
    }

    @Test
    fun `too large message names the page count`() {
        val message = PdfPageRenderer.tooLargeMessage(75)
        assertTrue(message.contains("75"))
        assertTrue(message.contains("PDF"))
        assertTrue(message.contains("拆分"))
    }
}
