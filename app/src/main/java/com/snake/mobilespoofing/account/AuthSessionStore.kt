package com.snake.mobilespoofing.account

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists the logged-in session in a private SharedPreferences file named `auth_session`.
 *
 * Only the token and the user JSON (`id`, `nickname`, `user_code`) are stored. No password is ever written:
 * the screens never pass it here and [AuthSession] has no field for it. The old `expires_at` key
 * is removed on write/clear because the live server does not return an expiry.
 */
@Singleton
class AuthSessionStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private fun prefs() = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Returns the cached session, or null when there is none (or it cannot be read back). */
    fun load(): AuthSession? {
        val token = prefs().getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() } ?: return null
        val user = AccountJson.parseUser(prefs().getString(KEY_USER, null)) ?: return null
        return AuthSession(token = token, user = user)
    }

    fun getUser(): AuthUser? = AccountJson.parseUser(prefs().getString(KEY_USER, null))

    fun save(session: AuthSession) {
        prefs().edit()
            .putString(KEY_TOKEN, session.token)
            .putString(KEY_USER, AccountJson.serializeUser(session.user))
            .remove(LEGACY_KEY_EXPIRES_AT)
            .apply()
    }

    /** Updates the cached profile (after GET /api/me) without touching the token. */
    fun updateUser(user: AuthUser) {
        prefs().edit().putString(KEY_USER, AccountJson.serializeUser(user)).apply()
    }

    fun clear() {
        prefs().edit()
            .remove(KEY_TOKEN)
            .remove(KEY_USER)
            .remove(LEGACY_KEY_EXPIRES_AT)
            .apply()
    }

    companion object {
        const val PREFS_NAME = "auth_session"
        private const val KEY_TOKEN = "token"
        private const val KEY_USER = "user"
        private const val LEGACY_KEY_EXPIRES_AT = "expires_at"
    }
}
