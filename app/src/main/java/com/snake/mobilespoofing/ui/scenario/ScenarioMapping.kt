package com.snake.mobilespoofing.ui.scenario

import com.snake.mobilespoofing.core.geo.EndBehavior
import com.snake.mobilespoofing.core.geo.TravelSpeeds
import com.snake.mobilespoofing.core.model.GeoPoint
import com.snake.mobilespoofing.ui.EditorSnapshot
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.SimulationMode

/** Longest allowed scenario name, counted after trimming. Mirrors the editor's own rule. */
const val SCENARIO_NAME_MAX_LENGTH = 40

/** Values stored on `ScenarioEntity.source`. */
const val SCENARIO_SOURCE_MANUAL = "MANUAL"
const val SCENARIO_SOURCE_AI = "AI"
const val SCENARIO_SOURCE_IMPORT = "IMPORT"

/** The editor fields a scenario row supplies. */
internal data class ScenarioEditorValues(
    val mode: SimulationMode,
    val selectedPoint: GeoPoint?,
    val routeWaypoints: List<GeoPoint>,
    val travelSpeed: TravelSpeeds,
    val endBehavior: EndBehavior,
    /** Playback multiplier carried by the row; 1.0 for rows saved before the feature existed. */
    val speedMultiplier: Double = 1.0,
    /** Per-waypoint dwell carried by the row, trimmed to the waypoint count. */
    val dwellSeconds: List<Double> = emptyList(),
)

/**
 * Maps a stored scenario (its `mode` string and decoded WGS84 points) to the editor fields.
 *
 * Returns null when the row cannot be applied at all: an unknown mode, or a static scenario with
 * no point. A route with fewer than [MainUiState.MIN_ROUTE_WAYPOINTS] points is still loaded — the
 * existing `canStart` rule keeps Start disabled, which is the same state a user gets after undoing
 * a waypoint themselves. Unknown speed/end-behavior names fall back to the editor defaults.
 */
internal fun scenarioEditorValues(
    modeName: String,
    points: List<GeoPoint>,
    speedName: String?,
    endBehaviorName: String?,
    speedMultiplier: Double = 1.0,
    dwellSeconds: List<Double> = emptyList(),
): ScenarioEditorValues? {
    val speed = travelSpeedOrDefault(speedName)
    val endBehavior = endBehaviorOrDefault(endBehaviorName)
    // Guard against a corrupt/legacy row: the movement source only accepts (0, 5].
    val multiplier = speedMultiplier.takeIf { it.isFinite() && it > 0.0 && it <= 5.0 } ?: 1.0
    return when (modeName) {
        SimulationMode.STATIC.name -> points.firstOrNull()?.let { point ->
            ScenarioEditorValues(
                mode = SimulationMode.STATIC,
                selectedPoint = point,
                routeWaypoints = emptyList(),
                travelSpeed = speed,
                endBehavior = endBehavior,
                speedMultiplier = multiplier,
                dwellSeconds = emptyList(),
            )
        }

        SimulationMode.ROUTE.name -> if (points.isEmpty()) {
            null
        } else {
            val cappedPoints = points.take(EditorSnapshot.MAX_ROUTE_WAYPOINTS)
            ScenarioEditorValues(
                mode = SimulationMode.ROUTE,
                selectedPoint = null,
                routeWaypoints = cappedPoints,
                travelSpeed = speed,
                endBehavior = endBehavior,
                speedMultiplier = multiplier,
                dwellSeconds = dwellSeconds.take(cappedPoints.size),
            )
        }

        else -> null
    }
}

internal fun travelSpeedOrDefault(name: String?): TravelSpeeds =
    TravelSpeeds.entries.firstOrNull { it.name == name } ?: TravelSpeeds.WALKING

internal fun endBehaviorOrDefault(name: String?): EndBehavior =
    EndBehavior.entries.firstOrNull { it.name == name } ?: EndBehavior.STOP

/** The WGS84 points the current editor state would save as a scenario, or null if not runnable. */
internal fun MainUiState.currentScenarioPoints(): List<GeoPoint>? = when (mode) {
    SimulationMode.STATIC -> selectedPoint?.let { listOf(it) }
    SimulationMode.ROUTE -> routeWaypoints.takeIf { it.size >= MainUiState.MIN_ROUTE_WAYPOINTS }
}

internal enum class ScenarioNameError { REQUIRED, TOO_LONG }

internal fun scenarioNameError(raw: String): ScenarioNameError? {
    val name = raw.trim()
    return when {
        name.isEmpty() -> ScenarioNameError.REQUIRED
        name.length > SCENARIO_NAME_MAX_LENGTH -> ScenarioNameError.TOO_LONG
        else -> null
    }
}

/** Why an AI draft cannot be stored as a scenario. */
internal enum class ScenarioDraftError { NAME_REQUIRED, NAME_TOO_LONG, INVALID_MODE, NO_POINTS, ROUTE_TOO_SHORT }

/**
 * The same rules the scenario editor applies to a name, plus the runnable-point checks a draft
 * from the AI assistant needs before it is persisted.
 */
internal fun scenarioDraftError(name: String, modeName: String, pointCount: Int): ScenarioDraftError? {
    val trimmed = name.trim()
    return when {
        trimmed.isEmpty() -> ScenarioDraftError.NAME_REQUIRED
        trimmed.length > SCENARIO_NAME_MAX_LENGTH -> ScenarioDraftError.NAME_TOO_LONG
        modeName == SimulationMode.STATIC.name ->
            if (pointCount < 1) ScenarioDraftError.NO_POINTS else null
        modeName == SimulationMode.ROUTE.name ->
            if (pointCount < MainUiState.MIN_ROUTE_WAYPOINTS) ScenarioDraftError.ROUTE_TOO_SHORT else null
        else -> ScenarioDraftError.INVALID_MODE
    }
}
