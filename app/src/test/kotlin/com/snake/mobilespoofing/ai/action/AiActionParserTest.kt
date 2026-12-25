package com.snake.mobilespoofing.ai.action

import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiActionParserTest {

    private fun point(latitude: Double, longitude: Double) =
        GeoPoint(latitude, longitude, CoordType.WGS84)

    private val setPointJson =
        """{"reply":"好的，已设置坐标点。","actions":[{"name":"set_point","args":{"latitude":32.4698,"longitude":119.9402}}]}"""

    @Test
    fun `parses a single set_point action`() {
        val plan = AiActionParser.parsePlan(setPointJson)

        assertNotNull(plan)
        assertEquals("好的，已设置坐标点。", plan!!.reply)
        assertEquals(listOf(AppAiAction.SetPoint(32.4698, 119.9402)), plan.actions)
    }

    @Test
    fun `parses multiple actions in order`() {
        val raw = """
            {"reply":"已切换到路线模式并设置路线。","actions":[
              {"name":"set_mode","args":{"mode":"route"}},
              {"name":"set_route","args":{"points":[{"latitude":32.4698,"longitude":119.9402},{"latitude":32.4700,"longitude":119.9410}],"speed":"cycling","endBehavior":"loop"}},
              {"name":"start_mock"}
            ]}
        """.trimIndent()

        val plan = AiActionParser.parsePlan(raw)

        assertNotNull(plan)
        assertEquals(3, plan!!.actions.size)
        assertEquals(AppAiAction.SetMode("ROUTE"), plan.actions[0])
        val route = plan.actions[1] as AppAiAction.SetRoute
        assertEquals(listOf(point(32.4698, 119.9402), point(32.4700, 119.9410)), route.points)
        assertEquals("CYCLING", route.speed)
        assertEquals("LOOP", route.endBehavior)
        assertEquals(AppAiAction.StartMock, plan.actions[2])
    }

    @Test
    fun `accepts a fenced json block surrounded by prose`() {
        val raw = "好的，下面是操作：\n```json\n$setPointJson\n```\n完成。"

        assertEquals(
            AiPlan("好的，已设置坐标点。", listOf(AppAiAction.SetPoint(32.4698, 119.9402))),
            AiActionParser.parsePlan(raw),
        )
    }

    @Test
    fun `accepts a bare json object surrounded by prose`() {
        val raw = "结果如下：$setPointJson 完毕"

        val plan = AiActionParser.parsePlan(raw)
        assertNotNull(plan)
        assertEquals(1, plan!!.actions.size)
    }

    @Test
    fun `accepts a reply-only object with no actions`() {
        val plan = AiActionParser.parsePlan("""{"reply":"你好，我是本 App 的助手。"}""")

        assertEquals(AiPlan("你好，我是本 App 的助手。", emptyList()), plan)
    }

    @Test
    fun `accepts an empty actions array`() {
        val plan = AiActionParser.parsePlan("""{"reply":"好的。","actions":[]}""")

        assertEquals(AiPlan("好的。", emptyList()), plan)
    }

    @Test
    fun `missing reply defaults to an empty string`() {
        val plan = AiActionParser.parsePlan("""{"actions":[{"name":"get_status"}]}""")

        assertNotNull(plan)
        assertEquals("", plan!!.reply)
        assertEquals(listOf<AppAiAction>(AppAiAction.GetStatus), plan.actions)
    }

    @Test
    fun `invalid json returns null without throwing`() {
        assertNull(AiActionParser.parsePlan("""{"reply":"x","actions":["""))
        assertNull(AiActionParser.parsePlan("not json at all"))
        assertNull(AiActionParser.parsePlan(""))
        assertNull(AiActionParser.parsePlan("{}"))
    }

    @Test
    fun `parseResult exposes the reason when json is malformed`() {
        val result = AiActionParser.parseResult("""{"reply":"x","actions":[""")

        assertFalse(result.isSuccess)
        assertNull(result.plan)
        assertTrue(result.errors.isNotEmpty())
    }

    @Test
    fun `an unknown action rejects the whole plan`() {
        val raw = """{"reply":"x","actions":[{"name":"set_point","args":{"latitude":1.0,"longitude":2.0}},{"name":"open_door","args":{}}]}"""

        assertNull(AiActionParser.parsePlan(raw))
        val result = AiActionParser.parseResult(raw)
        assertFalse(result.isSuccess)
        assertTrue(result.errors.any { it.contains("未知动作") })
    }

    @Test
    fun `an unknown action alone returns null`() {
        assertNull(AiActionParser.parsePlan("""{"reply":"x","actions":[{"name":"delete_everything"}]}"""))
    }

    @Test
    fun `out of range latitudes are rejected`() {
        assertNull(
            AiActionParser.parsePlan(
                """{"reply":"x","actions":[{"name":"set_point","args":{"latitude":90.1,"longitude":1.0}}]}""",
            ),
        )
        assertNull(
            AiActionParser.parsePlan(
                """{"reply":"x","actions":[{"name":"set_point","args":{"latitude":-90.1,"longitude":1.0}}]}""",
            ),
        )
    }

    @Test
    fun `out of range longitudes are rejected`() {
        assertNull(
            AiActionParser.parsePlan(
                """{"reply":"x","actions":[{"name":"set_point","args":{"latitude":1.0,"longitude":180.5}}]}""",
            ),
        )
        assertNull(
            AiActionParser.parsePlan(
                """{"reply":"x","actions":[{"name":"set_point","args":{"latitude":1.0,"longitude":-180.5}}]}""",
            ),
        )
    }

    @Test
    fun `range boundaries are accepted`() {
        assertNotNull(
            AiActionParser.parsePlan(
                """{"reply":"x","actions":[{"name":"set_point","args":{"latitude":90.0,"longitude":180.0}}]}""",
            ),
        )
        assertNotNull(
            AiActionParser.parsePlan(
                """{"reply":"x","actions":[{"name":"set_point","args":{"latitude":-90.0,"longitude":-180.0}}]}""",
            ),
        )
    }

    @Test
    fun `non finite coordinates are rejected`() {
        assertNull(
            AiActionParser.parsePlan(
                """{"reply":"x","actions":[{"name":"set_point","args":{"latitude":"NaN","longitude":1.0}}]}""",
            ),
        )
        assertNull(
            AiActionParser.parsePlan(
                """{"reply":"x","actions":[{"name":"set_point","args":{"latitude":1.0,"longitude":"Infinity"}}]}""",
            ),
        )
    }

    @Test
    fun `route requires at least two points`() {
        val raw = """{"reply":"x","actions":[{"name":"set_route","args":{"points":[{"latitude":1.0,"longitude":2.0}]}}]}"""

        assertNull(AiActionParser.parsePlan(raw))
        assertTrue(AiActionParser.parseResult(raw).errors.any { it.contains("至少") })
    }

    @Test
    fun `route accepts fifty points and rejects fifty one`() {
        val fifty = (1..50).joinToString(",") { """{"latitude":${30.0 + it / 1000.0},"longitude":${120.0 + it / 1000.0}}""" }
        val fiftyOne = (1..51).joinToString(",") { """{"latitude":${30.0 + it / 1000.0},"longitude":${120.0 + it / 1000.0}}""" }

        assertNotNull(
            AiActionParser.parsePlan("""{"reply":"x","actions":[{"name":"set_route","args":{"points":[$fifty]}}]}"""),
        )
        assertNull(
            AiActionParser.parsePlan("""{"reply":"x","actions":[{"name":"set_route","args":{"points":[$fiftyOne]}}]}"""),
        )
    }

    @Test
    fun `invalid speed and end behavior are rejected`() {
        assertNull(AiActionParser.parsePlan("""{"reply":"x","actions":[{"name":"set_speed","args":{"speed":"FLYING"}}]}"""))
        assertNull(AiActionParser.parsePlan("""{"reply":"x","actions":[{"name":"set_end_behavior","args":{"endBehavior":"EXPLODE"}}]}"""))
        assertNull(
            AiActionParser.parsePlan(
                """{"reply":"x","actions":[{"name":"set_route","args":{"points":[{"latitude":1.0,"longitude":2.0},{"latitude":1.1,"longitude":2.1}],"speed":"FLYING"}}]}""",
            ),
        )
        assertNull(
            AiActionParser.parsePlan(
                """{"reply":"x","actions":[{"name":"set_route","args":{"points":[{"latitude":1.0,"longitude":2.0},{"latitude":1.1,"longitude":2.1}],"endBehavior":"EXPLODE"}}]}""",
            ),
        )
    }

    @Test
    fun `invalid tab screen and mode are rejected`() {
        assertNull(AiActionParser.parsePlan("""{"reply":"x","actions":[{"name":"open_tab","args":{"tab":"HOME"}}]}"""))
        assertNull(AiActionParser.parsePlan("""{"reply":"x","actions":[{"name":"open_screen","args":{"screen":"UNKNOWN"}}]}"""))
        assertNull(AiActionParser.parsePlan("""{"reply":"x","actions":[{"name":"set_mode","args":{"mode":"FAST"}}]}"""))
    }

    @Test
    fun `lowercase enum values are normalised`() {
        val plan = AiActionParser.parsePlan(
            """{"reply":"x","actions":[{"name":"set_mode","args":{"mode":"route"}},{"name":"set_speed","args":{"speed":"walking"}},{"name":"set_end_behavior","args":{"endBehavior":"ping-pong"}}]}""",
        )

        assertNotNull(plan)
        assertEquals(
            listOf(AppAiAction.SetMode("ROUTE"), AppAiAction.SetSpeed("WALKING"), AppAiAction.SetEndBehavior("PING_PONG")),
            plan!!.actions,
        )
    }

    @Test
    fun `accepts lat lng aliases and array route points`() {
        val raw = """{"reply":"x","actions":[
            {"name":"set_point","args":{"lat":31.5,"lng":121.5}},
            {"name":"set_route","args":{"points":[[31.5,121.5],[31.6,121.6]]}}
        ]}"""

        val plan = AiActionParser.parsePlan(raw)
        assertNotNull(plan)
        assertEquals(AppAiAction.SetPoint(31.5, 121.5), plan!!.actions[0])
        val route = plan.actions[1] as AppAiAction.SetRoute
        assertEquals(listOf(point(31.5, 121.5), point(31.6, 121.6)), route.points)
        assertEquals(CoordType.WGS84, route.points[0].coordType)
    }

    @Test
    fun `accepts snake case argument aliases for route options`() {
        val raw = """{"reply":"x","actions":[{"name":"set_route","args":{"waypoints":[{"latitude":1.0,"longitude":2.0},{"latitude":1.1,"longitude":2.1}],"speed_name":"DRIVING","end_behavior":"STOP"}}]}"""

        val plan = AiActionParser.parsePlan(raw)
        assertNotNull(plan)
        val route = plan!!.actions.single() as AppAiAction.SetRoute
        assertEquals("DRIVING", route.speed)
        assertEquals("STOP", route.endBehavior)
    }

    @Test
    fun `accepts args as a json string and ignores unknown extra fields`() {
        val raw = """{"reply":"x","extra":1,"actions":[{"name":"set_point","args":"{\"latitude\":5.0,\"longitude\":6.0}","why":"test"}]}"""

        assertEquals(listOf<AppAiAction>(AppAiAction.SetPoint(5.0, 6.0)), AiActionParser.parsePlan(raw)!!.actions)
    }

    @Test
    fun `reports a missing required argument`() {
        val result = AiActionParser.parseResult("""{"reply":"x","actions":[{"name":"set_point","args":{"latitude":1.0}}]}""")

        assertFalse(result.isSuccess)
        assertTrue(result.errors.isNotEmpty())
        assertNull(result.plan)
    }

    @Test
    fun `text and name limits are enforced`() {
        val longText = "a".repeat(AiActionValidator.MAX_TEXT_LENGTH + 1)
        assertNull(
            AiActionParser.parsePlan("""{"reply":"x","actions":[{"name":"send_chat_message","args":{"nickname":"小明","text":"$longText"}}]}"""),
        )
        assertNull(
            AiActionParser.parsePlan("""{"reply":"x","actions":[{"name":"generate_scenario","args":{"text":"$longText"}}]}"""),
        )
        assertNull(AiActionParser.parsePlan("""{"reply":"x","actions":[{"name":"add_favorite","args":{"name":"   "}}]}"""))
        assertNull(
            AiActionParser.parsePlan("""{"reply":"x","actions":[{"name":"save_scenario","args":{"name":"${"x".repeat(41)}"}}]}"""),
        )
    }

    @Test
    fun `names are trimmed and open_chat nickname is optional`() {
        val plan = AiActionParser.parsePlan(
            """{"reply":"x","actions":[{"name":"add_favorite","args":{"name":"  公司  "}},{"name":"open_chat","args":{}},{"name":"open_chat","args":{"nickname":" 小明 "}}]}""",
        )

        assertEquals(
            listOf(AppAiAction.AddFavorite("公司"), AppAiAction.OpenChat(null), AppAiAction.OpenChat("小明")),
            plan!!.actions,
        )
    }

    @Test
    fun `actions that are not objects reject the plan`() {
        assertNull(AiActionParser.parsePlan("""{"reply":"x","actions":["set_point"]}"""))
        assertNull(AiActionParser.parsePlan("""{"reply":"x","actions":{}}"""))
    }

    @Test
    fun `every catalog action name round trips through the parser`() {
        val entries = listOf(
            """{"name":"open_tab","args":{"tab":"ME"}}""",
            """{"name":"open_screen","args":{"screen":"HISTORY"}}""",
            """{"name":"set_point","args":{"latitude":31.0,"longitude":121.0}}""",
            """{"name":"set_route","args":{"points":[{"latitude":31.0,"longitude":121.0},{"latitude":31.1,"longitude":121.1}],"speed":"CYCLING","endBehavior":"LOOP"}}""",
            """{"name":"add_waypoint","args":{"latitude":31.0,"longitude":121.0}}""",
            """{"name":"undo_waypoint"}""",
            """{"name":"clear_route"}""",
            """{"name":"set_mode","args":{"mode":"STATIC"}}""",
            """{"name":"set_speed","args":{"speed":"DRIVING"}}""",
            """{"name":"set_end_behavior","args":{"endBehavior":"STOP"}}""",
            """{"name":"use_current_location"}""",
            """{"name":"start_mock"}""",
            """{"name":"stop_mock"}""",
            """{"name":"get_status"}""",
            """{"name":"add_favorite","args":{"name":"公司"}}""",
            """{"name":"list_favorites"}""",
            """{"name":"delete_favorite","args":{"name":"公司"}}""",
            """{"name":"save_scenario","args":{"name":"校园"}}""",
            """{"name":"list_scenarios"}""",
            """{"name":"load_scenario","args":{"name":"校园"}}""",
            """{"name":"delete_scenario","args":{"name":"校园"}}""",
            """{"name":"show_history"}""",
            """{"name":"clear_history"}""",
            """{"name":"diagnose"}""",
            """{"name":"open_chat","args":{"nickname":"小明"}}""",
            """{"name":"send_chat_message","args":{"nickname":"小明","text":"你好"}}""",
            """{"name":"add_friend","args":{"query":"小明"}}""",
            """{"name":"open_group_chat","args":{"group":"室友群"}}""",
            """{"name":"send_group_message","args":{"group":"室友群","text":"今晚吃什么"}}""",
            """{"name":"open_admin"}""",
            """{"name":"logout"}""",
            """{"name":"generate_scenario","args":{"text":"从图书馆到食堂的步行路线"}}""",
        )
        val raw = """{"reply":"ok","actions":[${entries.joinToString(",")}]}"""

        val plan = AiActionParser.parsePlan(raw)

        assertNotNull(plan)
        assertEquals(AiActionNames.ALL, plan!!.actions.map(AiActionCatalog::nameOf))
        assertEquals(32, plan.actions.size)
    }

    @Test
    fun `social action argument aliases are accepted`() {
        val raw = """{"reply":"ok","actions":[
            {"name":"add_friend","args":{"user_code":"u000007"}},
            {"name":"open_group_chat","args":{"group_name":"室友群"}},
            {"name":"send_group_message","args":{"groupName":"室友群","message":"今晚吃什么"}}
        ]}"""

        val actions = AiActionParser.parsePlan(raw)!!.actions

        assertEquals(
            listOf(
                AppAiAction.AddFriend("u000007"),
                AppAiAction.OpenGroupChat("室友群"),
                AppAiAction.SendGroupMessage("室友群", "今晚吃什么"),
            ),
            actions,
        )
    }

    @Test
    fun `invalid social action arguments reject the plan`() {
        assertNull(AiActionParser.parsePlan("""{"reply":"x","actions":[{"name":"add_friend","args":{"query":"  "}}]}"""))
        assertNull(AiActionParser.parsePlan("""{"reply":"x","actions":[{"name":"open_group_chat","args":{"group":""}}]}"""))
        assertNull(AiActionParser.parsePlan("""{"reply":"x","actions":[{"name":"send_group_message","args":{"group":"室友群","text":" "}}]}"""))
        assertNull(AiActionParser.parsePlan("""{"reply":"x","actions":[{"name":"send_group_message","args":{"group":"室友群"}}]}"""))
    }

    @Test
    fun `parses optional long term memory from a reply`() {
        val plan = AiActionParser.parsePlan(
            """{"reply":"记住啦","memory":["用户喜欢喝奶茶","用户住在南京"],"actions":[]}""",
        )

        assertNotNull(plan)
        assertEquals(listOf("用户喜欢喝奶茶", "用户住在南京"), plan!!.memories)
        assertEquals(emptyList<AppAiAction>(), plan.actions)
    }

    @Test
    fun `malformed memory never rejects the reply`() {
        val plan = AiActionParser.parsePlan("""{"reply":"你好","memory":"不是数组"}""")

        assertEquals(AiPlan("你好"), plan)
    }

    @Test
    fun `parsePlan never throws on adversarial input`() {
        val inputs = listOf(
            "{", "}", "{{{{", "[1,2,3]", "{\"reply\":null}", "{\"actions\":null}",
            "{\"reply\":1,\"actions\":[]}", "{\"reply\":\"x\",\"actions\":[null]}",
            "{\"reply\":\"x\",\"actions\":[{\"name\":1}]}",
            "{\"reply\":\"x\",\"actions\":[{\"name\":\"set_point\",\"args\":[]}]}",
            "{\"reply\":\"x\",\"actions\":[{\"name\":\"set_route\",\"args\":{\"points\":[]}}]}",
        )
        for (input in inputs) {
            try {
                AiActionParser.parsePlan(input)
            } catch (e: Throwable) {
                throw AssertionError("parsePlan threw on: $input", e)
            }
        }
    }
}
