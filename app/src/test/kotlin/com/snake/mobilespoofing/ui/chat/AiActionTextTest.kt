package com.snake.mobilespoofing.ui.chat

import com.snake.mobilespoofing.ai.action.AppAiAction
import com.snake.mobilespoofing.core.geo.EndBehavior
import com.snake.mobilespoofing.core.geo.TravelSpeeds
import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.FavoriteItem
import com.snake.mobilespoofing.core.model.GeoPoint
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.SimulationMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiActionTextTest {

    private val point = GeoPoint(32.4698, 119.9402, CoordType.WGS84)

    @Test
    fun `state summary mentions the fields the model needs`() {
        val state = MainUiState(
            mode = SimulationMode.STATIC,
            selectedPoint = point,
            travelSpeed = TravelSpeeds.RUNNING,
            endBehavior = EndBehavior.LOOP,
            favorites = listOf(FavoriteItem(1, "公司", point)),
            chat = ChatUiState(pendingActions = listOf(AppAiAction.ClearRoute)),
        )

        val summary = AiActionText.stateSummary(state)

        assertTrue(summary.contains("模拟模式：STATIC"))
        assertTrue(summary.contains("32.46980"))
        assertTrue(summary.contains("RUNNING"))
        assertTrue(summary.contains("LOOP"))
        assertTrue(summary.contains("会话状态：Idle"))
        assertTrue(summary.contains("未登录"))
        assertTrue(summary.contains("收藏：1 个：公司"))
        assertTrue(summary.contains("待确认动作：1 个"))
    }

    @Test
    fun `empty favorites and scenarios have friendly one-liners`() {
        assertTrue(AiActionText.favoriteList(emptyList()).contains("还没有收藏"))
        assertTrue(AiActionText.scenarioList(emptyList()).contains("还没有保存的场景"))
    }

    @Test
    fun `favorite list reports names and coordinates`() {
        val text = AiActionText.favoriteList(listOf(FavoriteItem(1, "公司", point)))
        assertTrue(text.contains("公司"))
        assertTrue(text.contains("32.46980"))
    }

    @Test
    fun `state summary does not claim a point when none is set`() {
        assertFalse(AiActionText.stateSummary(MainUiState()).contains("32.46980"))
        assertTrue(AiActionText.stateSummary(MainUiState()).contains("未设置"))
    }
}
