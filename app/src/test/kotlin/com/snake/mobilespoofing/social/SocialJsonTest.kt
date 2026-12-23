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
    fun `parseConversations reads last_kind so image previews can show 图片`() {
        val list = SocialJson.parseConversations(
            """{"conversations":[{"id":9,"type":"dm","name":"bob","last_kind":"image","last_content":"/media/abc.webp"}]}""",
        )
        assertEquals("image", list.single().lastKind)
    }

    @Test
    fun `parseMediaUrl reads the uploaded media path`() {
        assertEquals(
            "/media/0123456789abcdef0123456789abcdef.webp",
            SocialJson.parseMediaUrl("""{"ok":true,"url":"/media/0123456789abcdef0123456789abcdef.webp"}"""),
        )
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
    fun `parseMessages reads the sender avatar URL`() {
        val list = SocialJson.parseMessages(
            """{"messages":[{"id":1,"sender_id":2,"sender_nickname":"bob","sender_avatar_url":"/avatars/2.png?v=9","content":"hi","created_at":5}]}""",
        )
        assertEquals("/avatars/2.png?v=9", list[0].senderAvatarUrl)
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
    fun `parseFriends reads the friend list including user_code and avatar`() {
        val body = """{"friends":[{"id":2,"nickname":"bob","user_code":"u000002","avatar_url":"/avatars/2.png"},{"id":3,"nickname":"carol","user_code":"u000003"}]}"""
        assertEquals(
            listOf(
                FriendDto(2L, "bob", "u000002", "/avatars/2.png"),
                FriendDto(3L, "carol", "u000003"),
            ),
            SocialJson.parseFriends(body),
        )
    }

    @Test
    fun `parseFriendRequests reads from_id and from_nickname`() {
        val body = """{"requests":[{"id":8,"from_id":2,"from_nickname":"bob","created_at":1797524000,"user_code":"u000002"}]}"""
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
    fun `parseUsers reads user_code and falls back to blank when it is absent`() {
        val body = """
            {"users":[
              {"id":4,"nickname":"dave","user_code":"u000004"},
              {"id":5,"nickname":"erin"},
              {"id":6,"nickname":"frank","user_code":""}
            ]}
        """.trimIndent()

        val users = SocialJson.parseUsers(body)

        assertEquals(
            listOf(
                UserDto(4L, "dave", "u000004"),
                UserDto(5L, "erin", ""),
                UserDto(6L, "frank", ""),
            ),
            users,
        )
        assertEquals("u000004", users[0].userCode)
        assertEquals("", users[1].userCode)
        assertEquals("", users[2].userCode)
        // Tolerate camelCase as a fallback, with snake_case taking precedence.
        assertEquals(
            "u000007",
            SocialJson.parseUsers("""{"users":[{"id":7,"nickname":"grace","userCode":"u000007"}]}""").single().userCode,
        )
        assertEquals(
            "u000007",
            SocialJson.parseUsers("""{"users":[{"id":7,"nickname":"grace","user_code":"u000007","userCode":"u999999"}]}""").single().userCode,
        )
    }

    @Test
    fun `parseMembers reads id nickname and role with a member default`() {
        val body = """
            {"conversation_id":5,"members":[
              {"id":1,"nickname":"bob","role":"owner","user_code":"u000001"},
              {"id":2,"nickname":"carol","role":"admin","user_code":"u000002"},
              {"id":3,"nickname":"dave","user_code":"u000003"}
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

    @Test
    fun `parseConversations reads last_kind voice and video and the dm remark`() {
        val list = SocialJson.parseConversations(
            """
                {"conversations":[
                  {"id":1,"type":"dm","name":"bob","last_kind":"voice","last_content":"/media/a.m4a","remark":"老板"},
                  {"id":2,"type":"dm","name":"carol","last_kind":"video","last_content":"/media/a.mp4"}
                ]}
            """.trimIndent(),
        )
        assertEquals("voice", list[0].lastKind)
        assertEquals("老板", list[0].remark)
        assertEquals("video", list[1].lastKind)
        assertEquals("", list[1].remark)
    }

    @Test
    fun `parseMessages reads the sender remark`() {
        val list = SocialJson.parseMessages(
            """{"messages":[{"id":10,"sender_id":2,"sender_nickname":"bob","sender_remark":"老板","kind":"voice","content":"/media/a.m4a","created_at":5}]}""",
        )
        assertEquals("老板", list.single().senderRemark)
        assertEquals("voice", list.single().kind)
        assertEquals("", SocialJson.parseMessages("""{"messages":[{"id":1,"sender_id":2,"sender_nickname":"bob","content":"hi","created_at":5}]}""").single().senderRemark)
    }

    @Test
    fun `parseFriend user member and request read the remark`() {
        assertEquals(
            "老板",
            SocialJson.parseFriends("""{"friends":[{"id":2,"nickname":"bob","remark":"老板"}]}""").single().remark,
        )
        assertEquals(
            "老板",
            SocialJson.parseUsers("""{"users":[{"id":2,"nickname":"bob","remark":"老板"}]}""").single().remark,
        )
        assertEquals(
            "老板",
            SocialJson.parseMembers("""{"members":[{"id":2,"nickname":"bob","remark":"老板"}]}""").single().remark,
        )
        assertEquals(
            "老板",
            SocialJson.parseFriendRequests("""{"requests":[{"id":1,"from_id":2,"from_nickname":"bob","created_at":5,"remark":"老板"}]}""").single().remark,
        )
    }
}
