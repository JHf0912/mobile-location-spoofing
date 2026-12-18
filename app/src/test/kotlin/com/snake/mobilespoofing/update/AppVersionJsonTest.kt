package com.snake.mobilespoofing.update

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionJsonTest {

    private val publicSample = """
        {"latest":{"versionCode":2,"versionName":"1.1.0","downloadUrl":"https://mobile.uhbijn.icu/download/app.apk","notes":"新版本测试","mandatory":false,"publishedAt":1797563345000}}
    """.trimIndent()

    @Test
    fun `parseLatest reads the live public sample`() {
        val info = AppVersionJson.parseLatest(publicSample)

        assertEquals(
            AppVersionInfo(
                versionCode = 2,
                versionName = "1.1.0",
                downloadUrl = "https://mobile.uhbijn.icu/download/app.apk",
                notes = "新版本测试",
                mandatory = false,
                publishedAt = 1797563345000L,
            ),
            info,
        )
        assertFalse(info!!.mandatory)
    }

    @Test
    fun `parseLatest returns null when the feed has no latest`() {
        assertNull(AppVersionJson.parseLatest("""{"latest":null}"""))
        assertNull(AppVersionJson.parseLatest("""{}"""))
    }

    @Test
    fun `parseLatest tolerates null and malformed input`() {
        assertNull(AppVersionJson.parseLatest(null as String?))
        assertNull(AppVersionJson.parseLatest(""))
        assertNull(AppVersionJson.parseLatest("not json"))
        assertNull(AppVersionJson.parseLatest("[]"))
        assertNull(AppVersionJson.parseLatest(null as JSONObject?))
        assertNull(AppVersionJson.parseLatest(JSONObject("""{"latest":{}}""")))
    }

    @Test
    fun `parseLatest accepts snake_case and flexible scalar types`() {
        val info = AppVersionJson.parseLatest(
            """{"latest":{"version_code":"5","version_name":"2.0.0","download_url":"http://x/app.apk","notes":"n","mandatory":1,"published_at":"123"}}""",
        )
        assertEquals(5, info?.versionCode)
        assertEquals("2.0.0", info?.versionName)
        assertEquals("http://x/app.apk", info?.downloadUrl)
        assertEquals("n", info?.notes)
        assertTrue(info!!.mandatory)
        assertEquals(123L, info.publishedAt)
    }

    @Test
    fun `parseLatest also accepts a bare version object`() {
        val info = AppVersionJson.parseLatest(JSONObject("""{"versionCode":3,"versionName":"1.2.0","downloadUrl":"https://x/app.apk"}"""))
        assertEquals(3, info?.versionCode)
        assertEquals("1.2.0", info?.versionName)
        assertFalse(info!!.mandatory)
        assertEquals("", info.notes)
    }

    @Test
    fun `parseAdmin reads latest and the history list`() {
        val payload = """
            {
              "latest": {"versionCode":2,"versionName":"1.1.0","downloadUrl":"https://mobile.uhbijn.icu/download/app.apk","notes":"新版本测试","mandatory":false,"publishedAt":1797563345000},
              "history": [
                {"versionCode":2,"versionName":"1.1.0","downloadUrl":"https://mobile.uhbijn.icu/download/app.apk","notes":"新版本测试","mandatory":false,"publishedAt":1797563345000},
                {"versionCode":1,"versionName":"1.0.0","downloadUrl":"https://mobile.uhbijn.icu/download/app-1.0.0.apk","notes":"","mandatory":true,"publishedAt":1797563000000}
              ]
            }
        """.trimIndent()

        val admin = AppVersionJson.parseAdmin(payload)

        assertEquals(2, admin?.latest?.versionCode)
        assertEquals(2, admin?.history?.size)
        assertEquals("1.0.0", admin?.history?.get(1)?.versionName)
        assertTrue(admin!!.history[1].mandatory)
    }

    @Test
    fun `parseAdmin tolerates null latest and missing history`() {
        val admin = AppVersionJson.parseAdmin("""{"latest":null}""")
        assertNull(admin?.latest)
        assertTrue(admin?.history.isNullOrEmpty())
        assertNull(AppVersionJson.parseAdmin("not json"))
        assertNull(AppVersionJson.parseAdmin(null as String?))
    }

    @Test
    fun `parseAdmin skips unusable history entries`() {
        val admin = AppVersionJson.parseAdmin(
            """{"latest":null,"history":[{"versionCode":0},{"nope":1},{"versionCode":4,"versionName":"1.3.0"}]}""",
        )
        assertEquals(1, admin?.history?.size)
        assertEquals(4, admin?.history?.first()?.versionCode)
    }
}
