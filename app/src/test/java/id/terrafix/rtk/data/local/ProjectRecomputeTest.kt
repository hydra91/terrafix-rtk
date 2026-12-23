package id.terrafix.rtk.data.local

import id.terrafix.rtk.core.geodesy.AntennaMeasureType
import id.terrafix.rtk.core.geodesy.CrsPresets
import id.terrafix.rtk.core.geodesy.EcefCoord
import id.terrafix.rtk.core.geodesy.GeodesyEngine
import id.terrafix.rtk.core.geodesy.GeodeticCoord
import id.terrafix.rtk.core.geodesy.GridCoord
import id.terrafix.rtk.core.geodesy.HorizontalCal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectRecomputeTest {

    @Test
    fun recomputeUpdatesMeasuredGnssPointsAndKeepsDesignControlPointsFixed() {
        val baseCrs = CrsPresets.tm3Indonesia("48.2")
        val raw = GeodeticCoord(-6.200000, 106.816667, 52.0)
        val initialGrid = GeodesyEngine.wgs84ToGrid(raw, baseCrs)

        val measured = SurveyPointEntity(
            id = 1L,
            projectId = 1L,
            name = "PT01",
            pointType = "SURVEY",
            isMeasuredGnss = true,
            rawLat = raw.latDeg,
            rawLon = raw.lonDeg,
            rawEllipH = raw.ellipHeight,
            north = initialGrid.north,
            east = initialGrid.east,
            elev = initialGrid.elev,
            poleHeight = 2.0,
            measureType = AntennaMeasureType.VERTICAL.name,
            apcOffset = 0.0,
            receiverReducedHeight = false
        )
        val controlBm = SurveyPointEntity(
            id = 2L,
            projectId = 1L,
            name = "BM01",
            pointType = "CONTROL",
            isMeasuredGnss = false,
            rawLat = 0.0,
            rawLon = 0.0,
            rawEllipH = 0.0,
            north = 814_500.0,
            east = 235_100.0,
            elev = 45.0
        )

        val shiftedCrs = baseCrs.copy(
            horizontalCal = HorizontalCal(
                originN = initialGrid.north,
                originE = initialGrid.east,
                shiftN = 10.0,
                shiftE = -5.0,
                isSinglePoint = true
            )
        )

        val updated = ProjectRepository.recomputePointList(
            points = listOf(measured, controlBm),
            crs = shiftedCrs,
            baseShifts = emptyMap(),
            corsShift = EcefCoord(0.0, 0.0, 0.0)
        )

        val outMeasured = updated.first { it.name == "PT01" }
        val outControl = updated.first { it.name == "BM01" }

        assertEquals(initialGrid.north + 10.0, outMeasured.north, 1e-4)
        assertEquals(initialGrid.east - 5.0, outMeasured.east, 1e-4)
        assertEquals(raw.latDeg, outMeasured.rawLat, 1e-9)
        assertEquals(raw.lonDeg, outMeasured.rawLon, 1e-9)

        assertEquals(814_500.0, outControl.north, 1e-9)
        assertEquals(235_100.0, outControl.east, 1e-9)
        assertEquals(45.0, outControl.elev, 1e-9)
    }

    @Test
    fun seedDataContainsChcNavAndSouthAntennaCatalogs() {
        val catalog = SeedData.defaultAntennaCatalog()
        val names = catalog.map { it.model }
        assertTrue(names.any { it.contains("i50") })
        assertTrue(names.any { it.contains("i73") })
        assertTrue(names.any { it.contains("i83") })
        assertTrue(names.any { it.contains("i93") })
        assertTrue(names.any { it.contains("Galaxy G1") })
        assertTrue(names.any { it.contains("Inno7") })
    }
}
