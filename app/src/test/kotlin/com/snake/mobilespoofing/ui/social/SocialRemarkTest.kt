package com.snake.mobilespoofing.ui.social

import com.snake.mobilespoofing.social.ConversationDto
import com.snake.mobilespoofing.social.FriendDto
import com.snake.mobilespoofing.social.FriendRequestDto
import com.snake.mobilespoofing.social.MemberDto
import com.snake.mobilespoofing.social.MessageDto
import com.snake.mobilespoofing.social.UserDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pure tests for the remark-priority display helpers and the media previews added in v0.1.8. */
class SocialRemarkTest {

    private fun message(kind: String = "text", content: String = "hi", remark: String = "") =
        MessageDto(
            id = 1L,
            senderId = 2L,
            senderNickname = "bob",
            kind = kind,
            content = content,
            createdAt = 1_700_000_000L,
            senderRemark = remark,
        )

    @Test
    fun `remark wins over nickname and a blank remark falls back`() {
        assertEquals("老板", displayNameOf("老板", "bob"))
        assertEquals("bob", displayNameOf("", "bob"))
        assertEquals("bob", displayNameOf("   ", "bob"))
        assertEquals("bob", displayNameOf(null, "bob"))
    }

    @Test
    fun `every social model prefers its remark`() {
        assertEquals("老板", FriendDto(1L, "bob", remark = "老板").displayName)
        assertEquals("老板", UserDto(1L, "bob", remark = "老板").displayName)
        assertEquals("老板", MemberDto(1L, "bob", remark = "老板").displayName)
        assertEquals("老板", FriendRequestDto(1L, 2L, "bob", 0L, remark = "老板").displayName)
        assertEquals("老板", message(remark = "老板").displayName)
        assertEquals("bob", FriendDto(1L, "bob").displayName)
    }

    @Test
    fun `dm conversation uses the remark while a group keeps its name`() {
        assertEquals(
            "老板",
            ConversationDto(1L, "dm", "bob", remark = "老板").displayName,
        )
        assertEquals(
            "周末聚会",
            ConversationDto(2L, "group", "周末聚会", remark = "老板").displayName,
        )
        assertEquals("bob", ConversationDto(1L, "dm", "bob").displayName)
    }

    @Test
    fun `conversation preview labels voice and video and image`() {
        assertEquals("[语音]", conversationPreview("voice", "/media/a.m4a"))
        assertEquals("[视频]", conversationPreview("video", "/media/a.mp4"))
        assertEquals("[图片]", conversationPreview("image", "/media/a.webp"))
        assertEquals("你好", conversationPreview("text", "你好"))
        assertNull(conversationPreview(null, null))
    }

    @Test
    fun `message preview labels voice and video for quote previews`() {
        assertEquals("[语音]", messagePreview(message("voice", "/media/a.m4a")))
        assertEquals("[视频]", messagePreview(message("video", "/media/a.mp4")))
        assertEquals("[图片]", messagePreview(message("image", "/media/a.webp")))
        assertEquals("hello world", messagePreview(message("text", "hello\nworld")))
    }

    @Test
    fun `quote content uses the remark as the sender name`() {
        val reply = message("text", "原文", remark = "老板")
        assertEquals("「引用 老板: 原文」\n回复", formatReplyContent(reply, "回复"))
    }

    @Test
    fun `voice duration is mm colon ss above a minute`() {
        assertEquals("0″", formatVoiceDuration(0))
        assertEquals("8″", formatVoiceDuration(8_400))
        assertEquals("1:05″", formatVoiceDuration(65_000))
        assertEquals("2:00″", formatVoiceDuration(120_000))
    }

    @Test
    fun `total unread sums the conversations`() {
        val state = SocialUiState(
            conversations = listOf(
                ConversationDto(1L, "dm", "a", unread = 2),
                ConversationDto(2L, "group", "b", unread = 5),
            ),
        )
        assertEquals(7, state.totalUnread)
        assertEquals(0, SocialUiState().totalUnread)
    }
}
