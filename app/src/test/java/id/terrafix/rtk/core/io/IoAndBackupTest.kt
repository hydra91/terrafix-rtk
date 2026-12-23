package id.terrafix.rtk.core.io

import id.terrafix.rtk.data.local.LineArcEntity
import id.terrafix.rtk.data.local.SurveyPointEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class IoAndBackupTest {

    @Test
    fun csvHandlesBomSemicolonAndBlankLines() {
        val raw = "\uFEFFName;North;East;Elev;Code\r\nBM01;9314200.123;700123.456;15.250;BM\r\n\r\n"
        val pts = CsvCodec.importPoints(raw, CsvFormatConfig(delimiter = ';', hasHeader = true))
        assertEquals(1, pts.size)
        assertEquals("BM01", pts[0].name)
        assertEquals(9314200.123, pts[0].north, 1e-6)
        assertEquals(700123.456, pts[0].east, 1e-6)
        assertEquals(15.250, pts[0].elev, 1e-6)
        assertEquals("BM", pts[0].code)
    }

    @Test
    fun dxfRoundTripPreservesPointsPolylinesAndLayers() {
        val pts = listOf(
            SurveyPointEntity(projectId = 1, name = "P1", north = 100.0, east = 200.0, elev = 10.0, layerName = "Batas"),
            SurveyPointEntity(projectId = 1, name = "P2", north = 120.0, east = 230.0, elev = 11.5, layerName = "Batas")
        )
        val lines = listOf(
            LineArcEntity(projectId = 1, name = "L1", verticesSerialized = "100.0,200.0,10.0;120.0,230.0,11.5", layerName = "Jalan")
        )
        val dxf = DxfCodec.export(pts, lines)
        val parsed = DxfCodec.parse(dxf)
        assertEquals(2, parsed.points.size)
        assertEquals(1, parsed.polylines.size)
        assertTrue("Batas" in parsed.layers)
        assertEquals(200.0, parsed.points[0].east, 1e-4)
        assertEquals(100.0, parsed.points[0].north, 1e-4)
    }

    @Test
    fun kmlAndGeoJsonRoundTripWgs84() {
        val pts = listOf(
            SurveyPointEntity(projectId = 1, name = "P1", rawLat = -6.200123, rawLon = 106.816789, rawEllipH = 42.5, north = 814431.0, east = 235048.0, elev = 40.0)
        )
        val kml = KmlGeoJsonCodec.exportKml("TestProj", pts, emptyList())
        val parsedKml = KmlGeoJsonCodec.parseKml(kml)
        assertEquals(1, parsedKml.size)
        assertEquals(-6.200123, parsedKml[0].latDeg, 1e-6)
        assertEquals(106.816789, parsedKml[0].lonDeg, 1e-6)

        val geo = KmlGeoJsonCodec.exportGeoJson(pts, emptyList())
        val parsedGeo = KmlGeoJsonCodec.parseGeoJson(geo)
        assertEquals(1, parsedGeo.size)
        assertEquals(-6.200123, parsedGeo[0].latDeg, 1e-6)
    }

    @Test
    fun backupZipRoundTripAndCorruptArchiveRejection() {
        val snap = DeploymentSnapshot(
            schemaVersion = 1,
            exportedAtIso = "2026-12-23T12:00:00Z",
            projectsJson = "[{\"name\":\"P1\"}]",
            pointsJson = "[]",
            linesJson = "[]",
            codesJson = "[]",
            ntripJson = "[]",
            receiversJson = "[]",
            settingsJson = "{}"
        )
        val baos = ByteArrayOutputStream()
        BackupManager.writeZip(snap, baos)
        val ok = BackupManager.readAndValidateZip(ByteArrayInputStream(baos.toByteArray()))
        assertTrue(ok.isSuccess)
        assertEquals(snap.projectsJson, ok.getOrThrow().projectsJson)

        val bad = BackupManager.readAndValidateZip(ByteArrayInputStream("NOT_A_ZIP".toByteArray()))
        assertTrue(bad.isFailure)
    }
}
