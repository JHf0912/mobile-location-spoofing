package com.snake.mobilespoofing.ui.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Parsing/matching are pure functions over JSON text, so they run on the JVM with the test
 * implementation of `org.json`; only the AssetManager read itself needs a device.
 */
class RegionDirectoryTest {

    private val cnJson = """
        [
          {
            "name": "Jiangsu",
            "native": "江苏省",
            "point": [33.0, 120.0],
            "districts": [
              {"name": "Nanjing", "native": "南京市", "point": [32.060833, 118.778889]},
              {"name": "Suzhou", "native": "苏州市", "point": [31.3, 120.619444]}
            ],
            "cities": [
              {"name": "Nanjing", "native": "", "point": [32.06167, 118.77778]},
              {"name": "Kunshan", "native": "", "point": [31.37762, 120.95431]}
            ]
          },
          {
            "name": "Broken",
            "native": "坏数据",
            "point": []
          }
        ]
    """.trimIndent()

    private val countriesJson = """
        [
          {"code": "JP", "name": "Japan", "point": [36.0, 138.0]},
          {"code": "XX", "name": "No Point"},
          {"code": "FR", "name": "France", "point": [46.0, 2.0]}
        ]
    """.trimIndent()

    @Test
    fun `cn parser keeps provinces districts and cities and drops entries without a usable point`() {
        val entries = regionEntriesFromCn(cnJson)

        // 1 province + 2 districts + 2 cities; "Broken" has an empty point and is skipped.
        assertEquals(5, entries.size)
        assertTrue(entries.any { it.native == "江苏省" })
        assertTrue(entries.any { it.native == "南京市" && it.lat == 32.060833 })
        assertTrue(entries.any { it.name == "Kunshan" })
    }

    @Test
    fun `search matches the native name and the english name`() {
        val entries = regionEntriesFromCn(cnJson)

        val byNative = matchRegions(entries, "南京")
        assertEquals(1, byNative.size)
        assertEquals("南京市", byNative.single().display)

        val byEnglish = matchRegions(entries, "kunshan")
        assertEquals("Kunshan", byEnglish.single().display)
    }

    @Test
    fun `search de-duplicates the same label at the same place`() {
        val entries = listOf(
            RegionEntry("Nanjing", "", 32.060833, 118.778889),
            RegionEntry("Nanjing", "", 32.060833, 118.778889),
            RegionEntry("Nanjing South", "", 31.9, 118.8),
        )

        val hits = matchRegions(entries, "Nanjing")

        assertEquals(2, hits.size)
        assertEquals("Nanjing", hits.first().display)
    }

    @Test
    fun `blank query and zero limit yield nothing`() {
        val entries = regionEntriesFromCn(cnJson)
        assertTrue(matchRegions(entries, "  ").isEmpty())
        assertTrue(matchRegions(entries, "南京", limit = 0).isEmpty())
    }

    @Test
    fun `limit caps the result count`() {
        val entries = (1..50).map { RegionEntry("City$it", "城市$it", 30.0 + it, 120.0 + it) }
        assertEquals(30, matchRegions(entries, "城市").size)
        assertEquals(5, matchRegions(entries, "城市", limit = 5).size)
    }

    @Test
    fun `country entries without a point are dropped`() {
        val entries = regionEntriesFromCountries(countriesJson)
        assertEquals(listOf("Japan", "France"), entries.map { it.name })
    }
}
