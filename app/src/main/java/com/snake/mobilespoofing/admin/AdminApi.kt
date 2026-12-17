package com.snake.mobilespoofing.admin

import com.snake.mobilespoofing.BuildConfig
import com.snake.mobilespoofing.net.httpCall
import java.util.Base64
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

/** The whole `GET /admin/api/stats` body. */
data class AdminStatsDto(
    val serverTime: Long = 0,
    val totalUsers: Int = 0,
    val onlineUsers: Int = 0,
    val loginsToday: Int = 0,
    val users: List<AdminUserDto> = emptyList(),
    val logins: List<AdminLoginLogDto> = emptyList(),
)

/**
 * The live server's operator API (Basic auth: user `admin`, password = the admin key).
 *
 *  - `GET  /admin/api/stats`                 -> [AdminStatsDto]
 *  - `POST /admin/api/users/{id}/block`      -> `{ok:true}` (404 when there is no such user)
 *  - `POST /admin/api/users/{id}/unblock`    -> `{ok:true}`
 */
interface AdminApi {
    suspend fun stats(key: String): AdminStatsDto
    suspend fun blockUser(key: String, userId: Long)
    suspend fun unblockUser(key: String, userId: Long)
}

/** A failed admin API call. [status] 401/403 means the admin key is wrong. */
class AdminApiException(val status: Int, override val message: String) : Exception(message)

/** True when the admin key was rejected (HTTP 401 or 403). */
val AdminApiException.isBadKey: Boolean get() = status == 401 || status == 403

/** The `Authorization: Basic base64("admin:" + key)` header value. */
fun adminBasicAuth(key: String): String =
    "Basic " + Base64.getEncoder().encodeToString("admin:$key".toByteArray(Charsets.UTF_8))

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

    override suspend fun stats(key: String): AdminStatsDto =
        call("GET", "/admin/api/stats", key) { AdminJson.parseStats(it) }

    override suspend fun blockUser(key: String, userId: Long) {
        call("POST", "/admin/api/users/$userId/block", key) { }
    }

    override suspend fun unblockUser(key: String, userId: Long) {
        call("POST", "/admin/api/users/$userId/unblock", key) { }
    }

    private suspend fun <T> call(
        method: String,
        path: String,
        key: String,
        parse: (String) -> T,
    ): T = httpCall(
        method = method,
        url = baseUrl.trim().trimEnd('/') + path,
        headers = mapOf("Authorization" to adminBasicAuth(key)),
        body = if (method == "POST") "{}" else null,
        onError = { status, message -> AdminApiException(status, message) },
        parse = parse,
    )
}
