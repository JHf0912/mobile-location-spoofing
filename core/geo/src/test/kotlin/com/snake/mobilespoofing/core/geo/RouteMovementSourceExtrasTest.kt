package com.snake.mobilespoofing.core.geo

import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Extra coverage for the speed multiplier and per-waypoint dwell extensions. */
class RouteMovementSourceExtrasTest {

    private val origin = GeoPoint(39.9042, 116.4074, CoordType.WGS84)

    /** An eastward route whose legs are exactly the given lengths. */
    private fun routeOf(vararg legMeters: Double, closedLoop: Boolean = false): Route {
        var point = origin
        val points = mutableListOf(point)
        legMeters.forEach { leg ->
            point = GeoMath.destination(point, bearingDeg = 90.0, distanceMeters = leg)
            points += point
        }
        return Route.of(points, closedLoop)
    }

    // ---------------------------------------------------------------- speed multiplier

    @Test
    fun `a speed multiplier of 2 halves the travel time`() {
        val route = routeOf(1000.0)
        val normal = RouteMovementSource(route, speedMetersPerSecond = 10.0, endBehavior = EndBehavior.STOP)
        val fast = RouteMovementSource(
            route,
            speedMetersPerSecond = 10.0,
            endBehavior = EndBehavior.STOP,
            speedMultiplier = 2.0,
        )

        assertEquals(100_000L, normal.durationMs)
        assertEquals(50_000L, fast.durationMs)

        val mid = fast.fixAt(25_000L)
        assertEquals(500.0, GeoMath.haversineDistanceMeters(origin, mid.point), 1.0)
        assertEquals(20.0f, mid.speedMetersPerSecond, 1e-3f)
        assertEquals(
            GeoMath.haversineDistanceMeters(origin, normal.fixAt(50_000L).point),
            GeoMath.haversineDistanceMeters(origin, mid.point),
            0.5,
        )
    }

    @Test
    fun `a speed multiplier of five is allowed`() {
        val source = RouteMovementSource(
            routeOf(1000.0),
            speedMetersPerSecond = 10.0,
            endBehavior = EndBehavior.STOP,
            speedMultiplier = 5.0,
        )
        assertEquals(20_000L, source.durationMs)
        assertEquals(50.0f, source.fixAt(10_000L).speedMetersPerSecond, 1e-3f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a zero speed multiplier is rejected`() {
        RouteMovementSource(routeOf(1000.0), 10.0, EndBehavior.STOP, speedMultiplier = 0.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a negative speed multiplier is rejected`() {
        RouteMovementSource(routeOf(1000.0), 10.0, EndBehavior.STOP, speedMultiplier = -1.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a speed multiplier above five is rejected`() {
        RouteMovementSource(routeOf(1000.0), 10.0, EndBehavior.STOP, speedMultiplier = 5.01)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a NaN speed multiplier is rejected`() {
        RouteMovementSource(routeOf(1000.0), 10.0, EndBehavior.STOP, speedMultiplier = Double.NaN)
    }

    // ---------------------------------------------------------------- dwell

    @Test
    fun `a dwell holds the waypoint with zero speed and no bearing`() {
        val route = routeOf(100.0, 100.0)
        val source = RouteMovementSource(route, 10.0, EndBehavior.STOP, dwellSeconds = listOf(0.0, 5.0, 3.0))
        val wp1 = route.waypointsWgs84[1]

        // leg 1 takes ~10 s, then the 5 s dwell at waypoint 1 runs from ~10 s to ~15 s.
        val fix = source.fixAt(12_000L)
        assertEquals(wp1, fix.point)
        assertEquals(0f, fix.speedMetersPerSecond, 1e-6f)
        assertFalse(fix.hasBearing)
        assertNull(fix.bearingAccuracyDegrees)
        assertEquals(0.3f, fix.speedAccuracyMetersPerSecond!!, 1e-6f)

        // Still held one millisecond before the dwell ends.
        val almostOver = source.fixAt(14_999L)
        assertEquals(wp1, almostOver.point)
        assertEquals(0f, almostOver.speedMetersPerSecond, 1e-6f)
    }

    @Test
    fun `travel resumes after a dwell and the final waypoint dwells too`() {
        val route = routeOf(100.0, 100.0)
        val source = RouteMovementSource(route, 10.0, EndBehavior.STOP, dwellSeconds = listOf(0.0, 5.0, 3.0))

        // Dwell at wp1 is ~10 s..15 s, so 20 s is 5 s into the second leg: 150 m from the origin.
        val resumed = source.fixAt(20_000L)
        assertEquals(150.0, GeoMath.haversineDistanceMeters(origin, resumed.point), 1.0)
        assertTrue(resumed.hasBearing)
        assertEquals(10.0f, resumed.speedMetersPerSecond, 1e-4f)
        assertEquals(90.0f, resumed.bearingDegrees, 0.5f)

        // The final waypoint has its own 3 s dwell (~25 s..28 s).
        val atEnd = source.fixAt(26_000L)
        assertEquals(route.waypointsWgs84.last(), atEnd.point)
        assertEquals(0f, atEnd.speedMetersPerSecond, 1e-6f)
        assertFalse(atEnd.hasBearing)
    }

    @Test
    fun `stop duration includes the dwell time`() {
        val route = routeOf(100.0, 100.0)
        val plain = RouteMovementSource(route, 10.0, EndBehavior.STOP)
        val withDwell = RouteMovementSource(route, 10.0, EndBehavior.STOP, dwellSeconds = listOf(0.0, 5.0, 3.0))

        assertEquals(20_000L, plain.durationMs)
        assertEquals(28_000L, withDwell.durationMs)
        assertFalse(withDwell.isComplete(27_999L))
        assertTrue(withDwell.isComplete(28_000L))

        val after = withDwell.fixAt(40_000L)
        assertEquals(0f, after.speedMetersPerSecond, 1e-6f)
        assertFalse(after.hasBearing)
        assertEquals(0.0, GeoMath.haversineDistanceMeters(route.waypointsWgs84.last(), after.point), 0.01)
    }

    @Test
    fun `a dwell list shorter than the route treats the missing entries as zero`() {
        val route = routeOf(100.0, 100.0)
        val source = RouteMovementSource(route, 10.0, EndBehavior.STOP, dwellSeconds = listOf(0.0, 5.0))
        // wp1 (index 1) dwells 5 s; wp2 (index 2) is missing and therefore does not dwell at all.
        assertEquals(25_000L, source.durationMs)
        assertTrue(source.isComplete(25_000L))
        assertFalse(source.isComplete(24_999L))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a negative dwell is rejected`() {
        RouteMovementSource(routeOf(100.0, 100.0), 10.0, EndBehavior.STOP, dwellSeconds = listOf(0.0, -1.0, 0.0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a NaN dwell is rejected`() {
        RouteMovementSource(routeOf(100.0, 100.0), 10.0, EndBehavior.STOP, dwellSeconds = listOf(0.0, Double.NaN, 0.0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a dwell list longer than the route is rejected`() {
        RouteMovementSource(
            routeOf(100.0, 100.0),
            10.0,
            EndBehavior.STOP,
            dwellSeconds = listOf(0.0, 0.0, 0.0, 0.0),
        )
    }

    @Test
    fun `an empty dwell list is the same as no dwells`() {
        val route = routeOf(100.0, 100.0)
        val plain = RouteMovementSource(route, 10.0, EndBehavior.STOP)
        val empty = RouteMovementSource(route, 10.0, EndBehavior.STOP, dwellSeconds = emptyList())
        val zeros = RouteMovementSource(route, 10.0, EndBehavior.STOP, dwellSeconds = listOf(0.0, 0.0, 0.0))

        assertEquals(plain.durationMs, empty.durationMs)
        assertEquals(plain.durationMs, zeros.durationMs)
        assertEquals(plain.fixAt(5_000L), empty.fixAt(5_000L))
        assertEquals(plain.fixAt(5_000L), zeros.fixAt(5_000L))
    }

    // ---------------------------------------------------------------- LOOP

    @Test
    fun `a loop repeats its dwells every cycle including at the closing waypoint`() {
        val route = routeOf(100.0, 100.0, closedLoop = true)
        val source = RouteMovementSource(
            route,
            10.0,
            EndBehavior.LOOP,
            dwellSeconds = listOf(0.5, 1.0, 1.5),
        )

        // One lap: ~400 m at 10 m/s = ~40 s, plus 0.5 + 1.0 + 1.5 s of dwell = ~43 s.
        assertEquals(43_000L, source.cycleDurationMs)

        // ~10 s: arrived at waypoint 1, inside its 1 s dwell.
        val held = source.fixAt(10_500L)
        assertEquals(route.waypointsWgs84[1], held.point)
        assertEquals(0f, held.speedMetersPerSecond, 1e-6f)

        // ~42.5 s: the closing leg arrives at waypoint 0 and dwells there for 0.5 s.
        val closingDwell = source.fixAt(42_800L)
        assertEquals(route.waypointsWgs84[0], closingDwell.point)
        assertEquals(0f, closingDwell.speedMetersPerSecond, 1e-6f)

        // Same phase repeats one cycle later.
        for (t in listOf(2_500L, 10_500L, 22_000L, 30_000L)) {
            val a = source.fixAt(t)
            val b = source.fixAt(t + 43_000L)
            assertEquals(0.0, GeoMath.haversineDistanceMeters(a.point, b.point), 0.01)
            assertEquals(a.speedMetersPerSecond, b.speedMetersPerSecond, 1e-6f)
            assertEquals(a.hasBearing, b.hasBearing)
        }
        assertEquals(0.0, GeoMath.haversineDistanceMeters(source.fixAt(0L).point, source.fixAt(43_000L).point), 0.01)
    }

    // ---------------------------------------------------------------- PING_PONG

    @Test
    fun `ping pong dwells at the same waypoint indexes on the way back`() {
        val route = routeOf(100.0, 100.0)
        val source = RouteMovementSource(
            route,
            10.0,
            EndBehavior.PING_PONG,
            dwellSeconds = listOf(0.0, 1.0, 5.0),
        )
        val wp0 = route.waypointsWgs84[0]
        val wp1 = route.waypointsWgs84[1]
        val wp2 = route.waypointsWgs84[2]

        // Travel 40 s + outbound dwells (1 + 5) + return dwells (1 + 0) = 47 s.
        assertEquals(47_000L, source.cycleDurationMs)
        assertNull("a ping-pong never completes on its own", source.durationMs)

        // Outbound: dwell 1 s at wp1 (~10 s), dwell 5 s at wp2 (~21 s..26 s).
        assertEquals(wp1, source.fixAt(10_500L).point)
        assertEquals(wp2, source.fixAt(23_000L).point)
        assertEquals(0f, source.fixAt(23_000L).speedMetersPerSecond, 1e-6f)

        // Return leg: heading flips, and we are 40 m back from the far end at 30 s.
        val back = source.fixAt(30_000L)
        assertEquals(270.0f, back.bearingDegrees, 0.5f)
        assertEquals(160.0, GeoMath.haversineDistanceMeters(origin, back.point), 1.0)

        // Back at wp1 it dwells again — same index, same 1 s hold.
        val backAtWp1 = source.fixAt(36_500L)
        assertEquals(wp1, backAtWp1.point)
        assertEquals(0f, backAtWp1.speedMetersPerSecond, 1e-6f)
        assertFalse(backAtWp1.hasBearing)

        // The whole cycle then repeats from wp0.
        val start = source.fixAt(0L)
        val nextCycle = source.fixAt(47_000L)
        assertEquals(0.0, GeoMath.haversineDistanceMeters(start.point, nextCycle.point), 0.01)
        assertEquals(start.hasBearing, nextCycle.hasBearing)

        // wp0 has no dwell (index 0 is 0.0): the return arrives and goes straight back out.
        assertTrue(source.fixAt(47_000L - 100L).hasBearing)
        assertEquals(wp0, route.waypointsWgs84[0])
    }

    // ---------------------------------------------------------------- spec pass-through

    @Test
    fun `route spec passes multiplier and dwell through to the source`() {
        val a = origin
        val b = GeoMath.destination(a, bearingDeg = 90.0, distanceMeters = 100.0)
        val spec = MovementSpec.RouteSpec(
            waypointsWgs84 = listOf(a, b),
            speedMetersPerSecond = 10.0,
            endBehavior = EndBehavior.STOP,
            speedMultiplier = 2.0,
            dwellSeconds = listOf(0.0, 4.0),
        )
        val source = spec.toMovementSource()

        // ~100 m at 20 m/s is ~5 s of travel, then 4 s of dwell at the final waypoint.
        assertEquals(9_000L, source.durationMs)
        assertFalse(source.isComplete(8_999L))
        assertTrue(source.isComplete(9_000L))

        val dwellFix = source.fixAt(7_000L)
        assertEquals(0f, dwellFix.speedMetersPerSecond, 1e-6f)
        assertFalse(dwellFix.hasBearing)
        assertEquals(b, dwellFix.point)

        val movingFix = source.fixAt(2_500L)
        assertEquals(50.0, GeoMath.haversineDistanceMeters(a, movingFix.point), 0.5)
        assertEquals(20.0f, movingFix.speedMetersPerSecond, 1e-3f)
    }

    @Test
    fun `route spec defaults keep the old behaviour`() {
        val a = origin
        val b = GeoMath.destination(a, bearingDeg = 90.0, distanceMeters = 100.0)
        val spec = MovementSpec.RouteSpec(listOf(a, b), 10.0, EndBehavior.STOP)
        assertEquals(1.0, spec.speedMultiplier, 0.0)
        assertTrue(spec.dwellSeconds.isEmpty())

        val source = spec.toMovementSource()
        assertEquals(10_000L, source.durationMs)
        assertEquals(50.0, GeoMath.haversineDistanceMeters(a, source.fixAt(5_000L).point), 0.5)
        assertEquals(10.0f, source.fixAt(5_000L).speedMetersPerSecond, 1e-3f)
    }
}