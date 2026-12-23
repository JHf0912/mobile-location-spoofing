package com.snake.mobilespoofing.admin

import com.snake.mobilespoofing.BuildConfig
import com.snake.mobilespoofing.net.httpCall
import com.snake.mobilespoofing.update.AdminAppVersion
import com.snake.mobilespoofing.update.AppVersionJson
import org.json.JSONArray
import org.json.JSONObject

/** One row of `users` in `GET /admin/api/stats`. */
data class AdminUserDto(
    val id: Long,
    val nickname: String,
    val createdAt: Long = 0,
    val lastSeen: Long = 0,
    val sessions: Int = 0,
    val online: Boolean = false,
    val blocked: Boolean = false,
)

/** One row of `logins` in `GET /admin/api/stats`. */
data class AdminLoginLogDto(
    val id: Long = 0,
    val nickname: String,
    val ip: String = "",
    val ua: String = "",
    val ok: Boolean = true,
    val reason: String = "",
    val createdAt: Long = 0,
)

/** One row of `feedback` in `GET /api/admin/stats`. */
data class AdminFeedbackDto(
    val id: Long = 0,
    val userId: Long = 0,
    val nickname: String = "",
    val userCode: String = "",
    val content: String = "",
    val appVersion: String = "",
    val device: String = "",
    val status: String = "open",
    val createdAt: Long = 0,
)

/** The whole `GET /admin/api/stats` body. */
data class AdminStatsDto(
    val serverTime: Long = 0,
    val totalUsers: Int = 0,
    val onlineUsers: Int = 0,
    val loginsToday: Int = 0,
    val users: List<AdminUserDto> = emptyList(),
    val logins: List<AdminLoginLogDto> = emptyList(),
    val feedback: List<AdminFeedbackDto> = emptyList(),
)

/**
 * The live server's operator API. The app sends its normal Bearer session token plus
 * the admin key in `X-Admin-Key`; the server verifies both and rate-limits failures per user.
 *
 *  - `GET  /api/admin/stats`                 -> [AdminStatsDto]
 *  - `POST /api/admin/users/{id}/block`      -> `{ok:true}` (404 when there is no such user)
 *  - `POST /api/admin/users/{id}/unblock`    -> `{ok:true}`
 *  - `GET  /api/admin/app-version`           -> [AdminAppVersion] (latest + history)
 *  - `POST /api/admin/app-version`           -> `{ok:true}` (publishes a new version)
 */
interface AdminApi {
    suspend fun stats(token: String, key: String): AdminStatsDto
    suspend fun blockUser(token: String, key: String, userId: Long)
    suspend fun unblockUser(token: String, key: String, userId: Long)
    suspend fun appVersion(token: String, key: String): AdminAppVersion
    suspend fun publishAppVersion(
        token: String,
        key: String,
        versionCode: Int,
        versionName: String,
        downloadUrl: String,
        notes: String,
        mandatory: Boolean,
    )
}

/** A failed admin API call. [status] 401/403 means the admin key is wrong. */
class AdminApiException(val status: Int, override val message: String) : Exception(message)

/** True when the admin key was rejected (HTTP 401 or 403). */
val AdminApiException.isBadKey: Boolean get() = status == 401 || status == 403

/** The headers for the app-side admin API: normal user session + admin key. */
fun adminAuthHeaders(token: String, key: String): Map<String, String> = mapOf(
    "Authorization" to "Bearer $token",
    "X-Admin-Key" to key,
)

/** Parsing for the admin JSON shapes (org.json only, so it is plain-JVM unit-testable). */
object AdminJson {

    fun parseStats(text: String): AdminStatsDto = parseStats(JSONObject(text))

    fun parseStats(json: JSONObject): AdminStatsDto = AdminStatsDto(
        serverTime = json.longFlexible("server_time"),
        totalUsers = json.intFlexible("total_users"),
        onlineUsers = json.intFlexible("online_users"),
        loginsToday = json.intFlexible("logins_today"),
        users = json.optJSONArray("users").mapObjects(::parseUser),
        logins = json.optJSONArray("logins").mapObjects(::parseLogin),
        feedback = json.optJSONArray("feedback").mapObjects(::parseFeedback),
    )

    fun parseUser(json: JSONObject): AdminUserDto = AdminUserDto(
        id = json.longFlexible("id"),
        nickname = json.optString("nickname"),
        createdAt = json.longFlexible("created_at"),
        lastSeen = json.longFlexible("last_seen"),
        sessions = json.intFlexible("sessions"),
        online = json.boolFlexible("online"),
        blocked = json.boolFlexible("blocked"),
    )

    fun parseLogin(json: JSONObject): AdminLoginLogDto = AdminLoginLogDto(
        id = json.longFlexible("id"),
        nickname = json.optString("nickname"),
        ip = json.optString("ip"),
        ua = json.optString("ua"),
        ok = json.boolFlexible("ok"),
        reason = json.optString("reason"),
        createdAt = json.longFlexible("created_at"),
    )

    fun parseFeedback(json: JSONObject): AdminFeedbackDto = AdminFeedbackDto(
        id = json.longFlexible("id"),
        userId = json.longFlexible("user_id"),
        nickname = json.optString("nickname"),
        userCode = json.optString("user_code"),
        content = json.optString("content"),
        appVersion = json.optString("app_version"),
        device = json.optString("device"),
        status = json.optString("status", "open"),
        createdAt = json.longFlexible("created_at"),
    )

    /** `GET /admin/api/app-version` -> latest + history (delegates to the tolerant version parser). */
    fun parseAppVersion(text: String): AdminAppVersion? = AppVersionJson.parseAdmin(text)

    fun parseAppVersion(json: JSONObject): AdminAppVersion? = AppVersionJson.parseAdmin(json)

    private inline fun <T> JSONArray?.mapObjects(transform: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        val out = ArrayList<T>(length())
        for (i in 0 until length()) {
            optJSONObject(i)?.let { out += transform(it) }
        }
        return out
    }
}

private fun JSONObject.longFlexible(key: String): Long = when (val value = opt(key)) {
    is Number -> value.toLong()
    is String -> value.toLongOrNull() ?: 0L
    else -> 0L
}

private fun JSONObject.intFlexible(key: String): Int = longFlexible(key).toInt()

private fun JSONObject.boolFlexible(key: String): Boolean = when (val value = opt(key)) {
    is Boolean -> value
    is Number -> value.toInt() != 0
    is String -> value == "1" || value.equals("true", ignoreCase = true)
    else -> false
}

/** [AdminApi] over the shared [httpCall] helper (`HttpURLConnection` + org.json, 10 s timeouts). */
class HttpAdminApi(
    private val baseUrl: String = BuildConfig.API_BASE_URL,
) : AdminApi {

    override suspend fun stats(token: String, key: String): AdminStatsDto =
        call("GET", "/api/admin/stats", token, key) { AdminJson.parseStats(it) }

    override suspend fun blockUser(token: String, key: String, userId: Long) {
        call("POST", "/api/admin/users/$userId/block", token, key) { }
    }

    override suspend fun unblockUser(token: String, key: String, userId: Long) {
        call("POST", "/api/admin/users/$userId/unblock", token, key) { }
    }

    override suspend fun appVersion(token: String, key: String): AdminAppVersion =
        call("GET", "/api/admin/app-version", token, key) { body ->
            AppVersionJson.parseAdmin(body)
                ?: throw IllegalStateException("invalid app version response")
        }

    override suspend fun publishAppVersion(
        token: String,
        key: String,
        versionCode: Int,
        versionName: String,
        downloadUrl: String,
        notes: String,
        mandatory: Boolean,
    ) {
        val payload = JSONObject().apply {
            put("versionCode", versionCode)
            put("versionName", versionName)
            put("downloadUrl", downloadUrl)
            put("notes", notes)
            put("mandatory", mandatory)
        }.toString()
        call("POST", "/api/admin/app-version", token, key, body = payload) { }
    }

    private suspend fun <T> call(
        method: String,
        path: String,
        token: String,
        key: String,
        body: String? = null,
        parse: (String) -> T,
    ): T = httpCall(
        method = method,
        url = baseUrl.trim().trimEnd('/') + path,
        headers = adminAuthHeaders(token, key),
        body = body ?: if (method == "POST") "{}" else null,
        onError = { status, message -> AdminApiException(status, message) },
        parse = parse,
    )
}
