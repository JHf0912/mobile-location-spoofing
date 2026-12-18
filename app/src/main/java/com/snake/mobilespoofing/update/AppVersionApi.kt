package com.snake.mobilespoofing.update

import com.snake.mobilespoofing.BuildConfig
import com.snake.mobilespoofing.net.HttpJson
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The public app-version feed (`GET /api/app/version`). */
interface AppVersionApi {
    /** The newest published version, or null when there is none / the call failed. */
    suspend fun latest(): AppVersionInfo?
}

/**
 * [AppVersionApi] over the shared [HttpJson] helper (HttpURLConnection + org.json, 10 s timeout).
 *
 * A non-200 answer is a failed check and throws [IOException], so a manual 检查更新 reports
 * 「检查更新失败」 instead of wrongly claiming 「已是最新版本」. A transport failure (DNS, timeout,
 * refused connection) propagates as its own exception. A 200 whose body has no parseable latest
 * version is `null` (genuinely "no version published").
 */
class HttpAppVersionApi(
    private val baseUrl: String = BuildConfig.API_BASE_URL,
) : AppVersionApi {

    override suspend fun latest(): AppVersionInfo? = withContext(Dispatchers.IO) {
        val (status, body) = HttpJson.httpJson(
            method = "GET",
            url = baseUrl.trim().trimEnd('/') + "/api/app/version",
            timeoutMs = TIMEOUT_MS,
        )
        if (status != 200) {
            throw IOException("app version request failed with HTTP $status")
        }
        AppVersionJson.parseLatest(body)
    }

    private companion object {
        const val TIMEOUT_MS = 10_000
    }
}
