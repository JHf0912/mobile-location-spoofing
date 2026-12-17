package com.snake.mobilespoofing.ui.history

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Wall-clock label for a run start / end. Locale-aware but stable format: yyyy-MM-dd HH:mm. */
internal fun formatRunTime(timestamp: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))

/**
 * Compact duration label: `mm:ss` below an hour, `h:mm:ss` above it. Locale-independent digits so
 * the value stays readable next to the timed session label on the main screen.
 */
internal fun formatRunDuration(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L)) / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
    }
}
