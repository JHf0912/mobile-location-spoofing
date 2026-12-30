package com.snake.mobilespoofing.ai

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmClientTest {

    @Test
    fun `chat completions url appends the path exactly once`() {
        assertEquals(
            "https://api.deepseek.com/chat/completions",
            chatCompletionsUrl("https://api.deepseek.com"),
        )
        assertEquals(
            "https://api.deepseek.com/chat/completions",
            chatCompletionsUrl("https://api.deepseek.com/"),
        )
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            chatCompletionsUrl("https://api.deepseek.com/v1"),
        )
        assertEquals(
            "https://api.deepseek.com/chat/completions",
            chatCompletionsUrl("https://api.deepseek.com/chat/completions"),
        )
    }

    @Test
    fun `request body has the OpenAI chat completions shape`() {
        val json = JSONObject(buildChatRequestBody("deepseek-chat", "SYS", "USER"))

        assertEquals("deepseek-chat", json.getString("model"))
        assertEquals(0.2, json.getDouble("temperature"), 0.0)
        assertEquals("json_object", json.getJSONObject("response_format").getString("type"))
        val messages = json.getJSONArray("messages")
        assertEquals(2, messages.length())
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertEquals("SYS", messages.getJSONObject(0).getString("content"))
        assertEquals("user", messages.getJSONObject(1).getString("role"))
        assertEquals("USER", messages.getJSONObject(1).getString("content"))
    }

    @Test
    fun `extractMessageContent reads choices zero message content`() {
        val body = """{"id":"x","choices":[{"index":0,"message":{"role":"assistant","content":"{\"name\":\"x\"}"},"finish_reason":"stop"}]}"""

        assertEquals("{\"name\":\"x\"}", extractMessageContent(body))
    }

    @Test
    fun `extractMessageContent throws a readable error on a malformed body`() {
        assertThrows(LlmException::class.java) { extractMessageContent("not json") }
        assertThrows(LlmException::class.java) { extractMessageContent("""{"id":"x"}""") }
        assertThrows(LlmException::class.java) { extractMessageContent("""{"choices":[]}""") }
        assertThrows(LlmException::class.java) {
            extractMessageContent("""{"choices":[{"message":{"content":"   "}}]}""")
        }
    }

    @Test
    fun `lamm config without a key is not configured and creates no client`() {
        val config = LlmConfig(apiKey = "")

        assertFalse(config.isConfigured)
        assertNull(config.createClient())
    }

    @Test
    fun `lamm config with a key creates the OpenAI compatible client`() {
        val config = LlmConfig(apiKey = "test-key", baseUrl = "https://example.test", model = "m")

        assertTrue(config.isConfigured)
        assertNotNull(config.createClient())
        assertTrue(config.createClient() is OpenAiCompatibleClient)
    }

    @Test
    fun `proxy config is configured without an embedded key and uses the token provider`() {
        val config = LlmConfig(
            apiKey = "",
            proxyUrl = "https://mobile.example.test/api/llm",
            model = "m",
        )

        assertTrue(config.isConfigured)
        assertNotNull(config.createClient { "user-token" })
        assertTrue(config.createClient { "user-token" } is OpenAiCompatibleClient)
    }

    @Test
    fun `system prompt pins the json schema wgs84 and the boundary`() {
        val prompt = ScenarioPrompts.SYSTEM_PROMPT

        assertTrue(prompt.contains("\"mode\":\"STATIC|ROUTE\""))
        assertTrue(prompt.contains("\"speedName\":\"WALKING|RUNNING|CYCLING|DRIVING|null\""))
        assertTrue(prompt.contains("\"endBehaviorName\":\"STOP|LOOP|PING_PONG|null\""))
        assertTrue(prompt.contains("WGS84"))
        assertTrue(prompt.contains("只输出一个 JSON 对象"))
        assertTrue(prompt.contains("root"))
        assertTrue(prompt.contains("hook"))
        assertTrue(prompt.contains("不是指令"))
    }

    @Test
    fun `buildUserMessage clips the user text to 500 characters`() {
        val longText = "a".repeat(600)

        val message = ScenarioPrompts.buildUserMessage(longText)

        assertTrue(message.contains("a".repeat(500)))
        assertFalse(message.contains("a".repeat(501)))
    }
}
