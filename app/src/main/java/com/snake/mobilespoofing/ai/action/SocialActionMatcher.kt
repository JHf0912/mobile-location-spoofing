package com.snake.mobilespoofing.ai.action

import com.snake.mobilespoofing.social.ConversationDto
import com.snake.mobilespoofing.social.UserDto

/**
 * Result of resolving a human-written friend or group name against the live social list.
 *
 * Only an exact user code / numeric id / nickname (or a single unambiguous group-name match) may
 * turn into a side effect. Anything else is returned as data so the caller can ask the user
 * instead of guessing — sending a private message or a friend request to the wrong person is not
 * recoverable.
 */
sealed interface SocialTargetMatch<out T> {
    data class Found<T>(val target: T) : SocialTargetMatch<T>
    data class Multiple<T>(val candidates: List<T>) : SocialTargetMatch<T>
    data class None<T>(val suggestions: List<T> = emptyList()) : SocialTargetMatch<T>
}

/** Pure matching rules for the social AI actions; no Android or network dependencies. */
object SocialActionMatcher {

    fun matchUser(query: String, users: List<UserDto>): SocialTargetMatch<UserDto> {
        val q = query.trim()
        if (q.isEmpty() || users.isEmpty()) return SocialTargetMatch.None()
        val distinct = users.distinctBy { it.id }

        val byId = distinct.filter {
            (it.userCode.isNotBlank() && it.userCode.equals(q, ignoreCase = true)) || it.id.toString() == q
        }
        if (byId.size == 1) return SocialTargetMatch.Found(byId.single())
        if (byId.size > 1) return SocialTargetMatch.Multiple(byId)

        val byNickname = distinct.filter { it.nickname.equals(q, ignoreCase = true) }
        if (byNickname.size == 1) return SocialTargetMatch.Found(byNickname.single())
        if (byNickname.size > 1) return SocialTargetMatch.Multiple(byNickname)

        return SocialTargetMatch.None(distinct)
    }

    fun matchGroup(groupName: String, conversations: List<ConversationDto>): SocialTargetMatch<ConversationDto> {
        val q = groupName.trim()
        val groups = conversations.filter { it.type == "group" && it.name.isNotBlank() }
        if (q.isEmpty() || groups.isEmpty()) return SocialTargetMatch.None()

        val exact = groups.filter { it.name.trim().equals(q, ignoreCase = true) }
        if (exact.size == 1) return SocialTargetMatch.Found(exact.single())
        if (exact.size > 1) return SocialTargetMatch.Multiple(exact)

        // A partial name is only a suggestion. Never auto-send to the single fuzzy candidate:
        // 「群」「室友」 can match one group by accident and sending a message is irreversible.
        val similar = groups.filter {
            it.name.contains(q, ignoreCase = true) || q.contains(it.name.trim(), ignoreCase = true)
        }
        if (similar.size > 1) return SocialTargetMatch.Multiple(similar)
        return SocialTargetMatch.None(similar)
    }
}
