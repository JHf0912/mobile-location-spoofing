package com.snake.mobilespoofing.ui

import com.snake.mobilespoofing.update.AppVersionInfo
import com.snake.mobilespoofing.update.UpdateDecision

/**
 * State of the 「版本更新提醒」 flow.
 *
 * [info] is the newest version the server advertised, [decision] what the evaluator made of it,
 * [dialogVisible] whether the update dialog should be on screen, [checking] while a request is
 * in flight, and [message] a one-shot result line for the manual 检查更新 entry.
 */
data class UpdateUiState(
    val info: AppVersionInfo? = null,
    val decision: UpdateDecision = UpdateDecision.NONE,
    val dialogVisible: Boolean = false,
    val checking: Boolean = false,
    val message: String? = null,
)
