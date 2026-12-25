package com.snake.mobilespoofing.service

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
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
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Shared foreground flag; set from MainActivity onStart/onStop. */
object MessageNotificationRuntime {
    @Volatile
    var appInForeground: Boolean = false
}

/**
 * Alarm-driven inbox poller. It replaces the old always-on foreground service: Android requires a
 * permanent notification for a foreground service, which the user explicitly does not want.
 * Instead an AlarmManager broadcast wakes a short receiver every 30 s; the receiver does one
 * `GET /api/conversations` call and schedules the next alarm. No permanent notification exists.
 */
class MessageNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != MessageNotificationScheduler.ACTION_POLL) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                MessageNotificationPoller.pollOnce(context)
            } finally {
                runCatching { pending.finish() }
                MessageNotificationScheduler.scheduleNext(context)
            }
        }
    }
}

/** Restores the polling alarm after a reboot without showing any notification. */
class MessageNotificationBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            MessageNotificationScheduler.start(context)
        }
    }
}

object MessageNotificationScheduler {
    const val ACTION_POLL = "com.snake.mobilespoofing.action.POLL_MESSAGES"
    private const val ALARM_REQUEST_CODE = 0x5A19
    private const val REPEAT_REQUEST_CODE = 0x5A1A
    private const val INTERVAL_MS = 30_000L
    private const val LEGACY_FOREGROUND_ID = 0x5A17
    private const val LEGACY_SERVICE_CHANNEL = "message_service"
    private const val MESSAGES_NOTIFICATION_ID = 0x5A18
    private const val STATE_PREFS_NAME = "message_notifications"

    /** First poll soon after sign-in; harmless while foreground (notification is suppressed). */
    fun start(context: Context) {
        clearLegacyForegroundNotification(context)
        val token = context.getSharedPreferences(AuthSessionStore.PREFS_NAME, Context.MODE_PRIVATE)
            .getString("token", null)
        if (token.isNullOrBlank()) return
        // A repeating (inexact) alarm is the safety net: it survives app-process death even when
        // the device/ROM refuses exact alarms. The one-shot below gives a quicker first response.
        val am = context.getSystemService(AlarmManager::class.java)
        runCatching {
            am?.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + 1_000L,
                60_000L,
                pendingIntent(context, REPEAT_REQUEST_CODE),
            )
        }
        scheduleNext(context, delayMs = 1_000L)
        // High-reliability mode (opt-in) additionally runs the in-process foreground service; the
        // alarms above stay as the safety net when that service is off or cannot start.
        MessageSyncService.start(context)
    }

    fun stop(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        runCatching { am?.cancel(pendingIntent(context, ALARM_REQUEST_CODE)) }
        runCatching { am?.cancel(pendingIntent(context, REPEAT_REQUEST_CODE)) }
        runCatching { NotificationManagerCompat.from(context).cancel(MESSAGES_NOTIFICATION_ID) }
        MessageSyncService.stop(context)
    }

    /** Sign-out: stop alarms and forget all accounts' unread baselines. */
    fun clearState(context: Context) {
        stop(context)
        runCatching {
            context.getSharedPreferences(STATE_PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    fun scheduleNext(context: Context, delayMs: Long = INTERVAL_MS) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val at = System.currentTimeMillis() + delayMs
        val pi = pendingIntent(context, ALARM_REQUEST_CODE)
        runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && am.canScheduleExactAlarms() ->
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ->
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                else -> am.set(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }
    }

    private fun pendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MessageNotificationReceiver::class.java).setAction(ACTION_POLL)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Removes the notification left by the v0.1.8 foreground service after an in-place update. */
    private fun clearLegacyForegroundNotification(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(LEGACY_FOREGROUND_ID) }
        val nm = context.getSystemService(NotificationManager::class.java)
        runCatching { nm?.deleteNotificationChannel(LEGACY_SERVICE_CHANNEL) }
    }
}

internal object MessageNotificationPoller {
    private const val CHANNEL_MESSAGES = "messages"
    private const val MESSAGES_NOTIFICATION_ID = 0x5A18
    private const val STATE_PREFS_NAME = "message_notifications"

    suspend fun pollOnce(context: Context) {
        val token = context.getSharedPreferences(AuthSessionStore.PREFS_NAME, Context.MODE_PRIVATE)
            .getString("token", null)?.takeIf { it.isNotBlank() } ?: return
        val prefs = context.getSharedPreferences(STATE_PREFS_NAME, Context.MODE_PRIVATE)
        val key = MessageNotificationRules.lastUnreadKey(token)
        val previous = prefs.getInt(key, -1)
        val conversations = try {
            HttpSocialApi().listConversations(token)
        } catch (e: SocialApiException) {
            if (e.status == 401) return
            return
        } catch (_: Exception) {
            return
        }
        val total = conversations.sumOf { it.unread }
        if (MessageNotificationRules.shouldPostNotification(previous, total, MessageNotificationRuntime.appInForeground)) {
            val latest = conversations.filter { it.unread > 0 }.maxByOrNull { it.lastAt ?: 0L }
            postUnreadNotification(context, total, latest)
        }
        if (previous != total) prefs.edit().putInt(key, total).apply()
    }

    private fun postUnreadNotification(
        context: Context,
        totalUnread: Int,
        latest: com.snake.mobilespoofing.social.ConversationDto?,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        ensureChannel(context)
        val title = latest?.remark?.takeIf { it.isNotBlank() }
            ?: latest?.name?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.notification_messages_title)
        val preview = latest?.let {
            when (it.lastKind) {
                "image" -> "[图片]"
                "voice" -> "[语音]"
                "video" -> "[视频]"
                else -> it.lastContent.orEmpty()
            }
        }.takeIf { !it.isNullOrBlank() }
            ?: context.getString(R.string.notification_messages_text, totalUnread)
        val notification: Notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(preview)
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setNumber(totalUnread)
            .build()
        runCatching { manager.notify(MESSAGES_NOTIFICATION_ID, notification) }
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_MESSAGES,
                context.getString(R.string.notification_channel_messages),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = context.getString(R.string.notification_channel_messages_desc) },
        )
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
