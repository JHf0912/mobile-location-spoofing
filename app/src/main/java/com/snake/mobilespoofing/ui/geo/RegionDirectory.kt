package com.snake.mobilespoofing.ui.geo

import android.content.res.AssetManager
import java.io.BufferedInputStream
import java.io.IOException
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** One search result: a human label plus its WGS84 position. */
data class RegionHit(
    val display: String,
    val lat: Double,
    val lng: Double,
)

/**
 * One directory entry kept in memory. [name] is usually the English name and [native] the
 * Chinese one; either may be blank, so matching checks both and the label prefers [native].
 */
internal data class RegionEntry(
    val name: String,
    val native: String,
    val lat: Double,
    val lng: Double,
) {
    val display: String
        get() = when {
            native.isBlank() -> name
            name.isBlank() -> native
            native == name -> native
            else -> native
        }

    fun matches(query: String): Boolean =
        name.contains(query, ignoreCase = true) || native.contains(query, ignoreCase = true)
}

/**
 * Offline place lookup over the bundled `regions/` assets (the open-source country/province/city
 * dataset copied into the app). Loading is lazy and cached for the process, so the ~0.6 MB of
 * decompressed Chinese JSON is read once on the first search instead of on every keystroke.
 *
 * All work runs on [Dispatchers.IO]; parsing is defensive and drops entries it cannot use rather
 * than failing the whole search (a single corrupt row must not hide the other 6 000).
 */
class RegionDirectory(private val assets: AssetManager) {

    private val mutex = Mutex()
    private var entries: List<RegionEntry>? = null

    suspend fun search(query: String, limit: Int = 30): List<RegionHit> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val all = loadEntries()
        return matchRegions(all, trimmed, limit)
    }

    private suspend fun loadEntries(): List<RegionEntry> = mutex.withLock {
        entries ?: withContext(Dispatchers.IO) {
            val loaded = buildList {
                addAll(readCn())
                addAll(readCountries())
            }
            loaded.also { entries = it }
        }
    }

    private fun readCn(): List<RegionEntry> {
        // The source tree stores the Chinese dataset gzipped (`CN.json.gz`), but AAPT decompresses
        // `.gz` assets when packaging, so the APK contains `CN.json`. Try both so the dataset loads
        // on a real device and from the raw source tree alike.
        val text = readAssetText("regions/CN.json.gz") ?: readAssetText("regions/CN.json")
        return text?.let(::regionEntriesFromCn).orEmpty()
    }

    private fun readCountries(): List<RegionEntry> = readAssetText("regions/countries.json")
        ?.let(::regionEntriesFromCountries)
        .orEmpty()

    /**
     * Reads an asset that may be plain UTF-8 JSON or gzip-compressed, sniffing the gzip magic bytes
     * (`0x1f 0x8b`) instead of assuming one. `regions/CN.json.gz` is gzip but `regions/countries.json`
     * is plain JSON, so unconditionally wrapping [GZIPInputStream] made the latter never load.
     */
    private fun readAssetText(path: String): String? = try {
        assets.open(path).use { stream ->
            val buffered = BufferedInputStream(stream)
            buffered.mark(2)
            val first = buffered.read()
            val second = buffered.read()
            buffered.reset()
            val input = if (first == 0x1f && second == 0x8b) {
                GZIPInputStream(buffered)
            } else {
                buffered
            }
            input.bufferedReader(Charsets.UTF_8).use { it.readText() }
        }
    } catch (_: IOException) {
        null
    } catch (_: Exception) {
        null
    }
}

/** Parses the Chinese dataset: provinces (with Chinese `native`) plus their districts and cities. */
internal fun regionEntriesFromCn(json: String): List<RegionEntry> {
    val result = ArrayList<RegionEntry>(8192)
    val provinces = try {
        JSONArray(json)
    } catch (_: Exception) {
        return emptyList()
    }
    for (provinceIndex in 0 until provinces.length()) {
        val province = provinces.optJSONObject(provinceIndex) ?: continue
        val provinceName = province.optString("name")
        val provinceNative = province.optString("native")
        province.optPoint("point")?.let { (lat, lng) ->
            result.add(RegionEntry(provinceName, provinceNative, lat, lng))
        }
        val districts = province.optJSONArray("districts")
        if (districts != null) {
            for (districtIndex in 0 until districts.length()) {
                val district = districts.optJSONObject(districtIndex) ?: continue
                district.optPoint("point")?.let { (lat, lng) ->
                    result.add(
                        RegionEntry(
                            name = district.optString("name"),
                            native = district.optString("native"),
                            lat = lat,
                            lng = lng,
                        ),
                    )
                }
            }
        }
        val cities = province.optJSONArray("cities")
        if (cities != null) {
            for (cityIndex in 0 until cities.length()) {
                val city = cities.optJSONObject(cityIndex) ?: continue
                city.optPoint("point")?.let { (lat, lng) ->
                    result.add(
                        RegionEntry(
                            name = city.optString("name"),
                            native = city.optString("native"),
                            lat = lat,
                            lng = lng,
                        ),
                    )
                }
            }
        }
    }
    return result
}

/** Parses `countries.json`: `[{name, point:[lat,lng]}, ...]`; entries without a point are skipped. */
internal fun regionEntriesFromCountries(json: String): List<RegionEntry> {
    val result = ArrayList<RegionEntry>(256)
    val countries = try {
        JSONArray(json)
    } catch (_: Exception) {
        return emptyList()
    }
    for (index in 0 until countries.length()) {
        val country = countries.optJSONObject(index) ?: continue
        country.optPoint("point")?.let { (lat, lng) ->
            result.add(RegionEntry(name = country.optString("name"), native = "", lat = lat, lng = lng))
        }
    }
    return result
}

/**
 * Filters [entries] by a substring of the English or native name, de-duplicates by label (the
 * dataset repeats the same city as both a district and a city row) and caps the result.
 * Order follows the dataset: provinces, then their districts, then cities, then countries.
 */
internal fun matchRegions(entries: List<RegionEntry>, query: String, limit: Int = 30): List<RegionHit> {
    if (query.isBlank() || limit <= 0) return emptyList()
    val seen = HashSet<String>()
    val hits = ArrayList<RegionHit>(limit)
    for (entry in entries) {
        if (hits.size >= limit) break
        if (!entry.matches(query)) continue
        val label = entry.display.trim()
        if (label.isEmpty()) continue
        // A duplicate label at (essentially) the same spot is noise; keep the first (most general)
        // row. Two different "Gulou District" belong to different cities, so the coordinate is part
        // of the key instead of the label alone.
        val key = String.format(Locale.ROOT, "%s@%.3f,%.3f", label, entry.lat, entry.lng)
        if (!seen.add(key)) continue
        hits.add(RegionHit(display = label, lat = entry.lat, lng = entry.lng))
    }
    return hits
}

/** Reads a `[lat, lng]` pair, rejecting anything that is not a usable position. */
private fun org.json.JSONObject.optPoint(key: String): Pair<Double, Double>? {
    val point = optJSONArray(key) ?: return null
    if (point.length() < 2) return null
    val lat = (point.opt(0) as? Number)?.toDouble() ?: return null
    val lng = (point.opt(1) as? Number)?.toDouble() ?: return null
    if (!lat.isFinite() || !lng.isFinite()) return null
    if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
    return lat to lng
}
