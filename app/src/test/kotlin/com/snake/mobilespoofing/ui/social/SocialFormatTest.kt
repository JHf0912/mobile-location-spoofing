package com.snake.mobilespoofing.ui.social

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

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

    @Test
    fun `chat list time is relative for recent days and dated for older days`() {
        val zone = ZoneId.systemDefault()
        val nowDate = LocalDate.of(2026, 12, 22)
        val now = nowDate.atTime(20, 0).atZone(zone).toInstant().toEpochMilli()
        fun at(date: LocalDate, hour: Int = 10) =
            date.atTime(hour, 30).atZone(zone).toInstant().toEpochMilli()

        assertEquals("10:30", formatSocialTime(at(nowDate), now))
        assertEquals("昨天", formatSocialTime(at(nowDate.minusDays(1)), now))
        assertTrue(formatSocialTime(at(nowDate.minusDays(3)), now).startsWith("星期"))
        assertEquals("11月1日", formatSocialTime(at(LocalDate.of(2026, 11, 1)), now))
        assertEquals("2025/12/1", formatSocialTime(at(LocalDate.of(2025, 12, 1)), now))
    }
}
