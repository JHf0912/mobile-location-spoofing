package com.snake.mobilespoofing.ui.scenario

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.core.geo.EndBehavior
import com.snake.mobilespoofing.core.geo.GeoMath
import com.snake.mobilespoofing.core.geo.TravelSpeeds
import com.snake.mobilespoofing.core.model.GeoPoint
import java.util.Locale
import kotlin.math.roundToInt

/** Distance and expected duration of one route, as shown on the scenario card / editor. */
internal data class RouteSummary(
    val totalMeters: Double,
    val durationSeconds: Double,
    val waypointCount: Int,
)

/**
 * Pure estimate of a route's length and play time.
 *
 * It deliberately mirrors [com.snake.mobilespoofing.core.geo.RouteMovementSource] instead of
 * constructing a full movement source: it must stay callable from a Compose card and from unit
 * tests without a `Route`/scheduler allocation, and a small drift (±0.5% haversine) between the
 * displayed estimate and the real playback is acceptable. [EndBehavior.PING_PONG] doubles the
 * distance, [EndBehavior.LOOP] closes the ring, and dwell time is added at every waypoint reached.
 *
 * Returns null when there is nothing runnable to summarise.
 */
internal fun routeSummary(
    points: List<GeoPoint>,
    speedMetersPerSecond: Double,
    endBehavior: EndBehavior,
    speedMultiplier: Double = 1.0,
    dwellSeconds: List<Double> = emptyList(),
): RouteSummary? {
    if (points.size < 2) return null
    if (!speedMetersPerSecond.isFinite() || speedMetersPerSecond <= 0.0) return null
    val multiplier = if (speedMultiplier.isFinite() && speedMultiplier > 0.0) speedMultiplier else 1.0
    val effectiveSpeed = speedMetersPerSecond * multiplier
    if (effectiveSpeed <= 0.0) return null

    var pathMeters = 0.0
    for (index in 0 until points.size - 1) {
        pathMeters += GeoMath.haversineDistanceMeters(points[index], points[index + 1])
    }
    val closeLoop = endBehavior == EndBehavior.LOOP
    if (closeLoop && points.size > 1) {
        pathMeters += GeoMath.haversineDistanceMeters(points.last(), points.first())
    }
    val totalMeters = if (endBehavior == EndBehavior.PING_PONG) pathMeters * 2 else pathMeters
    if (!totalMeters.isFinite() || totalMeters <= 0.0) return null

    // Dwell mirrors RouteMovementSource exactly: a waypoint is held when the route *arrives* at it.
    //  - STOP pays stops[1..n-1] (the first waypoint is never "arrived at").
    //  - LOOP pays every stop once per lap, including the closing return to waypoint 0.
    //  - PING_PONG pays out and back, but the two endpoints are each reached only once per lap:
    //    2 * sum(all stops) - stops[0] - stops[n-1].
    val dwellAt = DoubleArray(points.size) { dwellSeconds.getOrElse(it) { 0.0 }.coerceAtLeast(0.0) }
    val dwellTotal = when (endBehavior) {
        EndBehavior.STOP -> (1 until points.size).sumOf { dwellAt[it] }
        EndBehavior.LOOP -> dwellAt.sum()
        EndBehavior.PING_PONG -> 2.0 * dwellAt.sum() - dwellAt[0] - dwellAt[points.size - 1]
    }
    val travelSeconds = totalMeters / effectiveSpeed

    return RouteSummary(
        totalMeters = totalMeters,
        durationSeconds = travelSeconds + dwellTotal,
        waypointCount = points.size,
    )
}

/** Same estimate, taking the editor's own value types (used by the scenario editor/card). */
internal fun routeSummary(
    points: List<GeoPoint>,
    travelSpeed: TravelSpeeds,
    endBehavior: EndBehavior,
    speedMultiplier: Double = 1.0,
    dwellSeconds: List<Double> = emptyList(),
): RouteSummary? = routeSummary(
    points = points,
    speedMetersPerSecond = travelSpeed.metersPerSecond,
    endBehavior = endBehavior,
    speedMultiplier = speedMultiplier,
    dwellSeconds = dwellSeconds,
)

/** `总距离 ≈ 1.23 km · 预计 2 分 5 秒` in the current locale. */
@Composable
internal fun routeSummaryText(summary: RouteSummary): String {
    val distanceKm = String.format(Locale.ROOT, "%.2f", summary.totalMeters / 1000.0)
    val duration = formatDuration(summary.durationSeconds.toLong())
    return stringResource(R.string.route_summary, distanceKm, duration)
}

@Composable
internal fun formatDuration(totalSeconds: Long): String {
    val seconds = totalSeconds.coerceAtLeast(0L)
    return if (seconds < 60L) {
        stringResource(R.string.route_summary_seconds, seconds.toInt())
    } else {
        val minutes = seconds / 60L
        val rest = (seconds % 60L).toInt()
        stringResource(R.string.route_summary_minutes, minutes.toInt(), rest)
    }
}

/** Non-composable duration used where a plain string is needed (kept for tests/diagnostics). */
internal fun formatDurationPlain(totalSeconds: Double): String {
    val seconds = totalSeconds.roundToInt().coerceAtLeast(0)
    return if (seconds < 60) "${seconds}s" else "${seconds / 60}m ${seconds % 60}s"
}
