package id.terrafix.rtk.core.geodesy

data class GeodeticCoord(val latDeg: Double, val lonDeg: Double, val ellipHeight: Double)
data class EcefCoord(val x: Double, val y: Double, val z: Double)
data class GridCoord(val north: Double, val east: Double, val elev: Double)

enum class ProjectionType { UTM, TM3_INDONESIA, CUSTOM_TM, LOCAL_GRID }
enum class AntennaMeasureType { VERTICAL, SLANT }

data class HelmertParams(
    val dx: Double = 0.0,
    val dy: Double = 0.0,
    val dz: Double = 0.0,
    val rxArcSec: Double = 0.0,
    val ryArcSec: Double = 0.0,
    val rzArcSec: Double = 0.0,
    val scalePpm: Double = 0.0
) {
    val isIdentity: Boolean
        get() = dx == 0.0 && dy == 0.0 && dz == 0.0 &&
            rxArcSec == 0.0 && ryArcSec == 0.0 && rzArcSec == 0.0 && scalePpm == 0.0
}

data class HorizontalCal(
    val originN: Double = 0.0,
    val originE: Double = 0.0,
    val shiftN: Double = 0.0,
    val shiftE: Double = 0.0,
    val rotationRad: Double = 0.0,
    val scale: Double = 1.0,
    val isSinglePoint: Boolean = false
)

data class VerticalCal(
    val originN: Double = 0.0,
    val originE: Double = 0.0,
    val shiftH: Double = 0.0,
    val slopeN: Double = 0.0,
    val slopeE: Double = 0.0
)

data class CoordinateSystemConfig(
    val id: String,
    val name: String,
    val ellipsoid: Ellipsoid,
    val projectionType: ProjectionType,
    val centralMeridianDeg: Double,
    val scaleFactor: Double,
    val falseEasting: Double,
    val falseNorthing: Double,
    val helmert: HelmertParams = HelmertParams(),
    val horizontalCal: HorizontalCal? = null,
    val verticalCal: VerticalCal? = null,
    val constantGeoidN: Double = 0.0,
    val geoidGridPath: String? = null
)

data class AntennaReduction(
    val poleHeight: Double = 2.0,
    val measureType: AntennaMeasureType = AntennaMeasureType.VERTICAL,
    val apcOffset: Double = 0.0,
    val slantRadius: Double = 0.0,
    val receiverReducedHeight: Boolean = false
)

data class CalibrationPair(
    val name: String,
    val rawWgs84: GeodeticCoord,
    val knownGrid: GridCoord,
    val useHorizontal: Boolean = true,
    val useVertical: Boolean = true
)

data class PointResidual(
    val name: String,
    val dN: Double,
    val dE: Double,
    val dH: Double,
    val dHz: Double
)

data class CalibrationResult(
    val horizontalCal: HorizontalCal,
    val verticalCal: VerticalCal,
    val residuals: List<PointResidual>,
    val rmsH: Double,
    val rmsV: Double
)

object CrsPresets {
    private val tm3Zones = listOf(
        "46.1" to 91.5, "46.2" to 94.5,
        "47.1" to 97.5, "47.2" to 100.5,
        "48.1" to 103.5, "48.2" to 106.5,
        "49.1" to 109.5, "49.2" to 112.5,
        "50.1" to 115.5, "50.2" to 118.5,
        "51.1" to 121.5, "51.2" to 124.5,
        "52.1" to 127.5, "52.2" to 130.5,
        "53.1" to 133.5, "53.2" to 136.5,
        "54.1" to 139.5, "54.2" to 142.5
    )

    fun utm(zone: Int, south: Boolean): CoordinateSystemConfig {
        val cm = (zone - 1) * 6.0 - 180.0 + 3.0
        val hemi = if (south) "S" else "N"
        return CoordinateSystemConfig(
            id = "UTM_${zone}$hemi",
            name = "WGS84 / UTM Zone $zone$hemi",
            ellipsoid = Ellipsoid.WGS84,
            projectionType = ProjectionType.UTM,
            centralMeridianDeg = cm,
            scaleFactor = 0.9996,
            falseEasting = 500_000.0,
            falseNorthing = if (south) 10_000_000.0 else 0.0
        )
    }

    fun tm3Indonesia(zoneCode: String): CoordinateSystemConfig {
        val cm = tm3Zones.firstOrNull { it.first == zoneCode }?.second
            ?: error("Unknown Indonesia TM-3 zone: $zoneCode")
        return CoordinateSystemConfig(
            id = "TM3_$zoneCode",
            name = "DGN95 / Indonesia TM-3° Zone $zoneCode",
            ellipsoid = Ellipsoid.WGS84,
            projectionType = ProjectionType.TM3_INDONESIA,
            centralMeridianDeg = cm,
            scaleFactor = 0.9999,
            falseEasting = 200_000.0,
            falseNorthing = 1_500_000.0
        )
    }

    fun allIndonesianPresets(): List<CoordinateSystemConfig> {
        val tm3 = tm3Zones.map { tm3Indonesia(it.first) }
        val utmS = (46..54).map { utm(it, south = true) }
        val utmN = (46..54).map { utm(it, south = false) }
        return tm3 + utmS + utmN
    }
}
