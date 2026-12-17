package com.snake.mobilespoofing.ui.social

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialFormatTest {

    @Test
    fun `zero timestamp renders blank`() {
        assertEquals("", formatSocialTime(0L))
        assertEquals("", formatSocialTime(-1L))
    }

    @Test
    fun `seconds and milliseconds are both accepted`() {
        val seconds = 1_700_000_000L
        assertEquals(formatSocialTime(seconds), formatSocialTime(seconds * 1_000L))
        assertTrue(formatSocialTime(seconds).isNotBlank())
    }

    @Test
    fun `unread badge caps at 99 plus`() {
        assertEquals("3", unreadBadge(3))
        assertEquals("99", unreadBadge(99))
        assertEquals("99+", unreadBadge(100))
    }
}
