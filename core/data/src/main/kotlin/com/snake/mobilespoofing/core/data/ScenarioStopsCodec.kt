package com.snake.mobilespoofing.core.data

import org.json.JSONArray

/**
 * The on-disk shape of a scenario's per-waypoint dwell times: a JSON array of seconds, e.g.
 * `[0.0,5.0,0.0]`. `ScenarioEntity.stopsJson` holds `null` for scenarios that never had stops
 * (legacy rows, or a plain route with no pause), which decodes to an empty list.
 *
 * Decoding is deliberately forgiving in the same spirit as [ScenarioCodec]: this runs on the
 * scenarios stream, so a corrupt value must yield an empty list rather than throw and kill the
 * Flow. Negative or non-finite dwell times are clamped to 0.0; a non-numeric entry makes the whole
 * array malformed and also yields an empty list.
 */
object ScenarioStopsCodec {
    fun encode(stops: List<Double>): String =
        // Built by hand rather than via JSONArray.toString(): the Android and JVM org.json
        // implementations format doubles differently ("0.0" vs "0"), and the stored JSON is part
        // of the schema, so it must be stable across both. Double.toString() emits valid JSON
        // numbers and every non-finite/negative value is normalized to 0.0 first.
        stops.joinToString(separator = ",", prefix = "[", postfix = "]") { normalize(it).toString() }

    fun decode(json: String?): List<Double> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            val stops = ArrayList<Double>(array.length())
            for (index in 0 until array.length()) {
                val value = (array.opt(index) as? Number)?.toDouble() ?: return emptyList()
                if (!value.isFinite()) return emptyList()
                stops.add(normalize(value))
            }
            stops
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun normalize(value: Double): Double =
        if (value.isFinite() && value > 0.0) value else 0.0
}
