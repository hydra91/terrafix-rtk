package id.terrafix.rtk.core.cogo

import id.terrafix.rtk.core.geodesy.GridCoord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvancedCogoTest {

    @Test
    fun offsetDeflectionRotationBisectDivideAndAverage() {
        val off = AdvancedCogo.offsetPoint(GridCoord(0.0, 0.0, 10.0), GridCoord(100.0, 0.0, 12.0), station = 50.0, offsetRight = 10.0)
        assertEquals(50.0, off.north, 1e-6)
        assertEquals(10.0, off.east, 1e-6)
        assertEquals(11.0, off.elev, 1e-6)

        val defl = AdvancedCogo.deflection(GridCoord(0.0, 0.0, 0.0), GridCoord(10.0, 0.0, 0.0), GridCoord(10.0, 10.0, 0.0))
        assertEquals(90.0, defl.deflectionDeg, 1e-6)
        assertEquals("Right", defl.turnDirection)

        val rot = AdvancedCogo.rotatePoint(GridCoord(10.0, 0.0, 5.0), GridCoord(0.0, 0.0, 5.0), angleClockwiseDeg = 90.0)
        assertEquals(0.0, rot.north, 1e-6)
        assertEquals(10.0, rot.east, 1e-6)

        val bis = AdvancedCogo.bisectAngle(GridCoord(10.0, 0.0, 0.0), GridCoord(0.0, 0.0, 0.0), GridCoord(0.0, 10.0, 0.0), distance = 10.0)
        assertEquals(45.0, bis.bisectorAzimuthDeg, 1e-6)

        val div = AdvancedCogo.divideLineByCount(GridCoord(0.0, 0.0, 0.0), GridCoord(100.0, 0.0, 10.0), 4)
        assertEquals(3, div.size)
        assertEquals(25.0, div[0].north, 1e-6)

        val avg = AdvancedCogo.pointAverage(listOf(GridCoord(10.0, 20.0, 5.0), GridCoord(12.0, 22.0, 7.0)))
        assertEquals(11.0, avg.mean.north, 1e-6)
        assertEquals(21.0, avg.mean.east, 1e-6)
        assertEquals(6.0, avg.mean.elev, 1e-6)
    }

    @Test
    fun intersectionsTraverseAndAreaSubdivision() {
        val bb = AdvancedCogo.intersectBearingBearing(GridCoord(0.0, 0.0, 0.0), 45.0, GridCoord(0.0, 10.0, 0.0), 315.0)
        assertNotNull(bb)
        assertEquals(5.0, bb!!.north, 1e-5)
        assertEquals(5.0, bb.east, 1e-5)

        val dd = AdvancedCogo.intersectDistanceDistance(GridCoord(0.0, 0.0, 0.0), 5.0, GridCoord(0.0, 6.0, 0.0), 5.0)
        assertEquals(2, dd.size)
        assertEquals(4.0, kotlin.math.abs(dd[0].north), 1e-5)

        val trav = AdvancedCogo.solvePlotDeedTraverse(
            GridCoord(100.0, 100.0, 10.0),
            listOf(TraverseLeg(0.0, 10.0), TraverseLeg(90.0, 10.0), TraverseLeg(180.0, 10.0), TraverseLeg(270.0, 9.9))
        )
        assertEquals(0.1, trav.linearMisclosure, 1e-6)
        assertEquals(100.0, trav.adjustedPoints.last().east, 1e-6)

        val rect = listOf(GridCoord(0.0, 0.0, 0.0), GridCoord(100.0, 0.0, 0.0), GridCoord(100.0, 50.0, 0.0), GridCoord(0.0, 50.0, 0.0))
        val sub = AdvancedCogo.subdividePolygonParallel(rect, targetAreaSqM = 1500.0, cutAzimuthDeg = 90.0)
        assertNotNull(sub)
        assertEquals(1500.0, sub!!.achievedAreaSqM, 0.1)
    }

    @Test
    fun delaunayTinVolumeSideslopeAndFoundationGrid() {
        val pts = listOf(
            GridCoord(0.0, 0.0, 12.0),
            GridCoord(10.0, 0.0, 12.0),
            GridCoord(10.0, 10.0, 12.0),
            GridCoord(0.0, 10.0, 12.0)
        )
        val tin = TinAndRoadEngine.buildDelaunayTin(pts)
        assertEquals(2, tin.size)
        assertEquals(12.0, TinAndRoadEngine.queryTinElevation(tin, 5.0, 5.0)!!, 1e-5)
        val vol = TinAndRoadEngine.computeVolumeToPlane(tin, referenceElevation = 10.0)
        assertEquals(200.0, vol.cutVolumeM3, 1e-4)
        assertEquals(0.0, vol.fillVolumeM3, 1e-4)

        val grid = TinAndRoadEngine.generateFoundationGrid(GridCoord(100.0, 200.0, 10.0), 0.0, listOf(4.0, 4.0), listOf(5.0))
        assertEquals(6, grid.size)
        assertTrue(grid.any { it.first == "FND_B3" && kotlin.math.abs(it.second.north - 105.0) < 1e-6 && kotlin.math.abs(it.second.east - 208.0) < 1e-6 })
    }
}
