package com.snake.mobilespoofing.ui.chat

import com.snake.mobilespoofing.ai.action.AiActionCatalog
import com.snake.mobilespoofing.ai.action.AppAiAction

/** The user's answer to a pending confirmation question. */
enum class AiActionConfirmationDecision { CONFIRM, CANCEL }

/**
 * Recognises the reply to a 「确认执行吗？」 question.
 *
 * Deliberately tiny and deterministic (pure, unit-tested): only an exact confirm / cancel word
 * counts. Anything else returns null and is treated as an ordinary new chat message.
 */
object AiActionConfirmation {

    private val CONFIRM = setOf(
        "确认", "确定", "确认执行", "确定执行", "执行", "继续", "是的", "是", "好", "好的", "行", "可以",
        "ok", "yes", "y",
    )

    private val CANCEL = setOf(
        "取消", "不", "不用", "算了", "否", "不要", "不执行", "不确认", "cancel", "no", "n",
    )

    fun classify(raw: String): AiActionConfirmationDecision? {
        val text = raw.trim().lowercase().trim('。', '！', '!', '.', '~', ' ', '？', '?')
        if (text.isEmpty()) return null
        if (text in CONFIRM || text == "确认执行") return AiActionConfirmationDecision.CONFIRM
        if (text in CANCEL || text.contains("取消")) return AiActionConfirmationDecision.CANCEL
        return null
    }

    /** 「确认执行吗？」 plus one line per confirmation-required action. */
    fun prompt(actions: List<AppAiAction>): String {
        val lines = actions.mapNotNull { AiActionCatalog.confirmationPrompt(it) }
        return if (lines.isEmpty()) "确认执行吗？" else "确认执行吗？\n" + lines.joinToString("\n")
    }
}
