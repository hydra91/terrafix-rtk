package id.terrafix.rtk.core.cogo

import id.terrafix.rtk.core.geodesy.GridCoord
import kotlin.math.*

data class PointStakeoutDelta(
    val deltaN: Double,
    val deltaE: Double,
    val cutFillZ: Double,
    val horizontalDist: Double,
    val azimuthToTargetDeg: Double,
    val forwardDist: Double,
    val rightDist: Double
)

data class LineStakeoutDelta(
    val station: Double,
    val offsetRight: Double,
    val cutFillZ: Double,
    val footPoint: GridCoord,
    val isBeyondEnd: Boolean
)

object StakeoutGeometry {

    fun pointStakeout(current: GridCoord, target: GridCoord, headingDeg: Double? = null): PointStakeoutDelta {
        val dN = target.north - current.north
        val dE = target.east - current.east
        val cutFill = target.elev - current.elev
        val hDist = hypot(dN, dE)
        val az = AngleUtils.normalizeAzimuth(Math.toDegrees(atan2(dE, dN)))
        val hdgRad = Math.toRadians(headingDeg ?: 0.0)
        // Forward along heading unit vector (cos(hdg), sin(hdg)) in (N, E)
        val fwd = dN * cos(hdgRad) + dE * sin(hdgRad)
        // Right is 90 deg clockwise: (-sin(hdg), cos(hdg)) in (N, E)
        val right = -dN * sin(hdgRad) + dE * cos(hdgRad)
        return PointStakeoutDelta(dN, dE, cutFill, hDist, az, fwd, right)
    }

    fun lineStakeout(
        current: GridCoord,
        start: GridCoord,
        end: GridCoord,
        startStation: Double = 0.0
    ): LineStakeoutDelta {
        val vN = end.north - start.north
        val vE = end.east - start.east
        val len = hypot(vN, vE)
        if (len < 1e-9) {
            return LineStakeoutDelta(startStation, 0.0, start.elev - current.elev, start, true)
        }
        val uN = vN / len
        val uE = vE / len
        val pN = current.north - start.north
        val pE = current.east - start.east
        val proj = pN * uN + pE * uE
        // Right of travel vector (uN, uE) is (-uE, uN)
        val offsetRight = pN * (-uE) + pE * uN
        val t = proj / len
        val designZ = start.elev + t * (end.elev - start.elev)
        val foot = GridCoord(start.north + proj * uN, start.east + proj * uE, designZ)
        return LineStakeoutDelta(startStation + proj, offsetRight, designZ - current.elev, foot, proj < 0.0 || proj > len)
    }

    fun arcStakeout(
        current: GridCoord,
        start: GridCoord,
        mid: GridCoord,
        end: GridCoord,
        startStation: Double = 0.0
    ): LineStakeoutDelta {
        // Compute circumcenter of (start, mid, end) in (E, N) plane; fall back to lineStakeout if collinear
        val ax = start.east; val ay = start.north
        val bx = mid.east; val by = mid.north
        val cx = end.east; val cy = end.north
        val d = 2.0 * (ax * (by - cy) + bx * (cy - ay) + cx * (ay - by))
        if (abs(d) < 1e-6) {
            return lineStakeout(current, start, end, startStation)
        }
        val a2 = ax * ax + ay * ay
        val b2 = bx * bx + by * by
        val c2 = cx * cx + cy * cy
        val ux = (a2 * (by - cy) + b2 * (cy - ay) + c2 * (ay - by)) / d
        val uy = (a2 * (cx - bx) + b2 * (ax - cx) + c2 * (bx - ax)) / d
        val radius = hypot(ax - ux, ay - uy)

        val angS = atan2(ay - uy, ax - ux)
        val angM = atan2(by - uy, bx - ux)
        val angE = atan2(cy - uy, cx - ux)
        val angP = atan2(current.north - uy, current.east - ux)

        fun ccwDelta(from: Double, to: Double): Double {
            var diff = (to - from) % (2.0 * PI)
            if (diff < 0.0) diff += 2.0 * PI
            return diff
        }
        val isCcw = ccwDelta(angS, angM) < ccwDelta(angS, angE)
        val totalSweep = if (isCcw) ccwDelta(angS, angE) else ccwDelta(angE, angS)
        val pSweep = if (isCcw) ccwDelta(angS, angP) else ccwDelta(angP, angS)
        val arcLen = radius * totalSweep
        val stationAlong = radius * pSweep
        val distCenter = hypot(current.east - ux, current.north - uy)
        // Right of travel: outside circle for CCW, inside circle for CW
        val offsetRight = if (isCcw) distCenter - radius else radius - distCenter
        val t = if (arcLen > 1e-9) stationAlong / arcLen else 0.0
        val designZ = start.elev + t * (end.elev - start.elev)
        val foot = GridCoord(uy + radius * sin(angP), ux + radius * cos(angP), designZ)
        return LineStakeoutDelta(startStation + stationAlong, offsetRight, designZ - current.elev, foot, stationAlong > arcLen)
    }
}
