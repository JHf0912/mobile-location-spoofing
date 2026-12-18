package com.snake.mobilespoofing.core.geo

import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteFileCodecTest {

    // ---------------------------------------------------------------- GPX

    @Test
    fun `gpx trk is read with its name and WGS84 points`() {
        val file = RouteFileCodec.parse(
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
              <trk>
                <name>晨跑路线</name>
                <trkseg>
                  <trkpt lat="39.9042" lon="116.4074"/>
                  <trkpt lat="39.9052" lon="116.4074"><ele>50</ele></trkpt>
                  <trkpt lat="39.9062" lon="116.4084"/>
                </trkseg>
              </trk>
            </gpx>
            """.trimIndent(),
        )

        assertEquals("gpx", file.format)
        assertEquals("晨跑路线", file.name)
        assertEquals(3, file.points.size)
        assertEquals(39.9042, file.points[0].latitude, 1e-9)
        assertEquals(116.4074, file.points[0].longitude, 1e-9)
        assertEquals(39.9052, file.points[1].latitude, 1e-9)
        assertEquals(39.9062, file.points[2].latitude, 1e-9)
        assertTrue(file.points.all { it.coordType == CoordType.WGS84 })
    }

    @Test
    fun `gpx metadata name comes first`() {
        val file = RouteFileCodec.parseGpx(
            """
            <gpx><metadata><name>元数据名</name></metadata>
              <trk><name>轨迹名</name><trkseg><trkpt lat="30.0" lon="120.0"/></trkseg></trk>
            </gpx>
            """.trimIndent(),
        )
        assertEquals("元数据名", file.name)
    }

    @Test
    fun `gpx rte is the fallback when there is no trkpt`() {
        val file = RouteFileCodec.parseGpx(
            """
            <gpx>
              <rte>
                <name>步行</name>
                <rtept lat="30.0" lon="120.0"/>
                <rtept lat="30.1" lon="120.1"/>
              </rte>
            </gpx>
            """.trimIndent(),
        )
        assertEquals("步行", file.name)
        assertEquals(2, file.points.size)
        assertEquals(30.1, file.points[1].latitude, 1e-9)
        assertEquals(120.1, file.points[1].longitude, 1e-9)
    }

    @Test
    fun `gpx wpt is the fallback when there is neither trk nor rte`() {
        val file = RouteFileCodec.parseGpx(
            """
            <gpx>
              <wpt lat="30.0" lon="120.0"><name>一</name></wpt>
              <wpt lat="30.1" lon="120.1"/>
            </gpx>
            """.trimIndent(),
        )
        assertEquals(2, file.points.size)
        assertEquals(30.0, file.points[0].latitude, 1e-9)
        assertEquals("一", file.name)
    }

    @Test
    fun `a gpx without any point is rejected`() {
        val e = runCatching { RouteFileCodec.parseGpx("<gpx><trk><trkseg/></trk></gpx>") }.exceptionOrNull()
        assertTrue(e is RouteFileException)
    }

    @Test
    fun `a gpx point missing lat is rejected`() {
        val e = runCatching { RouteFileCodec.parseGpx("<gpx><trk><trkseg><trkpt lon=\"120.0\"/></trkseg></trk></gpx>") }
            .exceptionOrNull()
        assertTrue(e is RouteFileException)
    }

    @Test
    fun `a gpx non-numeric latitude is rejected`() {
        val e = runCatching {
            RouteFileCodec.parseGpx("<gpx><trk><trkseg><trkpt lat=\"abc\" lon=\"120.0\"/></trkseg></trk></gpx>")
        }.exceptionOrNull()
        assertTrue(e is RouteFileException)
    }

    // ---------------------------------------------------------------- KML

    @Test
    fun `kml LineString coordinates are lon,lat and may span newlines`() {
        val file = RouteFileCodec.parse(
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <kml xmlns="http://www.opengis.net/kml/2.2">
              <Document>
                <name>KML 路线</name>
                <Placemark>
                  <name>轨迹</name>
                  <LineString>
                    <tessellate>1</tessellate>
                    <coordinates>
                      116.4074,39.9042,0
                      116.4174,39.9142,0
                      116.4274,39.9242,0
                    </coordinates>
                  </LineString>
                </Placemark>
              </Document>
            </kml>
            """.trimIndent(),
        )

        assertEquals("kml", file.format)
        assertEquals("KML 路线", file.name)
        assertEquals(3, file.points.size)
        // Order is longitude first in KML text: latitude must be the SECOND number.
        assertEquals(39.9042, file.points[0].latitude, 1e-9)
        assertEquals(116.4074, file.points[0].longitude, 1e-9)
        assertEquals(39.9142, file.points[1].latitude, 1e-9)
        assertEquals(116.4174, file.points[1].longitude, 1e-9)
        assertEquals(39.9242, file.points[2].latitude, 1e-9)
        assertTrue(file.points.all { it.coordType == CoordType.WGS84 })
    }

    @Test
    fun `kml Point coordinates are accepted`() {
        val file = RouteFileCodec.parseKml(
            "<kml><Placemark><Point><coordinates>116.4074,39.9042</coordinates></Point></Placemark></kml>",
        )
        assertEquals(1, file.points.size)
        assertEquals(39.9042, file.points[0].latitude, 1e-9)
        assertEquals(116.4074, file.points[0].longitude, 1e-9)
    }

    @Test
    fun `kml with several LineStrings in one placemark is read as one path`() {
        val file = RouteFileCodec.parseKml(
            """
            <kml><Placemark><MultiGeometry>
              <LineString><coordinates>116.40,39.90 116.41,39.91</coordinates></LineString>
              <LineString><coordinates>116.42,39.92 116.43,39.93</coordinates></LineString>
            </MultiGeometry></Placemark></kml>
            """.trimIndent(),
        )
        assertEquals(4, file.points.size)
        assertEquals(39.93, file.points[3].latitude, 1e-9)
        assertEquals(116.43, file.points[3].longitude, 1e-9)
    }

    @Test
    fun `a kml without a usable placemark is rejected`() {
        val e = runCatching { RouteFileCodec.parseKml("<kml><Document><name>空</name></Document></kml>") }
            .exceptionOrNull()
        assertTrue(e is RouteFileException)
    }

    @Test
    fun `a kml coordinate with a bad tuple is rejected`() {
        val e = runCatching {
            RouteFileCodec.parseKml("<kml><Placemark><LineString><coordinates>116.4</coordinates></LineString></Placemark></kml>")
        }.exceptionOrNull()
        assertTrue(e is RouteFileException)
    }

    // ---------------------------------------------------------------- sniffing & malformed input

    @Test
    fun `parse sniffs the root element case-insensitively`() {
        val kml = RouteFileCodec.parse(
            "<?xml version=\"1.0\"?><!-- c --><KML><Placemark><Point><coordinates>116.4,39.9</coordinates></Point></Placemark></KML>",
        )
        assertEquals("kml", kml.format)
        assertEquals(1, kml.points.size)

        val gpx = RouteFileCodec.parse(
            "<GPX><trk><trkseg><trkpt lat=\"39.9\" lon=\"116.4\"/></trkseg></trk></GPX>",
        )
        assertEquals("gpx", gpx.format)
    }

    @Test
    fun `malformed xml is a RouteFileException`() {
        val e = runCatching { RouteFileCodec.parse("<gpx><trk><trkseg><trkpt lat=\"39.9\" lon=\"116.4\"/>") }
            .exceptionOrNull()
        assertTrue("expected RouteFileException but got $e", e is RouteFileException)
    }

    @Test
    fun `empty content is a RouteFileException`() {
        val e = runCatching { RouteFileCodec.parse("   \n ") }.exceptionOrNull()
        assertTrue(e is RouteFileException)
    }

    @Test
    fun `an unknown root element is unsupported`() {
        val e = runCatching { RouteFileCodec.parse("<html><body>hi</body></html>") }.exceptionOrNull()
        assertTrue(e is RouteFileException)
    }

    @Test
    fun `a doctype is rejected instead of resolving external entities`() {
        val xxe = """
            <?xml version="1.0"?>
            <!DOCTYPE gpx [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <gpx><trk><trkseg><trkpt lat="39.9" lon="116.4"/></trkseg></trk></gpx>
        """.trimIndent()
        val e = runCatching { RouteFileCodec.parse(xxe) }.exceptionOrNull()
        assertTrue("DOCTYPE must not be parsed: $e", e is RouteFileException)
    }

    @Test
    fun `a doctype is rejected regardless of case and before sniffing`() {
        val lowercase = """
            <?xml version="1.0"?>
            <!doctype gpx>
            <gpx><trk><trkseg><trkpt lat="39.9" lon="116.4"/></trkseg></trk></gpx>
        """.trimIndent()
        assertTrue(
            runCatching { RouteFileCodec.parse(lowercase) }.exceptionOrNull() is RouteFileException,
        )

        // parseGpx / parseKml are public entry points too: a DOCTYPE there must also be rejected.
        assertTrue(
            runCatching {
                RouteFileCodec.parseGpx("<!DOCTYPE gpx><gpx><wpt lat=\"1\" lon=\"2\"/></gpx>")
            }.exceptionOrNull() is RouteFileException,
        )
        assertTrue(
            runCatching {
                RouteFileCodec.parseKml(
                    "<!DOCTYPE kml><kml><Placemark><Point><coordinates>1,2</coordinates></Point></Placemark></kml>",
                )
            }.exceptionOrNull() is RouteFileException,
        )
    }

    // ---------------------------------------------------------------- validation

    @Test
    fun `an out-of-range latitude is rejected`() {
        val e = runCatching {
            RouteFileCodec.parseGpx("<gpx><trk><trkseg><trkpt lat=\"91.0\" lon=\"116.4\"/></trkseg></trk></gpx>")
        }.exceptionOrNull()
        assertTrue(e is RouteFileException)
        assertTrue(e!!.message!!.contains("纬度"))
    }

    @Test
    fun `an out-of-range longitude is rejected`() {
        val e = runCatching {
            RouteFileCodec.parseKml("<kml><Placemark><Point><coordinates>181.0,39.9</coordinates></Point></Placemark></kml>")
        }.exceptionOrNull()
        assertTrue(e is RouteFileException)
        assertTrue(e!!.message!!.contains("经度"))
    }

    @Test
    fun `non-finite coordinates are rejected`() {
        val e = runCatching {
            RouteFileCodec.parseGpx("<gpx><trk><trkseg><trkpt lat=\"NaN\" lon=\"116.4\"/></trkseg></trk></gpx>")
        }.exceptionOrNull()
        assertTrue(e is RouteFileException)
    }

    @Test
    fun `more than 500 points is rejected`() {
        val points = buildString {
            append("<gpx><trk><trkseg>")
            repeat(RouteFileCodec.MAX_POINTS + 1) { i ->
                append("<trkpt lat=\"${30.0 + i * 0.0001}\" lon=\"120.0\"/>")
            }
            append("</trkseg></trk></gpx>")
        }
        val e = runCatching { RouteFileCodec.parseGpx(points) }.exceptionOrNull()
        assertTrue(e is RouteFileException)
        assertTrue(e!!.message!!.contains("500"))
    }

    @Test
    fun `exactly 500 points is accepted`() {
        val points = buildString {
            append("<gpx><trk><trkseg>")
            repeat(RouteFileCodec.MAX_POINTS) { i ->
                append("<trkpt lat=\"${30.0 + i * 0.0001}\" lon=\"120.0\"/>")
            }
            append("</trkseg></trk></gpx>")
        }
        assertEquals(RouteFileCodec.MAX_POINTS, RouteFileCodec.parseGpx(points).points.size)
    }

    // ---------------------------------------------------------------- export round trips

    private fun wgs84(lat: Double, lon: Double) = GeoPoint(lat, lon, CoordType.WGS84)

    @Test
    fun `exportGpx round trips through parse`() {
        val points = listOf(wgs84(39.9042, 116.4074), wgs84(39.9142, 116.4174), wgs84(39.9242, 116.4274))
        val xml = RouteFileCodec.exportGpx("晨跑 & <测试>", points)
        assertTrue(xml.contains("<gpx"))
        assertTrue(xml.contains("version=\"1.1\""))

        val back = RouteFileCodec.parse(xml)
        assertEquals("gpx", back.format)
        assertEquals("晨跑 & <测试>", back.name)
        assertEquals(points.size, back.points.size)
        points.indices.forEach { i ->
            assertEquals(points[i].latitude, back.points[i].latitude, 1e-6)
            assertEquals(points[i].longitude, back.points[i].longitude, 1e-6)
            assertEquals(CoordType.WGS84, back.points[i].coordType)
        }
    }

    @Test
    fun `exportGpx writes trkpt lat and lon attributes`() {
        val xml = RouteFileCodec.exportGpx("n", listOf(wgs84(39.9042, 116.4074)))
        assertTrue(xml.contains("trkpt lat=\"39.9042"))
        assertTrue(xml.contains("lon=\"116.4074"))
        assertTrue(xml.contains("<trkseg>"))
    }

    @Test
    fun `exportKml round trips through parse`() {
        val points = listOf(wgs84(39.9042, 116.4074), wgs84(39.9142, 116.4174), wgs84(39.9242, 116.4274))
        val xml = RouteFileCodec.exportKml("我的路线 & <b>", points)
        assertTrue(xml.contains("<kml"))

        val back = RouteFileCodec.parse(xml)
        assertEquals("kml", back.format)
        assertEquals("我的路线 & <b>", back.name)
        assertEquals(points.size, back.points.size)
        points.indices.forEach { i ->
            assertEquals(points[i].latitude, back.points[i].latitude, 1e-6)
            assertEquals(points[i].longitude, back.points[i].longitude, 1e-6)
        }
        assertNotNull(back.name)
    }

    @Test
    fun `exportKml writes coordinates longitude first`() {
        val xml = RouteFileCodec.exportKml("n", listOf(wgs84(39.9042, 116.4074), wgs84(39.9142, 116.4174)))
        val start = xml.indexOf("<coordinates>") + "<coordinates>".length
        val text = xml.substring(start, xml.indexOf("</coordinates>", start)).trim()
        assertTrue("was: $text", text.startsWith("116.4074"))
    }

    @Test
    fun `exportKml of a single point round trips through the Point branch`() {
        val points = listOf(wgs84(39.9042, 116.4074))
        val back = RouteFileCodec.parse(RouteFileCodec.exportKml("单点", points))
        assertEquals(1, back.points.size)
        assertEquals(39.9042, back.points[0].latitude, 1e-6)
        assertEquals(116.4074, back.points[0].longitude, 1e-6)
    }

    @Test
    fun `export with a blank name leaves the name null when parsed back`() {
        val back = RouteFileCodec.parse(RouteFileCodec.exportGpx("  ", listOf(wgs84(39.9, 116.4), wgs84(39.91, 116.41))))
        assertNull(back.name)
    }

    @Test
    fun `export refuses an empty point list`() {
        val e = runCatching { RouteFileCodec.exportGpx("x", emptyList()) }.exceptionOrNull()
        assertTrue(e is IllegalArgumentException)
    }
}
