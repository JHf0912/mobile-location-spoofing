package com.snake.mobilespoofing.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Pure-JVM coverage for the parts of the in-app updater that carry URL / math / filename logic.
 * The networking and installer paths need an Android device and are exercised by the debug build.
 */
class UpdateDownloaderPureTest {

    private val baseUrl = "https://mobile.uhbijn.icu"

    // ---- UpdateUrl.resolve ------------------------------------------------------------------

    @Test
    fun `absolute https url is returned unchanged`() {
        assertEquals(
            "https://cdn.example.com/app.apk",
            UpdateUrl.resolve("https://cdn.example.com/app.apk", baseUrl),
        )
    }

    @Test
    fun `absolute http url is rejected (https only)`() {
        assertNull(UpdateUrl.resolve("http://cdn.example.com/app.apk", baseUrl))
    }

    @Test
    fun `relative path against an http base is rejected (https only)`() {
        assertNull(UpdateUrl.resolve("/downloads/app.apk", "http://mobile.uhbijn.icu"))
    }

    @Test
    fun `leading slash resolves against the base url`() {
        assertEquals(
            "https://mobile.uhbijn.icu/downloads/app.apk",
            UpdateUrl.resolve("/downloads/app.apk", baseUrl),
        )
    }

    @Test
    fun `base url trailing slash does not double up`() {
        assertEquals(
            "https://mobile.uhbijn.icu/downloads/app.apk",
            UpdateUrl.resolve("/downloads/app.apk", "https://mobile.uhbijn.icu/"),
        )
    }

    @Test
    fun `relative path without slash is invalid`() {
        assertNull(UpdateUrl.resolve("downloads/app.apk", baseUrl))
    }

    @Test
    fun `unknown scheme is invalid`() {
        assertNull(UpdateUrl.resolve("ftp://example.com/app.apk", baseUrl))
    }

    @Test
    fun `blank url is invalid`() {
        assertNull(UpdateUrl.resolve("   ", baseUrl))
    }

    // ---- UpdateDownloadMath.percent --------------------------------------------------------

    @Test
    fun `percent is null when total is unknown`() {
        assertNull(UpdateDownloadMath.percent(downloaded = 100, total = 0))
        assertNull(UpdateDownloadMath.percent(downloaded = 100, total = -1))
    }

    @Test
    fun `percent is a rounded-down integer`() {
        assertEquals(50, UpdateDownloadMath.percent(downloaded = 50, total = 100))
        assertEquals(33, UpdateDownloadMath.percent(downloaded = 1, total = 3))
        assertEquals(0, UpdateDownloadMath.percent(downloaded = 0, total = 100))
    }

    @Test
    fun `percent clamps above one hundred`() {
        assertEquals(100, UpdateDownloadMath.percent(downloaded = 150, total = 100))
    }

    @Test
    fun `percent handles large totals without overflow`() {
        assertEquals(100, UpdateDownloadMath.percent(downloaded = Long.MAX_VALUE / 2, total = Long.MAX_VALUE / 2))
    }

    // ---- sanitizeVersionName ---------------------------------------------------------------

    @Test
    fun `plain version name is kept`() {
        assertEquals("0.1.5", sanitizeVersionName("0.1.5"))
    }

    @Test
    fun `disallowed characters are dropped`() {
        assertEquals("v015", sanitizeVersionName("v 0/1:5"))
    }

    @Test
    fun `empty result falls back to update`() {
        assertEquals("update", sanitizeVersionName("///"))
        assertEquals("update", sanitizeVersionName(""))
    }

    @Test
    fun `allowed punctuation survives`() {
        assertEquals("1.0.0-beta_1", sanitizeVersionName("1.0.0-beta_1"))
    }
}
