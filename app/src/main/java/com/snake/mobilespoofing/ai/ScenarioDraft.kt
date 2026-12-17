package com.snake.mobilespoofing.ai

import com.snake.mobilespoofing.core.model.GeoPoint

/**
 * A scenario as proposed by the AI assistant, before it is applied to the editor or saved.
 *
 * [waypoints] are WGS84. The datum is set explicitly on every point the parsers build rather than
 * relying on [GeoPoint]'s GCJ02 default. [mode], [speedName] and [endBehaviorName] carry the
 * *names* of the corresponding enums so this type stays a plain string carrier across the AI
 * boundary; [ScenarioValidator] checks them against the real enum names. A null speed or end
 * behavior is only valid for STATIC scenarios.
 */
data class ScenarioDraft(
    val name: String,
    val mode: String,
    val waypoints: List<GeoPoint>,
    val speedName: String? = null,
    val endBehaviorName: String? = null,
    val note: String = "",
    val source: String = "AI",
)

/**
 * The two `SimulationMode` names a draft may carry.
 *
 * Kept as strings in this package so the AI layer does not have to import the UI enum; the names
 * are the enum's `name` values (`SimulationMode.STATIC.name == "STATIC"`).
 */
object ScenarioModes {
    const val STATIC = "STATIC"
    const val ROUTE = "ROUTE"
}
