package com.snake.mobilespoofing.ai

import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ScenarioValidatorTest {

    private fun point(latitude: Double, longitude: Double) =
        GeoPoint(latitude, longitude, CoordType.WGS84)

    private fun staticDraft(
        waypoints: List<GeoPoint> = listOf(point(32.4698, 119.9402)),
        speedName: String? = null,
        endBehaviorName: String? = null,
        name: String = "单点",
    ) = ScenarioDraft(
        name = name,
        mode = ScenarioModes.STATIC,
        waypoints = waypoints,
        speedName = speedName,
        endBehaviorName = endBehaviorName,
    )

    private fun routeDraft(
        waypoints: List<GeoPoint> = listOf(point(32.4698, 119.9402), point(32.4700, 119.9410)),
        speedName: String? = "WALKING",
        endBehaviorName: String? = "STOP",
    ) = ScenarioDraft(
        name = "路线",
        mode = ScenarioModes.ROUTE,
        waypoints = waypoints,
        speedName = speedName,
        endBehaviorName = endBehaviorName,
    )

    @Test
    fun `valid static and route drafts pass`() {
        assertTrue(ScenarioValidator.validate(staticDraft()).isEmpty())
        assertTrue(ScenarioValidator.validate(routeDraft()).isEmpty())
    }

    @Test
    fun `rejects non finite coordinates`() {
        val nan = ScenarioValidator.validate(staticDraft(waypoints = listOf(point(Double.NaN, 1.0))))
        assertTrue(nan.any { it.contains("有限") })

        val inf = ScenarioValidator.validate(staticDraft(waypoints = listOf(point(1.0, Double.POSITIVE_INFINITY))))
        assertTrue(inf.any { it.contains("有限") })
    }

    @Test
    fun `rejects latitude outside -90 to 90`() {
        assertTrue(ScenarioValidator.validate(staticDraft(waypoints = listOf(point(90.1, 1.0)))).isNotEmpty())
        assertTrue(ScenarioValidator.validate(staticDraft(waypoints = listOf(point(-90.1, 1.0)))).isNotEmpty())
        assertTrue(ScenarioValidator.validate(staticDraft(waypoints = listOf(point(90.0, 1.0)))).isEmpty())
    }

    @Test
    fun `rejects longitude outside -180 to 180`() {
        assertTrue(ScenarioValidator.validate(staticDraft(waypoints = listOf(point(1.0, 180.1)))).isNotEmpty())
        assertTrue(ScenarioValidator.validate(staticDraft(waypoints = listOf(point(1.0, -180.1)))).isNotEmpty())
        assertTrue(ScenarioValidator.validate(staticDraft(waypoints = listOf(point(1.0, 180.0)))).isEmpty())
    }

    @Test
    fun `rejects an unknown mode`() {
        val draft = staticDraft().copy(mode = "LOOP")
        val errors = ScenarioValidator.validate(draft)
        assertTrue(errors.any { it.contains("mode") })
        assertFalse(ScenarioValidator.isValid(draft))
    }

    @Test
    fun `route needs at least two waypoints`() {
        val errors = ScenarioValidator.validate(routeDraft(waypoints = listOf(point(32.4698, 119.9402))))
        assertTrue(errors.any { it.contains("2 个") })
    }

    @Test
    fun `rejects an unknown speed name`() {
        val errors = ScenarioValidator.validate(routeDraft(speedName = "TELEPORT"))
        assertTrue(errors.any { it.contains("speedName") })
    }

    @Test
    fun `rejects an unknown end behavior name`() {
        val errors = ScenarioValidator.validate(routeDraft(endBehaviorName = "EXPLODE"))
        assertTrue(errors.any { it.contains("endBehaviorName") })
    }

    @Test
    fun `route requires non null speed and end behavior`() {
        val errors = ScenarioValidator.validate(routeDraft(speedName = null, endBehaviorName = null))
        assertTrue(errors.any { it.contains("speedName") })
        assertTrue(errors.any { it.contains("endBehaviorName") })
    }

    @Test
    fun `static allows null speed and end behavior but still rejects bogus names`() {
        assertTrue(ScenarioValidator.validate(staticDraft(speedName = null, endBehaviorName = null)).isEmpty())
        assertTrue(ScenarioValidator.validate(staticDraft(speedName = "NOPE")).isNotEmpty())
    }

    @Test
    fun `rejects more than 50 waypoints`() {
        val many = List(ScenarioValidator.MAX_WAYPOINTS + 1) { point(32.4698, 119.9402) }
        val errors = ScenarioValidator.validate(routeDraft(waypoints = many))
        assertTrue(errors.any { it.contains("50") })
    }

    @Test
    fun `accepts exactly 50 waypoints`() {
        val many = List(ScenarioValidator.MAX_WAYPOINTS) { point(32.4698, 119.9402) }
        assertTrue(ScenarioValidator.validate(routeDraft(waypoints = many)).isEmpty())
    }

    @Test
    fun `rejects an empty waypoint list and a blank name`() {
        val errors = ScenarioValidator.validate(staticDraft(waypoints = emptyList(), name = " "))
        assertTrue(errors.any { it.contains("坐标点") })
        assertTrue(errors.any { it.contains("名称") })
    }

    @Test
    fun `rejects a name longer than the editor limit`() {
        val tooLong = "a".repeat(ScenarioValidator.MAX_NAME_LENGTH + 1)
        val errors = ScenarioValidator.validate(staticDraft(name = tooLong))
        assertTrue(errors.any { it.contains("名称") && it.contains("40") })
        assertTrue(ScenarioValidator.validate(staticDraft(name = "a".repeat(ScenarioValidator.MAX_NAME_LENGTH))).isEmpty())
    }

    @Test
    fun `reports several errors at once`() {
        val errors = ScenarioValidator.validate(
            ScenarioDraft(name = "", mode = "ROUTE", waypoints = listOf(point(100.0, 200.0))),
        )
        assertTrue(errors.size >= 3)
    }

    @Test
    fun `requireValid returns the draft or throws with all messages`() {
        val valid = staticDraft()
        assertEquals(valid, ScenarioValidator.requireValid(valid))

        val error = assertThrows(ScenarioValidationException::class.java) {
            ScenarioValidator.requireValid(routeDraft(speedName = null))
        }
        assertTrue(error.errors.isNotEmpty())
    }
}
