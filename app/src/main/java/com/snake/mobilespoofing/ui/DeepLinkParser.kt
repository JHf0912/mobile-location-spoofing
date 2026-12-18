package com.snake.mobilespoofing.ui

import android.net.Uri
import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import java.net.URI
import java.net.URLDecoder
import org.json.JSONArray

/**
 * A WGS84 position imported from a deep link or a shared snippet.
 *
 * [start] is the `start=1` hint carried by `mobilespoofing://set`. It is still parsed for backward
 * compatibility with the `tools/adb-cli` companion, but it has **no effect**: a link may only set
 * the point, never start a session on the user's behalf (see MainActivity).
 */
data class WgsPoint(
    val latitude: Double,
    val longitude: Double,
    val start: Boolean = false,
) {
    fun toGeoPoint(): GeoPoint = GeoPoint(latitude, longitude, CoordType.WGS84)
}

/**
 * The only things a deep link is allowed to do. Deliberately a tiny closed set: a link can select a
 * point or a route, never trigger an arbitrary ViewModel operation.
 */
sealed interface PendingLocationAction {
    /** `mobilespoofing://set?...` — set one static point. Never starts a session automatically. */
    data class SetPoint(val point: WgsPoint) : PendingLocationAction

    /** `mobilespoofing://route` — replace the editor with a route of WGS84 waypoints. */
    data class SetRoute(val points: List<GeoPoint>) : PendingLocationAction

    /** `ACTION_SEND` text/plain share — extract the first coordinate pair and set it. */
    data class SharedPoint(val point: WgsPoint) : PendingLocationAction
}

/**
 * Pure parser for the app's inbound deep links and shared text.
 *
 * The public functions that take an [android.net.Uri] are thin adapters over the string-based
 * functions, so every rule (scheme, host, ranges, caps) is exercised by plain JVM unit tests
 * without needing Android's Uri implementation.
 */
object DeepLinkParser {
    const val SCHEME = "mobilespoofing"
    const val HOST_SET = "set"
    const val HOST_ROUTE = "route"

    /** Intent extra that carries the route JSON `[[lat,lng], ...]`. */
    const val EXTRA_ROUTE_JSON = "routeJson"

    /** Intent action used by the share sheet. Kept as a literal so the parser stays JVM-testable. */
    private const val ACTION_SEND = "android.intent.action.SEND"

    const val MIN_ROUTE_POINTS = 2
    const val MAX_ROUTE_POINTS = 500

    private const val MIN_LATITUDE = -90.0
    private const val MAX_LATITUDE = 90.0
    private const val MIN_LONGITUDE = -180.0
    private const val MAX_LONGITUDE = 180.0

    // ---- Android Uri adapters -------------------------------------------------------------

    fun parseSet(uri: Uri?): WgsPoint? = parseSetUrl(uri?.toString())

    fun parseRoute(uri: Uri?, routeJsonExtra: String?): List<GeoPoint>? =
        parseRouteUrl(uri?.toString(), routeJsonExtra)

    // ---- Pure string parsing --------------------------------------------------------------

    /** Parses `mobilespoofing://set?lat=..&lng=..&start=1`. Returns null on any invalid input. */
    fun parseSetUrl(url: String?): WgsPoint? {
        val parsed = parseUri(url) ?: return null
        if (parsed.scheme != SCHEME || parsed.host != HOST_SET) return null

        val latitude = parsed.query["lat"]?.toDoubleOrNull() ?: return null
        val longitude = (parsed.query["lng"] ?: parsed.query["lon"])?.toDoubleOrNull() ?: return null
        if (!isValidCoordinate(latitude, longitude)) return null
        return WgsPoint(latitude, longitude, start = parseStartFlag(parsed.query["start"]))
    }

    /**
     * Parses `mobilespoofing://route` with either an explicit `routeJson` extra (preferred; the
     * `adb-cli` uses this because a long JSON payload is awkward in a query string) or a `points`
     * query parameter encoded as `lat,lng;lat,lng`.
     */
    fun parseRouteUrl(url: String?, routeJsonExtra: String?): List<GeoPoint>? {
        val parsed = parseUri(url) ?: return null
        if (parsed.scheme != SCHEME || parsed.host != HOST_ROUTE) return null

        val payload = routeJsonExtra?.takeIf { it.isNotBlank() }
            ?: parsed.query[EXTRA_ROUTE_JSON.lowercase()]
            ?: parsed.query["points"]
            ?: return null
        return parseRoutePoints(payload)
    }

    /**
     * Finds the first valid coordinate pair inside arbitrary shared text.
     *
     * Supported shapes, in priority order: `geo:lat,lng`; a labelled Chinese form such as
     * `纬度 32.4698 经度 119.9402` (also with `：` and `，`); and a bare `lat,lng` / `lat，lng`.
     */
    fun parseSharedText(text: String?): WgsPoint? {
        val input = text?.takeIf { it.isNotBlank() } ?: return null
        return firstValid(input, GEO_PAIR)
            ?: firstValid(input, LABELLED_PAIR)
            ?: firstValid(input, PLAIN_PAIR)
    }

    /**
     * Classifies an intent into the one action it is allowed to request, or null.
     * [sharedText] is only consulted for [ACTION_SEND]; [routeJson] only for the VIEW route link.
     */
    fun parseIntent(
        action: String?,
        uri: String?,
        routeJson: String?,
        sharedText: String?,
    ): PendingLocationAction? {
        if (action == ACTION_SEND) {
            return parseSharedText(sharedText)?.let(PendingLocationAction::SharedPoint)
        }
        if (uri.isNullOrBlank()) return null

        parseRouteUrl(uri, routeJson)?.let { return PendingLocationAction.SetRoute(it) }
        parseSetUrl(uri)?.let { return PendingLocationAction.SetPoint(it) }
        return null
    }

    // ---- Internals -------------------------------------------------------------------------

    private data class ParsedUri(
        val scheme: String,
        val host: String,
        val query: Map<String, String>,
    )

    private fun parseUri(url: String?): ParsedUri? {
        val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return null
        }
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase() ?: return null
        return ParsedUri(scheme, host, parseQuery(uri.rawQuery))
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrEmpty()) return emptyMap()
        val result = linkedMapOf<String, String>()
        for (part in rawQuery.split('&')) {
            if (part.isEmpty()) continue
            val key = part.substringBefore('=', missingDelimiterValue = "")
            val value = part.substringAfter('=', missingDelimiterValue = "")
            if (key.isEmpty()) continue
            result[decode(key).lowercase()] = decode(value)
        }
        return result
    }

    private fun decode(value: String): String = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (_: Exception) {
        value
    }

    private fun parseStartFlag(value: String?): Boolean {
        val normalized = value?.trim()?.lowercase() ?: return false
        return normalized in setOf("1", "true", "yes", "on")
    }

    private fun parseRoutePoints(payload: String): List<GeoPoint>? {
        val trimmed = payload.trim()
        return if (trimmed.startsWith("[")) parseJsonRoute(trimmed) else parseDelimitedRoute(trimmed)
    }

    private fun parseJsonRoute(text: String): List<GeoPoint>? {
        val array = try {
            JSONArray(text)
        } catch (_: Exception) {
            return null
        }
        if (array.length() !in MIN_ROUTE_POINTS..MAX_ROUTE_POINTS) return null

        val points = ArrayList<GeoPoint>(array.length())
        for (index in 0 until array.length()) {
            val pair = array.optJSONArray(index) ?: return null
            if (pair.length() < 2) return null
            val latitude = pair.optDouble(0, Double.NaN)
            val longitude = pair.optDouble(1, Double.NaN)
            if (!isValidCoordinate(latitude, longitude)) return null
            points += GeoPoint(latitude, longitude, CoordType.WGS84)
        }
        return points
    }

    private fun parseDelimitedRoute(text: String): List<GeoPoint>? {
        val pairs = text.split(';', '|').map { it.trim() }.filter { it.isNotEmpty() }
        if (pairs.size !in MIN_ROUTE_POINTS..MAX_ROUTE_POINTS) return null

        val points = ArrayList<GeoPoint>(pairs.size)
        for (pair in pairs) {
            val parts = pair.split(',').map { it.trim() }
            if (parts.size != 2) return null
            val latitude = parts[0].toDoubleOrNull() ?: return null
            val longitude = parts[1].toDoubleOrNull() ?: return null
            if (!isValidCoordinate(latitude, longitude)) return null
            points += GeoPoint(latitude, longitude, CoordType.WGS84)
        }
        return points
    }

    private fun firstValid(input: String, pattern: Regex): WgsPoint? =
        pattern.findAll(input).firstNotNullOfOrNull { match ->
            val latitude = match.groupValues[1].toDoubleOrNull()
            val longitude = match.groupValues[2].toDoubleOrNull()
            if (latitude != null && longitude != null && isValidCoordinate(latitude, longitude)) {
                WgsPoint(latitude, longitude)
            } else {
                null
            }
        }

    private fun isValidCoordinate(latitude: Double, longitude: Double): Boolean =
        latitude.isFinite() && longitude.isFinite() &&
            latitude in MIN_LATITUDE..MAX_LATITUDE && longitude in MIN_LONGITUDE..MAX_LONGITUDE

    private const val NUMBER = """-?(?:\d+(?:\.\d+)?|\.\d+)"""

    private val GEO_PAIR = Regex("""geo:\s*($NUMBER)\s*[,，]\s*($NUMBER)""", RegexOption.IGNORE_CASE)

    /** `纬度 32.4698 经度 119.9402`, `纬度：32.4698，经度：119.9402`, etc. */
    private val LABELLED_PAIR =
        Regex("""纬度\s*[:：]?\s*($NUMBER)[^0-9-]{0,8}?经度\s*[:：]?\s*($NUMBER)""")

    private val PLAIN_PAIR = Regex("""($NUMBER)\s*[,，]\s*($NUMBER)""")
}
