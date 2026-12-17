package com.snake.mobilespoofing.account

import com.snake.mobilespoofing.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * The local auth server's HTTP contract: `/api/health`, `/api/auth/register`, `/api/auth/login`,
 * `/api/me`, `/api/auth/change-password`.
 *
 * Every method is suspend and throws [AuthException] (with the server's code/message) or
 * [AuthNetworkException] when no HTTP response was received.
 */
interface AuthApi {
    suspend fun health(): ServerHealth

    suspend fun register(username: String, password: String, nickname: String? = null): AuthUser

    suspend fun login(username: String, password: String): AuthSession

    suspend fun me(token: String): AuthUser

    suspend fun updateProfile(
        token: String,
        nickname: String? = null,
        email: String? = null,
        bio: String? = null,
    ): AuthUser

    suspend fun changePassword(token: String, oldPassword: String, newPassword: String)
}

/**
 * [AuthApi] over `HttpURLConnection` + `org.json` (no third-party HTTP dependency).
 *
 * The blocking request runs on [Dispatchers.IO] and both timeouts are 10 s. Error bodies are
 * parsed from the documented `{"error":{"code":"...","message":"..."}}` shape; anything else
 * falls back to a plain `HTTP <status>` message.
 */
class HttpAuthApi(
    private val baseUrl: String = BuildConfig.API_BASE_URL,
) : AuthApi {

    override suspend fun health(): ServerHealth = call("GET", "/api/health") { body ->
        val json = JSONObject(body)
        ServerHealth(
            status = json.optString("status"),
            time = json.optLong("time"),
            version = json.optString("version"),
        )
    }

    override suspend fun register(username: String, password: String, nickname: String?): AuthUser =
        call(
            "POST",
            "/api/auth/register",
            body = JSONObject().apply {
                put("username", username)
                put("password", password)
                if (!nickname.isNullOrBlank()) put("nickname", nickname)
            },
        ) { body -> AccountJson.parseUser(JSONObject(body)) }

    override suspend fun login(username: String, password: String): AuthSession =
        call(
            "POST",
            "/api/auth/login",
            body = JSONObject().apply {
                put("username", username)
                put("password", password)
            },
        ) { body -> AccountJson.parseSession(JSONObject(body)) }

    override suspend fun me(token: String): AuthUser =
        call("GET", "/api/me", token = token) { body ->
            val json = JSONObject(body)
            // The documented shape is the user object itself; tolerate a {"user": {...}} wrapper.
            AccountJson.parseUser(json.optJSONObject("user") ?: json)
        }

    override suspend fun updateProfile(
        token: String,
        nickname: String?,
        email: String?,
        bio: String?,
    ): AuthUser = call(
        "PATCH",
        "/api/me",
        token = token,
        body = JSONObject().apply {
            if (nickname != null) put("nickname", nickname)
            if (email != null) put("email", email)
            if (bio != null) put("bio", bio)
        },
    ) { body -> AccountJson.parseUser(JSONObject(body)) }

    override suspend fun changePassword(token: String, oldPassword: String, newPassword: String) {
        call(
            "POST",
            "/api/auth/change-password",
            token = token,
            body = JSONObject().apply {
                put("oldPassword", oldPassword)
                put("newPassword", newPassword)
            },
        ) { }
    }

    private suspend fun <T> call(
        method: String,
        path: String,
        token: String? = null,
        body: JSONObject? = null,
        parse: (String) -> T,
    ): T = withContext(Dispatchers.IO) {
        val url = URL(baseUrl.trim().trimEnd('/') + path)
        var connection: HttpURLConnection? = null
        try {
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                if (token != null) setRequestProperty("Authorization", "Bearer $token")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }
            if (body != null) {
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw errorFromResponse(status, text)
            try {
                parse(text)
            } catch (e: AuthException) {
                throw e
            } catch (e: Exception) {
                throw AuthException(
                    message = e.message ?: "Invalid response from server",
                    httpStatus = status,
                    cause = e,
                )
            }
        } catch (e: AuthException) {
            throw e
        } catch (e: IOException) {
            throw AuthNetworkException(e.message ?: e.javaClass.simpleName, e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun errorFromResponse(status: Int, body: String): AuthException {
        val error = AccountJson.parseError(body)
        val message = error?.message?.takeIf { it.isNotBlank() } ?: "HTTP $status"
        return AuthException(message = message, code = error?.code, httpStatus = status)
    }

    companion object {
        const val TIMEOUT_MS = 10_000
    }
}
