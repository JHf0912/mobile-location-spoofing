package com.snake.mobilespoofing.ui.social

import com.snake.mobilespoofing.social.ConversationDto
import com.snake.mobilespoofing.social.FriendDto
import com.snake.mobilespoofing.social.UserDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM tests for the v0.1.8 fixes: the remark stamped on a locally created dm, the 60 s voice
 * recording cap and the voice-duration label.
 */
class SocialDmVoiceTest {

    @Test
    fun `dm remark comes from the contact first and falls back to the search result`() {
        val friends = listOf(FriendDto(1L, "bob", remark = "老板"))
        val users = listOf(UserDto(1L, "bob", remark = "旧备注"), UserDto(2L, "carol", remark = "卡萝"))

        assertEquals("老板", remarkForNickname("bob", friends, users))
        assertEquals("卡萝", remarkForNickname("carol", friends, users))
        assertEquals("", remarkForNickname("dave", friends, users))
    }

    @Test
    fun `blank friend remark falls back to a non-blank search remark`() {
        val friends = listOf(FriendDto(1L, "bob", remark = "   "))
        val users = listOf(UserDto(1L, "bob", remark = " 老板 "))

        assertEquals("老板", remarkForNickname("bob", friends, users))
        assertEquals("", remarkForNickname("bob", emptyList(), emptyList()))
    }

    @Test
    fun `nickname matching is exact so a similar name does not borrow a remark`() {
        val friends = listOf(FriendDto(1L, "bobby", remark = "老板"))

        assertEquals("", remarkForNickname("bob", friends))
    }

    @Test
    fun `the synthesized dm carries the remark as its display title`() {
        val remark = remarkForNickname("bob", listOf(FriendDto(1L, "bob", remark = "老板")))
        val dm = ConversationDto(id = 9L, type = "dm", name = "bob", remark = remark)

        assertEquals("老板", dm.displayName)
        assertEquals("bob", dm.name)
        val group = ConversationDto(id = 10L, type = "group", name = "周末聚会", remark = remark)
        assertEquals("周末聚会", group.displayName)
    }

    @Test
    fun `voice recordings are capped at sixty seconds`() {
        assertEquals(60_000, VoiceRecorder.MAX_DURATION_MS)
        assertEquals(60, VoiceRecorder.MAX_DURATION_MS / 1_000)
    }

    @Test
    fun `voice duration formatting handles sub-second and boundary values`() {
        assertEquals("0″", formatVoiceDuration(-5))
        assertEquals("0″", formatVoiceDuration(999))
        assertEquals("59″", formatVoiceDuration(59_999))
        assertEquals("1:00″", formatVoiceDuration(60_000))
        assertEquals("1:05″", formatVoiceDuration(65_999))
        assertEquals("2:00″", formatVoiceDuration(120_000))
    }

    @Test
    fun `search results are current only for the trimmed input they were fetched for`() {
        assertTrue(areSearchResultsCurrent("bob", "bob"))
        assertTrue(areSearchResultsCurrent("bob", "  bob  "))
        assertFalse(areSearchResultsCurrent("bob", "bobby"))
        assertFalse(areSearchResultsCurrent("bob", ""))
        assertFalse(areSearchResultsCurrent("bob", "   "))
        assertFalse(areSearchResultsCurrent("", "bob"))
        assertFalse(areSearchResultsCurrent("", ""))
    }
}
