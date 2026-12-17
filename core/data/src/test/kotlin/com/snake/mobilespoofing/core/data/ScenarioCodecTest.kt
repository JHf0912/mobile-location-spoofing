package com.snake.mobilespoofing.core.data

import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScenarioCodecTest {

    @Test
    fun `encode then decode round-trips waypoints as wgs84`() {
        val original = listOf(
            GeoPoint(latitude = 32.4698, longitude = 119.9402, coordType = CoordType.GCJ02),
            GeoPoint(latitude = 31.2304, longitude = 121.4737, coordType = CoordType.WGS84),
        )

        val decoded = ScenarioCodec.decode(ScenarioCodec.encode(original))

        assertEquals(
            original.map { it.copy(coordType = CoordType.WGS84) },
            decoded,
        )
        assertTrue(decoded!!.all { it.coordType == CoordType.WGS84 })
    }

    @Test
    fun `encode emits latitude longitude pairs`() {
        val json = ScenarioCodec.encode(listOf(GeoPoint(32.4698, 119.9402, CoordType.WGS84)))

        assertEquals("[[32.4698,119.9402]]", json)
    }

    @Test
    fun `empty array decodes to an empty list`() {
        assertEquals("[]", ScenarioCodec.encode(emptyList()))
        assertEquals(emptyList<GeoPoint>(), ScenarioCodec.decode("[]"))
    }

    @Test
    fun `malformed json returns null instead of throwing`() {
        listOf(
            "",
            "not json",
            "[",
            "{}",
            "null",
            "[1,2]",
            "[[1]]",
            "[[1,2,3]]",
            "[[1,\"x\"]]",
            "[[1,2],[3]]",
        ).forEach { bad ->
            assertNull("expected null for $bad", ScenarioCodec.decode(bad))
        }
    }

    @Test
    fun `out of range numbers are decoded as written for the caller to validate`() {
        assertEquals(
            listOf(GeoPoint(200.0, -999.0, CoordType.WGS84)),
            ScenarioCodec.decode("[[200,-999]]"),
        )
    }
}
