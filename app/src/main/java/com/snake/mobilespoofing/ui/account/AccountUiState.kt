package com.snake.mobilespoofing.ui.account

import com.snake.mobilespoofing.account.AuthUser

/**
 * State of the "我的" account tab, held inside [com.snake.mobilespoofing.ui.MainUiState].
 *
 * [checking] is the one-time session restore on app start; [loading] is any user-triggered
 * network action (login / register / profile save / change password).
 * [serverConnected] is the result of the last `GET /api/health` ([serverError] explains a
 * failure). [registerSuccessUsername] is a one-shot signal for the register screen to go back to
 * the login screen with the username prefilled; [notice] is a one-shot success message.
 */
data class AccountUiState(
    val user: AuthUser? = null,
    val checking: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val serverConnected: Boolean? = null,
    val serverError: String? = null,
    val serverChecking: Boolean = false,
    val registerSuccessUsername: String? = null,
    val notice: String? = null,
) {
    val isLoggedIn: Boolean get() = user != null
}
