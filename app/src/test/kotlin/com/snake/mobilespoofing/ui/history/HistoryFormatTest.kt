package com.snake.mobilespoofing.ui.history

import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryFormatTest {

    @Test
    fun `formats sub-hour durations as mm colon ss`() {
        assertEquals("00:00", formatRunDuration(0L))
        assertEquals("01:05", formatRunDuration(65_000L))
        assertEquals("59:59", formatRunDuration(3_599_000L))
    }

    @Test
    fun `formats an hour or more as h colon mm colon ss`() {
        assertEquals("1:00:00", formatRunDuration(3_600_000L))
        assertEquals("1:01:01", formatRunDuration(3_661_000L))
    }

    @Test
    fun `clamps negative durations to zero`() {
        assertEquals("00:00", formatRunDuration(-5_000L))
    }

    @Test
    fun `formats a timestamp as date and minute in the default zone`() {
        val originalLocale = Locale.getDefault()
        val originalZone = TimeZone.getDefault()
        try {
            Locale.setDefault(Locale.US)
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

            assertEquals("1970-01-01 00:00", formatRunTime(0L))
            assertEquals("2023-11-14 22:13", formatRunTime(1_700_000_000_000L))
        } finally {
            Locale.setDefault(originalLocale)
            TimeZone.setDefault(originalZone)
        }
    }
}
