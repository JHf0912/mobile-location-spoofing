package com.snake.mobilespoofing.service

import android.content.Context
import com.snake.mobilespoofing.account.AuthSessionStore
import com.snake.mobilespoofing.account.HttpAuthApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Keeps the signed-in session "online" on the server while the app is in the foreground.
 *
 * The server marks a session online when its `last_seen_at` is within 5 minutes, refreshed by any
 * authenticated request. This heartbeat calls `GET /api/me` every 60 s for as long as at least one
 * activity is visible ([SpoofingApp] starts/stops it from the activity lifecycle). Every failure —
 * a 401 expired token, a network error, a malformed response — is swallowed: the heartbeat must
 * never surface to the user or touch chat state.
 */
object PresenceHeartbeat {

    private const val INTERVAL_MS = 60_000L
    private const val KEY_TOKEN = "token"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    @Synchronized
    fun start(context: Context) {
        if (job?.isActive == true) return
        val appContext = context.applicationContext
        job = scope.launch {
            while (isActive) {
                delay(INTERVAL_MS)
                beat(appContext)
            }
        }
    }

    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
    }

    private suspend fun beat(context: Context) {
        val token = context.getSharedPreferences(AuthSessionStore.PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() } ?: return
        try {
            HttpAuthApi().me(token)
        } catch (_: Exception) {
            // 401 (expired token), network failure, or malformed response: stay silent.
        }
    }
}
