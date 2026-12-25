package com.snake.mobilespoofing.ai.action

import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiActionValidatorTest {

    private fun point(latitude: Double, longitude: Double) =
        GeoPoint(latitude, longitude, CoordType.WGS84)

    @Test
    fun `valid actions pass validation`() {
        val actions = listOf(
            AppAiAction.OpenTab("LOCATION"),
            AppAiAction.OpenScreen("SETTINGS"),
            AppAiAction.SetPoint(32.4698, 119.9402),
            AppAiAction.SetRoute(listOf(point(32.4698, 119.9402), point(32.47, 119.94)), "WALKING", "STOP"),
            AppAiAction.AddWaypoint(1.0, 2.0),
            AppAiAction.SetMode("ROUTE"),
            AppAiAction.SetSpeed("RUNNING"),
            AppAiAction.SetEndBehavior("PING_PONG"),
            AppAiAction.AddFavorite("公司"),
            AppAiAction.SendChatMessage("小明", "你好"),
            AppAiAction.AddFriend("小明"),
            AppAiAction.OpenGroupChat("室友群"),
            AppAiAction.SendGroupMessage("室友群", "今晚吃什么"),
            AppAiAction.GenerateScenario("从图书馆到食堂"),
        )
        actions.forEach { assertTrue("expected valid: $it -> ${AiActionValidator.validate(it)}", AiActionValidator.isValid(it)) }
    }

    @Test
    fun `coordinate range boundaries are inclusive`() {
        assertTrue(AiActionValidator.isValid(AppAiAction.SetPoint(90.0, 180.0)))
        assertTrue(AiActionValidator.isValid(AppAiAction.SetPoint(-90.0, -180.0)))
        assertFalse(AiActionValidator.isValid(AppAiAction.SetPoint(90.0001, 0.0)))
        assertFalse(AiActionValidator.isValid(AppAiAction.SetPoint(0.0, -180.0001)))
    }

    @Test
    fun `non finite coordinates fail`() {
        assertFalse(AiActionValidator.isValid(AppAiAction.SetPoint(Double.NaN, 1.0)))
        assertFalse(AiActionValidator.isValid(AppAiAction.SetPoint(1.0, Double.POSITIVE_INFINITY)))
        assertFalse(AiActionValidator.isValid(AppAiAction.AddWaypoint(1.0, Double.NEGATIVE_INFINITY)))
    }

    @Test
    fun `route point count must be two to fifty`() {
        assertFalse(AiActionValidator.isValid(AppAiAction.SetRoute(listOf(point(1.0, 2.0)))))
        assertTrue(AiActionValidator.isValid(AppAiAction.SetRoute(List(2) { point(1.0 + it, 2.0) })))
        assertTrue(AiActionValidator.isValid(AppAiAction.SetRoute(List(50) { point(1.0 + it / 100.0, 2.0) })))
        assertFalse(AiActionValidator.isValid(AppAiAction.SetRoute(List(51) { point(1.0 + it / 100.0, 2.0) })))
    }

    @Test
    fun `route validates every point`() {
        val bad = AppAiAction.SetRoute(listOf(point(1.0, 2.0), point(91.0, 2.0)))
        assertTrue(AiActionValidator.validate(bad).any { it.contains("第 2 个坐标点") })
    }

    @Test
    fun `route optional speed and end behavior must be legal when present`() {
        val points = listOf(point(1.0, 2.0), point(1.1, 2.1))
        assertTrue(AiActionValidator.isValid(AppAiAction.SetRoute(points)))
        assertTrue(AiActionValidator.isValid(AppAiAction.SetRoute(points, "CYCLING", "LOOP")))
        assertFalse(AiActionValidator.isValid(AppAiAction.SetRoute(points, "FLYING", null)))
        assertFalse(AiActionValidator.isValid(AppAiAction.SetRoute(points, null, "EXPLODE")))
    }

    @Test
    fun `enum-like strings are checked against the catalog`() {
        assertFalse(AiActionValidator.isValid(AppAiAction.OpenTab("HOME")))
        assertFalse(AiActionValidator.isValid(AppAiAction.OpenScreen("UNKNOWN")))
        assertFalse(AiActionValidator.isValid(AppAiAction.SetMode("FAST")))
        assertFalse(AiActionValidator.isValid(AppAiAction.SetSpeed("FLYING")))
        assertFalse(AiActionValidator.isValid(AppAiAction.SetEndBehavior("EXPLODE")))
    }

    @Test
    fun `names must be non blank and bounded`() {
        assertFalse(AiActionValidator.isValid(AppAiAction.AddFavorite("  ")))
        assertFalse(AiActionValidator.isValid(AppAiAction.DeleteFavorite("")))
        assertFalse(AiActionValidator.isValid(AppAiAction.SaveScenario("x".repeat(41))))
        assertTrue(AiActionValidator.isValid(AppAiAction.SaveScenario("x".repeat(40))))
    }

    @Test
    fun `chat text and nickname limits are enforced`() {
        assertFalse(AiActionValidator.isValid(AppAiAction.SendChatMessage(" ", "hi")))
        assertFalse(AiActionValidator.isValid(AppAiAction.SendChatMessage("小明", " ")))
        assertFalse(AiActionValidator.isValid(AppAiAction.SendChatMessage("小明", "x".repeat(501))))
        assertTrue(AiActionValidator.isValid(AppAiAction.SendChatMessage("小明", "x".repeat(500))))
        assertFalse(AiActionValidator.isValid(AppAiAction.SendChatMessage("x".repeat(41), "hi")))
        assertFalse(AiActionValidator.isValid(AppAiAction.GenerateScenario(" ")))
        assertFalse(AiActionValidator.isValid(AppAiAction.GenerateScenario("x".repeat(501))))
    }

    @Test
    fun `validateAll prefixes failing action indexes`() {
        val errors = AiActionValidator.validateAll(
            listOf(AppAiAction.GetStatus, AppAiAction.SetPoint(999.0, 0.0)),
        )
        assertEquals(1, errors.size)
        assertTrue(errors.single().contains("actions[1]"))
    }

    @Test
    fun `social action names and text are bounded`() {
        assertFalse(AiActionValidator.isValid(AppAiAction.AddFriend(" ")))
        assertFalse(AiActionValidator.isValid(AppAiAction.AddFriend("x".repeat(41))))
        assertFalse(AiActionValidator.isValid(AppAiAction.OpenGroupChat(" ")))
        assertFalse(AiActionValidator.isValid(AppAiAction.OpenGroupChat("x".repeat(41))))
        assertFalse(AiActionValidator.isValid(AppAiAction.SendGroupMessage(" ", "hi")))
        assertFalse(AiActionValidator.isValid(AppAiAction.SendGroupMessage("室友群", " ")))
        assertFalse(AiActionValidator.isValid(AppAiAction.SendGroupMessage("室友群", "x".repeat(501))))
        assertTrue(AiActionValidator.isValid(AppAiAction.SendGroupMessage("室友群", "x".repeat(500))))
    }
}
