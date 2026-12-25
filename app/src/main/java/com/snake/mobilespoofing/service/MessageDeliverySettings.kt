package com.snake.mobilespoofing.service

import android.content.Context
import androidx.core.content.edit

/**
 * Client preference for the opt-in high-reliability message channel.
 *
 * The default is off: new messages arrive through the alarm-driven [MessageNotificationReceiver],
 * which posts no permanent notification. When the user explicitly enables high reliability, a
 * foreground [MessageSyncService] keeps a process alive and polls every ~15 s, at the cost of a
 * persistent status-bar notification. The choice is local (SharedPreferences) and never touches the
 * server.
 */
object MessageDeliverySettings {

    const val PREFS_NAME = "message_delivery"
    const val KEY_HIGH_RELIABILITY = "high_reliability"

    fun isHighReliabilityEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_HIGH_RELIABILITY, false)

    /**
     * Persists the choice and immediately starts or stops the [MessageSyncService]. Turning the
     * switch off also removes the persistent notification through the service's `onDestroy`.
     */
    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit { putBoolean(KEY_HIGH_RELIABILITY, enabled) }
        if (enabled) {
            MessageSyncService.start(context)
        } else {
            MessageSyncService.stop(context)
        }
    }
}
