package com.snake.mobilespoofing.feedback

import com.snake.mobilespoofing.BuildConfig
import com.snake.mobilespoofing.net.httpCall
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import org.json.JSONObject

/** One user-authored bug report. Signed-in users only; the server records nickname/user_code. */
interface FeedbackApi {
    suspend fun submit(token: String, content: String, appVersion: String, device: String)
}

class FeedbackApiException(val status: Int, override val message: String) : Exception(message)

class HttpFeedbackApi(
    private val baseUrl: String = BuildConfig.API_BASE_URL,
) : FeedbackApi {
    override suspend fun submit(token: String, content: String, appVersion: String, device: String) {
        httpCall(
            method = "POST",
            url = baseUrl.trim().trimEnd('/') + "/api/feedback",
            headers = mapOf("Authorization" to "Bearer $token"),
            body = JSONObject().apply {
                put("content", content)
                put("app_version", appVersion)
                put("device", device)
            }.toString(),
            onError = { status, message -> FeedbackApiException(status, message) },
            parse = { },
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
object FeedbackModule {
    @Provides
    @Singleton
    fun provideFeedbackApi(): FeedbackApi = HttpFeedbackApi()
}
