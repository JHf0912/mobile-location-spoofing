package com.snake.mobilespoofing.ui.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM tests for the video-compression plan: the resolution/bitrate ladder, even-dimension
 * rounding (odd H.264 widths fail on some encoders) and the ≤ 5 MB upload gate.
 */
class VideoCompressionPlanTest {

    private fun attempt(height: Int, bitrate: Int = 1_000_000) =
        VideoCompressionAttempt(maxHeight = height, videoBitrate = bitrate)

    @Test
    fun `attempt ladder drops both height and bitrate at every rung`() {
        val attempts = VIDEO_COMPRESSION_ATTEMPTS

        assertEquals(listOf(720, 540, 480, 360), attempts.map { it.maxHeight })
        assertEquals(
            listOf(2_500_000, 1_600_000, 1_000_000, 600_000),
            attempts.map { it.videoBitrate },
        )
        for (index in 1 until attempts.size) {
            assertTrue(attempts[index].maxHeight < attempts[index - 1].maxHeight)
            assertTrue(attempts[index].videoBitrate < attempts[index - 1].videoBitrate)
        }
        assertTrue(attempts.all { it.maxHeight % 2 == 0 })
    }

    @Test
    fun `evenDimension rounds odd values down and never returns a non-positive size`() {
        assertEquals(720, evenDimension(721))
        assertEquals(540, evenDimension(540))
        assertEquals(1080, evenDimension(1081))
        assertEquals(2, evenDimension(3))
        assertEquals(2, evenDimension(1))
        assertEquals(2, evenDimension(0))
        assertEquals(2, evenDimension(-5))
        for (value in 2..2000) {
            assertEquals(0, evenDimension(value) % 2)
            assertTrue(evenDimension(value) <= value)
        }
    }

    @Test
    fun `scale height caps tall sources and never upscales`() {
        val plan = attempt(720)

        assertEquals(720, scaleHeightFor(1080, plan))
        assertEquals(540, scaleHeightFor(1080, attempt(540)))
        assertNull(scaleHeightFor(720, plan))
        assertNull(scaleHeightFor(480, plan))
        assertEquals(360, scaleHeightFor(361, attempt(360)))
    }

    @Test
    fun `a missing source height still applies the attempt cap`() {
        assertEquals(720, scaleHeightFor(null, attempt(720)))
        assertEquals(540, scaleHeightFor(null, attempt(540)))
        assertEquals(360, scaleHeightFor(null, attempt(360)))
    }

    @Test
    fun `uploadable sizes are non-empty and at most five megabytes`() {
        val cap = MAX_SOCIAL_MEDIA_BYTES.toLong()

        assertEquals(5L * 1024 * 1024, cap)
        assertFalse(isUploadableVideoSize(0))
        assertFalse(isUploadableVideoSize(-1))
        assertTrue(isUploadableVideoSize(1))
        assertTrue(isUploadableVideoSize(cap))
        assertFalse(isUploadableVideoSize(cap + 1))
    }
}
