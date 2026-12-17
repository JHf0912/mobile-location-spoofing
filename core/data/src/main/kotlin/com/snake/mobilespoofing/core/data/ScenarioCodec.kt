package com.snake.mobilespoofing.core.data

import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import org.json.JSONArray

/**
 * The on-disk shape of a scenario's waypoint list.
 *
 * Waypoints are always stored as WGS84 pairs in `[latitude, longitude]` order, because that is
 * what the location injectors accept. Decoding never throws: a corrupt row must not take down
 * the scenarios stream, so any malformed value yields `null` for the caller to handle.
 */
object ScenarioCodec {
    fun encode(points: List<GeoPoint>): String {
        val array = JSONArray()
        for (point in points) {
            array.put(JSONArray().put(point.latitude).put(point.longitude))
        }
        return array.toString()
    }

    fun decode(json: String): List<GeoPoint>? {
        return try {
            val array = JSONArray(json)
            val points = ArrayList<GeoPoint>(array.length())
            for (index in 0 until array.length()) {
                val pair = array.optJSONArray(index) ?: return null
                if (pair.length() != 2) return null
                val latitude = (pair.opt(0) as? Number)?.toDouble() ?: return null
                val longitude = (pair.opt(1) as? Number)?.toDouble() ?: return null
                if (!latitude.isFinite() || !longitude.isFinite()) return null
                points.add(
                    GeoPoint(
                        latitude = latitude,
                        longitude = longitude,
                        coordType = CoordType.WGS84,
                    ),
                )
            }
            points
        } catch (_: Exception) {
            null
        }
    }
}
