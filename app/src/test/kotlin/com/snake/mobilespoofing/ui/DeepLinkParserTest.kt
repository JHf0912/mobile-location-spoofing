package com.snake.mobilespoofing.ui

import com.snake.mobilespoofing.core.model.CoordType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Deep links and shared text are untrusted input, so every rule is checked here without Android's
 * Uri: the parsers are string based, which also makes range/cap boundaries cheap to test.
 */
class DeepLinkParserTest {

    // ---- mobilespoofing://set ---------------------------------------------------------------

    @Test
    fun `set url parses point and default start flag`() {
        val point = DeepLinkParser.parseSetUrl("mobilespoofing://set?lat=32.4698&lng=119.9402")

        assertNotNull(point)
        assertEquals(32.4698, point!!.latitude, 1e-9)
        assertEquals(119.9402, point.longitude, 1e-9)
        assertEquals(false, point.start)
    }

    @Test
    fun `set url honours start=1`() {
        // The flag is still parsed, but MainActivity deliberately ignores it (no silent auto-start).
        val point = DeepLinkParser.parseSetUrl("mobilespoofing://set?lat=-1.5&lng=2.5&start=1")
        assertEquals(true, point?.start)
    }

    @Test
    fun `set url accepts true as start flag and lon alias`() {
        val point = DeepLinkParser.parseSetUrl("mobilespoofing://set?lat=1&lon=2&start=true")
        assertNotNull(point)
        assertEquals(2.0, point!!.longitude, 1e-9)
        assertTrue(point.start)
    }

    @Test
    fun `set url rejects out of range latitude`() {
        assertNull(DeepLinkParser.parseSetUrl("mobilespoofing://set?lat=91&lng=0"))
    }

    @Test
    fun `set url rejects out of range longitude`() {
        assertNull(DeepLinkParser.parseSetUrl("mobilespoofing://set?lat=0&lng=181"))
    }

    @Test
    fun `set url rejects non finite values`() {
        assertNull(DeepLinkParser.parseSetUrl("mobilespoofing://set?lat=NaN&lng=1"))
        assertNull(DeepLinkParser.parseSetUrl("mobilespoofing://set?lat=1&lng=Infinity"))
    }

    @Test
    fun `set url rejects missing parameters and wrong host`() {
        assertNull(DeepLinkParser.parseSetUrl("mobilespoofing://set?lat=1"))
        assertNull(DeepLinkParser.parseSetUrl("mobilespoofing://route?lat=1&lng=2"))
        assertNull(DeepLinkParser.parseSetUrl("https://set?lat=1&lng=2"))
        assertNull(DeepLinkParser.parseSetUrl("not a url"))
        assertNull(DeepLinkParser.parseSetUrl(null))
    }

    @Test
    fun `set url accepts boundary values`() {
        assertNotNull(DeepLinkParser.parseSetUrl("mobilespoofing://set?lat=90&lng=180"))
        assertNotNull(DeepLinkParser.parseSetUrl("mobilespoofing://set?lat=-90&lng=-180"))
    }

    // ---- mobilespoofing://route -------------------------------------------------------------

    @Test
    fun `route url parses json extra`() {
        val points = DeepLinkParser.parseRouteUrl(
            "mobilespoofing://route",
            "[[32.1,119.9],[32.2,120.0],[32.3,120.1]]",
        )

        assertEquals(3, points?.size)
        assertEquals(32.1, points!![0].latitude, 1e-9)
        assertEquals(120.1, points[2].longitude, 1e-9)
        assertEquals(CoordType.WGS84, points[0].coordType)
    }

    @Test
    fun `route url parses delimited points query`() {
        val points = DeepLinkParser.parseRouteUrl(
            "mobilespoofing://route?points=32.1,119.9;32.2,120.0",
            null,
        )
        assertEquals(2, points?.size)
    }

    @Test
    fun `route url rejects fewer than two points`() {
        assertNull(DeepLinkParser.parseRouteUrl("mobilespoofing://route", "[[32.1,119.9]]"))
        assertNull(DeepLinkParser.parseRouteUrl("mobilespoofing://route", "[]"))
        assertNull(DeepLinkParser.parseRouteUrl("mobilespoofing://route?points=32.1,119.9", null))
    }

    @Test
    fun `route url rejects malformed json and bad ranges`() {
        assertNull(DeepLinkParser.parseRouteUrl("mobilespoofing://route", "not json"))
        assertNull(DeepLinkParser.parseRouteUrl("mobilespoofing://route", "[[91,0],[1,1]]"))
        assertNull(DeepLinkParser.parseRouteUrl("mobilespoofing://route", "[[1],[2,3]]"))
    }

    @Test
    fun `route url rejects more than the maximum`() {
        val tooMany = buildString {
            append('[')
            repeat(DeepLinkParser.MAX_ROUTE_POINTS + 1) { index ->
                if (index > 0) append(',')
                append("[32.0,119.0]")
            }
            append(']')
        }
        assertNull(DeepLinkParser.parseRouteUrl("mobilespoofing://route", tooMany))
    }

    @Test
    fun `route url accepts exactly the maximum`() {
        val max = buildString {
            append('[')
            repeat(DeepLinkParser.MAX_ROUTE_POINTS) { index ->
                if (index > 0) append(',')
                append("[32.0,119.0]")
            }
            append(']')
        }
        assertEquals(DeepLinkParser.MAX_ROUTE_POINTS, DeepLinkParser.parseRouteUrl("mobilespoofing://route", max)?.size)
    }

    // ---- shared text ------------------------------------------------------------------------

    @Test
    fun `shared text finds geo pair`() {
        val point = DeepLinkParser.parseSharedText("来看这里 geo:32.4698,119.9402 哈哈")
        assertEquals(32.4698, point!!.latitude, 1e-9)
        assertEquals(119.9402, point.longitude, 1e-9)
    }

    @Test
    fun `shared text finds plain pair with ascii and chinese comma`() {
        assertEquals(
            31.23,
            DeepLinkParser.parseSharedText("坐标 31.23, 121.47 附近")!!.latitude,
            1e-9,
        )
        assertEquals(
            121.47,
            DeepLinkParser.parseSharedText("坐标 31.23，121.47")!!.longitude,
            1e-9,
        )
    }

    @Test
    fun `shared text finds labelled chinese pair`() {
        val point = DeepLinkParser.parseSharedText("纬度 32.4698 经度 119.9402")
        assertEquals(32.4698, point!!.latitude, 1e-9)
        assertEquals(119.9402, point.longitude, 1e-9)

        val colon = DeepLinkParser.parseSharedText("纬度：32.4698，经度：119.9402")
        assertEquals(32.4698, colon!!.latitude, 1e-9)
    }

    @Test
    fun `shared text rejects out of range and non coordinate text`() {
        assertNull(DeepLinkParser.parseSharedText("纬度 100 经度 119.9"))
        assertNull(DeepLinkParser.parseSharedText("这里没有坐标"))
        assertNull(DeepLinkParser.parseSharedText(null))
        assertNull(DeepLinkParser.parseSharedText("   "))
    }

    // ---- intent classification --------------------------------------------------------------

    @Test
    fun `intent classifies share text and links`() {
        val shared = DeepLinkParser.parseIntent(
            action = "android.intent.action.SEND",
            uri = null,
            routeJson = null,
            sharedText = "http://x 32.4698,119.9402",
        )
        assertTrue(shared is PendingLocationAction.SharedPoint)

        val set = DeepLinkParser.parseIntent(
            action = "android.intent.action.VIEW",
            uri = "mobilespoofing://set?lat=1&lng=2&start=1",
            routeJson = null,
            sharedText = null,
        )
        assertTrue(set is PendingLocationAction.SetPoint)

        val route = DeepLinkParser.parseIntent(
            action = "android.intent.action.VIEW",
            uri = "mobilespoofing://route",
            routeJson = "[[1,2],[3,4]]",
            sharedText = null,
        )
        assertTrue(route is PendingLocationAction.SetRoute)
    }

    @Test
    fun `intent ignores unrelated actions and empty payloads`() {
        assertNull(DeepLinkParser.parseIntent("android.intent.action.MAIN", null, null, null))
        assertNull(DeepLinkParser.parseIntent("android.intent.action.VIEW", null, null, null))
        assertNull(DeepLinkParser.parseIntent("android.intent.action.SEND", null, null, "no coords"))
    }
}
