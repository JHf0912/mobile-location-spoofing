package com.snake.mobilespoofing.ai

import com.snake.mobilespoofing.core.model.CoordType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ScenarioJsonParserTest {

    @Test
    fun `parses a valid static draft`() {
        val raw = """{"name":"校园单点","mode":"STATIC","waypoints":[{"lat":32.4698,"lng":119.9402}],"speedName":null,"endBehaviorName":null,"note":"图书馆门口"}"""

        val draft = ScenarioJsonParser.parse(raw)

        assertEquals("校园单点", draft.name)
        assertEquals("STATIC", draft.mode)
        assertEquals(1, draft.waypoints.size)
        assertEquals(32.4698, draft.waypoints[0].latitude, 1e-12)
        assertEquals(119.9402, draft.waypoints[0].longitude, 1e-12)
        assertEquals(CoordType.WGS84, draft.waypoints[0].coordType)
        assertNull(draft.speedName)
        assertNull(draft.endBehaviorName)
        assertEquals("图书馆门口", draft.note)
        assertEquals("AI", draft.source)
    }

    @Test
    fun `parses a valid route draft`() {
        val raw = """{"name":"骑行路线","mode":"ROUTE","waypoints":[{"lat":32.4698,"lng":119.9402},{"lat":32.4700,"lng":119.9410}],"speedName":"CYCLING","endBehaviorName":"LOOP","note":"环线"}"""

        val draft = ScenarioJsonParser.parse(raw)

        assertEquals("ROUTE", draft.mode)
        assertEquals(2, draft.waypoints.size)
        assertEquals("CYCLING", draft.speedName)
        assertEquals("LOOP", draft.endBehaviorName)
        assertEquals(CoordType.WGS84, draft.waypoints[1].coordType)
    }

    @Test
    fun `tolerates a fenced json block with leading and trailing prose`() {
        val raw = """好的，下面是生成的场景：
```json
{"name":"骑行路线","mode":"ROUTE","waypoints":[{"lat":32.4698,"lng":119.9402},{"lat":32.4700,"lng":119.9410}],"speedName":"CYCLING","endBehaviorName":"LOOP","note":"环线"}
```
希望有帮助。"""

        val draft = ScenarioJsonParser.parse(raw)

        assertEquals("骑行路线", draft.name)
        assertEquals("ROUTE", draft.mode)
        assertEquals(2, draft.waypoints.size)
    }

    @Test
    fun `tolerates prose around a bare json object`() {
        val raw = "结果如下：{\"name\":\"x\",\"mode\":\"STATIC\",\"waypoints\":[{\"lat\":1.0,\"lng\":2.0}]} 完毕"

        val draft = ScenarioJsonParser.parse(raw)

        assertEquals("x", draft.name)
        assertEquals(1, draft.waypoints.size)
    }

    @Test
    fun `tolerates latitude and longitude aliases and array waypoints`() {
        val raw = """{"name":"x","mode":"STATIC","waypoints":[{"latitude":10.5,"longitude":20.5}]}"""

        val draft = ScenarioJsonParser.parse(raw)

        assertEquals(10.5, draft.waypoints[0].latitude, 0.0)
        assertEquals(20.5, draft.waypoints[0].longitude, 0.0)
    }

    @Test
    fun `fails with a readable message on malformed json`() {
        val error = assertThrows(ScenarioParseException::class.java) {
            ScenarioJsonParser.parse("""{"name":"x","mode":"STATIC","waypoints":[] "note":"x"}""")
        }

        assertNotNull(error.message)
        assertTrue(error.message.orEmpty().contains("JSON"))
    }

    @Test
    fun `fails with a readable message when there is no json object`() {
        val error = assertThrows(ScenarioParseException::class.java) {
            ScenarioJsonParser.parse("对不起，我只能输出文字，不能输出 JSON。")
        }

        assertTrue(error.message.orEmpty().contains("JSON"))
    }

    @Test
    fun `fails with a readable message when a required field is missing`() {
        val error = assertThrows(ScenarioParseException::class.java) {
            ScenarioJsonParser.parse("""{"mode":"STATIC","waypoints":[{"lat":1.0,"lng":2.0}]}""")
        }

        assertTrue(error.message.orEmpty().contains("name"))
    }

    @Test
    fun `fails when waypoints is missing`() {
        val error = assertThrows(ScenarioParseException::class.java) {
            ScenarioJsonParser.parse("""{"name":"x","mode":"STATIC"}""")
        }

        assertTrue(error.message.orEmpty().contains("waypoints"))
    }

    @Test
    fun `fails when a waypoint has no lat or lng`() {
        val noLat = assertThrows(ScenarioParseException::class.java) {
            ScenarioJsonParser.parse("""{"name":"x","mode":"STATIC","waypoints":[{"lng":2.0}]}""")
        }
        assertTrue(noLat.message.orEmpty().contains("lat"))

        val noLng = assertThrows(ScenarioParseException::class.java) {
            ScenarioJsonParser.parse("""{"name":"x","mode":"STATIC","waypoints":[{"lat":1.0}]}""")
        }
        assertTrue(noLng.message.orEmpty().contains("lng"))
    }

    @Test
    fun `parseOrNull returns null instead of throwing`() {
        assertNull(ScenarioJsonParser.parseOrNull("not json"))
        assertNotNull(ScenarioJsonParser.parseOrNull("""{"name":"x","mode":"STATIC","waypoints":[]}"""))
    }

    @Test
    fun `normalises enum-name case for tolerance`() {
        val draft = ScenarioJsonParser.parse(
            """{"name":"x","mode":"route","waypoints":[{"lat":1.0,"lng":2.0},{"lat":1.1,"lng":2.1}],"speedName":"walking","endBehaviorName":"stop"}""",
        )

        assertEquals("ROUTE", draft.mode)
        assertEquals("WALKING", draft.speedName)
        assertEquals("STOP", draft.endBehaviorName)
    }
}
