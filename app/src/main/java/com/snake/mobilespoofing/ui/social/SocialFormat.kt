package com.snake.mobilespoofing.ui.social

import com.snake.mobilespoofing.social.ConversationDto
import com.snake.mobilespoofing.social.FriendDto
import com.snake.mobilespoofing.social.FriendRequestDto
import com.snake.mobilespoofing.social.MemberDto
import com.snake.mobilespoofing.social.MessageDto
import com.snake.mobilespoofing.social.UserDto
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Epoch value -> a chat-list time label: today = HH:mm, yesterday = 昨天, this week = 星期X,
 * older = 10月18日 / 2025/12/1. The server sends seconds, but a few payloads carry milliseconds,
 * so a value below 10^12 is treated as seconds. 0 means "unknown" -> "".
 */
internal fun formatSocialTime(raw: Long, nowMillis: Long = System.currentTimeMillis()): String {
    if (raw <= 0L) return ""
    val millis = if (raw < 1_000_000_000_000L) raw * 1_000L else raw
    val zone = ZoneId.systemDefault()
    val d = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val now = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(d, now)
    return when {
        days == 0L -> Instant.ofEpochMilli(millis).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm"))
        days == 1L -> "昨天"
        days in 2L..6L -> listOf("星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日")[d.dayOfWeek.value - 1]
        d.year == now.year -> "${d.monthValue}月${d.dayOfMonth}日"
        else -> "${d.year}/${d.monthValue}/${d.dayOfMonth}"
    }
}

/** A short unread badge: 99+ above 99. */
internal fun unreadBadge(count: Int): String = if (count > 99) "99+" else count.toString()

/** A compact voice-message length: `8″` under a minute, `1:05″` above it. */
internal fun formatVoiceDuration(durationMs: Long): String {
    val seconds = (durationMs / 1_000L).coerceAtLeast(0L)
    return if (seconds < 60L) {
        "${seconds}″"
    } else {
        String.format(java.util.Locale.US, "%d:%02d″", seconds / 60L, seconds % 60L)
    }
}

/**
 * The name to show for a person: the caller's remark when it is set, otherwise the nickname.
 *
 * Remarks are a display-only alias. They must never be used as an API identifier: creating a dm /
 * group or adding a member still goes through the real nickname.
 */
internal fun displayNameOf(remark: String?, nickname: String): String {
    val trimmed = remark?.trim().orEmpty()
    return if (trimmed.isEmpty()) nickname else trimmed
}

/** Display name of a dm peer; group conversations keep their group name. */
internal val ConversationDto.displayName: String
    get() = if (type == "dm") displayNameOf(remark, name) else name

internal val FriendDto.displayName: String get() = displayNameOf(remark, nickname)

internal val UserDto.displayName: String get() = displayNameOf(remark, nickname)

internal val MemberDto.displayName: String get() = displayNameOf(remark, nickname)

internal val FriendRequestDto.displayName: String get() = displayNameOf(remark, fromNickname)

internal val MessageDto.displayName: String get() = displayNameOf(senderRemark, senderNickname)

/**
 * The remark to stamp on a locally synthesized dm row (after `POST /api/conversations`) for
 * [nickname], looked up in the contacts and the most recent user-search results. Remarks are
 * display-only: [nickname] stays the API identifier. Empty when neither list knows the user or the
 * remark is blank.
 */
internal fun remarkForNickname(
    nickname: String,
    friends: List<FriendDto>,
    users: List<UserDto> = emptyList(),
): String {
    val fromFriends = friends.firstOrNull { it.nickname == nickname }?.remark
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
    if (fromFriends != null) return fromFriends
    return users.firstOrNull { it.nickname == nickname }?.remark?.trim().orEmpty()
}

/**
 * True when the result set tagged with [resultsQuery] answers the text currently in the search box
 * ([input]). A blank box, or results fetched for an older query, are never current — the UI must
 * not render (or let the user tap) them.
 */
internal fun areSearchResultsCurrent(resultsQuery: String, input: String): Boolean {
    val trimmed = input.trim()
    return trimmed.isNotEmpty() && resultsQuery == trimmed
}

/**
 * Chat-list preview for a conversation, or null when there is nothing to show yet. Media messages
 * have a server URL as their content, so they get a bracketed placeholder instead.
 */
internal fun conversationPreview(lastKind: String?, lastContent: String?): String? =
    when (lastKind) {
        "image" -> "[图片]"
        "voice" -> "[语音]"
        "video" -> "[视频]"
        else -> lastContent
    }

/** Live list filter: match display name or last message text; blank query returns the list as-is. */
internal fun filterConversations(
    conversations: List<ConversationDto>,
    query: String,
): List<ConversationDto> {
    val q = query.trim()
    if (q.isEmpty()) return conversations
    return conversations.filter { conversation ->
        conversation.displayName.contains(q, ignoreCase = true) ||
            conversation.lastContent?.contains(q, ignoreCase = true) == true ||
            conversationPreview(conversation.lastKind, conversation.lastContent)
                ?.contains(q, ignoreCase = true) == true
    }
}

/** Stable sort with the pinned conversation ids first; the rest keep their server order. */
internal fun sortConversationsPinnedFirst(
    conversations: List<ConversationDto>,
    pinnedIds: Set<Long>,
): List<ConversationDto> =
    conversations.sortedWith(compareByDescending { it.id in pinnedIds })
