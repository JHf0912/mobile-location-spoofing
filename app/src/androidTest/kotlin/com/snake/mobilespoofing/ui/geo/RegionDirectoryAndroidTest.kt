package com.snake.mobilespoofing.ui.geo

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Exercises [RegionDirectory] against the real packaged assets.
 *
 * `regions/countries.json` is plain JSON while `regions/CN.json.gz` is gzip. Before the fix,
 * `readAssetText` always wrapped `GZIPInputStream`, so the plain file never loaded and country
 * search (e.g. "Japan") always returned nothing.
 */
@RunWith(AndroidJUnit4::class)
class RegionDirectoryAndroidTest {

    private val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets

    @Test
    fun plainCountriesJsonLoadsAndJapanIsSearchable() = runBlocking {
        val hits = RegionDirectory(assets).search("Japan", limit = 10)
        assertTrue("expected at least one match for Japan, got $hits", hits.isNotEmpty())
        assertTrue("Japan should appear by name: $hits", hits.any { it.display.contains("Japan", true) })
    }

    @Test
    fun chineseDatasetLoads() = runBlocking {
        // A Chinese query proves the CN dataset (gzip in the source tree, plain in the APK because
        // AAPT decompresses `.gz`) is decoded rather than skipped.
        val hits = RegionDirectory(assets).search("北京", limit = 10)
        assertTrue("expected Beijing in the CN dataset, got $hits", hits.isNotEmpty())
    }
}
