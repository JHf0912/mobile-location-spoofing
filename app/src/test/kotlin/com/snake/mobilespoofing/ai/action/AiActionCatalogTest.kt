package com.snake.mobilespoofing.ai.action

import com.snake.mobilespoofing.core.geo.EndBehavior
import com.snake.mobilespoofing.core.geo.TravelSpeeds
import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiActionCatalogTest {

    private fun point(latitude: Double, longitude: Double) =
        GeoPoint(latitude, longitude, CoordType.WGS84)

    private val sampleActions: List<AppAiAction> = listOf(
        AppAiAction.OpenTab("AI"),
        AppAiAction.OpenScreen("SCENARIOS"),
        AppAiAction.SetPoint(1.0, 2.0),
        AppAiAction.SetRoute(listOf(point(1.0, 2.0), point(1.1, 2.1))),
        AppAiAction.AddWaypoint(1.0, 2.0),
        AppAiAction.UndoWaypoint,
        AppAiAction.ClearRoute,
        AppAiAction.SetMode("STATIC"),
        AppAiAction.SetSpeed("WALKING"),
        AppAiAction.SetEndBehavior("STOP"),
        AppAiAction.UseCurrentLocation,
        AppAiAction.StartMock,
        AppAiAction.StopMock,
        AppAiAction.GetStatus,
        AppAiAction.AddFavorite("家"),
        AppAiAction.ListFavorites,
        AppAiAction.DeleteFavorite("家"),
        AppAiAction.SaveScenario("场景"),
        AppAiAction.ListScenarios,
        AppAiAction.LoadScenario("场景"),
        AppAiAction.DeleteScenario("场景"),
        AppAiAction.ShowHistory,
        AppAiAction.ClearHistory,
        AppAiAction.Diagnose,
        AppAiAction.OpenChat("小明"),
        AppAiAction.SendChatMessage("小明", "你好"),
        AppAiAction.AddFriend("小明"),
        AppAiAction.OpenGroupChat("室友群"),
        AppAiAction.SendGroupMessage("室友群", "今晚吃什么"),
        AppAiAction.OpenAdmin,
        AppAiAction.Logout,
        AppAiAction.GenerateScenario("校园路线"),
    )

    @Test
    fun `every action has a unique snake_case name and the catalog covers all of them`() {
        val names = sampleActions.map(AiActionCatalog::nameOf)

        assertEquals(32, names.size)
        assertEquals(32, names.toSet().size)
        assertEquals(AiActionNames.ALL, names)
        assertTrue(names.all { it.matches(Regex("[a-z]+(_[a-z]+)*")) })
    }

    @Test
    fun `promptCatalog lists every action name exactly once`() {
        val catalog = AiActionCatalog.promptCatalog()
        val listed = catalog.lineSequence()
            .filter { it.startsWith("- ") }
            .map { it.removePrefix("- ").substringBefore(" ") }
            .toList()

        assertEquals(AiActionNames.ALL, listed)
    }

    @Test
    fun `promptCatalog carries the general Q&A plus app action boundary`() {
        val catalog = AiActionCatalog.promptCatalog()

        assertTrue(catalog.contains("你可以回答任何正常问题"))
        assertTrue(catalog.contains("不得执行本 App 之外的任何动作"))
        assertTrue(catalog.contains("只输出一个 JSON 对象"))
        assertTrue(catalog.contains("set_route"))
        assertTrue(catalog.contains("WGS84"))
        assertTrue(catalog.contains("add_friend"))
        assertTrue(catalog.contains("send_group_message"))
        assertTrue(catalog.contains("长期记忆"))
    }

    @Test
    fun `confirmation required set is exactly the six destructive actions`() {
        val expected = setOf(
            AppAiAction.ClearHistory,
            AppAiAction.DeleteScenario("场景"),
            AppAiAction.DeleteFavorite("家"),
            AppAiAction.Logout,
            AppAiAction.StopMock,
            AppAiAction.ClearRoute,
        )
        val actual = sampleActions.filter { AiActionCatalog.isConfirmationRequired(it) }.toSet()

        assertEquals(expected, actual)
        assertEquals(
            setOf("clear_history", "delete_scenario", "delete_favorite", "logout", "stop_mock", "clear_route"),
            actual.map(AiActionCatalog::nameOf).toSet(),
        )
    }

    @Test
    fun `confirmation prompt is only present for confirmation-required actions`() {
        sampleActions.forEach { action ->
            if (AiActionCatalog.isConfirmationRequired(action)) {
                assertNotNull(AiActionCatalog.confirmationPrompt(action))
            } else {
                assertNull(AiActionCatalog.confirmationPrompt(action))
            }
        }
    }

    @Test
    fun `legal enum value sets match the real enums`() {
        assertEquals(TravelSpeeds.entries.map { it.name }.toSet(), AiActionCatalog.SPEEDS)
        assertEquals(EndBehavior.entries.map { it.name }.toSet(), AiActionCatalog.END_BEHAVIORS)
        assertEquals(setOf("STATIC", "ROUTE"), AiActionCatalog.MODES)
        assertEquals(setOf("AI", "LOCATION", "CHAT", "ME"), AiActionCatalog.TABS)
        assertEquals(
            setOf("SCENARIOS", "HISTORY", "LOGIN", "ADMIN", "SETTINGS", "SCENE_GEN"),
            AiActionCatalog.SCREENS,
        )
    }

    @Test
    fun `context describe is null for blank and wraps a non blank summary`() {
        assertNull(AiActionContext.describe("   "))
        val block = AiActionContext.describe("模式：STATIC")

        assertNotNull(block)
        assertTrue(block!!.contains("模式：STATIC"))
    }

    @Test
    fun `context system prompt appends the summary only when present`() {
        assertEquals(AiActionCatalog.promptCatalog(), AiActionContext.systemPrompt())
        assertTrue(AiActionContext.systemPrompt("模式：STATIC").contains("模式：STATIC"))
    }

    @Test
    fun `catalog does not mention an unknown action name`() {
        assertFalse(AiActionCatalog.promptCatalog().contains("delete_everything"))
    }
}
