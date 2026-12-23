package com.snake.mobilespoofing.ui.social

import com.snake.mobilespoofing.social.ConversationDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure tests for the conversation list's live filter / pinned-first sort and the prefs id codec. */
class SocialConversationHelpersTest {

    private fun conversation(
        id: Long,
        name: String,
        lastContent: String? = null,
    ) = ConversationDto(id = id, type = "dm", name = name, lastContent = lastContent)

    @Test
    fun `blank query returns the list unchanged`() {
        val list = listOf(conversation(1, "bob"), conversation(2, "carol"))
        assertEquals(list, filterConversations(list, "  "))
    }

    @Test
    fun `query matches the name case-insensitively`() {
        val list = listOf(conversation(1, "Bob"), conversation(2, "carol"))
        assertEquals(listOf(list[0]), filterConversations(list, "bo"))
    }

    @Test
    fun `query matches the last message content`() {
        val list = listOf(
            conversation(1, "bob", "明天开会"),
            conversation(2, "carol", "hello"),
        )
        assertEquals(listOf(list[0]), filterConversations(list, "开会"))
    }

    @Test
    fun `pinned conversations sort first and keep their relative order`() {
        val a = conversation(1, "a")
        val b = conversation(2, "b")
        val c = conversation(3, "c")

        val sorted = sortConversationsPinnedFirst(listOf(a, b, c), setOf(2L, 3L))

        assertEquals(listOf(b, c, a), sorted)
    }

    @Test
    fun `parseIdSet ignores blanks and non-numeric entries`() {
        assertEquals(setOf(3L, 4L, 5L), parseIdSet("3, 4,,x, 5"))
        assertTrue(parseIdSet(null).isEmpty())
        assertTrue(parseIdSet("").isEmpty())
    }

    @Test
    fun `encodeIdSet round-trips through parseIdSet`() {
        val ids = linkedSetOf(3L, 4L)
        assertEquals(ids, parseIdSet(encodeIdSet(ids)))
    }

    @Test
    fun `query matches a dm remark instead of the raw nickname`() {
        val bob = ConversationDto(id = 1, type = "dm", name = "bob", remark = "老板")
        val carol = conversation(2, "carol")
        assertEquals(listOf(bob), filterConversations(listOf(bob, carol), "老板"))
        assertTrue(filterConversations(listOf(bob, carol), "bob").isEmpty())
    }

    @Test
    fun `media last_kind is searchable by its placeholder`() {
        val voice = ConversationDto(id = 1, type = "dm", name = "bob", lastKind = "voice", lastContent = "/media/a.m4a")
        assertEquals(listOf(voice), filterConversations(listOf(voice), "[语音]"))
    }
}
