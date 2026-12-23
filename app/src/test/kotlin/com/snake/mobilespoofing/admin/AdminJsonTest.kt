package com.snake.mobilespoofing.admin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminJsonTest {

    @Test
    fun `parses the stats payload with users and login logs`() {
        val payload = """
            {
              "server_time": 1797524884,
              "total_users": 12,
              "online_users": 3,
              "logins_today": 7,
              "users": [
                {"id": 1, "nickname": "alice", "created_at": 100, "last_seen": 200,
                 "sessions": 2, "online": true, "blocked": false},
                {"id": 2, "nickname": "bob", "created_at": 110, "last_seen": 0,
                 "sessions": 0, "online": false, "blocked": true}
              ],
              "logins": [
                {"id": 9, "nickname": "alice", "ip": "1.2.3.4", "ua": "okhttp/4",
                 "ok": true, "reason": "", "created_at": 300},
                {"id": 10, "nickname": "bob", "ip": "5.6.7.8", "ua": "curl",
                 "ok": false, "reason": "bad password", "created_at": 301}
              ]
            }
        """.trimIndent()

        val stats = AdminJson.parseStats(payload)

        assertEquals(1797524884L, stats.serverTime)
        assertEquals(12, stats.totalUsers)
        assertEquals(3, stats.onlineUsers)
        assertEquals(7, stats.loginsToday)
        assertEquals(2, stats.users.size)
        assertEquals("alice", stats.users[0].nickname)
        assertTrue(stats.users[0].online)
        assertFalse(stats.users[0].blocked)
        assertEquals(2, stats.users[0].sessions)
        assertEquals(200L, stats.users[0].lastSeen)
        assertTrue(stats.users[1].blocked)
        assertFalse(stats.users[1].online)
        assertEquals(2, stats.logins.size)
        assertTrue(stats.logins[0].ok)
        assertEquals("1.2.3.4", stats.logins[0].ip)
        assertFalse(stats.logins[1].ok)
        assertEquals("bad password", stats.logins[1].reason)
    }

    @Test
    fun `tolerates numeric booleans and a missing collection`() {
        val stats = AdminJson.parseStats(
            """{"total_users":1,"users":[{"id":7,"nickname":"n","online":1,"blocked":0,"sessions":1}]}""",
        )
        assertTrue(stats.users.single().online)
        assertFalse(stats.users.single().blocked)
        assertTrue(stats.logins.isEmpty())
    }

    @Test
    fun `401 and 403 both mean the key was rejected`() {
        assertTrue(AdminApiException(401, "nope").isBadKey)
        assertTrue(AdminApiException(403, "nope").isBadKey)
        assertFalse(AdminApiException(500, "boom").isBadKey)
        assertFalse(AdminApiException(0, "network").isBadKey)
    }

    @Test
    fun `admin auth headers carry the user bearer token and admin key`() {
        val headers = adminAuthHeaders("tok", "secret")
        assertEquals("Bearer tok", headers["Authorization"])
        assertEquals("secret", headers["X-Admin-Key"])
    }

    @Test
    fun `parses the admin app-version payload with latest and history`() {
        val payload = """
            {
              "latest": {"versionCode":2,"versionName":"1.1.0","downloadUrl":"https://mobile.uhbijn.icu/download/app.apk","notes":"新版本测试","mandatory":false,"publishedAt":1797563345000},
              "history": [
                {"versionCode":2,"versionName":"1.1.0","downloadUrl":"https://mobile.uhbijn.icu/download/app.apk","notes":"新版本测试","mandatory":false,"publishedAt":1797563345000},
                {"versionCode":1,"versionName":"1.0.0","downloadUrl":"https://mobile.uhbijn.icu/download/app-1.0.0.apk","notes":"","mandatory":true,"publishedAt":1797563000000}
              ]
            }
        """.trimIndent()

        val version = AdminJson.parseAppVersion(payload)!!

        assertEquals(2, version.latest?.versionCode)
        assertEquals("1.1.0", version.latest?.versionName)
        assertEquals(1797563345000L, version.latest?.publishedAt)
        assertEquals(2, version.history.size)
        assertEquals("1.0.0", version.history[1].versionName)
        assertTrue(version.history[1].mandatory)
    }

    @Test
    fun `admin app-version tolerates null latest and missing history`() {
        val version = AdminJson.parseAppVersion(org.json.JSONObject("""{"latest":null}"""))!!
        assertEquals(null, version.latest)
        assertTrue(version.history.isEmpty())
        assertEquals(null, AdminJson.parseAppVersion("not json"))
    }
}
