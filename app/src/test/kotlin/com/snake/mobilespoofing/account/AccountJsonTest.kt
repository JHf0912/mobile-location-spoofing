package com.snake.mobilespoofing.account

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AccountJsonTest {

    @Test
    fun `parseUser reads every field of the user shape`() {
        val user = AccountJson.parseUser(
            JSONObject(
                """{"id":7,"username":"alice","nickname":"Alice","email":"a@example.com","bio":"hi","createdAt":1700000000000,"lastLoginAt":1700000001000}""",
            ),
        )

        assertEquals(7L, user.id)
        assertEquals("alice", user.username)
        assertEquals("Alice", user.nickname)
        assertEquals("a@example.com", user.email)
        assertEquals("hi", user.bio)
        assertEquals(1700000000000L, user.createdAt)
        assertEquals(1700000001000L, user.lastLoginAt)
    }

    @Test
    fun `parseUser tolerates missing optional fields`() {
        val user = AccountJson.parseUser(JSONObject("""{"id":1,"username":"bob","nickname":null}"""))

        assertEquals("bob", user.nickname)
        assertNull(user.email)
        assertEquals("", user.bio)
        assertEquals(0L, user.createdAt)
        assertNull(user.lastLoginAt)
    }

    @Test
    fun `parseSession reads token expiry and user`() {
        val session = AccountJson.parseSession(
            """{"token":"tok","expiresAt":1700000009999,"user":{"id":1,"username":"bob","nickname":"Bob"}}""",
        )

        assertNotNull(session)
        assertEquals("tok", session!!.token)
        assertEquals(1700000009999L, session.expiresAt)
        assertEquals("bob", session.user.username)
    }

    @Test
    fun `serializeUser round trips through parseUser`() {
        val user = AuthUser(
            id = 3,
            username = "carol",
            nickname = "Carol",
            email = null,
            bio = "bio",
            createdAt = 5L,
            lastLoginAt = 6L,
        )

        val back = AccountJson.parseUser(AccountJson.serializeUser(user))

        assertEquals(user, back)
    }

    @Test
    fun `parseError reads the documented error shape`() {
        val error = AccountJson.parseError("""{"error":{"code":"USERNAME_TAKEN","message":"用户名已存在"}}""")

        assertNotNull(error)
        assertEquals("USERNAME_TAKEN", error!!.code)
        assertEquals("用户名已存在", error.message)
        assertNull(AccountJson.parseError("not json"))
        assertNull(AccountJson.parseError("{}"))
    }
}
