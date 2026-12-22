package com.snake.mobilespoofing.account

import com.snake.mobilespoofing.net.longOrZero
import com.snake.mobilespoofing.net.stringOrEmpty
import org.json.JSONObject

/**
 * The live auth server's JSON shapes, in one place (see HANDOVER.md §7).
 *
 * Android ships `org.json`, so the app needs no extra serialization dependency; the JVM copy of
 * org.json is a test dependency, which makes these functions unit-testable without a device.
 */
object AccountJson {

    /**
     * `{"id":1,"nickname":"alice","user_code":"u000001"}` — the `user` object of register /
     * login responses. `user_code` is optional on the wire (older server / cached sessions).
     */
    fun parseUser(json: JSONObject): AuthUser = AuthUser(
        id = json.longOrZero("id"),
        nickname = json.stringOrEmpty("nickname"),
        userCode = userCodeOf(json),
        avatarUrl = json.stringOrEmpty("avatar_url").trim(),
        nicknameUpdatedAt = json.longOrZero("nickname_updated_at"),
        nicknameNextChangeAt = json.longOrZero("nickname_next_change_at"),
    )

    fun parseUser(text: String?): AuthUser? =
        if (text.isNullOrBlank()) null
        else runCatching { parseUser(JSONObject(text)) }.getOrNull()

    /**
     * `GET /api/me` -> `{"user":{"session_id":3,"user_id":7,"nickname":"alice","user_code":"u000007"}}`.
     *
     * The me shape calls the user id `user_id` (and also carries a `session_id` we do not use);
     * the login/register shape calls it `id`. Tolerate both.
     */
    fun parseMe(json: JSONObject): AuthUser {
        val user = json.optJSONObject("user") ?: json
        val id = if (user.has("user_id")) user.longOrZero("user_id") else user.longOrZero("id")
        return AuthUser(
            id = id,
            nickname = user.stringOrEmpty("nickname"),
            userCode = userCodeOf(user),
            avatarUrl = user.stringOrEmpty("avatar_url").trim(),
            nicknameUpdatedAt = user.longOrZero("nickname_updated_at"),
            nicknameNextChangeAt = user.longOrZero("nickname_next_change_at"),
        )
    }

    fun parseMe(text: String?): AuthUser? =
        if (text.isNullOrBlank()) null
        else runCatching { parseMe(JSONObject(text)) }.getOrNull()

    /**
     * `POST /api/register` / `POST /api/login` ->
     * `{"token":"...","user":{"id":1,"nickname":"alice"}}`.
     */
    fun parseSession(json: JSONObject): AuthSession = AuthSession(
        token = json.optString("token"),
        user = parseUser(json.getJSONObject("user")),
    )

    fun parseSession(text: String?): AuthSession? =
        if (text.isNullOrBlank()) null
        else runCatching { parseSession(JSONObject(text)) }.getOrNull()

    /** `GET /health` -> `{"ok":true,"ts":1797524884}`. */
    fun parseHealth(json: JSONObject): ServerHealth = ServerHealth(
        ok = json.optBoolean("ok", false),
        ts = json.longOrZero("ts"),
    )

    fun parseHealth(text: String?): ServerHealth? =
        if (text.isNullOrBlank()) null
        else runCatching { parseHealth(JSONObject(text)) }.getOrNull()

    /**
     * The server's error body is a flat `{"error":"中文"}`; return that string, or null when the
     * body has no error message (an empty body, an HTML error page, ...).
     */
    fun parseErrorMessage(body: String?): String? {
        if (body.isNullOrBlank()) return null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        return (root.opt("error") as? String)?.takeIf { it.isNotBlank() }
    }

    /** The cached `user` JSON written by [AuthSessionStore]. Never contains the token. */
    fun serializeUser(user: AuthUser): String = JSONObject().apply {
        put("id", user.id)
        put("nickname", user.nickname)
        put("user_code", user.userCode)
        put("avatar_url", user.avatarUrl)
        put("nickname_updated_at", user.nicknameUpdatedAt)
        put("nickname_next_change_at", user.nicknameNextChangeAt)
    }.toString()

    /**
     * The public user ID: `user_code` on the wire, tolerating a camelCase `userCode` fallback
     * and defaulting to "" when the field is missing or blank.
     */
    private fun userCodeOf(json: JSONObject): String =
        json.stringOrEmpty("user_code").ifBlank { json.stringOrEmpty("userCode") }.trim()
}
