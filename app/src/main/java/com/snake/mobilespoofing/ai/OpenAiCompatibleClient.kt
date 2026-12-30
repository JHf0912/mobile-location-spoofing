package com.snake.mobilespoofing.ai

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Minimal OpenAI-compatible chat-completions client built on [HttpURLConnection] + org.json.
 *
 * No third-party HTTP or JSON dependency is added: org.json ships with Android. The request is
 * `POST {baseUrl}/chat/completions` with a bearer token, the two chat messages, temperature 0.2
 * and `response_format: json_object` (DeepSeek and other OpenAI-compatible endpoints accept it).
 * The blocking work runs on [Dispatchers.IO]. Text requests time out after ~20 s; image requests
 * allow the read timeout to grow to at least 60 s because multimodal inference takes longer.
 *
 * Failures throw [LlmException] with a readable message. Response snippets are redacted of the API
 * key before being embedded, and the key is never part of any message.
 */
class OpenAiCompatibleClient(
    private val baseUrl: String,
    private val apiKey: String,
    private val model: String,
    private val connectTimeoutMs: Int = DEFAULT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_TIMEOUT_MS,
    /**
     * Optional per-request credential source for the server-side proxy. When present, the proxy
     * authenticates the app user's Bearer token instead of a static provider API key.
     */
    private val tokenProvider: (() -> String?)? = null,
) : LlmClient {

    override suspend fun complete(systemPrompt: String, userText: String): String =
        withContext(Dispatchers.IO) {
            val endpoint = chatCompletionsUrl(baseUrl)
            val payload = buildChatRequestBody(model, systemPrompt, userText)
            val response = post(endpoint, payload)
            extractMessageContent(response)
        }

    override suspend fun completeWithImages(
        systemPrompt: String,
        userText: String,
        imageDataUrls: List<String>,
    ): String = withContext(Dispatchers.IO) {
        val endpoint = chatCompletionsUrl(baseUrl)
        val payload = buildMultimodalChatRequestBody(model, systemPrompt, userText, imageDataUrls)
        val response = post(endpoint, payload, timeoutMs = maxOf(readTimeoutMs, MULTIMODAL_READ_TIMEOUT_MS))
        extractMessageContent(response)
    }

    private fun post(
        endpoint: String,
        payload: String,
        timeoutMs: Int = readTimeoutMs,
    ): String {
        var connection: HttpURLConnection? = null
        try {
            val bearer = tokenProvider?.invoke()?.takeIf { it.isNotBlank() } ?: apiKey
            if (bearer.isBlank()) throw LlmException("请先登录后再使用 AI 功能")
            connection = URL(endpoint).openConnection() as? HttpURLConnection
                ?: throw LlmException("LLM 接口地址无效：$endpoint")
            connection.requestMethod = "POST"
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = timeoutMs
            connection.doOutput = true
            connection.setRequestProperty("Authorization", "Bearer $bearer")
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw LlmException(httpErrorMessage(status, body, bearer))
            return body
        } catch (e: LlmException) {
            throw e
        } catch (e: IOException) {
            throw LlmException("无法连接 LLM 服务（$endpoint）：${e.message ?: e.javaClass.simpleName}", e)
        } catch (e: Exception) {
            throw LlmException("调用 LLM 失败：${e.message ?: e.javaClass.simpleName}", e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun httpErrorMessage(status: Int, body: String, bearer: String): String {
        val hint = when (status) {
            400 -> "请求参数有误"
            401, 403 -> "API Key 无效或没有访问权限"
            404 -> "接口路径或模型不存在"
            429 -> "请求过于频繁或额度不足"
            in 500..599 -> "LLM 服务暂时不可用"
            else -> "请求失败"
        }
        val detail = redact(body, bearer).trim().replace(Regex("\\s+"), " ").take(300)
        val suffix = if (detail.isEmpty()) "" else " 响应：$detail"
        return "LLM 请求失败（HTTP $status）：$hint。$suffix"
    }

    private fun redact(text: String, bearer: String): String {
        var out = text
        if (apiKey.isNotBlank()) out = out.replace(apiKey, "***")
        if (bearer.isNotBlank() && bearer != apiKey) out = out.replace(bearer, "***")
        return out
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 20_000
        const val MULTIMODAL_READ_TIMEOUT_MS = 60_000
    }
}

/** `{baseUrl}/chat/completions`, tolerating a trailing slash and an already-complete endpoint. */
internal fun chatCompletionsUrl(baseUrl: String): String {
    val trimmed = baseUrl.trim().trimEnd('/')
    val suffix = "/chat/completions"
    return if (trimmed.endsWith(suffix)) trimmed else trimmed + suffix
}

/**
 * The exact request body: model, the system+user messages, temperature 0.2 and JSON output mode.
 */
internal fun buildChatRequestBody(model: String, systemPrompt: String, userText: String): String {
    val messages = JSONArray()
        .put(JSONObject().put("role", "system").put("content", systemPrompt))
        .put(JSONObject().put("role", "user").put("content", userText))
    return JSONObject()
        .put("model", model)
        .put("messages", messages)
        .put("temperature", 0.2)
        .put("response_format", JSONObject().put("type", "json_object"))
        .toString()
}

/**
 * The multimodal request body: the system prompt stays a plain string and the user message's
 * content is an array of `{"type":"text"}` + one `{"type":"image_url"}` part per data URL
 * (the shape OpenAI-compatible chat-completions APIs accept).
 */
internal fun buildMultimodalChatRequestBody(
    model: String,
    systemPrompt: String,
    userText: String,
    imageDataUrls: List<String>,
): String {
    val userContent = JSONArray()
        .put(JSONObject().put("type", "text").put("text", userText))
    imageDataUrls.forEach { url ->
        userContent.put(
            JSONObject()
                .put("type", "image_url")
                .put("image_url", JSONObject().put("url", url)),
        )
    }
    val messages = JSONArray()
        .put(JSONObject().put("role", "system").put("content", systemPrompt))
        .put(JSONObject().put("role", "user").put("content", userContent))
    return JSONObject()
        .put("model", model)
        .put("messages", messages)
        .put("temperature", 0.2)
        .put("response_format", JSONObject().put("type", "json_object"))
        .toString()
}

/** Reads `choices[0].message.content` out of an OpenAI-compatible response body. */
internal fun extractMessageContent(raw: String): String {
    val root = try {
        JSONObject(raw)
    } catch (e: JSONException) {
        throw LlmException("LLM 响应不是有效 JSON：${e.message ?: "无法解析"}")
    }
    val choices = root.optJSONArray("choices")
        ?: throw LlmException("LLM 响应缺少 choices 字段")
    val first = choices.optJSONObject(0)
        ?: throw LlmException("LLM 响应 choices 为空")
    val message = first.optJSONObject("message")
        ?: throw LlmException("LLM 响应缺少 choices[0].message")
    val content = when (val value = message.opt("content")) {
        null, JSONObject.NULL -> throw LlmException("LLM 响应缺少 choices[0].message.content")
        is String -> value
        else -> throw LlmException("LLM 响应的 choices[0].message.content 不是字符串")
    }
    if (content.isBlank()) throw LlmException("LLM 返回了空内容")
    return content.trim()
}
