package id.terrafix.rtk.core.cogo

import id.terrafix.rtk.core.geodesy.GridCoord
import kotlin.math.atan2
import kotlin.math.hypot

data class InverseResult(
    val azimuthDeg: Double,
    val horizontalDist: Double,
    val slopeDist: Double,
    val deltaN: Double,
    val deltaE: Double,
    val deltaZ: Double,
    val verticalAngleDeg: Double,
    val gradePercent: Double
)

object InverseCalculator {
    fun compute(from: GridCoord, to: GridCoord): InverseResult {
        val dN = to.north - from.north
        val dE = to.east - from.east
        val dZ = to.elev - from.elev
        val hDist = hypot(dN, dE)
        val sDist = hypot(hDist, dZ)
        val az = AngleUtils.normalizeAzimuth(Math.toDegrees(atan2(dE, dN)))
        val vAngle = if (hDist > 1e-12) Math.toDegrees(atan2(dZ, hDist)) else 0.0
        val grade = if (hDist > 1e-12) (dZ / hDist) * 100.0 else 0.0
        return InverseResult(az, hDist, sDist, dN, dE, dZ, vAngle, grade)
    }
}
