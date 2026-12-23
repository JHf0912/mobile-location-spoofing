package com.snake.mobilespoofing.account

import com.snake.mobilespoofing.BuildConfig
import com.snake.mobilespoofing.net.HttpJson
import com.snake.mobilespoofing.net.httpCall
import org.json.JSONObject
import java.util.Base64

/**
 * The live auth server's HTTP contract (`https://mobile.uhbijn.icu`, HANDOVER.md §7).
 *
 * Every method is suspend and throws [AuthApiException] carrying the HTTP status and the
 * server's `{"error":"..."}` message. Status 0 ([HttpJson.STATUS_NETWORK_ERROR]) means no HTTP
 * response was received (DNS failure, timeout, connection refused).
 */
interface AuthApi {
    /**
     * POST /api/register `{nickname,pass}` (plus `userCode` only when [userCode] is non-blank)
     * -> 200 `{token,user:{id,nickname,user_code}}`; 409 nickname or user ID already taken.
     */
    suspend fun register(nickname: String, pass: String, userCode: String? = null): AuthSession

    /** POST /api/login `{nickname,pass}` -> 200 `{token,user}`; 401 bad credentials, 429 rate limited. */
    suspend fun login(nickname: String, pass: String): AuthSession

    /** GET /api/me (Bearer) -> 200 `{user:{session_id,user_id,nickname,user_code}}`; 401 when the token is invalid. */
    suspend fun me(token: String): AuthUser

    /** POST /api/logout (Bearer) -> `{ok:true}` (deletes the current session). */
    suspend fun logout(token: String)

    /** GET /health -> `{ok:true,ts}`. */
    suspend fun health(): ServerHealth

    /** POST /api/me/nickname `{nickname}` -> `{user}`; 429 when the 30-day cooldown is active. */
    suspend fun updateNickname(token: String, nickname: String): AuthUser

    /** POST /api/me/avatar `{data:base64}` -> `{user}` (server enforces JPG/PNG/WebP and 300 KB). */
    suspend fun uploadAvatar(token: String, imageBytes: ByteArray): AuthUser

    /** POST /api/me/avatar/remove -> `{user}`; back to the initial-letter avatar. */
    suspend fun removeAvatar(token: String): AuthUser
}

/**
 * [AuthApi] over `HttpURLConnection` + `org.json` (no third-party HTTP dependency).
 *
 * The blocking request runs on `Dispatchers.IO` and both timeouts are 10 s. [baseUrl] defaults to
 * the compile-time `BuildConfig.API_BASE_URL` (the live server `https://mobile.uhbijn.icu`).
 */
class HttpAuthApi(
    private val baseUrl: String = BuildConfig.API_BASE_URL,
) : AuthApi {

    override suspend fun register(nickname: String, pass: String, userCode: String?): AuthSession =
        call(
            "POST",
            "/api/register",
            body = JSONObject().apply {
                put("nickname", nickname)
                put("pass", pass)
                // Optional: a blank ID means "let the server assign u%06d", so omit the key
                // entirely rather than sending "" (which the server would reject as invalid).
                userCode?.trim()?.takeIf { it.isNotBlank() }?.let { put("userCode", it) }
            },
        ) { AccountJson.parseSession(JSONObject(it)) }

    override suspend fun login(nickname: String, pass: String): AuthSession =
        call(
            "POST",
            "/api/login",
            body = JSONObject().apply {
                put("nickname", nickname)
                put("pass", pass)
            },
        ) { AccountJson.parseSession(JSONObject(it)) }

    override suspend fun me(token: String): AuthUser =
        call("GET", "/api/me", token = token) { AccountJson.parseMe(JSONObject(it)) }

    override suspend fun logout(token: String) {
        call("POST", "/api/logout", token = token) { }
    }

    override suspend fun health(): ServerHealth =
        call("GET", "/health") { AccountJson.parseHealth(JSONObject(it)) }

    override suspend fun updateNickname(token: String, nickname: String): AuthUser =
        call(
            "POST",
            "/api/me/nickname",
            token = token,
            body = JSONObject().put("nickname", nickname),
        ) { AccountJson.parseMe(JSONObject(it)) }

    override suspend fun uploadAvatar(token: String, imageBytes: ByteArray): AuthUser =
        call(
            "POST",
            "/api/me/avatar",
            token = token,
            body = JSONObject().put("data", Base64.getEncoder().encodeToString(imageBytes)),
            timeoutMs = HttpJson.UPLOAD_TIMEOUT_MS,
        ) { AccountJson.parseMe(JSONObject(it)) }

    override suspend fun removeAvatar(token: String): AuthUser =
        call("POST", "/api/me/avatar/remove", token = token, body = JSONObject()) {
            AccountJson.parseMe(JSONObject(it))
        }

    private suspend fun <T> call(
        method: String,
        path: String,
        token: String? = null,
        body: JSONObject? = null,
        timeoutMs: Int = HttpJson.TIMEOUT_MS,
        parse: (String) -> T,
    ): T = httpCall(
        method = method,
        url = url(path),
        headers = if (token == null) emptyMap() else mapOf("Authorization" to HttpJson.bearer(token)),
        body = body?.toString(),
        timeoutMs = timeoutMs,
        onError = { status, message -> AuthApiException(status, message) },
        parse = parse,
    )

    private fun url(path: String): String = baseUrl.trim().trimEnd('/') + path
}
