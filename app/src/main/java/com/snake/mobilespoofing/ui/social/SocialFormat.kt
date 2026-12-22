package com.snake.mobilespoofing.ui.social

import com.snake.mobilespoofing.social.ConversationDto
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

/** Live list filter: match name or last message text; a blank query returns the list unchanged. */
internal fun filterConversations(
    conversations: List<ConversationDto>,
    query: String,
): List<ConversationDto> {
    val q = query.trim()
    if (q.isEmpty()) return conversations
    return conversations.filter { conversation ->
        conversation.name.contains(q, ignoreCase = true) ||
            conversation.lastContent?.contains(q, ignoreCase = true) == true
    }
}

/** Stable sort with the pinned conversation ids first; the rest keep their server order. */
internal fun sortConversationsPinnedFirst(
    conversations: List<ConversationDto>,
    pinnedIds: Set<Long>,
): List<ConversationDto> =
    conversations.sortedWith(compareByDescending { it.id in pinnedIds })
