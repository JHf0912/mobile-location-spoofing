package com.snake.mobilespoofing.service

import java.security.MessageDigest

/**
 * Pure, JVM-testable rules behind [MessageNotificationReceiver].
 *
 * The service keeps one "last seen unread total" per signed-in account (identified by a short hash
 * of the bearer token, never the token itself), so switching accounts or a re-issued token never
 * compares the new inbox with the old account's baseline.
 */
internal object MessageNotificationRules {

    /**
     * The SharedPreferences key holding one account's baseline. The token is only ever represented
     * by [accountId], so no credential is written to the notification prefs.
     */
    fun lastUnreadKey(token: String): String = "last_unread_" + accountId(token)

    /** Stable, opaque account id: the first 8 bytes of SHA-256(token) as 16 lowercase hex chars. */
    fun accountId(token: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
        return buildString(digest.size.coerceAtMost(8) * 2) {
            for (index in 0 until digest.size.coerceAtMost(8)) {
                val byte = digest[index].toInt() and 0xFF
                append(HEX[byte ushr 4])
                append(HEX[byte and 0x0F])
            }
        }
    }

    /**
     * Whether a poll that moved from [previous] to [current] total unread is "new messages":
     * -1 means no baseline yet (first poll after sign-in), which must never notify because those
     * messages were already unread before the app started watching.
     */
    fun shouldNotify(previous: Int, current: Int): Boolean = previous >= 0 && current > previous

    /**
     * Whether the poll should post the system notification. While the app is in the foreground
     * the chat tab already shows the unread badge, so only the baseline advances — the user is not
     * buzzed, and backgrounding the app later does not re-post the same growth.
     */
    fun shouldPostNotification(previous: Int, current: Int, appInForeground: Boolean): Boolean =
        !appInForeground && shouldNotify(previous, current)

    private const val HEX = "0123456789abcdef"
}
