package com.snake.mobilespoofing.ai

import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Thrown when an LLM response cannot be read as a [ScenarioDraft]. The message is user-readable.
 */
class ScenarioParseException(message: String) : Exception(message)

/**
 * Reads the JSON object an LLM returns into a [ScenarioDraft].
 *
 * The model is instructed to answer with JSON only, but models still wrap it in ```json fences or
 * add a sentence around it, so the first complete {...} block is extracted and parsed. Structural
 * problems (no JSON, malformed JSON, a missing required field) throw a [ScenarioParseException]
 * whose message can be shown to the user directly. Semantic checks (coordinate ranges, enum
 * names, waypoint counts) are [ScenarioValidator]'s job; the parser only reports what came out of
 * the model.
 */
object ScenarioJsonParser {

    /**
     * Parses [raw] into a draft, tolerating code fences and surrounding prose.
     *
     * @throws ScenarioParseException with a readable Chinese message when no JSON object is found,
     *   the JSON is malformed, or a required field is missing / has the wrong type.
     */
    fun parse(raw: String): ScenarioDraft {
        val candidates = jsonObjectCandidates(raw)
        if (candidates.isEmpty()) {
            throw ScenarioParseException("LLM 回复中没有找到完整的 JSON 对象（需要 {...}）。")
        }
        var lastError: ScenarioParseException? = null
        for (candidate in candidates) {
            try {
                return readDraft(JSONObject(candidate))
            } catch (e: JSONException) {
                // Keep the first (outermost) error: it describes the reply the model actually
                // sent, not one of the nested objects the candidate scan also visits.
                if (lastError == null) {
                    lastError = ScenarioParseException("JSON 格式有误：${e.message ?: "无法解析"}")
                }
            } catch (e: ScenarioParseException) {
                if (lastError == null) lastError = e
            }
        }
        throw lastError ?: ScenarioParseException("JSON 格式有误：无法解析")
    }

    /** Like [parse], but returns null instead of throwing. */
    fun parseOrNull(raw: String): ScenarioDraft? =
        try {
            parse(raw)
        } catch (_: ScenarioParseException) {
            null
        }

    private fun readDraft(root: JSONObject): ScenarioDraft {
        val name = root.requiredString("name")
        val mode = root.requiredString("mode")
        val rawWaypoints = root.opt("waypoints")
        if (rawWaypoints == null || rawWaypoints == JSONObject.NULL) {
            throw ScenarioParseException("缺少必填字段：waypoints")
        }
        val array = rawWaypoints as? JSONArray
            ?: throw ScenarioParseException("字段 waypoints 必须是数组")
        val waypoints = ArrayList<GeoPoint>(array.length())
        for (index in 0 until array.length()) {
            waypoints.add(readWaypoint(array.opt(index), index))
        }
        return ScenarioDraft(
            name = name.trim(),
            mode = mode.trim().uppercase(),
            waypoints = waypoints,
            speedName = root.optionalString("speedName")?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
            endBehaviorName = root.optionalString("endBehaviorName")?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
            note = root.optionalString("note").orEmpty(),
            source = "AI",
        )
    }

    private fun readWaypoint(raw: Any?, index: Int): GeoPoint {
        val position = index + 1
        return when (raw) {
            is JSONObject -> {
                val latitude = readCoordinate(raw, "lat", "latitude")
                    ?: throw ScenarioParseException("第 $position 个坐标点缺少 lat 字段")
                val longitude = readCoordinate(raw, "lng", "longitude")
                    ?: throw ScenarioParseException("第 $position 个坐标点缺少 lng 字段")
                GeoPoint(latitude, longitude, CoordType.WGS84)
            }

            is JSONArray -> {
                if (raw.length() < 2) {
                    throw ScenarioParseException("第 $position 个坐标点必须是 [lat, lng] 两个数字")
                }
                val latitude = (raw.opt(0) as? Number)?.toDouble()
                    ?: throw ScenarioParseException("第 $position 个坐标点的纬度必须是数字")
                val longitude = (raw.opt(1) as? Number)?.toDouble()
                    ?: throw ScenarioParseException("第 $position 个坐标点的经度必须是数字")
                GeoPoint(latitude, longitude, CoordType.WGS84)
            }

            else -> throw ScenarioParseException("第 $position 个坐标点必须是包含 lat/lng 的对象")
        }
    }

    private fun readCoordinate(obj: JSONObject, primary: String, alias: String): Double? {
        val value = when {
            obj.has(primary) -> obj.opt(primary)
            obj.has(alias) -> obj.opt(alias)
            else -> return null
        }
        if (value == null || value == JSONObject.NULL) return null
        return when (value) {
            is Number -> value.toDouble()
            is String -> value.trim().toDoubleOrNull()
                ?: throw ScenarioParseException("字段 $primary 必须是数字")
            else -> throw ScenarioParseException("字段 $primary 必须是数字")
        }
    }

    private fun JSONObject.requiredString(key: String): String {
        val value = opt(key)
        if (value == null || value == JSONObject.NULL) {
            throw ScenarioParseException("缺少必填字段：$key")
        }
        return value as? String ?: throw ScenarioParseException("字段 $key 必须是字符串")
    }

    private fun JSONObject.optionalString(key: String): String? {
        if (!has(key)) return null
        return when (val value = opt(key)) {
            null, JSONObject.NULL -> null
            is String -> value
            is Number, is Boolean -> value.toString()
            else -> throw ScenarioParseException("字段 $key 必须是字符串")
        }
    }
}

/**
 * Returns the text of the first complete JSON object starting at a `{`, ignoring braces inside
 * JSON strings (and their escapes). Returns null when no balanced object exists.
 */
internal fun extractFirstJsonObject(raw: String): String? {
    var searchFrom = 0
    while (searchFrom < raw.length) {
        val start = raw.indexOf('{', searchFrom)
        if (start < 0) return null
        val end = matchingBraceEnd(raw, start)
        if (end >= 0) return raw.substring(start, end + 1)
        searchFrom = start + 1
    }
    return null
}

/**
 * Every balanced top-level {...} block in [raw], in order. The parser tries them one by one so a
 * stray brace in the prose before the real JSON does not sink an otherwise usable reply.
 */
internal fun jsonObjectCandidates(raw: String): List<String> {
    val out = ArrayList<String>()
    var index = 0
    while (index < raw.length) {
        val start = raw.indexOf('{', index)
        if (start < 0) break
        val end = matchingBraceEnd(raw, start)
        if (end >= 0) out.add(raw.substring(start, end + 1))
        index = start + 1
    }
    return out
}

private fun matchingBraceEnd(raw: String, start: Int): Int {
    var depth = 0
    var inString = false
    var escaped = false
    for (i in start until raw.length) {
        val c = raw[i]
        if (inString) {
            when {
                escaped -> escaped = false
                c == '\\' -> escaped = true
                c == '"' -> inString = false
            }
        } else {
            when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
    }
    return -1
}
