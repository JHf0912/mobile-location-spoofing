package com.snake.mobilespoofing.ui.geo

import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.FavoriteItem
import com.snake.mobilespoofing.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PlaceFavoriteMatcherTest {

    private val hit = PlaceHit(
        name = "南京大学",
        address = "江苏省南京市栖霞区仙林大道163号",
        lat = 32.1139,
        lng = 118.9554,
    )

    @Test
    fun `finds a saved favorite with the same name and converted coordinate`() {
        val favorite = FavoriteItem(
            id = 7,
            name = "南京大学",
            point = PlaceFavoriteMatcher.wgs84Point(hit),
        )

        assertEquals(favorite, PlaceFavoriteMatcher.findFavorite(hit, listOf(favorite)))
    }

    @Test
    fun `same name far away or another name nearby is not the same favorite`() {
        val far = FavoriteItem(
            id = 7,
            name = "南京大学",
            point = GeoPoint(31.2, 121.4, CoordType.WGS84),
        )
        val other = FavoriteItem(
            id = 8,
            name = "南京大学鼓楼校区",
            point = PlaceFavoriteMatcher.wgs84Point(hit),
        )

        assertNull(PlaceFavoriteMatcher.findFavorite(hit, listOf(far, other)))
    }

    @Test
    fun `display name falls back to the address`() {
        assertNotNull(PlaceFavoriteMatcher.displayName(hit))
        assertEquals("某路1号", PlaceFavoriteMatcher.displayName(hit.copy(name = " ", address = "某路1号")))
    }

    @Test
    fun `a nameless hit can still toggle a saved favorite at the same point`() {
        val nameless = hit.copy(name = "", address = "")
        val saved = FavoriteItem(
            id = 9,
            name = "未命名收藏",
            point = PlaceFavoriteMatcher.wgs84Point(hit),
        )

        assertEquals(saved, PlaceFavoriteMatcher.findFavorite(nameless, listOf(saved)))
    }
}
