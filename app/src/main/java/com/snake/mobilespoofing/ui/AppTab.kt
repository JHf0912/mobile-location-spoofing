package com.snake.mobilespoofing.ui

/**
 * Root destinations of the bottom-tab shell (four equal tabs).
 *
 * [AI] is declared first and is the launch destination. Secondary pages (scenario library,
 * history, the old AI 场景生成 form, account sub-pages, social chat sub-pages, admin) remain
 * [AppScreen] values and are shown full-screen above this shell.
 */
enum class AppTab {
    AI,
    LOCATION,
    CHAT,
    ME,
}
