package com.snake.mobilespoofing

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.snake.mobilespoofing.core.geo.RouteFileCodec
import com.snake.mobilespoofing.core.geo.RouteFileException
import com.snake.mobilespoofing.core.model.CoordType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Proves the GPX/KML codec actually parses on Android's real `DocumentBuilderFactory`.
 *
 * The JVM test runs against the JDK parser, which supports every JAXP hardening feature; Android's
 * parser rejects several of them. Before the fix, applying those features unconditionally threw
 * `ParserConfigurationException`/`UnsupportedOperationException` on every device import.
 */
@RunWith(AndroidJUnit4::class)
class RouteFileCodecAndroidTest {

    @Test
    fun gpxParsesWithAndroidParser() {
        val gpx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="android-test" xmlns="http://www.topografix.com/GPX/1/1">
              <trk>
                <name>设备路线</name>
                <trkseg>
                  <trkpt lat="39.9042" lon="116.4074"/>
                  <trkpt lat="39.9142" lon="116.4174"/>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent()

        val file = RouteFileCodec.parseGpx(gpx)
        assertEquals("设备路线", file.name)
        assertEquals(2, file.points.size)
        assertEquals(39.9042, file.points[0].latitude, 1e-9)
        assertEquals(116.4174, file.points[1].longitude, 1e-9)
        assertTrue(file.points.all { it.coordType == CoordType.WGS84 })
    }

    @Test
    fun kmlParsesWithAndroidParser() {
        val kml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <kml xmlns="http://www.opengis.net/kml/2.2">
              <Document>
                <Placemark>
                  <LineString>
                    <coordinates>
                      116.4074,39.9042,0
                      116.4174,39.9142,0
                    </coordinates>
                  </LineString>
                </Placemark>
              </Document>
            </kml>
        """.trimIndent()

        val file = RouteFileCodec.parseKml(kml)
        assertEquals(2, file.points.size)
        // KML is longitude-first: latitude is the second number.
        assertEquals(39.9042, file.points[0].latitude, 1e-9)
        assertEquals(116.4074, file.points[0].longitude, 1e-9)
    }

    @Test
    fun doctypeIsRejectedOnDevice() {
        val xxe = "<?xml version=\"1.0\"?><!DOCTYPE gpx><gpx><trk><trkseg>" +
            "<trkpt lat=\"1.0\" lon=\"2.0\"/></trkseg></trk></gpx>"
        val error = runCatching { RouteFileCodec.parseGpx(xxe) }.exceptionOrNull()
        assertTrue("expected RouteFileException, got $error", error is RouteFileException)
    }
}
