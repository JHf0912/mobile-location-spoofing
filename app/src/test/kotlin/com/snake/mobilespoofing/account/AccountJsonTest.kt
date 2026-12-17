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
        val user = AuthUser(id = 3, nickname = "Carol")

        assertEquals(user, AccountJson.parseUser(AccountJson.serializeUser(user)))
    }

    @Test
    fun `parseUser tolerates missing fields`() {
        val user = AccountJson.parseUser("""{"id":1}""")

        assertEquals(1L, user!!.id)
        assertEquals("", user.nickname)
        assertNull(AccountJson.parseUser("not json"))
        assertNull(AccountJson.parseUser(null))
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
