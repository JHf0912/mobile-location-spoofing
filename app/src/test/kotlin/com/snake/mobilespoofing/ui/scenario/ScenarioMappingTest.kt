package com.snake.mobilespoofing.ui.scenario

import com.snake.mobilespoofing.core.geo.EndBehavior
import com.snake.mobilespoofing.core.geo.TravelSpeeds
import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.SimulationMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScenarioMappingTest {

    private val beijing = GeoPoint(39.9042, 116.4074, CoordType.WGS84)
    private val shanghai = GeoPoint(31.2304, 121.4737, CoordType.WGS84)

    @Test
    fun `static scenario loads its first point and clears the route`() {
        val values = scenarioEditorValues("STATIC", listOf(beijing, shanghai), "WALKING", "STOP")

        assertEquals(SimulationMode.STATIC, values?.mode)
        assertEquals(beijing, values?.selectedPoint)
        assertEquals(emptyList<GeoPoint>(), values?.routeWaypoints)
    }

    @Test
    fun `route scenario loads all waypoints and clears the selected point`() {
        val values = scenarioEditorValues("ROUTE", listOf(beijing, shanghai), "CYCLING", "LOOP")

        assertEquals(SimulationMode.ROUTE, values?.mode)
        assertNull(values?.selectedPoint)
        assertEquals(listOf(beijing, shanghai), values?.routeWaypoints)
        assertEquals(TravelSpeeds.CYCLING, values?.travelSpeed)
        assertEquals(EndBehavior.LOOP, values?.endBehavior)
    }

    @Test
    fun `unknown mode is rejected`() {
        assertNull(scenarioEditorValues("TELEPORT", listOf(beijing), "WALKING", "STOP"))
    }

    @Test
    fun `static without a point is rejected`() {
        assertNull(scenarioEditorValues("STATIC", emptyList(), null, null))
    }

    @Test
    fun `route without points is rejected`() {
        assertNull(scenarioEditorValues("ROUTE", emptyList(), null, null))
    }

    @Test
    fun `a route below the minimum is loaded so canStart stays false via the normal rule`() {
        val values = scenarioEditorValues("ROUTE", listOf(beijing), null, null)

        assertEquals(listOf(beijing), values?.routeWaypoints)
        assertTrue(MainUiState(mode = SimulationMode.ROUTE, routeWaypoints = values!!.routeWaypoints).canStart.not())
    }

    @Test
    fun `unknown speed and end behavior names fall back to the editor defaults`() {
        val values = scenarioEditorValues("STATIC", listOf(beijing), "FLYING", "EXPLODE")

        assertEquals(TravelSpeeds.WALKING, values?.travelSpeed)
        assertEquals(EndBehavior.STOP, values?.endBehavior)
    }

    @Test
    fun `null speed and end behavior names fall back to the editor defaults`() {
        val values = scenarioEditorValues("STATIC", listOf(beijing), null, null)

        assertEquals(TravelSpeeds.WALKING, values?.travelSpeed)
        assertEquals(EndBehavior.STOP, values?.endBehavior)
    }

    @Test
    fun `scenario name must not be blank after trimming`() {
        assertEquals(ScenarioNameError.REQUIRED, scenarioNameError("   "))
        assertNull(scenarioNameError("  home  "))
    }

    @Test
    fun `scenario name is capped at forty characters after trimming`() {
        assertNull(scenarioNameError("a".repeat(SCENARIO_NAME_MAX_LENGTH)))
        assertEquals(
            ScenarioNameError.TOO_LONG,
            scenarioNameError(" " + "a".repeat(SCENARIO_NAME_MAX_LENGTH + 1) + " "),
        )
    }

    @Test
    fun `draft validation mirrors the editor rules`() {
        assertEquals(ScenarioDraftError.NAME_REQUIRED, scenarioDraftError(" ", "STATIC", 1))
        assertEquals(ScenarioDraftError.NO_POINTS, scenarioDraftError("home", "STATIC", 0))
        assertEquals(ScenarioDraftError.ROUTE_TOO_SHORT, scenarioDraftError("loop", "ROUTE", 1))
        assertEquals(ScenarioDraftError.INVALID_MODE, scenarioDraftError("x", "WARP", 2))
        assertNull(scenarioDraftError("route", "ROUTE", 2))
    }

    @Test
    fun `current editor points follow the same shape as canStart`() {
        assertNull(MainUiState().currentScenarioPoints())
        assertEquals(listOf(beijing), MainUiState(selectedPoint = beijing).currentScenarioPoints())
        assertNull(
            MainUiState(mode = SimulationMode.ROUTE, routeWaypoints = listOf(beijing))
                .currentScenarioPoints(),
        )
        assertEquals(
            listOf(beijing, shanghai),
            MainUiState(mode = SimulationMode.ROUTE, routeWaypoints = listOf(beijing, shanghai))
                .currentScenarioPoints(),
        )
    }

    @Test
    fun `a route row carries its multiplier and stops, trimmed to the waypoint count`() {
        val values = scenarioEditorValues(
            modeName = "ROUTE",
            points = listOf(beijing, shanghai),
            speedName = "CYCLING",
            endBehaviorName = "STOP",
            speedMultiplier = 3.0,
            dwellSeconds = listOf(5.0, 10.0, 15.0),
        )

        assertEquals(3.0, values?.speedMultiplier ?: 0.0, 0.0)
        assertEquals(listOf(5.0, 10.0), values?.dwellSeconds)
    }

    @Test
    fun `an out-of-range multiplier falls back to one and a static row drops stops`() {
        val values = scenarioEditorValues(
            modeName = "STATIC",
            points = listOf(beijing),
            speedName = null,
            endBehaviorName = null,
            speedMultiplier = 99.0,
            dwellSeconds = listOf(5.0),
        )

        assertEquals(1.0, values?.speedMultiplier ?: 0.0, 0.0)
        assertEquals(emptyList<Double>(), values?.dwellSeconds)
    }
}
