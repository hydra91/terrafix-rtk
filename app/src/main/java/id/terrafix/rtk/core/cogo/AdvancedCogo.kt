package id.terrafix.rtk.core.cogo

import id.terrafix.rtk.core.geodesy.GridCoord
import kotlin.math.*

data class DeflectionResult(val interiorAngleDeg: Double, val deflectionDeg: Double, val turnDirection: String)
data class BisectResult(val bisectorAzimuthDeg: Double, val projectedPoint: GridCoord)
data class PointAverageResult(val mean: GridCoord, val rmsH: Double, val rmsV: Double, val residuals: List<GridCoord>)
data class TraverseLeg(val azimuthDeg: Double, val distance: Double, val deltaZ: Double = 0.0)
data class TraverseResult(
    val rawPoints: List<GridCoord>,
    val adjustedPoints: List<GridCoord>,
    val closureDeltaN: Double,
    val closureDeltaE: Double,
    val linearMisclosure: Double,
    val totalLength: Double,
    val relativePrecisionDenominator: Double
)
data class SubdivisionResult(val cutStart: GridCoord, val cutEnd: GridCoord, val achievedAreaSqM: Double)

object AdvancedCogo {

    fun offsetPoint(start: GridCoord, end: GridCoord, station: Double, offsetRight: Double, deltaZ: Double = 0.0): GridCoord {
        val inv = InverseCalculator.compute(start, end)
        val az = Math.toRadians(inv.azimuthDeg)
        val uN = cos(az); val uE = sin(az)
        val rN = -uE; val rE = uN
        val t = if (inv.horizontalDist > 1e-9) station / inv.horizontalDist else 0.0
        val baseZ = start.elev + t * (end.elev - start.elev)
        return GridCoord(
            north = start.north + station * uN + offsetRight * rN,
            east = start.east + station * uE + offsetRight * rE,
            elev = baseZ + deltaZ
        )
    }

    fun deflection(a: GridCoord, b: GridCoord, c: GridCoord): DeflectionResult {
        val azAB = InverseCalculator.compute(a, b).azimuthDeg
        val azBC = InverseCalculator.compute(b, c).azimuthDeg
        var defl = (azBC - azAB) % 360.0
        if (defl > 180.0) defl -= 360.0
        if (defl < -180.0) defl += 360.0
        val interior = 180.0 - abs(defl)
        val dir = when {
            abs(defl) < 1e-6 -> "Straight"
            defl > 0.0 -> "Right"
            else -> "Left"
        }
        return DeflectionResult(interior, abs(defl), dir)
    }

    fun rotatePoint(point: GridCoord, pivot: GridCoord, angleClockwiseDeg: Double, scale: Double = 1.0): GridCoord {
        val dn = point.north - pivot.north
        val de = point.east - pivot.east
        val r = Math.toRadians(angleClockwiseDeg)
        val c = cos(r) * scale
        val s = sin(r) * scale
        // Clockwise in (N, E): N' = N*cos - E*sin? Wait: Azimuth 0=N, 90=E -> clockwise by +90 maps (1,0) to (0,1):
        // N' = dn*cos(r) - de*sin(r), E' = dn*sin(r) + de*cos(r)
        return GridCoord(
            north = pivot.north + dn * c - de * s,
            east = pivot.east + dn * s + de * c,
            elev = point.elev
        )
    }

    fun transformPoints(points: List<GridCoord>, pivot: GridCoord, shiftN: Double, shiftE: Double, shiftZ: Double, rotDeg: Double, scale: Double): List<GridCoord> =
        points.map { p ->
            val rot = rotatePoint(p, pivot, rotDeg, scale)
            GridCoord(rot.north + shiftN, rot.east + shiftE, rot.elev + shiftZ)
        }

    fun bisectAngle(a: GridCoord, b: GridCoord, c: GridCoord, distance: Double): BisectResult {
        val azBA = InverseCalculator.compute(b, a).azimuthDeg
        val azBC = InverseCalculator.compute(b, c).azimuthDeg
        var diff = (azBC - azBA) % 360.0
        if (diff < 0.0) diff += 360.0
        val bisector = AngleUtils.normalizeAzimuth(azBA + diff / 2.0)
        val rad = Math.toRadians(bisector)
        return BisectResult(
            bisectorAzimuthDeg = bisector,
            projectedPoint = GridCoord(b.north + distance * cos(rad), b.east + distance * sin(rad), b.elev)
        )
    }

    fun divideLineByCount(start: GridCoord, end: GridCoord, segments: Int): List<GridCoord> {
        val n = segments.coerceAtLeast(1)
        return (1 until n).map { i ->
            val t = i.toDouble() / n
            GridCoord(
                start.north + t * (end.north - start.north),
                start.east + t * (end.east - start.east),
                start.elev + t * (end.elev - start.elev)
            )
        }
    }

    fun divideLineByInterval(start: GridCoord, end: GridCoord, intervalMeters: Double): List<GridCoord> {
        if (intervalMeters <= 1e-6) return emptyList()
        val len = InverseCalculator.compute(start, end).horizontalDist
        if (len <= intervalMeters) return emptyList()
        val out = mutableListOf<GridCoord>()
        var d = intervalMeters
        while (d < len - 1e-6) {
            val t = d / len
            out += GridCoord(
                start.north + t * (end.north - start.north),
                start.east + t * (end.east - start.east),
                start.elev + t * (end.elev - start.elev)
            )
            d += intervalMeters
        }
        return out
    }

    fun pointAverage(points: List<GridCoord>): PointAverageResult {
        require(points.isNotEmpty())
        val mN = points.map { it.north }.average()
        val mE = points.map { it.east }.average()
        val mZ = points.map { it.elev }.average()
        val mean = GridCoord(mN, mE, mZ)
        val residuals = points.map { GridCoord(it.north - mN, it.east - mE, it.elev - mZ) }
        val rmsH = sqrt(residuals.sumOf { it.north * it.north + it.east * it.east } / points.size)
        val rmsV = sqrt(residuals.sumOf { it.elev * it.elev } / points.size)
        return PointAverageResult(mean, rmsH, rmsV, residuals)
    }

    fun intersectBearingBearing(p1: GridCoord, az1Deg: Double, p2: GridCoord, az2Deg: Double): GridCoord? {
        val r1 = Math.toRadians(az1Deg); val r2 = Math.toRadians(az2Deg)
        val u1N = cos(r1); val u1E = sin(r1)
        val u2N = cos(r2); val u2E = sin(r2)
        val det = u1N * (-u2E) - (-u2N) * u1E
        if (abs(det) < 1e-9) return null
        val dN = p2.north - p1.north; val dE = p2.east - p1.east
        val t1 = (dN * (-u2E) - (-u2N) * dE) / det
        return GridCoord(p1.north + t1 * u1N, p1.east + t1 * u1E, (p1.elev + p2.elev) / 2.0)
    }

    fun intersectBearingDistance(p1: GridCoord, az1Deg: Double, p2: GridCoord, radius: Double): List<GridCoord> {
        val r = Math.toRadians(az1Deg)
        val uN = cos(r); val uE = sin(r)
        val fN = p1.north - p2.north; val fE = p1.east - p2.east
        val b = 2.0 * (fN * uN + fE * uE)
        val c = fN * fN + fE * fE - radius * radius
        val disc = b * b - 4.0 * c
        if (disc < 0.0) return emptyList()
        val s = sqrt(disc)
        val t1 = (-b + s) / 2.0
        val t2 = (-b - s) / 2.0
        return listOf(t1, t2).distinctBy { kotlin.math.round(it * 1e6) }.map { t ->
            GridCoord(p1.north + t * uN, p1.east + t * uE, (p1.elev + p2.elev) / 2.0)
        }
    }

    fun intersectDistanceDistance(p1: GridCoord, r1: Double, p2: GridCoord, r2: Double): List<GridCoord> {
        val dN = p2.north - p1.north; val dE = p2.east - p1.east
        val d = hypot(dN, dE)
        if (d < 1e-9 || d > r1 + r2 || d < abs(r1 - r2)) return emptyList()
        val a = (r1 * r1 - r2 * r2 + d * d) / (2.0 * d)
        val h2 = (r1 * r1 - a * a).coerceAtLeast(0.0)
        val h = sqrt(h2)
        val mN = p1.north + a * dN / d
        val mE = p1.east + a * dE / d
        val rx = -dE * (h / d)
        val ry = dN * (h / d)
        val sol1 = GridCoord(mN + rx, mE + ry, (p1.elev + p2.elev) / 2.0)
        val sol2 = GridCoord(mN - rx, mE - ry, (p1.elev + p2.elev) / 2.0)
        return if (h < 1e-6) listOf(sol1) else listOf(sol1, sol2)
    }

    fun intersectLineLine(a1: GridCoord, a2: GridCoord, b1: GridCoord, b2: GridCoord): GridCoord? {
        val az1 = InverseCalculator.compute(a1, a2).azimuthDeg
        val az2 = InverseCalculator.compute(b1, b2).azimuthDeg
        return intersectBearingBearing(a1, az1, b1, az2)
    }

    /**
     * Plot Deed & Bowditch (Compass Rule) Closed Traverse Adjustment.
     */
    fun solvePlotDeedTraverse(start: GridCoord, legs: List<TraverseLeg>): TraverseResult {
        val raw = mutableListOf(start)
        var cur = start
        var totalLen = 0.0
        for (leg in legs) {
            val r = Math.toRadians(leg.azimuthDeg)
            cur = GridCoord(cur.north + leg.distance * cos(r), cur.east + leg.distance * sin(r), cur.elev + leg.deltaZ)
            raw += cur
            totalLen += leg.distance
        }
        val dN = cur.north - start.north
        val dE = cur.east - start.east
        val dZ = cur.elev - start.elev
        val misclosure = hypot(dN, dE)
        val prec = if (misclosure > 1e-9) totalLen / misclosure else Double.POSITIVE_INFINITY

        val adj = mutableListOf(start)
        var cumDist = 0.0
        for (i in legs.indices) {
            cumDist += legs[i].distance
            val ratio = if (totalLen > 1e-9) cumDist / totalLen else 0.0
            val p = raw[i + 1]
            adj += GridCoord(p.north - dN * ratio, p.east - dE * ratio, p.elev - dZ * ratio)
        }
        return TraverseResult(raw, adj, dN, dE, misclosure, totalLen, prec)
    }

    /**
     * Parallel-line Area Subdivision (splits polygon along a fixed azimuth line to match targetAreaSqM).
     * Uses binary search + Sutherland-Hodgman half-plane clipping (< 0.01 m² accuracy).
     */
    fun subdividePolygonParallel(polygon: List<GridCoord>, targetAreaSqM: Double, cutAzimuthDeg: Double): SubdivisionResult? {
        if (polygon.size < 3) return null
        val total = AreaCalculator.computePolygon(polygon).areaSqMeters
        if (targetAreaSqM <= 0.0 || targetAreaSqM >= total) return null

        val r = Math.toRadians(cutAzimuthDeg)
        val uN = cos(r); val uE = sin(r)
        val nN = -uE; val nE = uN // normal to cut line

        fun proj(p: GridCoord) = p.north * nN + p.east * nE
        var lo = polygon.minOf { proj(it) }
        var hi = polygon.maxOf { proj(it) }

        fun clipHalfPlane(c: Double): List<GridCoord> {
            val out = mutableListOf<GridCoord>()
            for (i in polygon.indices) {
                val a = polygon[i]
                val b = polygon[(i + 1) % polygon.size]
                val da = proj(a) - c
                val db = proj(b) - c
                if (da <= 0.0) out += a
                if ((da < 0.0 && db > 0.0) || (da > 0.0 && db < 0.0)) {
                    val t = da / (da - db)
                    out += GridCoord(a.north + t * (b.north - a.north), a.east + t * (b.east - a.east), a.elev + t * (b.elev - a.elev))
                }
            }
            return out
        }

        var mid = (lo + hi) / 2.0
        repeat(45) {
            mid = (lo + hi) / 2.0
            val a = AreaCalculator.computePolygon(clipHalfPlane(mid)).areaSqMeters
            if (a < targetAreaSqM) lo = mid else hi = mid
        }
        val clipped = clipHalfPlane(mid)
        // Find endpoints lying on the cut line (|proj(p) - mid| < 1e-3)
        val onLine = clipped.filter { abs(proj(it) - mid) < 1e-2 }
        val sorted = onLine.sortedBy { it.north * uN + it.east * uE }
        val pStart = sorted.firstOrNull() ?: return null
        val pEnd = sorted.lastOrNull() ?: return null
        return SubdivisionResult(pStart, pEnd, AreaCalculator.computePolygon(clipped).areaSqMeters)
    }
}
