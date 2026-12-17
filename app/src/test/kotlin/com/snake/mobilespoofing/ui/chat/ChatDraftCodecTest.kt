package com.snake.mobilespoofing.ui.chat

import com.snake.mobilespoofing.ai.ScenarioDraft
import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ChatDraftCodecTest {

    @Test
    fun `encode then decode round trips a scenario draft`() {
        val draft = ScenarioDraft(
            name = "仙林路线",
            mode = "ROUTE",
            waypoints = listOf(
                GeoPoint(32.4698, 119.9402, CoordType.WGS84),
                GeoPoint(32.4705, 119.9415, CoordType.WGS84),
            ),
            speedName = "WALKING",
            endBehaviorName = "LOOP",
            note = "测试",
            source = "AI",
        )

        val decoded = ChatDraftCodec.decode(ChatDraftCodec.encode(draft))

        assertNotNull(decoded)
        assertEquals("仙林路线", decoded!!.name)
        assertEquals("ROUTE", decoded.mode)
        assertEquals(2, decoded.waypoints.size)
        assertEquals(32.4698, decoded.waypoints[0].latitude, 0.0)
        assertEquals(119.9402, decoded.waypoints[0].longitude, 0.0)
        assertEquals("WALKING", decoded.speedName)
        assertEquals("LOOP", decoded.endBehaviorName)
        assertEquals("测试", decoded.note)
    }

    @Test
    fun `decode returns null for content that is not a draft`() {
        assertNull(ChatDraftCodec.decode("hello"))
        assertNull(ChatDraftCodec.decode("{}"))
    }
}
