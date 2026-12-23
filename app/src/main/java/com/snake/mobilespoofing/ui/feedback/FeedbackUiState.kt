package com.snake.mobilespoofing.ui.feedback

/** State for the 用户体验反馈 form. The text lives in memory only. */
data class FeedbackUiState(
    val text: String = "",
    val submitting: Boolean = false,
    val message: String? = null,
    val error: String? = null,
)
