package com.snake.mobilespoofing.ui.social

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Epoch value -> a compact local time label. The server sends seconds, but a few payloads carry
 * milliseconds, so a value below 10^12 is treated as seconds. 0 means "unknown" -> "".
 */
internal fun formatSocialTime(raw: Long): String {
    if (raw <= 0L) return ""
    val millis = if (raw < 1_000_000_000_000L) raw * 1_000L else raw
    return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(millis))
}

/** A short unread badge: 99+ above 99. */
internal fun unreadBadge(count: Int): String = if (count > 99) "99+" else count.toString()
