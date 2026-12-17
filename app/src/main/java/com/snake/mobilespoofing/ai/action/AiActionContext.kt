package com.snake.mobilespoofing.ai.action

/**
 * Optional helper for embedding a plain-text snapshot of the current app state in the system
 * prompt. Pure string work only: the UI builds its own summary (current tab, mode, point count,
 * whether a session is running, …) and passes it in.
 */
object AiActionContext {

    /** Returns a labelled block for a non-blank summary, or null when there is nothing to add. */
    fun describe(stateSummary: String): String? {
        val trimmed = stateSummary.trim()
        if (trimmed.isEmpty()) return null
        return "当前 App 状态（只读，供规划参考）：\n$trimmed"
    }

    /** The action catalog with an optional state block appended. */
    fun systemPrompt(stateSummary: String? = null): String = buildString {
        append(AiActionCatalog.promptCatalog())
        val block = stateSummary?.let { describe(it) }
        if (block != null) append("\n\n").append(block)
    }
}
