package id.terrafix.rtk.core.cogo

import id.terrafix.rtk.core.geodesy.GridCoord
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.sqrt

class CoreCogoTest {

    @Test
    fun angleConversionsAndQuadrantBearing() {
        val dms = AngleUtils.degToDms(135.5)
        assertEquals(135, dms.degrees)
        assertEquals(30, dms.minutes)
        assertEquals(0.0, dms.seconds, 1e-6)
        assertEquals(135.5, AngleUtils.dmsToDeg(dms), 1e-9)
        assertEquals("S 44°30'00.00\" E", AngleUtils.azimuthToQuadrantBearing(135.5))
        assertEquals(200.0, AngleUtils.degToGon(180.0), 1e-9)
        assertEquals(180.0, AngleUtils.gonToDeg(200.0), 1e-9)
    }

    @Test
    fun inverseCalculator345Triangle() {
        val res = InverseCalculator.compute(GridCoord(1000.0, 2000.0, 10.0), GridCoord(1004.0, 2003.0, 15.0))
        assertEquals(5.0, res.horizontalDist, 1e-6)
        assertEquals(sqrt(50.0), res.slopeDist, 1e-6)
        assertEquals(36.8698976458, res.azimuthDeg, 1e-5)
        assertEquals(100.0, res.gradePercent, 1e-6)
        assertEquals(45.0, res.verticalAngleDeg, 1e-5)
    }

    @Test
    fun areaCalculatorRectangle() {
        val rect = listOf(
            GridCoord(0.0, 0.0, 10.0),
            GridCoord(100.0, 0.0, 10.0),
            GridCoord(100.0, 50.0, 10.0),
            GridCoord(0.0, 50.0, 10.0)
        )
        val res = AreaCalculator.computePolygon(rect)
        assertEquals(5000.0, res.areaSqMeters, 1e-6)
        assertEquals(0.5, res.areaHectares, 1e-6)
        assertEquals(50.0, res.areaAres, 1e-6)
        assertEquals(300.0, res.perimeterMeters, 1e-6)
        assertEquals(50.0, res.centroid.north, 1e-6)
        assertEquals(25.0, res.centroid.east, 1e-6)
    }

    @Test
    fun pointAndLineArcStakeoutGeometry() {
        val pt = StakeoutGeometry.pointStakeout(
            current = GridCoord(100.0, 200.0, 12.0),
            target = GridCoord(103.0, 204.0, 10.5),
            headingDeg = 90.0
        )
        assertEquals(5.0, pt.horizontalDist, 1e-6)
        assertEquals(-1.5, pt.cutFillZ, 1e-6)
        assertEquals(4.0, pt.forwardDist, 1e-6)
        assertEquals(-3.0, pt.rightDist, 1e-6)

        val line = StakeoutGeometry.lineStakeout(
            current = GridCoord(50.0, 10.0, 11.0),
            start = GridCoord(0.0, 0.0, 10.0),
            end = GridCoord(100.0, 0.0, 12.0)
        )
        assertEquals(50.0, line.station, 1e-6)
        assertEquals(10.0, line.offsetRight, 1e-6)
        assertEquals(0.0, line.cutFillZ, 1e-6)

        val arc = StakeoutGeometry.arcStakeout(
            current = GridCoord(10.0, 12.0, 5.0),
            start = GridCoord(0.0, 10.0, 5.0),
            mid = GridCoord(10.0, 10.0 + (10.0 - 10.0), 5.0), // fallback collinear check handled cleanly
            end = GridCoord(20.0, 10.0, 5.0)
        )
        assertEquals(10.0, arc.station, 1e-3)
        assertEquals(2.0, arc.offsetRight, 1e-3)
    }
}
