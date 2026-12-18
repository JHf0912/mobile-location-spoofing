package com.snake.mobilespoofing.update

import org.json.JSONObject

/** The whole `GET /admin/api/app-version` body: newest version plus published history. */
data class AdminAppVersion(
    val latest: AppVersionInfo?,
    val history: List<AppVersionInfo> = emptyList(),
)

/**
 * Tolerant parsing for both app-version feeds (org.json only, so it is plain-JVM unit-testable).
 *
 * Every entry point accepts a raw body string or a parsed [JSONObject] and returns null instead
 * of throwing on malformed input. Both camelCase (what the live server sends) and snake_case
 * keys are accepted, and missing optional fields fall back to their defaults.
 */
object AppVersionJson {

    /** `GET /api/app/version` body: `{"latest": {...} | null}`. */
    fun parseLatest(text: String?): AppVersionInfo? {
        if (text.isNullOrBlank()) return null
        return try {
            parseLatest(JSONObject(text))
        } catch (_: Exception) {
            null
        }
    }

    fun parseLatest(json: JSONObject?): AppVersionInfo? {
        if (json == null) return null
        val latest = json.optJSONObject("latest")
        if (latest != null) return parseInfo(latest)
        // Also accept a bare version object (no "latest" wrapper).
        if (json.has("versionCode") || json.has("version_code")) return parseInfo(json)
        return null
    }

    /** `GET /admin/api/app-version` body: `{"latest": {...} | null, "history": [...]}`. */
    fun parseAdmin(text: String?): AdminAppVersion? {
        if (text.isNullOrBlank()) return null
        return try {
            parseAdmin(JSONObject(text))
        } catch (_: Exception) {
            null
        }
    }

    fun parseAdmin(json: JSONObject?): AdminAppVersion? {
        if (json == null) return null
        val latest = json.optJSONObject("latest")?.let(::parseInfo)
        val array = json.optJSONArray("history")
        val history = if (array == null) {
            emptyList()
        } else {
            (0 until array.length()).mapNotNull { index -> array.optJSONObject(index)?.let(::parseInfo) }
        }
        return AdminAppVersion(latest = latest, history = history)
    }

    /** One version object; null when it has no usable positive versionCode. */
    fun parseInfo(json: JSONObject): AppVersionInfo? {
        val versionCode = json.versionInt("versionCode", "version_code") ?: return null
        if (versionCode <= 0) return null
        return AppVersionInfo(
            versionCode = versionCode,
            versionName = json.versionString("versionName", "version_name"),
            downloadUrl = json.versionString("downloadUrl", "download_url"),
            notes = json.versionString("notes"),
            mandatory = json.versionBool("mandatory"),
            publishedAt = json.versionLong("publishedAt", "published_at"),
        )
    }
}

private fun JSONObject.firstPresent(vararg keys: String): Any? {
    for (key in keys) {
        if (!has(key) || isNull(key)) continue
        val value = opt(key)
        if (value != null && value != JSONObject.NULL) return value
    }
    return null
}

private fun JSONObject.versionInt(vararg keys: String): Int? = when (val value = firstPresent(*keys)) {
    is Number -> value.toInt()
    is String -> value.trim().toIntOrNull()
    else -> null
}

private fun JSONObject.versionLong(vararg keys: String): Long = when (val value = firstPresent(*keys)) {
    is Number -> value.toLong()
    is String -> value.trim().toLongOrNull() ?: 0L
    else -> 0L
}

private fun JSONObject.versionString(vararg keys: String): String = when (val value = firstPresent(*keys)) {
    null -> ""
    is String -> value
    else -> value.toString()
}

private fun JSONObject.versionBool(vararg keys: String): Boolean = when (val value = firstPresent(*keys)) {
    is Boolean -> value
    is Number -> value.toInt() != 0
    is String -> value.equals("true", ignoreCase = true) || value == "1"
    else -> false
}
