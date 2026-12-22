package com.snake.mobilespoofing.account

/**
 * A user of the live auth server.
 *
 * `POST /api/register` and `POST /api/login` return `{token, user:{id, nickname, user_code}}`;
 * `GET /api/me` wraps `{user:{session_id, user_id, nickname, user_code}}`. [userCode] is the
 * public, human-friendly ID (e.g. `u000006`) that can be shared for friend search. Accounts
 * created before the server introduced it (and old cached sessions) fall back to an empty
 * string; the UI then shows the numeric [id] instead.
 */
data class AuthUser(
    val id: Long,
    val nickname: String,
    val userCode: String = "",
    val avatarUrl: String = "",
    val nicknameUpdatedAt: Long = 0,
    val nicknameNextChangeAt: Long = 0,
)

/** A logged-in session: the bearer token and the user it belongs to. */
data class AuthSession(
    val token: String,
    val user: AuthUser,
)

/** The body of a successful `GET /health`: `{"ok":true,"ts":1797524884}`. */
data class ServerHealth(
    val ok: Boolean,
    val ts: Long,
)

/**
 * A failed auth call.
 *
 * [status] is the HTTP status code the server answered with: 401 = bad credentials or an invalid
 * token, 409 = nickname or user ID already taken, 429 = too many login attempts. [message] is the server's
 * `{"error":"..."}` text when it sent one. A status of
 * [com.snake.mobilespoofing.net.HttpJson.STATUS_NETWORK_ERROR] (0) means no HTTP response was
 * received at all (DNS, timeout, connection refused).
 */
class AuthApiException(val status: Int, override val message: String) : Exception(message)

/** True when the server rejected the token / credentials (HTTP 401). */
val AuthApiException.isUnauthorized: Boolean get() = status == 401
