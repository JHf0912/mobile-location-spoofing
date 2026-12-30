package com.snake.mobilespoofing.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.snake.mobilespoofing.MainActivity
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.account.AuthSessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Opt-in high-reliability message channel: a foreground service that polls `GET /api/conversations`
 * every ~15 s so new messages still arrive when Doze defers the alarm-driven poller.
 *
 * It only runs while [MessageDeliverySettings] has high reliability enabled, and owns a persistent
 * status-bar notification (a foreground-service requirement). Stopping the service removes that
 * notification. The alarm-driven [MessageNotificationReceiver] stays active as a safety net, so
 * disabling high reliability never loses normal polling.
 */
class MessageSyncService : Service() {

    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A sticky restart must not resurrect the service after the user disabled the switch.
        if (!MessageDeliverySettings.isHighReliabilityEnabled(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground()
        startPolling()
        return START_STICKY
    }

    override fun onDestroy() {
        pollJob?.cancel()
        pollJob = null
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        NotificationManagerCompat.from(this).cancel(NOTIFICATION_ID)
        super.onDestroy()
    }

    private fun startInForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startPolling() {
        if (pollJob?.isActive == true) return
        // onDestroy cancels the scope; if this same instance receives another onStartCommand
        // afterwards (sticky restart), rebuild the scope so polling can resume.
        if (!scope.isActive) {
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        }
        pollJob = scope.launch {
            while (isActive) {
                MessageNotificationPoller.pollOnce(applicationContext)
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun buildNotification(): Notification {
        ensureChannel()
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.delivery_sync_notification_text))
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            // Silent and un-timestamped: the foreground service needs *a* notification, but it
            // must never look like a "syncing messages" status the user has to dismiss.
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        // The pre-0.2.6 channel was IMPORTANCE_LOW and titled "消息同步中"; a channel's importance
        // can only be set at creation, so 0.2.6 uses a new id and drops the old one.
        manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.delivery_sync_channel_name),
                NotificationManager.IMPORTANCE_MIN,
            ).apply {
                description = getString(R.string.delivery_sync_channel_desc)
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            },
        )
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_ID = "message_sync_v2"
        /** Pre-0.2.6 channel, removed on first start so it stops appearing in settings. */
        private const val LEGACY_CHANNEL_ID = "message_sync"
        const val NOTIFICATION_ID = 0x5A1B
        private const val POLL_INTERVAL_MS = 15_000L

        /** Starts the service only when high reliability is enabled and a session token exists. */
        fun start(context: Context) {
            if (!MessageDeliverySettings.isHighReliabilityEnabled(context)) return
            val token = context.getSharedPreferences(AuthSessionStore.PREFS_NAME, Context.MODE_PRIVATE)
                .getString("token", null)?.takeIf { it.isNotBlank() }
            if (token == null) return
            // Background start (e.g. BOOT_COMPLETED) can be denied on Android 12+; the alarm-driven
            // safety net keeps polling, so a refused foreground start is not an error.
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, MessageSyncService::class.java),
                )
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MessageSyncService::class.java))
        }
    }
}
