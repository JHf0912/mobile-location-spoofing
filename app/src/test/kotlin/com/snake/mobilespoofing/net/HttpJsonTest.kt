package com.snake.mobilespoofing.net

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpJsonTest {

    @Test
    fun `errorMessage returns the server error string`() {
        assertEquals("昵称已被占用", HttpJson.errorMessage(409, """{"error":"昵称已被占用"}"""))
        assertEquals(
            "登录尝试过于频繁，请稍后再试",
            HttpJson.errorMessage(429, """{"error":"登录尝试过于频繁，请稍后再试"}"""),
        )
        assertEquals("unauthorized", HttpJson.errorMessage(401, """{"error":"unauthorized"}"""))
    }

    @Test
    fun `errorMessage falls back to the status for a non-json body`() {
        assertEquals("HTTP 502", HttpJson.errorMessage(502, "<html>bad gateway</html>"))
        assertEquals("HTTP 500", HttpJson.errorMessage(500, null))
        assertEquals("HTTP 404", HttpJson.errorMessage(404, "{}"))
        assertEquals("HTTP 400", HttpJson.errorMessage(400, """{"error":""}"""))
    }

    @Test
    fun `bearer and isSuccess helpers`() {
        assertEquals("Bearer abc", HttpJson.bearer("abc"))
        assertEquals(true, HttpJson.isSuccess(200))
        assertEquals(true, HttpJson.isSuccess(299))
        assertEquals(false, HttpJson.isSuccess(401))
    }

    @Test
    fun `json reader helpers tolerate null and missing values`() {
        val json = JSONObject("""{"a":1,"b":null,"c":"x","d":"42","e":2.5}""")

        assertEquals(1L, json.longOrZero("a"))
        assertEquals(0L, json.longOrZero("b"))
        assertEquals(0L, json.longOrZero("missing"))
        assertNull(json.longOrNull("b"))
        assertEquals(42L, json.longOrNull("d"))
        assertEquals(2L, json.longOrNull("e"))
        assertNull(json.stringOrNull("b"))
        assertEquals("x", json.stringOrEmpty("c"))
        assertEquals("", json.stringOrEmpty("missing"))
    }

    @Test
    fun `upload timeout is more generous than the default request timeout`() {
        assertEquals(10_000, HttpJson.TIMEOUT_MS)
        assertEquals(60_000, HttpJson.UPLOAD_TIMEOUT_MS)
        assertTrue(HttpJson.UPLOAD_TIMEOUT_MS > HttpJson.TIMEOUT_MS)
    }
}
