package com.snake.mobilespoofing.update

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Remembers the version an optional-update dialog was dismissed for, so the same prompt does not
 * come back on every launch. A mandatory update ignores this store and is always shown.
 */
@Singleton
class AppUpdateStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private fun prefs() = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** The versionCode last dismissed by the user, or 0 when none was ever dismissed. */
    fun dismissedVersionCode(): Int = prefs().getInt(KEY_DISMISSED_VERSION_CODE, 0)

    /** Records that the user chose 「稍后」 for this version. */
    fun dismiss(versionCode: Int) {
        prefs().edit().putInt(KEY_DISMISSED_VERSION_CODE, versionCode).apply()
    }

    companion object {
        const val PREFS_NAME = "app_update"
        private const val KEY_DISMISSED_VERSION_CODE = "dismissed_version_code"
    }
}
