package com.snake.mobilespoofing.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountJsonTest {

    @Test
    fun `parseSession reads token and user from the register login shape`() {
        val session = AccountJson.parseSession(
            """{"token":"tok_abc","user":{"id":7,"nickname":"alice"}}""",
        )

        assertNotNull(session)
        assertEquals("tok_abc", session!!.token)
        assertEquals(7L, session.user.id)
        assertEquals("alice", session.user.nickname)
        assertEquals("", session.user.userCode)
    }

    @Test
    fun `parseSession reads user_code from the register and login shape`() {
        val session = AccountJson.parseSession(
            """{"token":"tok_abc","user":{"id":6,"nickname":"accept","user_code":"u000006"}}""",
        )

        assertEquals(AuthUser(6, "accept", "u000006"), session!!.user)
        assertEquals("u000006", session.user.userCode)
    }

    @Test
    fun `parseMe reads user_code from the me wrapper`() {
        val user = AccountJson.parseMe(
            """{"user":{"session_id":3,"user_id":7,"nickname":"alice","user_code":"u000007"}}""",
        )

        assertEquals(AuthUser(7, "alice", "u000007"), user)
        assertEquals("u000007", user!!.userCode)
    }

    @Test
    fun `parseMe reads avatar and nickname cooldown fields`() {
        val user = AccountJson.parseMe(
            """{"user":{"user_id":7,"nickname":"alice","user_code":"u000007","avatar_url":"/avatars/7.webp?v=3","nickname_updated_at":1797943000,"nickname_next_change_at":1800535000}}""",
        )

        assertEquals("/avatars/7.webp?v=3", user!!.avatarUrl)
        assertEquals(1797943000L, user.nicknameUpdatedAt)
        assertEquals(1800535000L, user.nicknameNextChangeAt)
    }

    @Test
    fun `serializeUser keeps avatar and nickname cooldown through a round trip`() {
        val user = AuthUser(9, "bob", "u000009", "/avatars/9.png", 100L, 2592100L)
        assertEquals(user, AccountJson.parseUser(AccountJson.serializeUser(user)))
    }

    @Test
    fun `user_code tolerates camelCase and defaults blank when missing`() {
        assertEquals(
            "u000009",
            AccountJson.parseUser("""{"id":9,"nickname":"bob","userCode":"u000009"}""")!!.userCode,
        )
        assertEquals("", AccountJson.parseUser("""{"id":9,"nickname":"bob"}""")!!.userCode)
        assertEquals("", AccountJson.parseUser("""{"id":9,"nickname":"bob","user_code":""}""")!!.userCode)
        assertEquals("", AccountJson.parseUser("""{"id":9,"nickname":"bob","user_code":"   "}""")!!.userCode)
        // snake_case wins when both spellings are present; camelCase is only a fallback.
        assertEquals(
            "u000009",
            AccountJson.parseUser("""{"id":9,"user_code":"u000009","userCode":"u999999"}""")!!.userCode,
        )
        assertEquals("", AccountJson.parseMe("""{"user":{"id":9,"nickname":"bob"}}""")!!.userCode)
    }

    @Test
    fun `parseMe reads user_id from the me wrapper`() {
        val user = AccountJson.parseMe(
            """{"user":{"session_id":3,"user_id":7,"nickname":"alice"}}""",
        )

        assertNotNull(user)
        assertEquals(7L, user!!.id)
        assertEquals("alice", user.nickname)
    }

    @Test
    fun `parseMe falls back to id when user_id is absent`() {
        val user = AccountJson.parseMe("""{"user":{"id":9,"nickname":"bob"}}""")
        assertEquals(9L, user!!.id)
        assertEquals("bob", user.nickname)
    }

    @Test
    fun `parseHealth reads ok and ts`() {
        val health = AccountJson.parseHealth("""{"ok":true,"ts":1797524884}""")

        assertNotNull(health)
        assertTrue(health!!.ok)
        assertEquals(1797524884L, health.ts)
        assertEquals(ServerHealth(ok = true, ts = 1797524884L), health)
    }

    @Test
    fun `parseErrorMessage reads the flat error string`() {
        assertEquals("昵称已被占用", AccountJson.parseErrorMessage("""{"error":"昵称已被占用"}"""))
        assertEquals("昵称或密码错误", AccountJson.parseErrorMessage("""{"error":"昵称或密码错误"}"""))
        assertNull(AccountJson.parseErrorMessage("not json"))
        assertNull(AccountJson.parseErrorMessage("{}"))
        assertNull(AccountJson.parseErrorMessage(""))
        assertNull(AccountJson.parseErrorMessage(null))
    }

    @Test
    fun `serializeUser round trips through parseUser`() {
        val user = AuthUser(id = 3, nickname = "Carol", userCode = "u000003")

        assertEquals(user, AccountJson.parseUser(AccountJson.serializeUser(user)))
        assertEquals("u000003", AccountJson.parseUser(AccountJson.serializeUser(user))!!.userCode)
    }

    @Test
    fun `parseUser tolerates missing fields`() {
        val user = AccountJson.parseUser("""{"id":1}""")

        assertEquals(1L, user!!.id)
        assertEquals("", user.nickname)
        assertEquals("", user.userCode)
        assertNull(AccountJson.parseUser("not json"))
        assertNull(AccountJson.parseUser(null))
    }

    @Test
    fun `a cached session written before user_code still parses with a blank user code`() {
        val user = AccountJson.parseUser("""{"id":7,"nickname":"alice"}""")
        assertEquals(AuthUser(id = 7, nickname = "alice"), user)
        assertEquals("", user!!.userCode)
    }

    @Test
    fun `parseSession returns null for junk`() {
        assertNull(AccountJson.parseSession("not json"))
        assertNull(AccountJson.parseSession(""))
        assertNull(AccountJson.parseSession(null))
    }

    @Test
    fun `isUnauthorized is only true for 401`() {
        assertTrue(AuthApiException(401, "unauthorized").isUnauthorized)
        assertTrue(AuthApiException(401, "昵称或密码错误").isUnauthorized)
        assertFalse(AuthApiException(409, "昵称已被占用").isUnauthorized)
        assertFalse(AuthApiException(0, "timeout").isUnauthorized)
    }
}
