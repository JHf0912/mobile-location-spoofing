package com.snake.mobilespoofing.ai.action

import com.snake.mobilespoofing.social.ConversationDto
import com.snake.mobilespoofing.social.UserDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialActionMatcherTest {

    private val xiaoming = UserDto(id = 1, nickname = "小明", userCode = "u000001")
    private val xiaohong = UserDto(id = 2, nickname = "小红", userCode = "u000002")

    @Test
    fun `matches a user by exact nickname or user code or numeric id`() {
        assertEquals(
            SocialTargetMatch.Found(xiaoming),
            SocialActionMatcher.matchUser("小明", listOf(xiaoming, xiaohong)),
        )
        assertEquals(
            SocialTargetMatch.Found(xiaohong),
            SocialActionMatcher.matchUser("U000002", listOf(xiaoming, xiaohong)),
        )
        assertEquals(
            SocialTargetMatch.Found(xiaohong),
            SocialActionMatcher.matchUser("2", listOf(xiaoming, xiaohong)),
        )
    }

    @Test
    fun `never auto-picks a fuzzy user match`() {
        val match = SocialActionMatcher.matchUser("明", listOf(xiaoming))

        assertTrue(match is SocialTargetMatch.None)
        assertEquals(listOf(xiaoming), (match as SocialTargetMatch.None).suggestions)
    }

    @Test
    fun `duplicate exact nicknames are reported as ambiguous`() {
        val second = UserDto(id = 3, nickname = "小明", userCode = "u000003")

        val match = SocialActionMatcher.matchUser("小明", listOf(xiaoming, second))

        assertTrue(match is SocialTargetMatch.Multiple)
        assertEquals(2, (match as SocialTargetMatch.Multiple).candidates.size)
    }

    private val roommates = ConversationDto(id = 10, type = "group", name = "室友群")
    private val study = ConversationDto(id = 11, type = "group", name = "学习群")
    private val dm = ConversationDto(id = 12, type = "dm", name = "室友群")

    @Test
    fun `matches a group by exact name and ignores direct messages`() {
        val match = SocialActionMatcher.matchGroup("室友群", listOf(roommates, study, dm))

        assertEquals(SocialTargetMatch.Found(roommates), match)
    }

    @Test
    fun `a partial group name is only a suggestion and never a match`() {
        val partial = SocialActionMatcher.matchGroup("室友", listOf(roommates, study))
        assertTrue(partial is SocialTargetMatch.None)
        assertEquals(listOf(roommates), (partial as SocialTargetMatch.None).suggestions)

        val ambiguous = SocialActionMatcher.matchGroup("群", listOf(roommates, study))
        assertTrue(ambiguous is SocialTargetMatch.Multiple)
        assertEquals(listOf(roommates, study), (ambiguous as SocialTargetMatch.Multiple).candidates)
    }

    @Test
    fun `unknown group returns none`() {
        assertTrue(SocialActionMatcher.matchGroup("旅游群", listOf(roommates, study)) is SocialTargetMatch.None)
        assertTrue(SocialActionMatcher.matchGroup("室友群", listOf(dm)) is SocialTargetMatch.None)
    }
}
