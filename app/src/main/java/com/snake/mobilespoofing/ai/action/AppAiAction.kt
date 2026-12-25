package com.snake.mobilespoofing.ai.action

import com.snake.mobilespoofing.core.model.GeoPoint

/**
 * One concrete operation the AI assistant may perform inside this app.
 *
 * This is the pure planning boundary: [AiActionParser] turns an LLM reply (or local keyword input)
 * into these values, and the UI layer executes them against `MainViewModel`. Nothing in this
 * package touches Android, a ViewModel or a repository, so it is plain-JVM unit-testable.
 *
 * Enum-like fields (tab, screen, mode, speed, endBehavior) carry the exact uppercase names the
 * rest of the app uses; [AiActionCatalog] lists the legal values and [AiActionValidator] checks
 * them. Coordinates are WGS84 — the parser stamps [com.snake.mobilespoofing.core.model.CoordType.WGS84]
 * on every [GeoPoint] it builds so no caller has to guess the datum.
 */
sealed interface AppAiAction {

    /** Switch the root bottom tab. [tab] is one of AI, LOCATION, CHAT, ME. */
    data class OpenTab(val tab: String) : AppAiAction

    /** Open a secondary full-screen page: SCENARIOS, HISTORY, LOGIN, ADMIN, SETTINGS, SCENE_GEN. */
    data class OpenScreen(val screen: String) : AppAiAction

    /** Set the single simulated location (the STATIC-mode point). */
    data class SetPoint(val latitude: Double, val longitude: Double) : AppAiAction

    /**
     * Replace the whole route. [speed] / [endBehavior] are optional; null means "leave the
     * current choice alone". [points] must hold 2..50 WGS84 points.
     */
    data class SetRoute(
        val points: List<GeoPoint>,
        val speed: String? = null,
        val endBehavior: String? = null,
    ) : AppAiAction

    /** Append one waypoint to the current route. */
    data class AddWaypoint(val latitude: Double, val longitude: Double) : AppAiAction

    /** Remove the last waypoint of the current route. */
    data object UndoWaypoint : AppAiAction

    /** Clear every waypoint of the current route. */
    data object ClearRoute : AppAiAction

    /** "STATIC" (single point) or "ROUTE". */
    data class SetMode(val mode: String) : AppAiAction

    /** "WALKING", "RUNNING", "CYCLING" or "DRIVING". */
    data class SetSpeed(val speed: String) : AppAiAction

    /** "STOP", "LOOP" or "PING_PONG". */
    data class SetEndBehavior(val endBehavior: String) : AppAiAction

    /** Use the device's real current location as the simulated point. */
    data object UseCurrentLocation : AppAiAction

    data object StartMock : AppAiAction

    data object StopMock : AppAiAction

    data object GetStatus : AppAiAction

    data class AddFavorite(val name: String) : AppAiAction

    data object ListFavorites : AppAiAction

    data class DeleteFavorite(val name: String) : AppAiAction

    data class SaveScenario(val name: String) : AppAiAction

    data object ListScenarios : AppAiAction

    data class LoadScenario(val name: String) : AppAiAction

    data class DeleteScenario(val name: String) : AppAiAction

    data object ShowHistory : AppAiAction

    data object ClearHistory : AppAiAction

    data object Diagnose : AppAiAction

    /** Open a chat. [nickname] is the other person's nickname; null opens the chat list. */
    data class OpenChat(val nickname: String? = null) : AppAiAction

    data class SendChatMessage(val nickname: String, val text: String) : AppAiAction

    /** Send a friend request. [query] is a nickname, public user code or numeric user id. */
    data class AddFriend(val query: String) : AppAiAction

    /** Open a group chat by its group name. */
    data class OpenGroupChat(val group: String) : AppAiAction

    /** Send a text message to a group chat, addressed by its group name. */
    data class SendGroupMessage(val group: String, val text: String) : AppAiAction

    data object OpenAdmin : AppAiAction

    data object Logout : AppAiAction

    /** Ask the scenario generator to turn [text] into a scenario draft. */
    data class GenerateScenario(val text: String) : AppAiAction
}
