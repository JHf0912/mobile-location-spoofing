package com.snake.mobilespoofing.ai

import com.snake.mobilespoofing.core.model.CoordType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineScenarioParserTest {

    @Test
    fun `walking phrase becomes a static draft`() {
        val draft = OfflineScenarioParser.parse("在南京大学仙林校区附近步行单点：32.4698, 119.9402")

        assertNotNull(draft)
        draft!!
        assertEquals("STATIC", draft.mode)
        assertEquals("WALKING", draft.speedName)
        assertNull(draft.endBehaviorName)
        assertEquals(1, draft.waypoints.size)
        assertEquals(32.4698, draft.waypoints[0].latitude, 0.0)
        assertEquals(119.9402, draft.waypoints[0].longitude, 0.0)
        assertEquals(CoordType.WGS84, draft.waypoints[0].coordType)
        assertTrue(draft.name.contains("步行"))
        assertTrue(draft.name.contains("单点"))
        assertTrue(ScenarioValidator.isValid(draft))
    }

    @Test
    fun `route phrase keeps all coordinate pairs and the cycling speed`() {
        val draft = OfflineScenarioParser.parse(
            "路线：32.4698,119.9402 -> 32.4700,119.9410 -> 32.4705,119.9415，骑行",
        )

        assertNotNull(draft)
        draft!!
        assertEquals("ROUTE", draft.mode)
        assertEquals(3, draft.waypoints.size)
        assertEquals("CYCLING", draft.speedName)
        assertEquals("STOP", draft.endBehaviorName)
        assertEquals(32.4700, draft.waypoints[1].latitude, 0.0)
        assertEquals(119.9415, draft.waypoints[2].longitude, 0.0)
        assertTrue(ScenarioValidator.isValid(draft))
    }

    @Test
    fun `recognises all four speed words`() {
        assertEquals("WALKING", OfflineScenarioParser.parse("步行 单点 32.4698,119.9402")?.speedName)
        assertEquals("RUNNING", OfflineScenarioParser.parse("跑步 单点 32.4698,119.9402")?.speedName)
        assertEquals("CYCLING", OfflineScenarioParser.parse("骑行 单点 32.4698,119.9402")?.speedName)
        assertEquals("DRIVING", OfflineScenarioParser.parse("驾车 单点 32.4698,119.9402")?.speedName)
    }

    @Test
    fun `two coordinate pairs without a mode word imply a route`() {
        val draft = OfflineScenarioParser.parse("32.4698,119.9402 和 32.4700,119.9410")

        assertNotNull(draft)
        draft!!
        assertEquals("ROUTE", draft.mode)
        assertEquals(2, draft.waypoints.size)
        // A route must still be valid: the parser defaults speed to WALKING and end to STOP.
        assertEquals("WALKING", draft.speedName)
        assertEquals("STOP", draft.endBehaviorName)
        assertTrue(ScenarioValidator.isValid(draft))
    }

    @Test
    fun `comma chained coordinate pairs are all read`() {
        val draft = OfflineScenarioParser.parse("32.4698,119.9402,32.4700,119.9410,32.4705,119.9415")

        assertNotNull(draft)
        assertEquals(3, draft!!.waypoints.size)
        assertEquals(32.4705, draft.waypoints[2].latitude, 0.0)
    }

    @Test
    fun `a distance with a single point synthesises a two point route`() {
        val draft = OfflineScenarioParser.parse("从 32.4698,119.9402 出发，步行 2 公里")

        assertNotNull(draft)
        draft!!
        assertEquals("ROUTE", draft.mode)
        assertEquals(2, draft.waypoints.size)
        assertEquals("WALKING", draft.speedName)
        val expectedDelta = 2000.0 / 111_320.0
        assertEquals(32.4698 + expectedDelta, draft.waypoints[1].latitude, 1e-9)
        assertEquals(119.9402, draft.waypoints[1].longitude, 0.0)
        assertTrue(draft.name.contains("2 公里"))
        assertTrue(ScenarioValidator.isValid(draft))
    }

    @Test
    fun `recognises metres as a distance unit`() {
        val draft = OfflineScenarioParser.parse("单点 32.4698,119.9402，500 米")

        assertNotNull(draft)
        assertTrue(draft!!.name.contains("500 米"))
    }

    @Test
    fun `recognises loop and ping pong end behaviors`() {
        val loop = OfflineScenarioParser.parse("路线 32.4698,119.9402 -> 32.4700,119.9410 骑行 循环")!!
        assertEquals("LOOP", loop.endBehaviorName)

        val pingPong = OfflineScenarioParser.parse("路线 32.4698,119.9402 -> 32.4700,119.9410 骑行 往返")!!
        assertEquals("PING_PONG", pingPong.endBehaviorName)
    }

    @Test
    fun `returns null when there is no coordinate pair`() {
        assertNull(OfflineScenarioParser.parse("我想模拟一个不存在的场景"))
        assertNull(OfflineScenarioParser.parse(""))
    }
}
