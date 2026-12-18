package com.snake.mobilespoofing.ai

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultimodalRequestBodyTest {

    private val dataUrl = "data:image/jpeg;base64,AAAA"

    @Test
    fun `multimodal request keeps the system message and builds a content array`() {
        val json = JSONObject(
            buildMultimodalChatRequestBody(
                model = "deepseek-chat",
                systemPrompt = "SYS",
                userText = "USER",
                imageDataUrls = listOf(dataUrl),
            ),
        )

        assertEquals("deepseek-chat", json.getString("model"))
        assertEquals(0.2, json.getDouble("temperature"), 0.0)
        assertEquals("json_object", json.getJSONObject("response_format").getString("type"))

        val messages = json.getJSONArray("messages")
        assertEquals(2, messages.length())
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertEquals("SYS", messages.getJSONObject(0).getString("content"))

        val user = messages.getJSONObject(1)
        assertEquals("user", user.getString("role"))
        val parts = user.getJSONArray("content")
        assertEquals(2, parts.length())
        assertEquals("text", parts.getJSONObject(0).getString("type"))
        assertEquals("USER", parts.getJSONObject(0).getString("text"))
        assertEquals("image_url", parts.getJSONObject(1).getString("type"))
        assertEquals(dataUrl, parts.getJSONObject(1).getJSONObject("image_url").getString("url"))
    }

    @Test
    fun `each image gets its own image_url part in order`() {
        val second = "data:image/jpeg;base64,BBBB"
        val json = JSONObject(
            buildMultimodalChatRequestBody("m", "S", "U", listOf(dataUrl, second)),
        )

        val parts = json.getJSONArray("messages").getJSONObject(1).getJSONArray("content")
        assertEquals(3, parts.length())
        assertEquals(dataUrl, parts.getJSONObject(1).getJSONObject("image_url").getString("url"))
        assertEquals(second, parts.getJSONObject(2).getJSONObject("image_url").getString("url"))
        assertTrue(parts.getJSONObject(1).has("image_url"))
    }
}
