package com.snake.mobilespoofing.ui.scenario

import com.snake.mobilespoofing.core.geo.EndBehavior
import com.snake.mobilespoofing.core.geo.GeoMath
import com.snake.mobilespoofing.core.geo.TravelSpeeds
import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteSummaryTest {

    private val beijing = GeoPoint(39.9042, 116.4074, CoordType.WGS84)
    private val shanghai = GeoPoint(31.2304, 121.4737, CoordType.WGS84)
    private val hangzhou = GeoPoint(30.2741, 120.1551, CoordType.WGS84)

    @Test
    fun `fewer than two points has no summary`() {
        assertNull(routeSummary(emptyList(), 1.4, EndBehavior.STOP))
        assertNull(routeSummary(listOf(beijing), 1.4, EndBehavior.STOP))
    }

    @Test
    fun `a single leg uses the haversine distance at the chosen speed`() {
        val summary = routeSummary(listOf(beijing, shanghai), TravelSpeeds.WALKING, EndBehavior.STOP)!!

        val expectedMeters = GeoMath.haversineDistanceMeters(beijing, shanghai)
        assertEquals(expectedMeters, summary.totalMeters, 0.5)
        assertEquals(expectedMeters / TravelSpeeds.WALKING.metersPerSecond, summary.durationSeconds, 0.001)
        assertEquals(2, summary.waypointCount)
    }

    @Test
    fun `a 2x multiplier halves travel time`() {
        val base = routeSummary(listOf(beijing, shanghai), TravelSpeeds.CYCLING, EndBehavior.STOP)!!
        val fast = routeSummary(
            listOf(beijing, shanghai),
            TravelSpeeds.CYCLING,
            EndBehavior.STOP,
            speedMultiplier = 2.0,
        )!!

        assertEquals(base.totalMeters, fast.totalMeters, 0.5)
        assertEquals(base.durationSeconds / 2.0, fast.durationSeconds, 0.001)
    }

    @Test
    fun `dwell seconds are added on top of travel time`() {
        val plain = routeSummary(listOf(beijing, shanghai), TravelSpeeds.WALKING, EndBehavior.STOP)!!
        val halted = routeSummary(
            listOf(beijing, shanghai),
            TravelSpeeds.WALKING,
            EndBehavior.STOP,
            dwellSeconds = listOf(10.0, 5.0),
        )!!

        // STOP never pays a dwell at the starting waypoint, so only stops[1] (= 5.0) is added.
        assertEquals(plain.durationSeconds + 5.0, halted.durationSeconds, 0.001)
    }

    @Test
    fun `loop dwell pays every stop once while ping pong skips both endpoints once`() {
        val points = listOf(beijing, shanghai, hangzhou)
        val stops = listOf(4.0, 6.0, 8.0)
        val travel = GeoMath.haversineDistanceMeters(beijing, shanghai) +
            GeoMath.haversineDistanceMeters(shanghai, hangzhou)
        val speed = TravelSpeeds.DRIVING.metersPerSecond

        val loop = routeSummary(points, TravelSpeeds.DRIVING, EndBehavior.LOOP, dwellSeconds = stops)!!
        val loopTravel = travel + GeoMath.haversineDistanceMeters(hangzhou, beijing)
        assertEquals(loopTravel / speed + 18.0, loop.durationSeconds, 0.001)

        val pingPong = routeSummary(points, TravelSpeeds.DRIVING, EndBehavior.PING_PONG, dwellSeconds = stops)!!
        // 2 * sum(4,6,8) - 4 - 8 = 24 s of dwell, on top of the doubled travel time.
        assertEquals(travel * 2.0 / speed + 24.0, pingPong.durationSeconds, 0.001)
    }

    @Test
    fun `loop closes the ring so its distance exceeds the open route`() {
        val points = listOf(beijing, shanghai, hangzhou)
        val open = routeSummary(points, TravelSpeeds.DRIVING, EndBehavior.STOP)!!
        val loop = routeSummary(points, TravelSpeeds.DRIVING, EndBehavior.LOOP)!!

        assertEquals(
            open.totalMeters + GeoMath.haversineDistanceMeters(hangzhou, beijing),
            loop.totalMeters,
            0.5,
        )
    }

    @Test
    fun `ping pong doubles the distance`() {
        val points = listOf(beijing, shanghai, hangzhou)
        val oneWay = routeSummary(points, TravelSpeeds.DRIVING, EndBehavior.STOP)!!
        val thereAndBack = routeSummary(points, TravelSpeeds.DRIVING, EndBehavior.PING_PONG)!!

        assertEquals(oneWay.totalMeters * 2.0, thereAndBack.totalMeters, 0.5)
        assertEquals(oneWay.durationSeconds * 2.0, thereAndBack.durationSeconds, 0.001)
    }

    @Test
    fun `non-positive speed has no summary`() {
        assertNull(routeSummary(listOf(beijing, shanghai), 0.0, EndBehavior.STOP))
        assertNull(routeSummary(listOf(beijing, shanghai), -1.0, EndBehavior.STOP))
    }

    @Test
    fun `a malformed multiplier falls back to 1x`() {
        val normal = routeSummary(listOf(beijing, shanghai), TravelSpeeds.WALKING, EndBehavior.STOP)!!
        val bad = routeSummary(
            listOf(beijing, shanghai),
            TravelSpeeds.WALKING,
            EndBehavior.STOP,
            speedMultiplier = 0.0,
        )!!

        assertTrue(bad.durationSeconds == normal.durationSeconds)
    }
}
