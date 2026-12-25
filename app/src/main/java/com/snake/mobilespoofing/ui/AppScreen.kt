package com.snake.mobilespoofing.ui

/**
 * Full-screen secondary destinations, shown above the bottom-tab shell.
 *
 * The app deliberately has no Navigation Compose dependency: [AppScreen] is held in the
 * view-model state and `BackHandler` returns to [HOME], i.e. the previously active tab. The
 * root tabs themselves are [AppTab] (AI / LOCATION / CHAT / ME).
 */
enum class AppScreen {
    HOME,
    SCENARIOS,
    HISTORY,
    AI,
    AI_MEMORY,
    LOGIN,
    REGISTER,
    CHAT_ROOM,
    FRIENDS,
    ADD_FRIEND,
    NEW_CHAT,
    NEW_GROUP,
    EDIT_PROFILE,
    FEEDBACK,
    ADMIN,
}
