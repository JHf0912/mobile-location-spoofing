package com.snake.mobilespoofing.ai

import com.snake.mobilespoofing.core.geo.EndBehavior
import com.snake.mobilespoofing.core.geo.TravelSpeeds
import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import java.util.Locale

/**
 * Deterministic, offline fallback for the scenario assistant. Used when no LLM_API_KEY is
 * configured (or when the online call fails), so the feature still works without a network.
 *
 * It recognises a deliberately small vocabulary:
 *  - mode: 单点 / 静态 ... vs 路线 / 路径 / 轨迹; else 2+ coordinate pairs imply a route;
 *  - speed: 步行 / 跑步 / 骑行 / 驾车 (plus a few common synonyms) -> TravelSpeeds name;
 *  - end behavior: 循环 -> LOOP, 往返 -> PING_PONG, 停止 -> STOP (ROUTE defaults to STOP);
 *  - coordinates: "32.4698,119.9402" pairs, any number, separated by any punctuation;
 *  - distance: "2 公里" / "500 米". With a single point this synthesises a second waypoint
 *    straight north, so "从 32.4698,119.9402 步行 2 公里" becomes a two-point route.
 *
 * [parse] returns null when the text has no coordinate pair; it never throws. Semantic
 * correctness is still checked by [ScenarioValidator] by the caller.
 */
object OfflineScenarioParser {

    const val NO_COORDINATE_MESSAGE = "离线解析需要至少一组坐标，例如：32.4698,119.9402"

    private const val METERS_PER_DEGREE_LATITUDE = 111_320.0

    private val COORDINATE_PAIR = Regex("""(-?\d{1,3}(?:\.\d+)?)\s*[,，]\s*(-?\d{1,3}(?:\.\d+)?)""")
    private val DISTANCE = Regex("""(\d+(?:\.\d+)?)\s*(公里|千米|km|米|m)""", RegexOption.IGNORE_CASE)

    private val STATIC_WORDS = listOf("单点", "静态", "静止", "固定点", "定点")
    private val ROUTE_WORDS = listOf("路线", "路径", "轨迹", "route")

    private val SPEED_KEYWORDS: List<Pair<String, TravelSpeeds>> = listOf(
        "步行" to TravelSpeeds.WALKING,
        "走路" to TravelSpeeds.WALKING,
        "散步" to TravelSpeeds.WALKING,
        "walking" to TravelSpeeds.WALKING,
        "跑步" to TravelSpeeds.RUNNING,
        "慢跑" to TravelSpeeds.RUNNING,
        "running" to TravelSpeeds.RUNNING,
        "骑行" to TravelSpeeds.CYCLING,
        "骑车" to TravelSpeeds.CYCLING,
        "自行车" to TravelSpeeds.CYCLING,
        "cycling" to TravelSpeeds.CYCLING,
        "驾车" to TravelSpeeds.DRIVING,
        "开车" to TravelSpeeds.DRIVING,
        "驾驶" to TravelSpeeds.DRIVING,
        "driving" to TravelSpeeds.DRIVING,
    )

    fun parse(text: String): ScenarioDraft? {
        val source = text.trim()
        if (source.isEmpty()) return null

        val points = findCoordinates(source)
        if (points.isEmpty()) return null

        val distanceMeters = findDistanceMeters(source)
        val speed = findSpeed(source)
        val hasStaticWord = STATIC_WORDS.any { source.contains(it, ignoreCase = true) }
        val hasRouteWord = ROUTE_WORDS.any { source.contains(it, ignoreCase = true) }

        val mode = when {
            hasStaticWord -> ScenarioModes.STATIC
            hasRouteWord -> ScenarioModes.ROUTE
            points.size >= 2 -> ScenarioModes.ROUTE
            distanceMeters != null -> ScenarioModes.ROUTE
            else -> ScenarioModes.STATIC
        }

        val truncated = points.size > ScenarioValidator.MAX_WAYPOINTS
        var waypoints = if (truncated) points.take(ScenarioValidator.MAX_WAYPOINTS) else points

        val noteParts = ArrayList<String>()
        noteParts += "离线规则解析"
        if (mode == ScenarioModes.ROUTE && waypoints.size == 1 && distanceMeters != null) {
            waypoints = waypoints + endpointNorthOf(waypoints.first(), distanceMeters)
            noteParts += "按正北方向约 ${formatDistance(distanceMeters)} 生成终点"
        } else if (distanceMeters != null) {
            noteParts += "描述中提到约 ${formatDistance(distanceMeters)}"
        }
        if (truncated) noteParts += "只保留前 ${ScenarioValidator.MAX_WAYPOINTS} 个坐标点"

        val speedName = if (mode == ScenarioModes.ROUTE) {
            (speed ?: TravelSpeeds.WALKING).name
        } else {
            speed?.name
        }
        val endBehaviorName = if (mode == ScenarioModes.ROUTE) {
            (findEndBehavior(source) ?: EndBehavior.STOP).name
        } else {
            null
        }

        return ScenarioDraft(
            name = deriveName(mode, speed, distanceMeters, waypoints.size),
            mode = mode,
            waypoints = waypoints,
            speedName = speedName,
            endBehaviorName = endBehaviorName,
            note = noteParts.joinToString("；"),
            source = "AI",
        )
    }

    private fun findCoordinates(text: String): List<GeoPoint> =
        COORDINATE_PAIR.findAll(text).mapNotNull { match ->
            val latitude = match.groupValues[1].toDoubleOrNull() ?: return@mapNotNull null
            val longitude = match.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
            GeoPoint(latitude, longitude, CoordType.WGS84)
        }.toList()

    private fun findSpeed(text: String): TravelSpeeds? =
        SPEED_KEYWORDS.firstOrNull { text.contains(it.first, ignoreCase = true) }?.second

    private fun findDistanceMeters(text: String): Double? {
        val match = DISTANCE.find(text) ?: return null
        val value = match.groupValues[1].toDoubleOrNull() ?: return null
        val unit = match.groupValues[2].lowercase(Locale.ROOT)
        return if (unit == "公里" || unit == "千米" || unit == "km") value * 1000.0 else value
    }

    private fun findEndBehavior(text: String): EndBehavior? = when {
        text.contains("循环") || text.contains("环线") ||
            text.contains("loop", ignoreCase = true) -> EndBehavior.LOOP

        text.contains("往返") || text.contains("来回") ||
            text.contains("ping", ignoreCase = true) -> EndBehavior.PING_PONG

        text.contains("停止") || text.contains("结束") ||
            text.contains("停在终点") -> EndBehavior.STOP

        else -> null
    }

    /** Deterministic endpoint [meters] due north of [start] (flat-earth approximation, fine here). */
    private fun endpointNorthOf(start: GeoPoint, meters: Double): GeoPoint {
        val latitude = (start.latitude + meters / METERS_PER_DEGREE_LATITUDE).coerceIn(-90.0, 90.0)
        return GeoPoint(latitude, start.longitude, CoordType.WGS84)
    }

    private fun deriveName(
        mode: String,
        speed: TravelSpeeds?,
        distanceMeters: Double?,
        waypointCount: Int,
    ): String {
        val kind = if (mode == ScenarioModes.ROUTE) "路线" else "单点"
        val speedLabel = when (speed) {
            TravelSpeeds.WALKING -> "步行"
            TravelSpeeds.RUNNING -> "跑步"
            TravelSpeeds.CYCLING -> "骑行"
            TravelSpeeds.DRIVING -> "驾车"
            null -> "离线"
        }
        val lead = speedLabel + kind
        return when {
            distanceMeters != null -> "$lead · ${formatDistance(distanceMeters)}"
            waypointCount > 1 -> "$lead · $waypointCount 个点"
            else -> lead
        }
    }

    private fun formatDistance(meters: Double): String =
        if (meters >= 1000.0) {
            val km = meters / 1000.0
            if (km == km.toLong().toDouble()) "${km.toLong()} 公里"
            else String.format(Locale.US, "%.1f 公里", km)
        } else {
            if (meters == meters.toLong().toDouble()) "${meters.toLong()} 米"
            else String.format(Locale.US, "%.0f 米", meters)
        }
}
