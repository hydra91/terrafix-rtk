package id.terrafix.rtk.ui.survey

import id.terrafix.rtk.core.geodesy.CrsPresets
import id.terrafix.rtk.core.geodesy.GridCoord
import id.terrafix.rtk.core.io.DxfCodec
import id.terrafix.rtk.data.local.LineArcEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapViewportAndDxfPerfTest {

    @Test
    fun tileGridPlanNeverExceedsCacheBudgetOnHighDpiTallPhone() {
        // Reproduces ROG Phone 9 FE (1080x2400, density 2.625) zoomed out on a 257-parcel village DXF
        val scales = listOf(0.05f, 0.15f, 0.5f, 1.5f, 4f, 20f, 120f)
        for (scale in scales) {
            val plan = MapViewportMath.computeTileGridPlan(
                latDeg = -8.46,
                lonDeg = 118.73,
                scalePxPerMeter = scale,
                widthPx = 1080f,
                heightPx = 2400f,
                density = 2.625f
            )
            assertTrue(
                "Scale $scale requested ${plan.totalTiles} tiles (zoom=${plan.zoom}, tilePx=${plan.tilePx}), exceeding safe cache budget 48",
                plan.totalTiles in 1..48
            )
            assertTrue("Zoom ${plan.zoom} should be in 5..19", plan.zoom in 5..19)
        }
    }

    @Test
    fun parsedLineGeometryPrecomputesBoundsAndCullsOffscreenParcels() {
        val lines = (0 until 300).map { i ->
            val n0 = 564_000.0 + (i % 30) * 20.0
            val e0 = 225_000.0 + (i / 30) * 20.0
            val verts = listOf(
                GridCoord(n0, e0, 0.0),
                GridCoord(n0 + 15.0, e0, 0.0),
                GridCoord(n0 + 15.0, e0 + 15.0, 0.0),
                GridCoord(n0, e0 + 15.0, 0.0)
            )
            LineArcEntity(
                id = i.toLong() + 1,
                projectId = 1L,
                name = "DXF_BIDANG_${i + 1}",
                layerName = "BIDANG",
                isClosedPolygon = true,
                verticesSerialized = DxfCodec.serializeVertices(verts)
            )
        }

        val parsed = MapViewportMath.parseLines(lines)
        assertEquals(300, parsed.size)

        // Small viewport covering only ~2x2 parcels around (564000..564040, 225000..225040)
        val visible = parsed.filter { it.intersects(563_995.0, 564_040.0, 224_995.0, 225_040.0) }
        assertTrue("Expected culling to keep small subset, got ${visible.size}", visible.size in 4..12)
        assertFalse(parsed.last().intersects(563_995.0, 564_040.0, 224_995.0, 225_040.0))
    }

    @Test
    fun diagnoseCrsMismatchDetectsUtmInTm3AndLocalCadAndAcceptsValidBimaTm3() {
        val tm3502 = CrsPresets.tm3Indonesia("50.2")
        val utm50s = CrsPresets.utm(50, south = true)

        // Valid Bima BPN TM-3 50.2 coordinates (-8.46, 118.73 -> N~564,500 E~225,300)
        assertNull(MapViewportMath.diagnoseCrsMismatch(GridCoord(564_500.0, 225_300.0, 10.0), tm3502))

        // UTM 50S coordinates loaded while TM-3 50.2 is active -> warns UTM mismatch
        val utmInTm3 = MapViewportMath.diagnoseCrsMismatch(GridCoord(9_064_500.0, 690_500.0, 10.0), tm3502)
        assertNotNull(utmInTm3)
        assertTrue(utmInTm3!!.contains("UTM", ignoreCase = true))

        // Local CAD (0..500m) loaded while TM-3 50.2 is active -> warns Local CAD
        val localInTm3 = MapViewportMath.diagnoseCrsMismatch(GridCoord(250.0, 180.0, 0.0), tm3502)
        assertNotNull(localInTm3)
        assertTrue(localInTm3!!.contains("lokal", ignoreCase = true))

        // TM-3 BPN coordinates loaded while UTM 50S is active -> warns TM-3 mismatch
        val tm3InUtm = MapViewportMath.diagnoseCrsMismatch(GridCoord(564_500.0, 225_300.0, 10.0), utm50s)
        assertNotNull(tm3InUtm)
        assertTrue(tm3InUtm!!.contains("TM-3", ignoreCase = true))
    }

    @Test
    fun dxfCodecParsesLegacyR12PolylineVertexSeqend() {
        val legacyDxf = """
            0
            SECTION
            2
            ENTITIES
            0
            POLYLINE
            8
            BIDANG_LAMA
            70
            1
            0
            VERTEX
            8
            BIDANG_LAMA
            10
            225000.0
            20
            564000.0
            0
            VERTEX
            8
            BIDANG_LAMA
            10
            225020.0
            20
            564000.0
            0
            VERTEX
            8
            BIDANG_LAMA
            10
            225020.0
            20
            564030.0
            0
            SEQEND
            0
            ENDSEC
            0
            EOF
        """.trimIndent()

        val doc = DxfCodec.parse(legacyDxf)
        assertEquals(1, doc.polylines.size)
        assertTrue(doc.polylines[0].closed)
        assertEquals("BIDANG_LAMA", doc.polylines[0].layer)
        assertEquals(3, doc.polylines[0].vertices.size)
        assertEquals(564030.0, doc.polylines[0].vertices[2].north, 1e-4)
        assertEquals(225020.0, doc.polylines[0].vertices[2].east, 1e-4)
    }

    @Test
    fun parentTileCropComputesExactQuadrantForZoomFallback() {
        // Tile (z=17, tx=108545, ty=68813) sits in bottom-right quadrant of (z=16, tx=54272, ty=34406)
        val crop1 = MapViewportMath.parentTileCrop(z = 17, tx = 108545, ty = 68813, deltaZ = 1, tileSizePx = 256)
        assertNotNull(crop1)
        assertEquals(16, crop1!!.parentZ)
        assertEquals(54272, crop1.parentTx)
        assertEquals(34406, crop1.parentTy)
        assertEquals(128, crop1.srcX)
        assertEquals(128, crop1.srcY)
        assertEquals(128, crop1.srcSize)

        // 2 levels up (deltaZ=2 -> 64px quadrant)
        val crop2 = MapViewportMath.parentTileCrop(z = 17, tx = 108545, ty = 68813, deltaZ = 2, tileSizePx = 256)
        assertNotNull(crop2)
        assertEquals(15, crop2!!.parentZ)
        assertEquals(27136, crop2.parentTx)
        assertEquals(17203, crop2.parentTy)
        assertEquals(64, crop2.srcX)
        assertEquals(64, crop2.srcY)
        assertEquals(64, crop2.srcSize)
    }

    @Test
    fun classifiesMeasuredGnssVsImportedPointsEvenForWgs84Kml() {
        val measured = id.terrafix.rtk.data.local.SurveyPointEntity(
            projectId = 1L, name = "PT1", pointType = "SURVEY", isMeasuredGnss = true, fixQuality = "FIXED"
        )
        val csvImported = id.terrafix.rtk.data.local.SurveyPointEntity(
            projectId = 1L, name = "CSV1", pointType = "INPUT", isMeasuredGnss = false, fixQuality = "IMPORT"
        )
        val kmlImported = id.terrafix.rtk.data.local.SurveyPointEntity(
            projectId = 1L, name = "KML1", pointType = "INPUT", isMeasuredGnss = true, fixQuality = "IMPORT"
        )
        val dxfCorner = id.terrafix.rtk.data.local.SurveyPointEntity(
            projectId = 1L, name = "DXF_S1", pointType = "IMPORT", isMeasuredGnss = false, fixQuality = "IMPORT"
        )
        assertEquals(PointOrigin.MEASURED_GNSS, MapViewportMath.classifyPointOrigin(measured))
        assertEquals(PointOrigin.IMPORTED, MapViewportMath.classifyPointOrigin(csvImported))
        assertEquals(PointOrigin.IMPORTED, MapViewportMath.classifyPointOrigin(kmlImported))
        assertEquals(PointOrigin.IMPORTED, MapViewportMath.classifyPointOrigin(dxfCorner))
    }

    @Test
    fun extractsUniqueParcelCornersAndClosedSegmentsForStakeout() {
        // Two adjacent 10x10m parcels sharing 2 boundary corners -> 8 raw vertices, 6 unique corners
        val p1 = LineArcEntity(
            id = 1L, projectId = 1L, name = "DXF_BIDANG_1", layerName = "BIDANG", isClosedPolygon = true,
            verticesSerialized = DxfCodec.serializeVertices(
                listOf(
                    GridCoord(564000.0, 225000.0, 0.0),
                    GridCoord(564010.0, 225000.0, 0.0),
                    GridCoord(564010.0, 225010.0, 0.0),
                    GridCoord(564000.0, 225010.0, 0.0)
                )
            )
        )
        val p2 = LineArcEntity(
            id = 2L, projectId = 1L, name = "DXF_BIDANG_2", layerName = "BIDANG", isClosedPolygon = true,
            verticesSerialized = DxfCodec.serializeVertices(
                listOf(
                    GridCoord(564000.0, 225010.005, 0.0), // shared corner within 2cm
                    GridCoord(564010.0, 225010.005, 0.0), // shared corner within 2cm
                    GridCoord(564010.0, 225020.0, 0.0),
                    GridCoord(564000.0, 225020.0, 0.0)
                )
            )
        )
        val parsed = MapViewportMath.parseLines(listOf(p1, p2))
        val uniqueCorners = MapViewportMath.extractUniqueParcelCorners(parsed, toleranceMeters = 0.02)
        assertEquals(6, uniqueCorners.size)

        // Closed 4-vertex parcel must produce 4 boundary segments (including closing edge 4->1)
        val segs = MapViewportMath.parcelSegments(parsed[0])
        assertEquals(4, segs.size)
        assertEquals(10.0, segs[3].lengthMeters, 1e-3)
    }
}
