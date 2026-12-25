package com.snake.mobilespoofing.ai.action

import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAiCommandParserTest {

    private fun point(latitude: Double, longitude: Double) =
        GeoPoint(latitude, longitude, CoordType.WGS84)

    private fun actions(text: String): List<AppAiAction> =
        LocalAiCommandParser.parse(text)?.actions ?: emptyList()

    @Test
    fun `starts and stops the mock`() {
        assertEquals(listOf<AppAiAction>(AppAiAction.StartMock), actions("开始模拟"))
        assertEquals(listOf<AppAiAction>(AppAiAction.StartMock), actions("帮我开始模拟"))
        assertEquals(listOf<AppAiAction>(AppAiAction.StopMock), actions("停止模拟"))
    }

    @Test
    fun `navigates the four bottom tabs`() {
        assertEquals(listOf<AppAiAction>(AppAiAction.OpenTab("LOCATION")), actions("去模拟定位"))
        assertEquals(listOf<AppAiAction>(AppAiAction.OpenTab("AI")), actions("去AI"))
        assertEquals(listOf<AppAiAction>(AppAiAction.OpenTab("CHAT")), actions("去聊天"))
        assertEquals(listOf<AppAiAction>(AppAiAction.OpenTab("ME")), actions("去我的"))
    }

    @Test
    fun `route editing commands`() {
        assertEquals(listOf<AppAiAction>(AppAiAction.ClearRoute), actions("清空路线"))
        assertEquals(listOf<AppAiAction>(AppAiAction.UndoWaypoint), actions("撤销"))
        assertEquals(listOf<AppAiAction>(AppAiAction.UndoWaypoint), actions("撤销上一个途经点"))
        assertEquals(listOf<AppAiAction>(AppAiAction.GetStatus), actions("看状态"))
        assertEquals(listOf<AppAiAction>(AppAiAction.GetStatus), actions("查看当前状态"))
    }

    @Test
    fun `simple coordinate sentence sets a point`() {
        val expected = listOf<AppAiAction>(AppAiAction.SetPoint(32.4698, 119.9402))

        assertEquals(expected, actions("定位到 32.4698, 119.9402"))
        assertEquals(expected, actions("把坐标设为 32.4698 119.9402"))
        assertEquals(expected, actions("纬度 32.4698 经度 119.9402"))
        assertEquals(expected, actions("32.4698，119.9402"))
    }

    @Test
    fun `route sentence becomes set_route with wgs84 points`() {
        val plan = LocalAiCommandParser.parse("从 32.4698,119.9402 到 32.4700,119.9410")

        assertNotNull(plan)
        val action = plan!!.actions.single() as AppAiAction.SetRoute
        assertEquals(listOf(point(32.4698, 119.9402), point(32.4700, 119.9410)), action.points)
        assertEquals(CoordType.WGS84, action.points[0].coordType)
        assertNull(action.speed)
        assertNull(action.endBehavior)
    }

    @Test
    fun `route sentence reads speed and end behavior words`() {
        val action = actions("从 32.4698,119.9402 到 32.4700,119.9410 骑行 环线").single() as AppAiAction.SetRoute

        assertEquals("CYCLING", action.speed)
        assertEquals("LOOP", action.endBehavior)
    }

    @Test
    fun `add waypoint sentence`() {
        assertEquals(
            listOf<AppAiAction>(AppAiAction.AddWaypoint(32.4698, 119.9402)),
            actions("添加途经点 32.4698, 119.9402"),
        )
    }

    @Test
    fun `mode speed and end behavior commands`() {
        assertEquals(listOf<AppAiAction>(AppAiAction.SetMode("ROUTE")), actions("切换到路线模式"))
        assertEquals(listOf<AppAiAction>(AppAiAction.SetMode("STATIC")), actions("单点模式"))
        assertEquals(listOf<AppAiAction>(AppAiAction.SetSpeed("CYCLING")), actions("把速度改为骑行"))
        assertEquals(listOf<AppAiAction>(AppAiAction.SetEndBehavior("PING_PONG")), actions("到达终点后往返"))
        assertEquals(listOf<AppAiAction>(AppAiAction.SetEndBehavior("STOP")), actions("终点行为设为停止"))
    }

    @Test
    fun `list and utility commands`() {
        assertEquals(listOf<AppAiAction>(AppAiAction.ListFavorites), actions("收藏列表"))
        assertEquals(listOf<AppAiAction>(AppAiAction.ListScenarios), actions("场景列表"))
        assertEquals(listOf<AppAiAction>(AppAiAction.ShowHistory), actions("历史记录"))
        assertEquals(listOf<AppAiAction>(AppAiAction.Diagnose), actions("诊断一下"))
        assertEquals(listOf<AppAiAction>(AppAiAction.ClearHistory), actions("清空历史"))
        assertEquals(listOf<AppAiAction>(AppAiAction.Logout), actions("退出登录"))
        assertEquals(listOf<AppAiAction>(AppAiAction.OpenAdmin), actions("打开管理后台"))
        assertEquals(listOf<AppAiAction>(AppAiAction.UseCurrentLocation), actions("使用当前位置"))
    }

    @Test
    fun `named scenario commands`() {
        assertEquals(listOf<AppAiAction>(AppAiAction.SaveScenario("我的通勤")), actions("保存场景 我的通勤"))
        assertEquals(listOf<AppAiAction>(AppAiAction.LoadScenario("我的通勤")), actions("加载场景：我的通勤"))
        assertEquals(listOf<AppAiAction>(AppAiAction.DeleteScenario("我的通勤")), actions("删除场景 我的通勤"))
        assertEquals(listOf<AppAiAction>(AppAiAction.SaveScenario("校园")), actions("保存场景：校园"))
    }

    @Test
    fun `named favorite commands`() {
        assertEquals(listOf<AppAiAction>(AppAiAction.AddFavorite("公司")), actions("添加收藏 公司"))
        assertEquals(listOf<AppAiAction>(AppAiAction.DeleteFavorite("公司")), actions("删除收藏：公司"))
    }

    @Test
    fun `chat message and chat target`() {
        assertEquals(
            listOf<AppAiAction>(AppAiAction.SendChatMessage("小明", "你好")),
            actions("给小明发消息：你好"),
        )
        assertEquals(listOf<AppAiAction>(AppAiAction.OpenChat("小明")), actions("和小明聊天"))
        assertEquals(listOf<AppAiAction>(AppAiAction.OpenTab("CHAT")), actions("打开聊天"))
    }

    @Test
    fun `social commands add friends and use group chats`() {
        assertEquals(listOf<AppAiAction>(AppAiAction.AddFriend("小明")), actions("加小明为好友"))
        assertEquals(listOf<AppAiAction>(AppAiAction.AddFriend("小明")), actions("添加好友 小明"))
        assertEquals(
            listOf<AppAiAction>(AppAiAction.SendGroupMessage("室友群", "今晚吃什么")),
            actions("给室友群发消息：今晚吃什么"),
        )
        assertEquals(listOf<AppAiAction>(AppAiAction.OpenGroupChat("室友群")), actions("和室友群群聊"))
    }

    @Test
    fun `generate scenario keeps the description text`() {
        assertEquals(
            listOf<AppAiAction>(AppAiAction.GenerateScenario("从图书馆到食堂的步行路线")),
            actions("生成场景：从图书馆到食堂的步行路线"),
        )
    }

    @Test
    fun `open screen commands`() {
        assertEquals(listOf<AppAiAction>(AppAiAction.OpenScreen("SETTINGS")), actions("打开设置"))
        assertEquals(listOf<AppAiAction>(AppAiAction.OpenScreen("SCENE_GEN")), actions("场景生成"))
        assertEquals(listOf<AppAiAction>(AppAiAction.OpenScreen("LOGIN")), actions("去登录"))
        assertEquals(listOf<AppAiAction>(AppAiAction.OpenScreen("SCENARIOS")), actions("打开场景"))
    }

    @Test
    fun `out of range coordinates make the local parser return null`() {
        assertNull(LocalAiCommandParser.parse("定位到 91.0, 119.9"))
        assertNull(LocalAiCommandParser.parse("从 91.0,119.9 到 92.0,120.0"))
    }

    @Test
    fun `empty and unrelated text returns null`() {
        assertNull(LocalAiCommandParser.parse(""))
        assertNull(LocalAiCommandParser.parse("   "))
        assertNull(LocalAiCommandParser.parse("今天天气怎么样"))
        assertNull(LocalAiCommandParser.parse("你好"))
    }

    @Test
    fun `successful local plans carry a non blank reply`() {
        val plan = LocalAiCommandParser.parse("开始模拟")

        assertNotNull(plan)
        assertTrue(plan!!.reply.isNotBlank())
    }

    @Test
    fun `local parser never throws on arbitrary text`() {
        val inputs = listOf("开始模拟", "。。。", "{", "给发消息：", "从 1,1 到 2,2", "保存场景", "删除场景")
        for (input in inputs) {
            try {
                LocalAiCommandParser.parse(input)
            } catch (e: Throwable) {
                throw AssertionError("threw on: $input", e)
            }
        }
    }
}
