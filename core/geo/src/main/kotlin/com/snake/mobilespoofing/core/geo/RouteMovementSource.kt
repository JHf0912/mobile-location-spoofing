/*
 * The 1×–5× playback multiplier and "dwell at each waypoint" concept are adapted from
 * 0xfnzero/gps-locator. Copyright (c) 2026 0xfnzero, MIT License.
 * See docs/third-party/NOTICE.md. The implementation here is an independently written pure function.
 */
package com.snake.mobilespoofing.core.geo

import com.snake.mobilespoofing.core.model.Fix
import com.snake.mobilespoofing.core.model.GeoPoint
import kotlin.math.roundToLong

/**
 * One phase of a route schedule: either travelling along the route or holding at a waypoint.
 *
 * A dwell is expressed as a zero-length leg with [dwellWaypointIndex] set, which keeps the two
 * cases in one flat time-ordered list instead of two parallel structures that could disagree.
 */
private data class RoutePhase(
    val startMeters: Double,
    val endMeters: Double,
    val durationSeconds: Double,
    val reversed: Boolean,
    /** Non-null while dwelling at that waypoint. */
    val dwellWaypointIndex: Int?,
)

/**
 * The full ordered phase list plus cumulative start times, so `elapsed -> phase` is a binary
 * search. Precomputed once in the constructor: `fixAt` must not allocate per tick.
 */
private class RouteSchedule(val phases: List<RoutePhase>) {
    val startSeconds: DoubleArray = DoubleArray(phases.size)
    val totalSeconds: Double

    init {
        var cursor = 0.0
        for (i in phases.indices) {
            startSeconds[i] = cursor
            cursor += phases[i].durationSeconds
        }
        totalSeconds = cursor
    }

    fun phaseIndexAt(t: Double): Int {
        val found = startSeconds.binarySearch(t)
        // An exact hit on a boundary belongs to the phase that *starts* there, which is what makes
        // the turnaround instant report the return leg rather than the outbound one.
        if (found >= 0) return found.coerceAtMost(phases.size - 1)
        return (-found - 2).coerceIn(0, phases.size - 1)
    }
}

/**
 * Moves along a [Route] at a constant ground speed, optionally faster than nominal and pausing at
 * waypoints.
 *
 * Position is a pure function of elapsed time, so a tick that fires late reports the correct
 * position for that moment instead of lagging behind by however long it was delayed. Dwells are
 * part of that function, not a counter incremented by ticks: a 1 Hz timer and a 10 Hz one therefore
 * visit exactly the same waypoints for the same wall-clock time.
 *
 * @param speedMultiplier scales the travel speed; `2.0` halves the time a leg takes. Bounded to
 *   `(0, 5]` because a route played back at 20× is no longer travel in any meaningful sense and
 *   makes the reported speed fiction.
 * @param dwellSeconds per-waypoint hold time, indexed like [Route.waypointsWgs84]. Empty means no
 *   dwells; a shorter list means the missing entries are `0` (no hold). A waypoint's dwell applies
 *   when the route *arrives* at it — the first waypoint is only "arrived at" at the end of a loop
 *   cycle, never at `elapsedMs = 0`.
 */
class RouteMovementSource(
    private val route: Route,
    private val speedMetersPerSecond: Double,
    private val endBehavior: EndBehavior,
    private val speedMultiplier: Double = 1.0,
    private val dwellSeconds: List<Double> = emptyList(),
) : MovementSource {

    private val effectiveSpeed: Double = speedMetersPerSecond * speedMultiplier

    init {
        require(speedMetersPerSecond > 0.0) {
            "speedMetersPerSecond must be positive, got $speedMetersPerSecond"
        }
        require(speedMultiplier > 0.0 && speedMultiplier <= MAX_SPEED_MULTIPLIER) {
            "speedMultiplier must be in (0, $MAX_SPEED_MULTIPLIER], got $speedMultiplier"
        }
        require(route.totalMeters > 0.0) { "route has zero length" }
        require(endBehavior != EndBehavior.LOOP || route.closedLoop) {
            "EndBehavior.LOOP walks a closed ring, so the route must be built with closedLoop = true; " +
                "an open route would teleport back to the start at the end of every cycle"
        }
        require(dwellSeconds.size <= route.waypointsWgs84.size) {
            "dwellSeconds has ${dwellSeconds.size} entries but the route has only " +
                "${route.waypointsWgs84.size} waypoints"
        }
        require(dwellSeconds.all { it.isFinite() && it >= 0.0 }) {
            "dwellSeconds must be finite and non-negative, got $dwellSeconds"
        }
    }

    private val schedule: RouteSchedule = buildSchedule()

    /** Where the trip ends for [EndBehavior.STOP]: the last point reached by one lap. */
    private val endPoint: GeoPoint = route.positionAt(route.totalMeters).point

    /**
     * Length of one full cycle: a lap for LOOP, out-and-back for PING_PONG, and the whole trip
     * (including dwells) for STOP.
     */
    val cycleDurationMs: Long = (schedule.totalSeconds * 1000.0).roundToLong()

    override val durationMs: Long? = when (endBehavior) {
        EndBehavior.STOP -> cycleDurationMs
        EndBehavior.LOOP, EndBehavior.PING_PONG -> null
    }

    override fun fixAt(elapsedMs: Long): Fix {
        val elapsedSeconds = elapsedMs / 1000.0
        return when (endBehavior) {
            EndBehavior.STOP -> {
                val t = elapsedSeconds.coerceAtLeast(0.0)
                if (t >= schedule.totalSeconds) {
                    stoppedFix(endPoint)
                } else {
                    fixAtTime(t)
                }
            }
            // Double.mod, never the % operator. Kotlin's % on Double is truncated and takes the
            // sign of the dividend, so a negative elapsed time would come back negative and the
            // phase lookup would silently land on the first phase.
            EndBehavior.LOOP, EndBehavior.PING_PONG -> fixAtTime(elapsedSeconds.mod(schedule.totalSeconds))
        }
    }

    private fun fixAtTime(t: Double): Fix {
        val index = schedule.phaseIndexAt(t)
        val phase = schedule.phases[index]

        val dwellAt = phase.dwellWaypointIndex
        if (dwellAt != null) {
            // A receiver that is holding still reports the waypoint exactly, no heading, zero speed.
            return stoppedFix(route.waypointsWgs84[dwellAt])
        }

        val localSeconds = t - schedule.startSeconds[index]
        val fraction = if (phase.durationSeconds > 0.0) {
            (localSeconds / phase.durationSeconds).coerceIn(0.0, 1.0)
        } else {
            1.0
        }
        val distance = phase.startMeters + (phase.endMeters - phase.startMeters) * fraction
        val position = route.positionAt(distance)

        val bearing = if (phase.reversed) {
            // positionAt returns the *forward* bearing of the leg. Travelling back along it means
            // the opposite direction — mirroring the distance alone would report a heading 180°
            // off for the entire return leg.
            GeoMath.normalizeBearing(position.bearingDeg + 180.0)
        } else {
            position.bearingDeg
        }

        return Fix(
            point = position.point,
            speedMetersPerSecond = effectiveSpeed.toFloat(),
            bearingDegrees = bearing.toFloat(),
            hasBearing = true,
            verticalAccuracyMeters = 10f,
            // A real receiver's speed error scales with how fast it is going; 5% is a
            // realistic floor-ish estimate, with 0.3 m/s as the absolute lower bound.
            speedAccuracyMetersPerSecond = maxOf(0.3f, effectiveSpeed.toFloat() * 0.05f),
            bearingAccuracyDegrees = 10f,
        )
    }

    private fun stoppedFix(point: GeoPoint): Fix = Fix(
        point = point,
        speedMetersPerSecond = 0f,
        bearingDegrees = 0f,
        hasBearing = false,
        // Stopped: no heading at all, so no bearing accuracy either. Speed is a solid zero,
        // hence a tight (but nonzero) speed accuracy.
        speedAccuracyMetersPerSecond = 0.3f,
        bearingAccuracyDegrees = null,
    )

    /**
     * Builds the phase list.
     *
     * A "lap" is the same for every end behaviour: leg `i` runs from waypoint `i` to waypoint
     * `(i + 1) % size`, and a closed ring contributes its closing leg, which is also how
     * [EndBehavior.STOP] on a closed route kept ending at the first waypoint before dwells existed.
     * LOOP repeats one lap; PING_PONG appends the exact reverse lap; STOP takes one lap.
     */
    private fun buildSchedule(): RouteSchedule {
        val points = route.waypointsWgs84
        val distances = route.waypointDistancesMeters
        val legCount = if (route.closedLoop) points.size else points.size - 1
        val phases = mutableListOf<RoutePhase>()

        fun dwell(atWaypoint: Int) {
            val seconds = dwellSeconds.getOrElse(atWaypoint) { 0.0 }
            if (seconds > 0.0) {
                val at = distances[atWaypoint]
                phases += RoutePhase(
                    startMeters = at,
                    endMeters = at,
                    durationSeconds = seconds,
                    reversed = false,
                    dwellWaypointIndex = atWaypoint,
                )
            }
        }

        fun forwardLeg(legIndex: Int) {
            val from = distances[legIndex]
            val to = distances[legIndex + 1]
            phases += RoutePhase(
                startMeters = from,
                endMeters = to,
                durationSeconds = (to - from) / effectiveSpeed,
                reversed = false,
                dwellWaypointIndex = null,
            )
            dwell((legIndex + 1) % points.size)
        }

        fun reverseLeg(legIndex: Int) {
            val from = distances[legIndex + 1]
            val to = distances[legIndex]
            phases += RoutePhase(
                startMeters = from,
                endMeters = to,
                durationSeconds = (from - to) / effectiveSpeed,
                reversed = true,
                dwellWaypointIndex = null,
            )
            dwell(legIndex)
        }

        for (i in 0 until legCount) forwardLeg(i)
        if (endBehavior == EndBehavior.PING_PONG) {
            // Same waypoint indexes in reverse: the hold at each waypoint is symmetric, so the
            // return pass ends up dwelling at 0 while the outbound pass dwelled at the far end.
            for (i in legCount - 1 downTo 0) reverseLeg(i)
        }

        return RouteSchedule(phases)
    }

    companion object {
        /** Upper bound on [RouteMovementSource.speedMultiplier]. */
        const val MAX_SPEED_MULTIPLIER: Double = 5.0
    }
}
