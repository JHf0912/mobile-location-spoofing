package com.snake.mobilespoofing.ui.account

import com.snake.mobilespoofing.account.AuthUser

/**
 * State of the "我的" account tab, held inside [com.snake.mobilespoofing.ui.MainUiState].
 *
 * [checking] is the one-time session restore on app start; [loading] is any user-triggered
 * network action (login / register). [serverConnected] is the result of the last `GET /health`
 * ([serverError] explains a failure).
 */
data class AccountUiState(
    val user: AuthUser? = null,
    val checking: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val serverConnected: Boolean? = null,
    val serverError: String? = null,
    val serverChecking: Boolean = false,
) {
    val isLoggedIn: Boolean get() = user != null
}
