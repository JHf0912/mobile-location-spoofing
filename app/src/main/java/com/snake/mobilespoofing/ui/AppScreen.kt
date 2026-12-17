package com.snake.mobilespoofing.ui

/**
 * Top-level destinations of the single-activity app.
 *
 * The app deliberately has no Navigation Compose dependency: there are only four destinations and
 * no arguments in a route. [AppScreen] is held in `rememberSaveable` state by the root composable
 * and `BackHandler` returns to [HOME]; the scenario list/editor pair is a nested two-step handled
 * inside the scenario flow.
 */
enum class AppScreen {
    HOME,
    SCENARIOS,
    HISTORY,
    AI,
}
