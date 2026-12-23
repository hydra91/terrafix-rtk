package id.terrafix.rtk.core.cogo

import id.terrafix.rtk.core.geodesy.GridCoord
import kotlin.math.*

data class TinTriangle(val a: GridCoord, val b: GridCoord, val c: GridCoord)
data class VolumeResult(val cutVolumeM3: Double, val fillVolumeM3: Double, val netVolumeM3: Double, val triangleCount: Int)

data class RoadDesign(
    val name: String,
    val start: GridCoord,
    val end: GridCoord,
    val halfWidthMeters: Double = 3.5,
    val cutSlopeRatio: Double = 1.0,  // 1:1
    val fillSlopeRatio: Double = 1.5  // 1:1.5
)

data class SideslopeResult(
    val station: Double,
    val offsetFromCenter: Double,
    val hingeOffset: Double,
    val isCut: Boolean,
    val distToCatchPoint: Double,
    val cutFillAtCurrent: Double
)

/**
 * Bowyer-Watson Delaunay TIN Surface, Cut/Fill Volume, Road/Sideslope, and Foundation Grid engine.
 */
object TinAndRoadEngine {

    fun buildDelaunayTin(points: List<GridCoord>): List<TinTriangle> {
        if (points.size < 3) return emptyList()
        val minN = points.minOf { it.north }; val maxN = points.maxOf { it.north }
        val minE = points.minOf { it.east }; val maxE = points.maxOf { it.east }
        val dMax = max(maxN - minN, maxE - minE).coerceAtLeast(10.0)
        val midN = (minN + maxN) / 2.0; val midE = (minE + maxE) / 2.0

        val stA = GridCoord(midN - 20 * dMax, midE - 20 * dMax, 0.0)
        val stB = GridCoord(midN + 20 * dMax, midE, 0.0)
        val stC = GridCoord(midN - 20 * dMax, midE + 20 * dMax, 0.0)
        val superVerts = setOf(stA, stB, stC)

        val triangles = mutableListOf(TinTriangle(stA, stB, stC))

        fun inCircumcircle(t: TinTriangle, p: GridCoord): Boolean {
            val ax = t.a.east - p.east; val ay = t.a.north - p.north
            val bx = t.b.east - p.east; val by = t.b.north - p.north
            val cx = t.c.east - p.east; val cy = t.c.north - p.north
            val orient = (t.b.east - t.a.east) * (t.c.north - t.a.north) - (t.b.north - t.a.north) * (t.c.east - t.a.east)
            val det = (ax * ax + ay * ay) * (bx * cy - cx * by) -
                (bx * bx + by * by) * (ax * cy - cx * ay) +
                (cx * cx + cy * cy) * (ax * by - bx * ay)
            return if (orient > 0) det > 1e-9 else det < -1e-9
        }

        for (p in points) {
            val bad = triangles.filter { inCircumcircle(it, p) }
            val edges = mutableListOf<Pair<GridCoord, GridCoord>>()
            fun addEdge(u: GridCoord, v: GridCoord) {
                val rev = edges.indexOfFirst { (e1, e2) -> (e1 == u && e2 == v) || (e1 == v && e2 == u) }
                if (rev >= 0) edges.removeAt(rev) else edges += u to v
            }
            for (t in bad) {
                addEdge(t.a, t.b); addEdge(t.b, t.c); addEdge(t.c, t.a)
            }
            triangles.removeAll(bad)
            for ((u, v) in edges) triangles += TinTriangle(u, v, p)
        }
        return triangles.filter { it.a !in superVerts && it.b !in superVerts && it.c !in superVerts }
    }

    fun queryTinElevation(tin: List<TinTriangle>, north: Double, east: Double): Double? {
        for (t in tin) {
            val denom = (t.b.north - t.c.north) * (t.a.east - t.c.east) + (t.c.east - t.b.east) * (t.a.north - t.c.north)
            if (abs(denom) < 1e-9) continue
            val w1 = ((t.b.north - t.c.north) * (east - t.c.east) + (t.c.east - t.b.east) * (north - t.c.north)) / denom
            val w2 = ((t.c.north - t.a.north) * (east - t.c.east) + (t.a.east - t.c.east) * (north - t.c.north)) / denom
            val w3 = 1.0 - w1 - w2
            if (w1 >= -1e-6 && w2 >= -1e-6 && w3 >= -1e-6) {
                return w1 * t.a.elev + w2 * t.b.elev + w3 * t.c.elev
            }
        }
        return null
    }

    fun computeVolumeToPlane(tin: List<TinTriangle>, referenceElevation: Double): VolumeResult {
        var cut = 0.0
        var fill = 0.0
        for (t in tin) {
            val area = 0.5 * abs(
                t.a.east * (t.b.north - t.c.north) +
                    t.b.east * (t.c.north - t.a.north) +
                    t.c.east * (t.a.north - t.b.north)
            )
            val avgDiff = ((t.a.elev + t.b.elev + t.c.elev) / 3.0) - referenceElevation
            val vol = area * avgDiff
            if (vol >= 0.0) cut += vol else fill += -vol
        }
        return VolumeResult(cut, fill, cut - fill, tin.size)
    }

    fun computeSideslope(current: GridCoord, road: RoadDesign): SideslopeResult {
        val line = StakeoutGeometry.lineStakeout(current, road.start, road.end)
        val absOff = abs(line.offsetRight)
        val designHingeZ = line.footPoint.elev
        val dZ = current.elev - designHingeZ // positive = ground above road (Cut), negative = Fill
        val isCut = dZ >= 0.0
        val slope = if (isCut) road.cutSlopeRatio else road.fillSlopeRatio
        val expectedCatchOffset = road.halfWidthMeters + abs(dZ) * slope
        val distToCatch = expectedCatchOffset - absOff
        return SideslopeResult(line.station, line.offsetRight, road.halfWidthMeters, isCut, distToCatch, -dZ)
    }

    fun generateFoundationGrid(
        origin: GridCoord,
        baselineAzimuthDeg: Double,
        xSpacings: List<Double>,
        ySpacings: List<Double>,
        prefix: String = "FND"
    ): List<Pair<String, GridCoord>> {
        val r = Math.toRadians(baselineAzimuthDeg)
        val uN = cos(r); val uE = sin(r) // along baseline (Y)
        val rN = -uE; val rE = uN        // perpendicular right (X)
        val xs = buildList { add(0.0); var s = 0.0; xSpacings.forEach { s += it; add(s) } }
        val ys = buildList { add(0.0); var s = 0.0; ySpacings.forEach { s += it; add(s) } }
        val out = mutableListOf<Pair<String, GridCoord>>()
        ys.forEachIndexed { row, y ->
            xs.forEachIndexed { col, x ->
                val label = "${prefix}_${('A' + row)}${col + 1}"
                out += label to GridCoord(origin.north + y * uN + x * rN, origin.east + y * uE + x * rE, origin.elev)
            }
        }
        return out
    }
}
