package com.snake.mobilespoofing.ui.admin

import com.snake.mobilespoofing.admin.AdminStatsDto

/**
 * State of the 管理入口 (admin) flow, held in [com.snake.mobilespoofing.ui.MainUiState].
 *
 * [key] is the admin key the operator typed. It lives in memory only — never persisted to
 * SavedStateHandle, a file, or a log. [authenticated] becomes true after the first successful
 * `GET /admin/api/stats`; [stats] is the newest snapshot ([loading] while a refresh is in
 * flight, [error] when the last refresh failed).
 */
data class AdminUiState(
    val key: String = "",
    val authenticating: Boolean = false,
    val authError: String? = null,
    val authenticated: Boolean = false,
    val stats: AdminStatsDto? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val busyUserId: Long? = null,
    val actionError: String? = null,
)
