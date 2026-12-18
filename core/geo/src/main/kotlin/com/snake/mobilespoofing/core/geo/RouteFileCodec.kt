/*
 * GPX / KML parsing and export formats adapted from 0xfnzero/gps-locator (LocationDocumentCodec).
 * Copyright (c) 2026 0xfnzero, MIT License. See docs/third-party/NOTICE.md.
 */
package com.snake.mobilespoofing.core.geo

import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import java.io.IOException
import java.io.StringReader
import java.util.Locale
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilder
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource
import org.xml.sax.SAXException

/** Raised when a GPX/KML file cannot be read as a route. */
class RouteFileException(message: String) : Exception(message)

/**
 * A route imported from a file.
 *
 * [points] are always WGS84 (GPX and KML are WGS84 by definition). They may only be handed to
 * [Route.of] as-is; anything derived from the map UI needs conversion from GCJ02 first.
 */
data class RouteFile(
    val name: String?,
    val points: List<GeoPoint>,
    /** Lower-case file format tag, `"gpx"` or `"kml"`. */
    val format: String,
)

/**
 * Reads and writes the two route formats users actually have: GPX tracks and KML Placemarks.
 *
 * Parsing is deliberately narrow. It reads the first usable track/route/waypoint block instead of
 * proposing a full GPX 1.1 implementation, because anything else (routes with multiple segments,
 * timestamps, extensions) would be silently collapsed into a polyline anyway. What it does not
 * understand it rejects with a [RouteFileException] rather than returning a plausible-but-wrong
 * path.
 *
 * The XML parser is hardened against XXE: an imported file is untrusted input, and a DOCTYPE is
 * rejected outright since neither format needs one.
 */
object RouteFileCodec {

    /** Upper bound on imported points. A 500-point track is already a lot to animate at 1 Hz. */
    const val MAX_POINTS: Int = 500

    private const val FORMAT_GPX = "gpx"
    private const val FORMAT_KML = "kml"

    private const val LABEL_GPX = "GPX"
    private const val LABEL_KML = "KML"

    private val WHITESPACE = Regex("\\s+")

    // ---------------------------------------------------------------- parse

    /** Parses [content] as GPX or KML, sniffing the root element case-insensitively. */
    fun parse(content: String): RouteFile {
        rejectDoctype(content)
        return when (val format = sniffFormat(content)) {
            FORMAT_GPX -> parseGpx(content)
            FORMAT_KML -> parseKml(content)
            else -> throw RouteFileException("不支持的路线文件格式：$format")
        }
    }

    fun parseGpx(content: String): RouteFile {
        rejectDoctype(content)
        val root = rootOf(content, FORMAT_GPX)
        if (!localName(root).equals(FORMAT_GPX, ignoreCase = true)) {
            throw RouteFileException("不是 GPX 文件：根元素为 <${root.tagName}>")
        }

        // Fallback chain: a real track first (trk/trkpt), then a planned route (rte/rtept), then a
        // bare waypoint list (wpt). Files exported by map tools use all three.
        var raw = firstDescendant(root, "trk")?.let { descendants(it, "trkpt") }.orEmpty()
        if (raw.isEmpty()) {
            raw = firstDescendant(root, "rte")?.let { descendants(it, "rtept") }.orEmpty()
        }
        if (raw.isEmpty()) {
            raw = descendants(root, "wpt")
        }

        val candidates = raw.mapIndexed { index, element -> gpxCoordinate(element, index) }
        return RouteFile(
            name = firstDescendantText(root, "name"),
            points = validate(candidates, LABEL_GPX),
            format = FORMAT_GPX,
        )
    }

    fun parseKml(content: String): RouteFile {
        rejectDoctype(content)
        val root = rootOf(content, FORMAT_KML)
        if (!localName(root).equals(FORMAT_KML, ignoreCase = true)) {
            throw RouteFileException("不是 KML 文件：根元素为 <${root.tagName}>")
        }

        // First Placemark that yields coordinates wins. Within one Placemark a LineString is
        // preferred over a Point, and every LineString in a MultiGeometry is concatenated so a
        // track split into several segments still reads as one path.
        val candidates = mutableListOf<RawCoordinate>()
        placemarks@ for (placemark in descendants(root, "Placemark")) {
            for (lineString in descendants(placemark, "LineString")) {
                for (coordinates in descendants(lineString, "coordinates")) {
                    candidates += kmlCoordinates(coordinates.textContent)
                }
            }
            if (candidates.isEmpty()) {
                for (point in descendants(placemark, "Point")) {
                    for (coordinates in descendants(point, "coordinates")) {
                        candidates += kmlCoordinates(coordinates.textContent)
                    }
                }
            }
            if (candidates.isNotEmpty()) break@placemarks
        }

        return RouteFile(
            name = firstDescendantText(root, "name"),
            points = validate(candidates, LABEL_KML),
            format = FORMAT_KML,
        )
    }

    // ---------------------------------------------------------------- export

    /**
     * Writes a GPX 1.1 track.
     *
     * Coordinates are written as given — they are assumed to be WGS84, which is what GPX means. A
     * GCJ02 point passed here would be re-read as WGS84 and land hundreds of metres off.
     */
    fun exportGpx(name: String, points: List<GeoPoint>): String {
        requireExportable(points)
        val safeName = escapeXml(name)
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<gpx version=\"1.1\" creator=\"MobileLocationSpoofing\"")
            append(" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
            if (name.isNotBlank()) {
                append("  <metadata>\n")
                append("    <name>").append(safeName).append("</name>\n")
                append("  </metadata>\n")
            }
            append("  <trk>\n")
            if (name.isNotBlank()) {
                append("    <name>").append(safeName).append("</name>\n")
            }
            append("    <trkseg>\n")
            points.forEach { point ->
                append("      <trkpt lat=\"").append(formatDegrees(point.latitude))
                    .append("\" lon=\"").append(formatDegrees(point.longitude))
                    .append("\"/>\n")
            }
            append("    </trkseg>\n")
            append("  </trk>\n")
            append("</gpx>\n")
        }
    }

    /** Writes a KML 2.2 document: a LineString for the path, a Point for a single position. */
    fun exportKml(name: String, points: List<GeoPoint>): String {
        requireExportable(points)
        val safeName = escapeXml(name)
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<kml xmlns=\"http://www.opengis.net/kml/2.2\">\n")
            append("  <Document>\n")
            if (name.isNotBlank()) {
                append("    <name>").append(safeName).append("</name>\n")
            }
            append("    <Placemark>\n")
            if (name.isNotBlank()) {
                append("      <name>").append(safeName).append("</name>\n")
            }
            if (points.size == 1) {
                append("      <Point>\n")
                append("        <coordinates>").append(kmlCoordinate(points[0]))
                    .append("</coordinates>\n")
                append("      </Point>\n")
            } else {
                append("      <LineString>\n")
                append("        <tessellate>1</tessellate>\n")
                append("        <coordinates>\n")
                points.forEach { point ->
                    append("          ").append(kmlCoordinate(point)).append('\n')
                }
                append("        </coordinates>\n")
                append("      </LineString>\n")
            }
            append("    </Placemark>\n")
            append("  </Document>\n")
            append("</kml>\n")
        }
    }

    // ---------------------------------------------------------------- XML plumbing

    /**
     * Builds a parser that refuses DOCTYPE and never resolves external entities.
     *
     * An imported route file is user-supplied, so the classic XXE payload must die at the parser
     * rather than after it has read `/etc/passwd` into a `<name>`. Every hardening call is applied
     * on a best-effort basis inside its own try/catch: Android's `DocumentBuilderFactory` throws
     * `ParserConfigurationException` for several of these JAXP features and
     * `UnsupportedOperationException` for `setXIncludeAware`/`setAttribute`, and a single
     * unsupported feature must not break every real-device import. The DOCTYPE pre-check in
     * [rejectDoctype] is the platform-independent guard that keeps working when none of these
     * features is honoured.
     */
    private fun newDocumentBuilder(): DocumentBuilder {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isExpandEntityReferences = false
        }
        fun quietly(configure: () -> Unit) {
            try {
                configure()
            } catch (_: Throwable) {
                // Feature not supported by this platform's parser; the DOCTYPE pre-check still holds.
            }
        }
        quietly { factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        quietly { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        quietly { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        quietly { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        quietly { factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        quietly { factory.isXIncludeAware = false }
        quietly { factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "") }
        quietly { factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "") }
        return try {
            factory.newDocumentBuilder()
        } catch (e: Throwable) {
            // A factory that cannot even produce a builder is a real configuration failure, but
            // it must still surface as RouteFileException rather than an unchecked exception.
            throw RouteFileException("无法初始化 XML 解析器：${e.message}")
        }
    }

    /** Untrusted input: a DOCTYPE is never legitimate in GPX/KML, so reject it on every platform. */
    private fun rejectDoctype(content: String) {
        if (content.contains("<!DOCTYPE", ignoreCase = true)) {
            throw RouteFileException("路线文件包含不允许的 DOCTYPE 声明")
        }
    }

    private fun parseDocument(content: String): Document {
        if (content.isBlank()) {
            throw RouteFileException("路线文件内容为空")
        }
        rejectDoctype(content)
        val builder = newDocumentBuilder()
        return try {
            builder.parse(InputSource(StringReader(content)))
        } catch (e: RouteFileException) {
            throw e
        } catch (e: SAXException) {
            throw RouteFileException("路线文件不是合法的 XML：${e.message}")
        } catch (e: IOException) {
            throw RouteFileException("读取路线文件失败：${e.message}")
        } catch (e: Exception) {
            // Some parsers throw a runtime exception for malformed input; normalise it so callers
            // only ever have to catch RouteFileException.
            throw RouteFileException("解析路线文件失败：${e.message}")
        }
    }

    private fun rootOf(content: String, expectedFormat: String): Element {
        val label = if (expectedFormat == FORMAT_GPX) LABEL_GPX else LABEL_KML
        val document = parseDocument(content)
        return document.documentElement ?: throw RouteFileException("$label 内容为空：缺少根元素")
    }

    /**
     * Finds the format of the root element without trusting anything before it.
     *
     * A GPX export usually starts with an XML declaration and may start with comments, so the naive
     * "does the text contain `<kml`" test is both order-sensitive and fooled by a `<name>` that
     * mentions the other format. This walks the prolog properly.
     */
    private fun sniffFormat(content: String): String {
        var index = 0
        while (index < content.length) {
            val lt = content.indexOf('<', index)
            if (lt < 0) break
            when {
                content.startsWith("<?", lt) -> {
                    val end = content.indexOf("?>", lt)
                    if (end < 0) break
                    index = end + 2
                }
                content.startsWith("<!--", lt) -> {
                    val end = content.indexOf("-->", lt)
                    if (end < 0) break
                    index = end + 3
                }
                content.startsWith("<!", lt) -> {
                    val end = content.indexOf('>', lt)
                    if (end < 0) break
                    index = end + 1
                }
                else -> {
                    var end = lt + 1
                    while (end < content.length && isTagNameChar(content[end])) end++
                    val tag = content.substring(lt + 1, end)
                    val name = tag.substringAfterLast(':')
                    return when {
                        name.equals(FORMAT_GPX, ignoreCase = true) -> FORMAT_GPX
                        name.equals(FORMAT_KML, ignoreCase = true) -> FORMAT_KML
                        else -> throw RouteFileException("不支持的路线文件格式：根元素 <$tag> 既不是 GPX 也不是 KML")
                    }
                }
            }
        }
        throw RouteFileException("不支持的路线文件格式：内容为空或没有 XML 根元素")
    }

    private fun isTagNameChar(c: Char): Boolean =
        c.isLetterOrDigit() || c == '_' || c == '-' || c == '.' || c == ':'

    private fun localName(element: Element): String = element.tagName.substringAfterLast(':')

    /** All descendants of [root] named [wantName], in document order. */
    private fun descendants(root: Element, wantName: String): List<Element> {
        val found = mutableListOf<Element>()
        collect(root, wantName, found)
        return found
    }

    private fun collect(parent: Element, wantName: String, out: MutableList<Element>) {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node is Element) {
                if (localName(node).equals(wantName, ignoreCase = true)) out += node
                collect(node, wantName, out)
            }
        }
    }

    private fun firstDescendant(root: Element, wantName: String): Element? =
        descendants(root, wantName).firstOrNull()

    private fun firstDescendantText(root: Element, wantName: String): String? =
        firstDescendant(root, wantName)?.textContent?.trim()?.takeIf { it.isNotEmpty() }

    // ---------------------------------------------------------------- coordinates

    private data class RawCoordinate(val latitude: Double, val longitude: Double)

    private fun gpxCoordinate(element: Element, index: Int): RawCoordinate {
        val latText = element.getAttribute("lat").orEmpty()
        val lonText = element.getAttribute("lon").orEmpty()
        if (latText.isBlank() || lonText.isBlank()) {
            throw RouteFileException("GPX 第 ${index + 1} 个轨迹点缺少 lat/lon 属性")
        }
        return RawCoordinate(
            latitude = parseDouble(latText, "GPX 第 ${index + 1} 个轨迹点的纬度"),
            longitude = parseDouble(lonText, "GPX 第 ${index + 1} 个轨迹点的经度"),
        )
    }

    /**
     * Parses KML `<coordinates>` text.
     *
     * KML order is longitude,latitude[,altitude] — the opposite of GPX attributes and of every
     * human-facing map picker. Swapping them here would put a Beijing route somewhere off the coast
     * of Somalia, so this is asserted by tests rather than trusted to comments.
     */
    private fun kmlCoordinates(text: String): List<RawCoordinate> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        return trimmed.split(WHITESPACE).mapNotNull { token ->
            if (token.isEmpty()) return@mapNotNull null
            val parts = token.split(',')
            if (parts.size < 2) {
                throw RouteFileException("KML 坐标格式错误：\"$token\" 应为 \"经度,纬度[,海拔]\"")
            }
            // Longitude first — see above.
            val longitude = parseDouble(parts[0].trim(), "KML 坐标的经度（\"$token\"）")
            val latitude = parseDouble(parts[1].trim(), "KML 坐标的纬度（\"$token\"）")
            RawCoordinate(latitude = latitude, longitude = longitude)
        }
    }

    private fun parseDouble(text: String, what: String): Double =
        text.trim().toDoubleOrNull()
            ?: throw RouteFileException("$what 不是有效数字：\"$text\"")

    private fun validate(candidates: List<RawCoordinate>, label: String): List<GeoPoint> {
        if (candidates.isEmpty()) {
            throw RouteFileException("$label 文件中没有可用的坐标点")
        }
        if (candidates.size > MAX_POINTS) {
            throw RouteFileException("$label 文件包含 ${candidates.size} 个坐标点，超过上限 $MAX_POINTS")
        }
        return candidates.mapIndexed { index, raw ->
            val lat = raw.latitude
            val lon = raw.longitude
            if (!lat.isFinite() || !lon.isFinite()) {
                throw RouteFileException(
                    "$label 第 ${index + 1} 个坐标不是有限数值：($lat, $lon)",
                )
            }
            if (lat < -90.0 || lat > 90.0) {
                throw RouteFileException(
                    "$label 第 ${index + 1} 个坐标的纬度 $lat 超出 [-90, 90]",
                )
            }
            if (lon < -180.0 || lon > 180.0) {
                throw RouteFileException(
                    "$label 第 ${index + 1} 个坐标的经度 $lon 超出 [-180, 180]",
                )
            }
            GeoPoint(latitude = lat, longitude = lon, coordType = CoordType.WGS84)
        }
    }

    // ---------------------------------------------------------------- export helpers

    private fun requireExportable(points: List<GeoPoint>) {
        require(points.isNotEmpty()) { "route needs at least one point to export" }
        require(points.size <= MAX_POINTS) {
            "route has ${points.size} points, more than the $MAX_POINTS limit"
        }
        require(points.all { it.latitude.isFinite() && it.longitude.isFinite() }) {
            "route contains non-finite coordinates; a NaN cannot be written to a coordinate file"
        }
    }

    /**
     * Eight decimals is ~1 mm, far finer than any saved route needs, and it keeps the text plain
     * decimal instead of the scientific notation `Double.toString` produces for tiny values.
     */
    private fun formatDegrees(value: Double): String = String.format(Locale.ROOT, "%.8f", value)

    private fun kmlCoordinate(point: GeoPoint): String =
        "${formatDegrees(point.longitude)},${formatDegrees(point.latitude)},0"

    private fun escapeXml(value: String): String = buildString {
        value.forEach { c ->
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(c)
            }
        }
    }
}
