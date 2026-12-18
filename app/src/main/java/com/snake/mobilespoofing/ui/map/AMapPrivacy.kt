package com.snake.mobilespoofing.ui.map

import android.content.Context
import com.amap.api.maps.MapsInitializer
import com.amap.api.services.core.ServiceSettings

/**
 * AMap 10.x refuses to initialise a `MapView` until the host app has shown its privacy policy and
 * recorded the user's consent. Both calls must happen in every process before the map is created;
 * skipping them leaves the map blank.
 *
 * Consent is stored in a small preference file rather than in memory because the requirement
 * survives process restarts.
 */
object AMapPrivacy {

    private const val PREFS_NAME = "amap_privacy"
    private const val KEY_AGREED = "agreed"

    fun isAgreed(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AGREED, false)

    fun agree(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AGREED, true)
            .apply()
        // Apply the Search SDK flags first and independently: on an ABI without the map native
        // library the MapsInitializer calls can fail with UnsatisfiedLinkError, and that must not
        // stop the (pure-Java) search consent from being recorded in the same process.
        applyToSearchSdk(context)
        runCatching {
            MapsInitializer.updatePrivacyShow(context, true, true)
            MapsInitializer.updatePrivacyAgree(context, true)
        }
    }

    /** Idempotent; call before creating a `MapView` when consent was recorded earlier. */
    fun applyToSdk(context: Context) {
        applyToSearchSdk(context)
        MapsInitializer.updatePrivacyShow(context, true, true)
        MapsInitializer.updatePrivacyAgree(context, true)
    }

    /**
     * The Search SDK (com.amap.api:search) is a separate component with its own privacy
     * requirement. On 9.x it exposes [ServiceSettings.updatePrivacyShow] / [updatePrivacyAgree];
     * skipping them makes every query fail with a compliance error. Kept in its own method so the
     * place-search screen can satisfy it even if the map card was never composed. Both calls are
     * idempotent.
     */
    fun applyToSearchSdk(context: Context) {
        runCatching {
            ServiceSettings.updatePrivacyShow(context, true, true)
            ServiceSettings.updatePrivacyAgree(context, true)
        }
    }
}
