package com.snake.mobilespoofing.ai

import com.snake.mobilespoofing.BuildConfig

/**
 * The single operation the AI features need from a language model.
 *
 * Implementations are suspend and do their blocking network I/O on [kotlinx.coroutines.Dispatchers.IO].
 * A failure is reported by throwing an exception whose message is safe to show to the user
 * ([LlmException] for the bundled OpenAI-compatible client).
 */
interface LlmClient {
    suspend fun complete(systemPrompt: String, userText: String): String

    /**
     * Like [complete], but with image attachments supplied as `data:image/...;base64,...` URLs.
     * The default ignores them so text-only implementations keep working.
     */
    suspend fun completeWithImages(
        systemPrompt: String,
        userText: String,
        imageDataUrls: List<String>,
    ): String = complete(systemPrompt, userText)
}

/** A user-presentable LLM failure. Its message never contains the API key. */
class LlmException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Compile-time LLM settings, read from `BuildConfig` fields generated from local.properties /
 * Gradle properties / environment variables (see app/build.gradle.kts).
 *
 * An empty `apiKey` is the supported "offline mode": [createClient] returns null and the screen
 * falls back to [OfflineScenarioParser] instead of trying the network.
 */
data class LlmConfig(
    val apiKey: String = "",
    val baseUrl: String = DEFAULT_BASE_URL,
    val model: String = DEFAULT_MODEL,
    /**
     * When non-blank, calls go to our own server-side proxy instead of the model provider.
     * Release builds set this to `{API_BASE_URL}/api/llm`; the client sends the signed-in user's
     * Bearer token and the real provider key stays on the server.
     */
    val proxyUrl: String = "",
) {
    val isConfigured: Boolean get() = apiKey.isNotBlank() || proxyUrl.isNotBlank()

    /**
     * Returns null when neither a direct key nor a proxy is configured — callers then use the
     * offline path. [tokenProvider] is required for the proxy path; it is invoked per request so
     * a login/logout is picked up without rebuilding the client.
     */
    fun createClient(tokenProvider: (() -> String?)? = null): LlmClient? = when {
        proxyUrl.isNotBlank() -> OpenAiCompatibleClient(
            baseUrl = proxyUrl,
            apiKey = "",
            model = model,
            tokenProvider = tokenProvider,
        )
        apiKey.isNotBlank() -> OpenAiCompatibleClient(baseUrl = baseUrl, apiKey = apiKey, model = model)
        else -> null
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.deepseek.com"
        const val DEFAULT_MODEL = "deepseek-chat"

        fun fromBuildConfig(): LlmConfig = LlmConfig(
            apiKey = BuildConfig.LLM_API_KEY,
            baseUrl = BuildConfig.LLM_BASE_URL.ifBlank { DEFAULT_BASE_URL },
            model = BuildConfig.LLM_MODEL.ifBlank { DEFAULT_MODEL },
            proxyUrl = BuildConfig.LLM_PROXY_URL,
        )
    }
}
