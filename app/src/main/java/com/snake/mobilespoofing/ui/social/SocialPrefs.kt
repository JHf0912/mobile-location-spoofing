package com.snake.mobilespoofing.ui.social

import android.content.Context
import androidx.core.content.edit

/**
 * Tiny local store for the chat list's pinned / muted conversation ids.
 *
 * These are purely a client preference (the server has no notion of them), so they live in
 * [android.content.SharedPreferences] rather than Room or the live API. Both sets are persisted as
 * a comma-separated list of conversation ids; a missing, blank or malformed entry is ignored.
 */
class SocialPrefs(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadPinned(): Set<Long> = parseIdSet(prefs.getString(KEY_PINNED, null))

    fun loadMuted(): Set<Long> = parseIdSet(prefs.getString(KEY_MUTED, null))

    fun savePinned(ids: Set<Long>) {
        prefs.edit { putString(KEY_PINNED, encodeIdSet(ids)) }
    }

    fun saveMuted(ids: Set<Long>) {
        prefs.edit { putString(KEY_MUTED, encodeIdSet(ids)) }
    }

    private companion object {
        const val PREFS_NAME = "social_prefs"
        const val KEY_PINNED = "pinned_conversation_ids"
        const val KEY_MUTED = "muted_conversation_ids"
    }
}

/** Parses a stored id list; blank / null / non-numeric entries drop out. Pure for unit tests. */
internal fun parseIdSet(raw: String?): Set<Long> =
    raw
        ?.split(',')
        ?.mapNotNull { it.trim().toLongOrNull() }
        ?.toSet()
        .orEmpty()

/** Encodes an id set for storage. Pure for unit tests. */
internal fun encodeIdSet(ids: Set<Long>): String = ids.joinToString(",")
