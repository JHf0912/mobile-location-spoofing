package com.snake.mobilespoofing.ui.social

/**
 * Outcome of one AI assistant social action (add friend / open chat / send message).
 *
 * The assistant shows [message] verbatim in its reply bubble: [ok] only says whether the action
 * really happened. Messages are written for the user (e.g. “还不是好友，请先发送好友申请”),
 * never for logs.
 */
data class SocialOperationResult(val ok: Boolean, val message: String)
