package com.snake.mobilespoofing.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.snake.mobilespoofing.MainActivity
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.account.AuthSessionStore
import com.snake.mobilespoofing.social.HttpSocialApi
import com.snake.mobilespoofing.social.SocialApiException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service that watches the live social inbox while the user is logged in.
 *
 * It reads the bearer token straight from the `auth_session` SharedPreferences file (the same one
 * [AuthSessionStore] writes) — no Hilt injection is available to a started Service, and the token
 * must survive a process restart. Every [POLL_INTERVAL_MS] it calls `GET /api/conversations` and
 * compares the summed unread count with the previous poll's; when the total grows it posts a
 * system notification whose tap opens [MainActivity]. No token => the service stops itself.
 *
 * The service also exposes the two channels it owns: [CHANNEL_SERVICE] (low importance, the
 * ongoing foreground notification) and [CHANNEL_MESSAGES] (default importance, new messages).
 */
class MessageNotificationService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pollJob: Job? = null
    private val api = HttpSocialApi()

    private val statePrefs by lazy {
        getSharedPreferences(STATE_PREFS_NAME, Context.MODE_PRIVATE)
    }

    override fun onCreate() {
        super.onCreate()
        createChannels()
        startForegroundCompat()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (pollJob == null) {
            pollJob = scope.launch { pollLoop() }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.coroutineContext.cancelChildren()
        super.onDestroy()
    }

    private suspend fun pollLoop() {
        // -1 = no baseline for this account yet: the first successful poll records the count
        // without notifying, so signing in does not buzz for messages that were already unread.
        var lastUnread = -1
        var baselineKey: String? = null
        while (scope.isActive) {
            val token = readToken()
            if (token.isNullOrBlank()) {
                stopSelf()
                return
            }
            val key = MessageNotificationRules.lastUnreadKey(token)
            if (key != baselineKey) {
                // A different account (or rotated token) owns a different baseline: never compare
                // its inbox with the previous account's unread count.
                baselineKey = key
                lastUnread = statePrefs.getInt(key, -1)
            }
            val total = try {
                api.listConversations(token).sumOf { it.unread }
            } catch (e: SocialApiException) {
                if (e.status == 401) {
                    stopSelf()
                    return
                }
                null
            } catch (_: Exception) {
                null
            }
            if (total != null) {
                if (MessageNotificationRules.shouldPostNotification(
                        previous = lastUnread,
                        current = total,
                        appInForeground = appInForeground,
                    )
                ) {
                    postUnreadNotification(total)
                }
                // Always advance the baseline, including while the app is in the foreground and
                // when messages were read elsewhere: the same growth is never notified twice.
                if (lastUnread != total) {
                    lastUnread = total
                    statePrefs.edit().putInt(key, lastUnread).apply()
                }
            }
            delay(POLL_INTERVAL_MS)
        }
    }

    /** Reads the bearer token from the `auth_session` prefs the app's AuthSessionStore owns. */
    private fun readToken(): String? =
        getSharedPreferences(AuthSessionStore.PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TOKEN, null)
            ?.takeIf { it.isNotBlank() }

    private fun createChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SERVICE,
                getString(R.string.notification_channel_service),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_service_desc)
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_MESSAGES,
                getString(R.string.notification_channel_messages),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = getString(R.string.notification_channel_messages_desc)
            },
        )
    }

    private fun startForegroundCompat() {
        val notification = NotificationCompat.Builder(this, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_service_title))
            .setContentText(getString(R.string.notification_service_text))
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        when {
            // remoteMessaging is only a declared FGS type from Android 14 (API 34).
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> startForeground(
                FOREGROUND_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING,
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> startForeground(
                FOREGROUND_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE,
            )
            else -> startForeground(FOREGROUND_ID, notification)
        }
    }

    @SuppressLint("MissingPermission")
    private fun postUnreadNotification(totalUnread: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = NotificationManagerCompat.from(this)
        if (!manager.areNotificationsEnabled()) return
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_messages_title))
            .setContentText(getString(R.string.notification_messages_text, totalUnread))
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setNumber(totalUnread)
            .build()
        runCatching { manager.notify(MESSAGES_NOTIFICATION_ID, notification) }
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_SERVICE = "message_service"
        const val CHANNEL_MESSAGES = "messages"
        private const val FOREGROUND_ID = 0x5A17
        private const val MESSAGES_NOTIFICATION_ID = 0x5A18
        private const val POLL_INTERVAL_MS = 30_000L
        private const val STATE_PREFS_NAME = "message_notifications"
        private const val KEY_TOKEN = "token"

        /**
         * True while the app has a started (visible) activity, set from MainActivity's
         * onStart/onStop. While foregrounded the in-app badge already shows the unread count, so
         * the poller only advances the baseline instead of posting a system notification.
         */
        @Volatile
        var appInForeground: Boolean = false

        /** Starts the poller; safe to call repeatedly (onStartCommand keeps one job). */
        fun start(context: Context) {
            val intent = Intent(context, MessageNotificationService::class.java)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        /** Stops the poller and removes its foreground notification. */
        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, MessageNotificationService::class.java)) }
        }

        /**
         * Sign-out / rejected session: stop the poller, cancel any "new messages" alert and forget
         * every account's unread baseline so the next account starts from a clean slate.
         */
        fun clearState(context: Context) {
            stop(context)
            runCatching {
                context.getSharedPreferences(STATE_PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .commit()
            }
            runCatching { NotificationManagerCompat.from(context).cancel(MESSAGES_NOTIFICATION_ID) }
        }
    }
}
