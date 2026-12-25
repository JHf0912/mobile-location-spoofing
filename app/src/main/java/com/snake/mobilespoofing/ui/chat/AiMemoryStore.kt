package com.snake.mobilespoofing.ui.chat

import android.content.Context
import com.snake.mobilespoofing.ai.AiMemoryPolicy
import org.json.JSONArray

/**
 * Tiny SharedPreferences-backed store for [com.snake.mobilespoofing.ai.AiMemoryPolicy].
 *
 * It is intentionally local-only (no server sync): the assistant's profile is a convenience, and
 * this app has no account-level cloud data store. The JSON codec is separate so it can be unit
 * tested without Android.
 */
class AiMemoryStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<String> = AiMemoryCodec.decode(prefs.getString(KEY_MEMORIES, null))

    fun save(items: List<String>) {
        prefs.edit().putString(KEY_MEMORIES, AiMemoryCodec.encode(items)).apply()
    }

    companion object {
        private const val PREFS_NAME = "ai_memory"
        private const val KEY_MEMORIES = "memories"
    }
}

/** JSON list <-> normalized memory list, pure so JVM unit tests can cover malformed input. */
object AiMemoryCodec {
    fun decode(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val values = ArrayList<String>(array.length())
        for (index in 0 until array.length()) {
            val value = array.opt(index) as? String ?: continue
            values += value
        }
        return AiMemoryPolicy.normalize(values).take(AiMemoryPolicy.MAX_ENTRIES)
    }

    fun encode(items: List<String>): String {
        val array = JSONArray()
        items.forEach { array.put(it) }
        return array.toString()
    }
}
