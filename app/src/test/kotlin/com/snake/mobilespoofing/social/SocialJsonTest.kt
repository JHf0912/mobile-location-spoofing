package com.snake.mobilespoofing.social

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialJsonTest {

    @Test
    fun `parseConversations reads snake_case fields and nullable last fields`() {
        val body = """
            {"conversations":[
              {"id":1,"type":"dm","name":"bob","owner_id":null,"last_read_id":0,"last_content":null,"last_at":null,"unread":0},
              {"id":5,"type":"group","name":"周末聚会","owner_id":3,"last_read_id":42,"last_content":"你好","last_at":1797524884,"unread":3}
            ]}
        """.trimIndent()

        val list = SocialJson.parseConversations(body)

        assertEquals(2, list.size)
        assertEquals(ConversationDto(1L, "dm", "bob", null, null, 0, 0L), list[0])
        assertEquals(ConversationDto(5L, "group", "周末聚会", "你好", 1797524884L, 3, 42L), list[1])
    }

    @Test
    fun `parseConversations tolerates an empty or missing array`() {
        assertTrue(SocialJson.parseConversations("""{"conversations":[]}""").isEmpty())
        assertTrue(SocialJson.parseConversations("{}").isEmpty())
        assertTrue(SocialJson.parseConversations(null).isEmpty())
    }

    @Test
    fun `parseMessages reads sender kind content and created_at`() {
        val body = """
            {"messages":[{"id":10,"sender_id":2,"sender_nickname":"bob","kind":"text","content":"你好","created_at":1797524884}]}
        """.trimIndent()

        val list = SocialJson.parseMessages(body)

        assertEquals(1, list.size)
        assertEquals(MessageDto(10L, 2L, "bob", "text", "你好", 1797524884L), list[0])
    }

    @Test
    fun `parseMessage defaults a blank kind to text`() {
        val list = SocialJson.parseMessages("""{"messages":[{"id":1,"sender_id":2,"sender_nickname":"bob","content":"hi","created_at":5}]}""")
        assertEquals("text", list[0].kind)
    }

    @Test
    fun `parseMessageId reads the sendMessage response id`() {
        assertEquals(123L, SocialJson.parseMessageId("""{"id":123}"""))
    }

    @Test
    fun `parseConversationId reads conversation_id from the create response`() {
        assertEquals(5L, SocialJson.parseConversationId("""{"conversation_id":5,"type":"dm"}"""))
        assertEquals(6L, SocialJson.parseConversationId("""{"conversation_id":6,"type":"group"}"""))
    }

    @Test
    fun `parseFriends reads the friend list`() {
        val body = """{"friends":[{"id":2,"nickname":"bob"},{"id":3,"nickname":"carol"}]}"""
        assertEquals(
            listOf(FriendDto(2L, "bob"), FriendDto(3L, "carol")),
            SocialJson.parseFriends(body),
        )
    }

    @Test
    fun `parseFriendRequests reads from_id and from_nickname`() {
        val body = """{"requests":[{"id":8,"from_id":2,"from_nickname":"bob","created_at":1797524000}]}"""
        assertEquals(
            listOf(FriendRequestDto(8L, 2L, "bob", 1797524000L)),
            SocialJson.parseFriendRequests(body),
        )
    }

    @Test
    fun `parseUsers reads the user search result`() {
        val body = """{"users":[{"id":4,"nickname":"dave"}]}"""
        assertEquals(listOf(UserDto(4L, "dave")), SocialJson.parseUsers(body))
    }

    @Test
    fun `parseMembers reads id nickname and role with a member default`() {
        val body = """
            {"conversation_id":5,"members":[
              {"id":1,"nickname":"bob","role":"owner"},
              {"id":2,"nickname":"carol","role":"admin"},
              {"id":3,"nickname":"dave"}
            ]}
        """.trimIndent()

        assertEquals(
            listOf(
                MemberDto(1L, "bob", "owner"),
                MemberDto(2L, "carol", "admin"),
                MemberDto(3L, "dave", "member"),
            ),
            SocialJson.parseMembers(body),
        )
        assertTrue(SocialJson.parseMembers("{}").isEmpty())
        assertTrue(SocialJson.parseMembers(null).isEmpty())
    }

    @Test
    fun `parseOk reads acknowledgements`() {
        assertTrue(SocialJson.parseOk("""{"ok":true}"""))
        assertFalse(SocialJson.parseOk("""{"ok":false}"""))
        assertFalse(SocialJson.parseOk(null))
    }

    @Test
    fun `isUnauthorized is only true for 401`() {
        assertTrue(SocialApiException(401, "unauthorized").isUnauthorized)
        assertFalse(SocialApiException(403, "不是该会话成员").isUnauthorized)
    }
}
