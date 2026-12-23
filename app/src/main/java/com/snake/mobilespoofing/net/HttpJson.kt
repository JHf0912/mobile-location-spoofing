package com.snake.mobilespoofing.net

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** One HTTP response: the status code plus the fully-read UTF-8 body (empty when there is none). */
data class HttpTextResponse(val status: Int, val body: String)

/**
 * The tiny shared HTTP + JSON layer for the API clients (`account.HttpAuthApi`, `social.HttpSocialApi`).
 *
 * It is deliberately built on [HttpURLConnection] and `org.json` only: both ship with Android, and
 * the JVM org.json test dependency makes the parsing code unit-testable without a device.
 *
 * [request] is blocking. [httpJson] is the same call in the conventional `(status, body)` pair.
 * Neither throws for a non-2xx answer: the caller decides what to do with the status. A transport
 * failure (DNS, timeout, refused connection) is an [IOException]; [httpCall] translates it to
 * status [STATUS_NETWORK_ERROR].
 */
object HttpJson {
    const val TIMEOUT_MS = 10_000

    /**
     * Timeout for upload calls (chat media / avatar): a base64 body is several times the binary
     * size and mobile uplinks are slow, so the 10 s default is too tight for `POST /api/media`.
     */
    const val UPLOAD_TIMEOUT_MS = 60_000

    /** Status used by the API clients when no HTTP response was received at all. */
    const val STATUS_NETWORK_ERROR = 0

    fun httpJson(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        timeoutMs: Int = TIMEOUT_MS,
    ): Pair<Int, String> = request(method, url, headers, body, timeoutMs).let { it.status to it.body }

    /**
     * Runs one blocking HTTP request and returns its status and body text.
     *
     * @throws IOException when no HTTP response was received at all (unknown host, timeout, ...).
     */
    fun request(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        timeoutMs: Int = TIMEOUT_MS,
    ): HttpTextResponse {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method.uppercase()
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            for ((name, value) in headers) connection.setRequestProperty(name, value)
            if (body != null) {
                val bytes = body.toByteArray(Charsets.UTF_8)
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                // NB: do NOT use setFixedLengthStreamingMode here. On the JDK's HttpURLConnection
                // a streaming-mode request makes getErrorStream() null on 4xx/5xx, so the server's
                // {"error":"..."} body would be lost. Buffered mode returns the error body fine.
                connection.outputStream.use { it.write(bytes) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            return HttpTextResponse(status, text)
        } finally {
            connection.disconnect()
        }
    }

    /**
     * The server's error shape is a flat `{"error":"中文"}`; return that string when present and
     * fall back to `HTTP <status>` for anything else (proxy error page, empty body, ...).
     */
    fun errorMessage(status: Int, body: String?): String {
        if (!body.isNullOrBlank()) {
            val error = runCatching { JSONObject(body).opt("error") }.getOrNull()
            if (error is String && error.isNotBlank()) return error
        }
        return "HTTP $status"
    }

    fun isSuccess(status: Int): Boolean = status in 200..299

    fun bearer(token: String): String = "Bearer $token"
}

/**
 * Runs one blocking [HttpJson.request] on [Dispatchers.IO] and normalises the failure paths:
 *
 *  - an [IOException] becomes `onError(STATUS_NETWORK_ERROR, reason)`
 *  - a non-2xx status becomes `onError(status, HttpJson.errorMessage(status, body))`
 *  - a body that cannot be parsed becomes `onError(status, its message)`
 *
 * `onError` returns the API layer's own exception (e.g. `AuthApiException` / `SocialApiException`).
 */
suspend fun <T> httpCall(
    method: String,
    url: String,
    headers: Map<String, String> = emptyMap(),
    body: String? = null,
    timeoutMs: Int = HttpJson.TIMEOUT_MS,
    onError: (status: Int, message: String) -> Exception,
    parse: (String) -> T,
): T = withContext(Dispatchers.IO) {
    val response = try {
        HttpJson.request(method, url, headers, body, timeoutMs)
    } catch (e: IOException) {
        throw onError(
            HttpJson.STATUS_NETWORK_ERROR,
            e.message?.takeIf { it.isNotBlank() } ?: "网络连接失败",
        )
    }
    if (!HttpJson.isSuccess(response.status)) {
        throw onError(response.status, HttpJson.errorMessage(response.status, response.body))
    }
    try {
        parse(response.body)
    } catch (e: Exception) {
        throw onError(response.status, e.message?.takeIf { it.isNotBlank() } ?: "服务器返回了无法解析的数据")
    }
}

// ---- small org.json reader helpers shared by AccountJson / SocialJson -------------------------

/** A JSON number (or numeric string) as a Long; missing/null/other -> 0. */
fun JSONObject.longOrZero(key: String): Long = when (val value = opt(key)) {
    is Number -> value.toLong()
    is String -> value.toLongOrNull() ?: 0L
    else -> 0L
}

/** A JSON number as a Long; missing/null -> null (for `last_at` & similar nullable timestamps). */
fun JSONObject.longOrNull(key: String): Long? = when (val value = opt(key)) {
    null, JSONObject.NULL -> null
    is Number -> value.toLong()
    is String -> value.toLongOrNull()
    else -> null
}

/** A JSON string; missing/null/empty -> null. */
fun JSONObject.stringOrNull(key: String): String? {
    val value = opt(key) ?: return null
    if (value == JSONObject.NULL) return null
    return value.toString().takeIf { it.isNotEmpty() }
}

/** A JSON string; missing/null -> "". */
fun JSONObject.stringOrEmpty(key: String): String = stringOrNull(key).orEmpty()
