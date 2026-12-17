package com.snake.mobilespoofing.ui

/**
 * Full-screen secondary destinations, shown above the bottom-tab shell.
 *
 * The app deliberately has no Navigation Compose dependency: [AppScreen] is held in
 * `rememberSaveable` state by the root composable and `BackHandler` returns to [HOME], i.e. the
 * previously active tab. The root tabs themselves are [AppTab] (AI / LOCATION / ME).
 */
enum class AppScreen {
    HOME,
    SCENARIOS,
    HISTORY,
    AI,
    LOGIN,
    REGISTER,
    PROFILE_EDIT,
    CHANGE_PASSWORD,
}
