package com.snake.mobilespoofing.account

import org.json.JSONObject

/**
 * The auth server's JSON shapes, in one place.
 *
 * Android ships `org.json`, so the app needs no extra serialization dependency; the JVM copy of
 * org.json is a test dependency, which makes these functions unit-testable without a device.
 */
object AccountJson {

    /** The `{"error":{"code":"...","message":"..."}}` body of a failed response. */
    data class ApiError(val code: String?, val message: String?)

    fun parseUser(json: JSONObject): AuthUser {
        val username = json.optString("username")
        val nickname = json.optString("nickname").ifBlank { username }
        return AuthUser(
            id = json.longOrZero("id"),
            username = username,
            nickname = nickname,
            email = if (json.isNull("email")) null else json.optString("email").takeIf { it.isNotBlank() },
            bio = json.optString("bio"),
            createdAt = json.longOrZero("createdAt"),
            lastLoginAt = json.optionalLong("lastLoginAt"),
        )
    }

    fun parseUser(text: String?): AuthUser? =
        if (text.isNullOrBlank()) null
        else runCatching { parseUser(JSONObject(text)) }.getOrNull()

    /** `POST /api/auth/login` -> `{"token","expiresAt","user"}`. */
    fun parseSession(json: JSONObject): AuthSession = AuthSession(
        token = json.getString("token"),
        expiresAt = json.longOrZero("expiresAt"),
        user = parseUser(json.getJSONObject("user")),
    )

    fun parseSession(text: String?): AuthSession? =
        if (text.isNullOrBlank()) null
        else runCatching { parseSession(JSONObject(text)) }.getOrNull()

    /** The `user json` stored by [AuthSessionStore]. Never contains the token. */
    fun serializeUser(user: AuthUser): String = JSONObject().apply {
        put("id", user.id)
        put("username", user.username)
        put("nickname", user.nickname)
        if (user.email == null) put("email", JSONObject.NULL) else put("email", user.email)
        put("bio", user.bio)
        put("createdAt", user.createdAt)
        if (user.lastLoginAt == null) put("lastLoginAt", JSONObject.NULL) else put("lastLoginAt", user.lastLoginAt)
    }.toString()

    fun parseError(body: String?): ApiError? {
        if (body.isNullOrBlank()) return null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val error = root.optJSONObject("error") ?: return null
        return ApiError(
            code = error.optString("code").takeIf { it.isNotBlank() },
            message = error.optString("message").takeIf { it.isNotBlank() },
        )
    }

    private fun JSONObject.longOrZero(key: String): Long = when (val value = opt(key)) {
        is Number -> value.toLong()
        is String -> value.toLongOrNull() ?: 0L
        else -> 0L
    }

    private fun JSONObject.optionalLong(key: String): Long? = when (val value = opt(key)) {
        null, JSONObject.NULL -> null
        is Number -> value.toLong()
        is String -> value.toLongOrNull()
        else -> null
    }
}
