package com.snake.mobilespoofing.ui.geo

import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceSearchMappingTest {

    @Test
    fun `address joins administrative levels and the street without separators`() {
        assertEquals(
            "江苏省南京市鼓楼区中山北路1号",
            formatPlaceAddress("江苏省", "南京市", "鼓楼区", "中山北路1号"),
        )
    }

    @Test
    fun `address skips blanks and exact duplicates`() {
        assertEquals("江苏省南京市", formatPlaceAddress("江苏省", "  ", "南京市", ""))
        assertEquals("江苏省南京市", formatPlaceAddress("江苏省", "江苏省", "南京市", null))
    }

    @Test
    fun `address skips a part already contained in an accepted one`() {
        // "南京市鼓楼区" already contains "南京市", so the shorter duplicate is dropped.
        assertEquals(
            "江苏省南京市鼓楼区",
            formatPlaceAddress("江苏省", "南京市", "南京市鼓楼区", ""),
        )
    }

    @Test
    fun `an empty address is an empty string, not placeholders`() {
        assertEquals("", formatPlaceAddress(null, " ", "", null))
    }

    @Test
    fun `poi mapping keeps name, levels and the full address`() {
        val hit = poiToPlaceHit(
            name = " 南京大学 ",
            province = "江苏省",
            city = "南京市",
            district = "鼓楼区",
            address = "汉口路22号",
            latitude = 32.056,
            longitude = 118.777,
        )!!

        assertEquals("南京大学", hit.name)
        assertEquals("江苏省南京市鼓楼区汉口路22号", hit.address)
        assertEquals("南京市", hit.city)
        assertEquals("鼓楼区", hit.district)
        assertEquals(32.056, hit.lat, 0.0)
        assertEquals(118.777, hit.lng, 0.0)
        assertNull(hit.distanceMeters)
    }

    @Test
    fun `poi mapping rejects an unusable coordinate`() {
        assertNull(poiToPlaceHit("x", null, null, null, null, Double.NaN, 118.0))
        assertNull(poiToPlaceHit("x", null, null, null, null, 91.0, 118.0))
        assertNull(poiToPlaceHit("x", null, null, null, null, 32.0, 181.0))
    }

    @Test
    fun `offline region hit maps to a GCJ02 place hit`() {
        val hit = regionHitToPlaceHit(RegionHit(display = "南京市", lat = 32.0608, lng = 118.7789))

        assertEquals("南京市", hit.name)
        assertEquals("南京市", hit.address)
        // The dataset is WGS84 while PlaceHit is GCJ02, so the offset is applied (not identical).
        assertTrue(hit.lat != 32.0608 || hit.lng != 118.7789)
        assertTrue(hit.lat in 31.9..32.2)
        assertTrue(hit.lng in 118.6..119.0)
    }

    @Test
    fun `offline display with a separator keeps the last segment as the name`() {
        val hit = regionHitToPlaceHit(RegionHit(display = "江苏省 / 南京市", lat = 32.0, lng = 118.8))

        assertEquals("南京市", hit.name)
        assertEquals("江苏省 / 南京市", hit.address)
    }

    @Test
    fun `distance formatting uses metres below one kilometre and kilometres above`() {
        assertEquals("350 m", formatDistanceMeters(350.4))
        assertEquals("1.2 km", formatDistanceMeters(1234.0))
        assertEquals("", formatDistanceMeters(-1.0))
        assertEquals("", formatDistanceMeters(Double.NaN))
    }

    @Test
    fun `distance from a current point is null without an origin and positive otherwise`() {
        val hit = poiToPlaceHit("x", null, null, null, null, 32.0608, 118.7789)!!

        assertNull(distanceMetersFrom(null, hit))
        val distance = distanceMetersFrom(
            GeoPoint(32.0608, 118.7789, CoordType.WGS84),
            hit,
        )
        assertNotNull(distance)
        assertTrue(distance!! < 2_000.0)
    }

    @Test
    fun `recent searches keep the newest first, dedupe ignoring case and cap the list`() {
        val existing = listOf("Nanjing University", "碧桂园", "新街口")

        assertEquals(
            listOf("碧桂园", "Nanjing University", "新街口"),
            mergeRecent(existing, "碧桂园"),
        )
        assertEquals(
            listOf("Nanjing University", "碧桂园", "新街口"),
            mergeRecent(existing, "Nanjing University"),
        )
    }

    @Test
    fun `recent searches are capped`() {
        val existing = (1..10).map { "query$it" }
        val merged = mergeRecent(existing, "new", max = 8)

        assertEquals(8, merged.size)
        assertEquals("new", merged.first())
    }

    @Test
    fun `blank recent queries are not stored`() {
        assertEquals(listOf("a"), mergeRecent(listOf("a"), "   "))
    }
}
