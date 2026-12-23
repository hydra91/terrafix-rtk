package id.terrafix.rtk.core.geodesy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

class GeodesyEngineTest {

    @Test
    fun jakartaTm3Zone48_2ForwardAndInverseRoundTripSubMillimeter() {
        val crs = CrsPresets.tm3Indonesia("48.2")
        assertEquals(106.5, crs.centralMeridianDeg, 1e-9)
        assertEquals(0.9999, crs.scaleFactor, 1e-9)
        assertEquals(200_000.0, crs.falseEasting, 1e-9)
        assertEquals(1_500_000.0, crs.falseNorthing, 1e-9)

        val jakarta = GeodeticCoord(-6.200000, 106.816667, 50.0)
        val grid = GeodesyEngine.wgs84ToGrid(jakarta, crs, AntennaReduction(poleHeight = 0.0))
        assertTrue("Expected Jakarta TM3 east ~235048, got ${grid.east}", grid.east in 234_900.0..235_200.0)
        assertTrue("Expected Jakarta TM3 north ~814400, got ${grid.north}", grid.north in 814_000.0..815_000.0)

        val back = GeodesyEngine.gridToWgs84(grid, crs)
        assertEquals(jakarta.latDeg, back.latDeg, 1e-8)
        assertEquals(jakarta.lonDeg, back.lonDeg, 1e-8)
        assertEquals(jakarta.ellipHeight, back.ellipHeight, 1e-4)
    }

    @Test
    fun utmSouthernAndNorthernHemisphereFalseNorthings() {
        val utm48S = CrsPresets.utm(48, south = true)
        assertEquals(10_000_000.0, utm48S.falseNorthing, 1e-9)
        val jakarta = GeodeticCoord(-6.200000, 106.816667, 25.0)
        val gSouth = GeodesyEngine.wgs84ToGrid(jakarta, utm48S, AntennaReduction(poleHeight = 0.0))
        assertTrue("UTM 48S north should be ~9314xxx, got ${gSouth.north}", gSouth.north in 9_310_000.0..9_320_000.0)
        val backSouth = GeodesyEngine.gridToWgs84(gSouth, utm48S)
        assertEquals(jakarta.latDeg, backSouth.latDeg, 1e-8)
        assertEquals(jakarta.lonDeg, backSouth.lonDeg, 1e-8)

        val utm47N = CrsPresets.utm(47, south = false)
        assertEquals(0.0, utm47N.falseNorthing, 1e-9)
        val medan = GeodeticCoord(3.595196, 98.672226, 30.0)
        val gNorth = GeodesyEngine.wgs84ToGrid(medan, utm47N, AntennaReduction(poleHeight = 0.0))
        assertTrue("UTM 47N north should be ~397xxx, got ${gNorth.north}", gNorth.north in 395_000.0..400_000.0)
        val backNorth = GeodesyEngine.gridToWgs84(gNorth, utm47N)
        assertEquals(medan.latDeg, backNorth.latDeg, 1e-8)
        assertEquals(medan.lonDeg, backNorth.lonDeg, 1e-8)
    }

    @Test
    fun imuReceiverReducedHeightSkipsDoubleSubtractionAndSlantWorks() {
        val crs = CrsPresets.tm3Indonesia("48.2")
        val raw = GeodeticCoord(-6.200000, 106.816667, 100.0)

        val imuOn = GeodesyEngine.wgs84ToGrid(
            raw, crs,
            AntennaReduction(poleHeight = 2.0, apcOffset = 0.085, receiverReducedHeight = true)
        )
        assertEquals(100.0, imuOn.elev, 1e-6)

        val verticalOff = GeodesyEngine.wgs84ToGrid(
            raw, crs,
            AntennaReduction(poleHeight = 2.0, measureType = AntennaMeasureType.VERTICAL, apcOffset = 0.085, receiverReducedHeight = false)
        )
        assertEquals(100.0 - 2.085, verticalOff.elev, 1e-6)

        val slantOff = GeodesyEngine.wgs84ToGrid(
            raw, crs,
            AntennaReduction(poleHeight = 2.0, measureType = AntennaMeasureType.SLANT, apcOffset = 0.085, slantRadius = 0.075, receiverReducedHeight = false)
        )
        val expectedSlant = 100.0 - (sqrt(2.0 * 2.0 - 0.075 * 0.075) + 0.085)
        assertEquals(expectedSlant, slantOff.elev, 1e-6)
    }

    @Test
    fun helmert7ParamAndBaseEcefShiftAccuracy() {
        val baseCrs = CrsPresets.utm(48, south = true)
        val helmertCrs = baseCrs.copy(
            helmert = HelmertParams(dx = 12.5, dy = -8.2, dz = 5.1, rxArcSec = 0.2, ryArcSec = -0.1, rzArcSec = 0.3, scalePpm = 1.5)
        )
        val raw = GeodeticCoord(-6.2, 106.8, 40.0)
        val shifted = GeodesyEngine.wgs84ToGrid(raw, helmertCrs, AntennaReduction(poleHeight = 0.0))
        val back = GeodesyEngine.gridToWgs84(shifted, helmertCrs)
        assertEquals(raw.latDeg, back.latDeg, 1e-7)
        assertEquals(raw.lonDeg, back.lonDeg, 1e-7)
        assertEquals(raw.ellipHeight, back.ellipHeight, 1e-3)

        val baseShifted = GeodesyEngine.wgs84ToGrid(
            raw, baseCrs, AntennaReduction(poleHeight = 0.0),
            baseOrCorsShiftEcef = EcefCoord(1.0, -2.0, 0.5)
        )
        val unshifted = GeodesyEngine.wgs84ToGrid(raw, baseCrs, AntennaReduction(poleHeight = 0.0))
        assertTrue(abs(baseShifted.north - unshifted.north) > 0.1 || abs(baseShifted.east - unshifted.east) > 0.1)
    }

    @Test
    fun siteCalibration4ParamAndInclinedPlaneZeroResidualsOnSyntheticData() {
        val baseCrs = CrsPresets.tm3Indonesia("48.2")
        val rawPts = listOf(
            GeodeticCoord(-6.2000, 106.8000, 50.0),
            GeodeticCoord(-6.2000, 106.8100, 52.0),
            GeodeticCoord(-6.2100, 106.8100, 48.0),
            GeodeticCoord(-6.2100, 106.8000, 55.0)
        )
        val angle = Math.toRadians(1.2)
        val scale = 1.00015
        val pairs = rawPts.mapIndexed { idx, raw ->
            val p0 = GeodesyEngine.wgs84ToGrid(raw, baseCrs, AntennaReduction(poleHeight = 0.0))
            val nKnown = p0.north * scale * kotlin.math.cos(angle) - p0.east * scale * kotlin.math.sin(angle) + 12.34
            val eKnown = p0.north * scale * kotlin.math.sin(angle) + p0.east * scale * kotlin.math.cos(angle) - 8.76
            val zKnown = p0.elev + 2.5 + 0.0002 * (p0.north - 814000.0) - 0.0001 * (p0.east - 233000.0)
            CalibrationPair("BM${idx + 1}", raw, GridCoord(nKnown, eKnown, zKnown))
        }
        val result = GeodesyEngine.solveSiteCalibration(pairs, baseCrs)
        assertTrue("Expected rmsH < 0.0005, got ${result.rmsH}", result.rmsH < 0.0005)
        assertTrue("Expected rmsV < 0.0005, got ${result.rmsV}", result.rmsV < 0.0005)
    }

    @Test
    fun singlePointLocalizationReplacesHorizontalCalAndStacksOverGeoid() {
        val baseCrs = CrsPresets.tm3Indonesia("48.2")
        val geoid = object : GeoidModel {
            override fun undulation(latDeg: Double, lonDeg: Double): Double = 22.4
        }
        val raw = GeodeticCoord(-6.2, 106.8, 100.0)
        val knownBm = GridCoord(814_500.0, 235_100.0, 80.0)
        val (hCal, vCal) = GeodesyEngine.solveSinglePointLocalization(raw, knownBm, baseCrs, AntennaReduction(poleHeight = 0.0), geoid)
        assertTrue(hCal.isSinglePoint)

        val calibratedCrs = baseCrs.copy(horizontalCal = hCal, verticalCal = vCal)
        val out = GeodesyEngine.wgs84ToGrid(raw, calibratedCrs, AntennaReduction(poleHeight = 0.0), geoid = geoid)
        assertEquals(knownBm.north, out.north, 1e-4)
        assertEquals(knownBm.east, out.east, 1e-4)
        assertEquals(knownBm.elev, out.elev, 1e-4)
    }

    @Test
    fun gtxAndEsriAsciiGeoidBilinearInterpolation() {
        val buf = ByteBuffer.allocate(40 + 4 * 4).order(ByteOrder.BIG_ENDIAN)
        buf.putDouble(-7.0)  // latMin
        buf.putDouble(106.0) // lonMin
        buf.putDouble(1.0)   // dLat
        buf.putDouble(1.0)   // dLon
        buf.putInt(2)        // nLat (rows)
        buf.putInt(2)        // nLon (cols)
        buf.putFloat(10.0f); buf.putFloat(20.0f) // row 0 (lat -7)
        buf.putFloat(30.0f); buf.putFloat(40.0f) // row 1 (lat -6)
        val gtx = GtxGeoidGrid.parse(buf.array())
        assertEquals(25.0, gtx.undulation(-6.5, 106.5), 1e-5)

        val asc = """
            ncols 2
            nrows 2
            xllcorner 106.0
            yllcorner -7.0
            cellsize 1.0
            NODATA_value -9999
            30.0 40.0
            10.0 20.0
        """.trimIndent()
        val esri = EsriAsciiGeoidGrid.parse(asc)
        assertEquals(25.0, esri.undulation(-6.5, 106.5), 1e-5)
    }
}
