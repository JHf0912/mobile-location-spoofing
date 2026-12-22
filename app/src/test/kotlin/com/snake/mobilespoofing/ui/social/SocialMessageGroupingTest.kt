package com.snake.mobilespoofing.ui.social

import com.snake.mobilespoofing.social.MessageDto
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM tests for day grouping, sender grouping, the unread divider and reply quoting. */
class SocialMessageGroupingTest {

    private val zone: TimeZone = TimeZone.getTimeZone("UTC")
    private val nowMs = 1_700_000_000_000L // 2023-11-14T22:13:20Z
    private val dayMs = 86_400_000L

    private fun message(
        id: Long,
        senderId: Long,
        createdAtSeconds: Long,
        content: String = "m$id",
        kind: String = "text",
    ) = MessageDto(
        id = id,
        senderId = senderId,
        senderNickname = "u$senderId",
        kind = kind,
        content = content,
        createdAt = createdAtSeconds,
    )

    private fun ChatRow.messageOrNull(): ChatRow.Message? = this as? ChatRow.Message

    @Test
    fun `a day separator appears before the first message of each day`() {
        val messages = listOf(
            message(1, 1, (nowMs - 2 * dayMs) / 1000),
            message(2, 1, nowMs / 1000),
        )

        val rows = buildChatRows(messages, unreadAtOpen = 0, nowMillis = nowMs, zone = zone)

        assertEquals(4, rows.size)
        assertTrue(rows[0] is ChatRow.Day)
        assertTrue(rows[1] is ChatRow.Message)
        assertTrue(rows[2] is ChatRow.Day)
        assertTrue(rows[3] is ChatRow.Message)
        assertEquals(SocialDayBucket.EARLIER, (rows[0] as ChatRow.Day).bucket)
        assertEquals(SocialDayBucket.TODAY, (rows[2] as ChatRow.Day).bucket)
    }

    @Test
    fun `same-day messages do not repeat the day separator`() {
        val base = nowMs / 1000
        val messages = listOf(
            message(1, 1, base),
            message(2, 1, base + 60),
        )

        val rows = buildChatRows(messages, unreadAtOpen = 0, nowMillis = nowMs, zone = zone)

        assertEquals(1, rows.count { it is ChatRow.Day })
    }

    @Test
    fun `only the first message of a sender run shows the header`() {
        val base = nowMs / 1000
        val messages = listOf(
            message(1, 7, base),
            message(2, 7, base + 10),
            message(3, 8, base + 20),
        )

        val rows = buildChatRows(messages, unreadAtOpen = 0, nowMillis = nowMs, zone = zone)
        val bubbles = rows.mapNotNull { it.messageOrNull() }

        assertEquals(3, bubbles.size)
        assertTrue(bubbles[0].showHeader)
        assertFalse(bubbles[1].showHeader)
        assertTrue(bubbles[2].showHeader)
    }

    @Test
    fun `a day separator starts a new header run for the same sender`() {
        val today = nowMs / 1000
        val yesterday = (nowMs - dayMs) / 1000
        val messages = listOf(
            message(1, 1, yesterday),
            message(2, 1, today),
        )

        val rows = buildChatRows(messages, unreadAtOpen = 0, nowMillis = nowMs, zone = zone)
        val bubbles = rows.mapNotNull { it.messageOrNull() }

        assertTrue(bubbles[0].showHeader)
        assertTrue(bubbles[1].showHeader)
    }

    @Test
    fun `unread divider index clamps and ignores a zero count`() {
        assertEquals(-1, unreadDividerIndex(5, 0))
        assertEquals(3, unreadDividerIndex(5, 2))
        assertEquals(0, unreadDividerIndex(3, 10))
        assertEquals(-1, unreadDividerIndex(0, 2))
    }

    @Test
    fun `unread divider is inserted before the first unread message`() {
        val base = nowMs / 1000
        val messages = listOf(
            message(1, 1, base),
            message(2, 1, base + 1),
            message(3, 1, base + 2),
        )

        val rows = buildChatRows(messages, unreadAtOpen = 2, nowMillis = nowMs, zone = zone)

        assertEquals(1, rows.count { it is ChatRow.Unread })
        val unreadIndex = rows.indexOfFirst { it is ChatRow.Unread }
        val firstBubbleAfterUnread = rows.drop(unreadIndex + 1).mapNotNull { it.messageOrNull() }.first()
        assertEquals(2L, firstBubbleAfterUnread.message.id)
    }

    @Test
    fun `buildChatRows tolerates no messages`() {
        assertTrue(buildChatRows(emptyList(), nowMillis = nowMs, zone = zone).isEmpty())
    }

    @Test
    fun `reply content quotes the sender and truncates to 40 chars`() {
        val replied = message(9, 3, nowMs / 1000, content = "x".repeat(60))

        val content = formatReplyContent(replied, "好的")

        assertEquals("「引用 u3: ${"x".repeat(40)}」\n好的", content)
    }

    @Test
    fun `reply content keeps short text intact`() {
        val replied = message(9, 3, nowMs / 1000, content = "你好")

        assertEquals("「引用 u3: 你好」\n收到", formatReplyContent(replied, "收到"))
    }

    @Test
    fun `reply content quotes an image as 图片 instead of its URL`() {
        val replied = message(9, 3, nowMs / 1000, content = "/media/abc.webp", kind = "image")

        assertEquals("「引用 u3: [图片]」\n你看这张", formatReplyContent(replied, "你看这张"))
    }
}
