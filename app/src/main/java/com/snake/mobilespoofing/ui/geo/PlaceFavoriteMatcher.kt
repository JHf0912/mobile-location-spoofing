package com.snake.mobilespoofing.ui.geo

import com.snake.mobilespoofing.core.geo.CoordinateTransformer
import com.snake.mobilespoofing.core.geo.GeoMath
import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.FavoriteItem
import com.snake.mobilespoofing.core.model.GeoPoint

/**
 * Bridges a search hit (AMap GCJ02) to the favorites table (WGS84) and answers whether a result
 * is already saved. Name plus proximity keeps two different shops in one mall from sharing a
 * heart, while allowing the tiny coordinate round-trip tolerance of the GCJ02 conversion.
 */
object PlaceFavoriteMatcher {
    const val MATCH_RADIUS_METERS = 50.0

    fun displayName(hit: PlaceHit): String = hit.name.trim().ifBlank { hit.address.trim() }

    fun wgs84Point(hit: PlaceHit): GeoPoint =
        CoordinateTransformer.toWgs84(GeoPoint(hit.lat, hit.lng, CoordType.GCJ02))

    fun findFavorite(hit: PlaceHit, favorites: List<FavoriteItem>): FavoriteItem? {
        val name = displayName(hit)
        if (name.isEmpty()) return null
        val point = wgs84Point(hit)
        return favorites.firstOrNull { favorite ->
            favorite.name.trim().equals(name, ignoreCase = true) &&
                GeoMath.haversineDistanceMeters(point, favorite.point) <= MATCH_RADIUS_METERS
        }
    }
}
