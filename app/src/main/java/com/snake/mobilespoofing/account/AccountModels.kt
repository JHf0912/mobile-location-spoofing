package com.snake.mobilespoofing.account

/**
 * A user as returned by the local auth server.
 *
 * Fields mirror the server's user JSON exactly. [email] and [lastLoginAt] are nullable because a
 * fresh account has neither yet; [bio] defaults to the empty string.
 */
data class AuthUser(
    val id: Long,
    val username: String,
    val nickname: String,
    val email: String? = null,
    val bio: String = "",
    val createdAt: Long = 0,
    val lastLoginAt: Long? = null,
)

/** A logged-in session: the bearer token, its expiry and the cached user profile. */
data class AuthSession(
    val token: String,
    val expiresAt: Long,
    val user: AuthUser,
)

/** The body of a successful `GET /api/health`. */
data class ServerHealth(
    val status: String,
    val time: Long = 0,
    val version: String = "",
)

/**
 * A user-presentable auth failure.
 *
 * [code] is the server's `error.code` when the server answered with the documented error shape;
 * [httpStatus] is null when no HTTP response was received at all (see [AuthNetworkException]).
 */
open class AuthException(
    message: String,
    val code: String? = null,
    val httpStatus: Int? = null,
    cause: Throwable? = null,
) : Exception(message, cause)

/** The server could not be reached: DNS failure, connection refused, timeout, ... */
class AuthNetworkException(message: String, cause: Throwable? = null) : AuthException(message, cause = cause)

/** True when the server rejected the bearer token (HTTP 401). */
val AuthException.isUnauthorized: Boolean get() = httpStatus == 401

/** Error codes the auth server documents. Kept here so neither layer has to spell literals. */
object AuthErrorCodes {
    const val VALIDATION_ERROR = "VALIDATION_ERROR"
    const val USERNAME_TAKEN = "USERNAME_TAKEN"
    const val UNAUTHORIZED = "UNAUTHORIZED"
    const val INVALID_CREDENTIALS = "INVALID_CREDENTIALS"
}
