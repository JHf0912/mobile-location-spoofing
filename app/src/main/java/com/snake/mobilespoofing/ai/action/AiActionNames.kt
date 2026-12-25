package com.snake.mobilespoofing.ai.action

/**
 * The wire names of every [AppAiAction]. These are the exact `name` values an LLM must put in
 * `actions[i].name`; they never change and are never localised.
 */
object AiActionNames {
    const val OPEN_TAB = "open_tab"
    const val OPEN_SCREEN = "open_screen"
    const val SET_POINT = "set_point"
    const val SET_ROUTE = "set_route"
    const val ADD_WAYPOINT = "add_waypoint"
    const val UNDO_WAYPOINT = "undo_waypoint"
    const val CLEAR_ROUTE = "clear_route"
    const val SET_MODE = "set_mode"
    const val SET_SPEED = "set_speed"
    const val SET_END_BEHAVIOR = "set_end_behavior"
    const val USE_CURRENT_LOCATION = "use_current_location"
    const val START_MOCK = "start_mock"
    const val STOP_MOCK = "stop_mock"
    const val GET_STATUS = "get_status"
    const val ADD_FAVORITE = "add_favorite"
    const val LIST_FAVORITES = "list_favorites"
    const val DELETE_FAVORITE = "delete_favorite"
    const val SAVE_SCENARIO = "save_scenario"
    const val LIST_SCENARIOS = "list_scenarios"
    const val LOAD_SCENARIO = "load_scenario"
    const val DELETE_SCENARIO = "delete_scenario"
    const val SHOW_HISTORY = "show_history"
    const val CLEAR_HISTORY = "clear_history"
    const val DIAGNOSE = "diagnose"
    const val OPEN_CHAT = "open_chat"
    const val SEND_CHAT_MESSAGE = "send_chat_message"
    const val ADD_FRIEND = "add_friend"
    const val OPEN_GROUP_CHAT = "open_group_chat"
    const val SEND_GROUP_MESSAGE = "send_group_message"
    const val OPEN_ADMIN = "open_admin"
    const val LOGOUT = "logout"
    const val GENERATE_SCENARIO = "generate_scenario"

    /** Every legal action name, in the same order as [AiActionCatalog.promptCatalog]. */
    val ALL: List<String> = listOf(
        OPEN_TAB,
        OPEN_SCREEN,
        SET_POINT,
        SET_ROUTE,
        ADD_WAYPOINT,
        UNDO_WAYPOINT,
        CLEAR_ROUTE,
        SET_MODE,
        SET_SPEED,
        SET_END_BEHAVIOR,
        USE_CURRENT_LOCATION,
        START_MOCK,
        STOP_MOCK,
        GET_STATUS,
        ADD_FAVORITE,
        LIST_FAVORITES,
        DELETE_FAVORITE,
        SAVE_SCENARIO,
        LIST_SCENARIOS,
        LOAD_SCENARIO,
        DELETE_SCENARIO,
        SHOW_HISTORY,
        CLEAR_HISTORY,
        DIAGNOSE,
        OPEN_CHAT,
        SEND_CHAT_MESSAGE,
        ADD_FRIEND,
        OPEN_GROUP_CHAT,
        SEND_GROUP_MESSAGE,
        OPEN_ADMIN,
        LOGOUT,
        GENERATE_SCENARIO,
    )

    /**
     * The destructive actions that must pass a user confirmation before the UI executes them.
     * Kept here (not derived from a description flag) so [AiActionCatalog.isConfirmationRequired]
     * and the prompt catalog cannot drift apart.
     */
    val CONFIRMATION_REQUIRED: Set<String> = setOf(
        CLEAR_HISTORY,
        DELETE_SCENARIO,
        DELETE_FAVORITE,
        LOGOUT,
        STOP_MOCK,
        CLEAR_ROUTE,
    )
}
