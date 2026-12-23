package com.snake.mobilespoofing.ui.social

import com.snake.mobilespoofing.social.MessageDto
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure helpers that turn the flat message list into the rows a chat transcript draws:
 * day separators, the "以下为未读" divider, and messages flagged with whether their sender header
 * (avatar / nickname) should show.
 *
 * Kept free of Compose so it can be unit-tested on the JVM. Timestamps follow the same rule as
 * [formatSocialTime]: a value below 10^12 is seconds, at or above it is milliseconds.
 */
enum class SocialDayBucket { TODAY, YESTERDAY, EARLIER }

/** One rendered chat row. A [Day] carries its bucket + date so the UI can pick a localized label. */
sealed class ChatRow {
    data class Day(val bucket: SocialDayBucket, val dateLabel: String) : ChatRow()
    object Unread : ChatRow()
    data class Message(val message: MessageDto, val showHeader: Boolean) : ChatRow()
}

/** Normalises a server timestamp (seconds or milliseconds) to epoch milliseconds. 0 stays 0. */
internal fun toEpochMillis(raw: Long): Long =
    if (raw in 1 until 1_000_000_000_000L) raw * 1_000L else raw

private fun startOfDay(millis: Long, zone: TimeZone): Long {
    val cal = Calendar.getInstance(zone)
    cal.timeInMillis = millis
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

/** The day keyword for [raw] relative to [nowMillis] (今天 / 昨天 / an explicit date). */
internal fun socialDayBucket(
    raw: Long,
    nowMillis: Long,
    zone: TimeZone = TimeZone.getDefault(),
): SocialDayBucket {
    val day = startOfDay(toEpochMillis(raw), zone)
    val today = startOfDay(nowMillis, zone)
    val yesterday = run {
        val cal = Calendar.getInstance(zone)
        cal.timeInMillis = today
        cal.add(Calendar.DAY_OF_MONTH, -1)
        startOfDay(cal.timeInMillis, zone)
    }
    return when {
        day >= today -> SocialDayBucket.TODAY
        day == yesterday -> SocialDayBucket.YESTERDAY
        else -> SocialDayBucket.EARLIER
    }
}

/** A short date label for the day separators whose bucket is [SocialDayBucket.EARLIER]. */
internal fun socialDateLabel(raw: Long, zone: TimeZone = TimeZone.getDefault()): String {
    if (raw <= 0L) return ""
    return SimpleDateFormat("MM-dd", Locale.getDefault()).apply { this.timeZone = zone }
        .format(Date(toEpochMillis(raw)))
}

/** True when [aRaw] and [bRaw] land on different local calendar days. 0 = unknown, never differs. */
internal fun isDifferentSocialDay(
    aRaw: Long,
    bRaw: Long,
    zone: TimeZone = TimeZone.getDefault(),
): Boolean {
    if (aRaw <= 0L || bRaw <= 0L) return false
    return startOfDay(toEpochMillis(aRaw), zone) != startOfDay(toEpochMillis(bRaw), zone)
}

/**
 * Index of the first unread message, or -1 when there is nothing unread. The last [unreadCount]
 * messages are treated as unread; a count that exceeds the loaded window clamps to the start.
 */
internal fun unreadDividerIndex(messageCount: Int, unreadCount: Int): Int =
    if (unreadCount <= 0 || messageCount <= 0) -1
    else (messageCount - unreadCount).coerceAtLeast(0)

/**
 * Builds the transcript rows for [messages]:
 *  - a [ChatRow.Day] before the first message of every local day,
 *  - a [ChatRow.Unread] before the first of the last [unreadAtOpen] messages (when > 0),
 *  - [ChatRow.Message] rows with `showHeader` true only for the first message of a sender run
 *    (a day separator or unread divider also starts a new run).
 */
internal fun buildChatRows(
    messages: List<MessageDto>,
    unreadAtOpen: Int = 0,
    nowMillis: Long = System.currentTimeMillis(),
    zone: TimeZone = TimeZone.getDefault(),
): List<ChatRow> {
    if (messages.isEmpty()) return emptyList()
    val unreadStart = unreadDividerIndex(messages.size, unreadAtOpen)
    val rows = ArrayList<ChatRow>(messages.size + 4)
    var prevSenderId: Long? = null
    messages.forEachIndexed { index, message ->
        val firstOfDay = index == 0 ||
            isDifferentSocialDay(messages[index - 1].createdAt, message.createdAt, zone)
        if (firstOfDay) {
            rows.add(
                ChatRow.Day(
                    bucket = socialDayBucket(message.createdAt, nowMillis, zone),
                    dateLabel = socialDateLabel(message.createdAt, zone),
                ),
            )
            prevSenderId = null
        }
        if (index == unreadStart) {
            rows.add(ChatRow.Unread)
            prevSenderId = null
        }
        if (message.kind == "system") {
            rows.add(ChatRow.Message(message, showHeader = false))
            prevSenderId = null
        } else {
            val showHeader = prevSenderId != message.senderId
            rows.add(ChatRow.Message(message, showHeader))
            prevSenderId = message.senderId
        }
    }
    return rows
}

/**
 * The content actually sent when replying: a quoted one-liner (sender + first 40 chars of the
 * replied message) prepended to [text], so the server stores a normal text message.
 */
internal fun formatReplyContent(replyTo: MessageDto, text: String): String =
    "「引用 ${replyTo.displayName}: ${messagePreview(replyTo)}」\n$text"

/** One-line text used in quote previews; media messages have no readable text content. */
internal fun messagePreview(message: MessageDto, maxChars: Int = 40): String =
    when (message.kind) {
        "image" -> "[图片]"
        "voice" -> "[语音]"
        "video" -> "[视频]"
        else -> message.content.take(maxChars).replace('\n', ' ')
    }
