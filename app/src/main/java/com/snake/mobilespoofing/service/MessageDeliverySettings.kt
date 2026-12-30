package com.snake.mobilespoofing.service

import android.content.Context
import androidx.core.content.edit

/**
 * Client preference for the high-reliability message channel.
 *
 * The default is ON since 0.2.6: a foreground [MessageSyncService] keeps a process alive and polls
 * every ~15 s, which is what makes messages arrive promptly even when Doze defers the alarm-driven
 * [MessageNotificationReceiver]. The service's requirement notification is deliberately silent and
 * low-importance (it carries no "syncing" copy), so keeping it on costs no visible clutter.
 *
 * A user who does not want the foreground service turns the switch off once; that explicit `false`
 * is persisted and never overridden by the default. The choice is local (SharedPreferences) and
 * never touches the server.
 */
object MessageDeliverySettings {

    const val PREFS_NAME = "message_delivery"
    const val KEY_HIGH_RELIABILITY = "high_reliability"

    fun isHighReliabilityEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_HIGH_RELIABILITY, true)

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
