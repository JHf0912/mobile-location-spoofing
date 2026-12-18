package com.snake.mobilespoofing.ui.geo

import android.content.Context
import com.amap.api.services.core.AMapException
import com.amap.api.services.core.LatLonPoint
import com.amap.api.services.core.PoiItem
import com.amap.api.services.poisearch.PoiResult
import com.amap.api.services.poisearch.PoiSearch
import com.snake.mobilespoofing.core.geo.CoordinateTransformer
import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import com.snake.mobilespoofing.ui.map.AMapPrivacy
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * One place returned by a search.
 *
 * [lat]/[lng] are AMap GCJ02, i.e. the same datum the map and [com.snake.mobilespoofing.ui.MainViewModel.onMapPointSelected]
 * expect. The offline fallback converts its WGS84 dataset rows to GCJ02 before building a hit so
 * every [PlaceHit] can be applied through the same boundary conversion.
 */
data class PlaceHit(
    val name: String,
    val address: String,
    val district: String = "",
    val city: String = "",
    val lat: Double,
    val lng: Double,
    val distanceMeters: Double? = null,
)

/** Where the hits came from, so the screen can show an honest badge. */
enum class PlaceSearchSource { ONLINE, OFFLINE }

/**
 * One search response. [message] is a user-facing explanation filled for the offline fallback or a
 * hard failure; the screen shows it instead of guessing.
 */
data class PlaceSearchOutcome(
    val hits: List<PlaceHit>,
    val source: PlaceSearchSource,
    val message: String? = null,
)

/**
 * Concatenates the administrative levels and the street address, skipping blanks and exact
 * duplicates. AMap's `snippet` is a street-level address, so concatenating without separators
 * produces the familiar `江苏省南京市鼓楼区中山北路1号` phrasing.
 */
fun formatPlaceAddress(
    province: String?,
    city: String?,
    district: String?,
    address: String?,
): String {
    val parts = listOf(province, city, district, address)
        .map { it?.trim().orEmpty() }
        .filter { it.isNotEmpty() }
    val accepted = ArrayList<String>(parts.size)
    for (part in parts) {
        if (accepted.any { it == part }) continue
        // A later part that already contains an accepted one (a POI's street address often repeats
        // the city/district) replaces it, so the string never says 南京市 twice.
        accepted.removeAll { part.contains(it) }
        accepted.add(part)
    }
    return accepted.joinToString(separator = "")
}

/**
 * Maps the primitives AMap gives us to a [PlaceHit]. Kept free of AMap types so it is unit-testable.
 * Returns null for a non-finite / out-of-range coordinate, which some POIs can carry.
 */
fun poiToPlaceHit(
    name: String?,
    province: String?,
    city: String?,
    district: String?,
    address: String?,
    latitude: Double,
    longitude: Double,
    distanceMeters: Double? = null,
): PlaceHit? {
    if (!latitude.isFinite() || !longitude.isFinite()) return null
    if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
    return PlaceHit(
        name = name?.trim().orEmpty(),
        address = formatPlaceAddress(province, city, district, address),
        district = district?.trim().orEmpty(),
        city = city?.trim().orEmpty(),
        lat = latitude,
        lng = longitude,
        distanceMeters = distanceMeters,
    )
}

/**
 * Maps an offline [RegionHit] (WGS84 in the bundled dataset) to a [PlaceHit] in GCJ02, so the
 * offline fallback flows through exactly the same selection path as an online hit.
 */
fun regionHitToPlaceHit(hit: RegionHit): PlaceHit {
    val gcj = CoordinateTransformer.wgsToGcj(
        GeoPoint(hit.lat, hit.lng, CoordType.WGS84),
    )
    val label = hit.display.trim()
    return PlaceHit(
        name = label.substringAfterLast(" / ").trim().ifEmpty { label },
        address = label,
        lat = gcj.latitude,
        lng = gcj.longitude,
    )
}

/** Distance from a current WGS84 point to a GCJ02 hit, in metres (spherical approximation). */
fun distanceMetersFrom(originWgs84: GeoPoint?, hit: PlaceHit): Double? {
    if (originWgs84 == null) return null
    val point = CoordinateTransformer.toWgs84(GeoPoint(hit.lat, hit.lng, CoordType.GCJ02))
    return com.snake.mobilespoofing.core.geo.GeoMath.haversineDistanceMeters(originWgs84, point)
}

/** `350 m` / `1.2 km`; used next to a result. Locale-independent so tests are stable. */
fun formatDistanceMeters(meters: Double): String {
    if (!meters.isFinite() || meters < 0.0) return ""
    return if (meters < 1000.0) {
        String.format(Locale.ROOT, "%.0f m", meters)
    } else {
        String.format(Locale.ROOT, "%.1f km", meters / 1000.0)
    }
}

/**
 * Online place search through the AMap Search SDK (`com.amap.api:search`).
 *
 * The SDK's callback API is wrapped in a cancellable coroutine. All failures (constructor
 * [AMapException], non-1000 result code, null result) resolve to an empty list instead of throwing:
 * the repository treats that as "fall back to the offline directory", which is what the user sees.
 */
class AmapPlaceSearcher(private val context: Context) {

    suspend fun search(keyword: String, limit: Int = 20): List<PlaceHit> {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return emptyList()
        // Never touch the AMap SDK (including its privacy flags) before the user has consented.
        // The screen shows the shared [com.snake.mobilespoofing.ui.map.AMapConsent] card first.
        if (!AMapPrivacy.isAgreed(context)) return emptyList()
        // The Search SDK has its own privacy contract; a query before it is accepted fails.
        AMapPrivacy.applyToSearchSdk(context)

        // A hung SDK callback must not leave the search screen spinning forever.
        val result = withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
            withContext(Dispatchers.Main) {
                try {
                    val query = PoiSearch.Query(trimmed, "", "").apply {
                        pageSize = limit.coerceIn(1, MAX_PAGE_SIZE)
                        pageNum = 1
                        cityLimit = false // nationwide
                    }
                    // The 9.x API has no PoiSearch.newInstance(): it is constructed with a Context
                    // and a Query, and the constructor throws AMapException on a bad key/params.
                    val search = PoiSearch(context, query)
                    searchPoi(search, limit)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }
        return result ?: emptyList()
    }

    private suspend fun searchPoi(search: PoiSearch, limit: Int): List<PlaceHit> =
        suspendCancellableCoroutine { continuation ->
            search.setOnPoiSearchListener(object : PoiSearch.OnPoiSearchListener {
                override fun onPoiSearched(result: PoiResult?, rCode: Int) {
                    if (!continuation.isActive) return
                    if (rCode != AMapException.CODE_AMAP_SUCCESS || result == null) {
                        continuation.resume(emptyList())
                        return
                    }
                    val hits = result.pois.orEmpty()
                        .asSequence()
                        .take(limit)
                        .mapNotNull { poi -> poi.toPlaceHit() }
                        .toList()
                    continuation.resume(hits)
                }

                override fun onPoiItemSearched(item: PoiItem?, rCode: Int) {
                    // Single-POI lookups are not used here; the listener interface requires it.
                }
            })
            continuation.invokeOnCancellation {
                runCatching { search.setOnPoiSearchListener(null) }
            }
            search.searchPOIAsyn()
        }

    private fun PoiItem.toPlaceHit(): PlaceHit? {
        val point: LatLonPoint = latLonPoint ?: return null
        return poiToPlaceHit(
            name = title,
            province = provinceName,
            city = cityName,
            district = adName,
            address = snippet,
            latitude = point.latitude,
            longitude = point.longitude,
        )
    }

    private companion object {
        /** AMap caps a POI search page at 20 results. */
        const val MAX_PAGE_SIZE = 20

        /** Hard upper bound so a stalled SDK callback cannot hang the search UI. */
        const val SEARCH_TIMEOUT_MS = 10_000L
    }
}

/**
 * Local recent-search store: a JSON array under one preference file, newest first, de-duplicated
 * case-insensitively and capped at [MAX_RECENT]. Kept in SharedPreferences because it must survive
 * process death and is not worth a database table.
 */
class PlaceSearchHistory(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<String> {
        val raw = prefs.getString(KEY_RECENT, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val value = array.optString(index).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }.take(MAX_RECENT)
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Adds one query and returns the merged list that is now stored. */
    fun add(query: String): List<String> {
        val merged = mergeRecent(load(), query, MAX_RECENT)
        val array = JSONArray()
        merged.forEach { array.put(it) }
        prefs.edit().putString(KEY_RECENT, array.toString()).apply()
        return merged
    }

    companion object {
        const val PREFS_NAME = "place_search_recent"
        const val KEY_RECENT = "items"
        const val MAX_RECENT = 8
    }
}

/** Pure merge rule for the recent-search list: trim, dedupe ignoring case, newest first, cap. */
fun mergeRecent(existing: List<String>, query: String, max: Int = 8): List<String> {
    val trimmed = query.trim()
    if (trimmed.isEmpty() || max <= 0) return existing.take(max.coerceAtLeast(0))
    val result = ArrayList<String>(max)
    result.add(trimmed)
    for (candidate in existing) {
        if (result.size >= max) break
        if (result.any { it.equals(candidate, ignoreCase = true) }) continue
        result.add(candidate)
    }
    return result
}
