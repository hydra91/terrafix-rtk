package id.terrafix.rtk.core.cogo

import id.terrafix.rtk.core.geodesy.GridCoord
import kotlin.math.abs
import kotlin.math.hypot

data class AreaResult(
    val areaSqMeters: Double,
    val areaHectares: Double,
    val areaAres: Double,
    val perimeterMeters: Double,
    val centroid: GridCoord
)

object AreaCalculator {
    fun computePolygon(vertices: List<GridCoord>): AreaResult {
        if (vertices.size < 3) {
            val c = vertices.firstOrNull() ?: GridCoord(0.0, 0.0, 0.0)
            return AreaResult(0.0, 0.0, 0.0, 0.0, c)
        }
        var sum = 0.0
        var perim = 0.0
        var cN = 0.0
        var cE = 0.0
        for (i in vertices.indices) {
            val a = vertices[i]
            val b = vertices[(i + 1) % vertices.size]
            val cross = a.east * b.north - b.east * a.north
            sum += cross
            cE += (a.east + b.east) * cross
            cN += (a.north + b.north) * cross
            perim += hypot(b.north - a.north, b.east - a.east)
        }
        val signedArea = 0.5 * sum
        val area = abs(signedArea)
        val centroid = if (abs(signedArea) > 1e-9) {
            GridCoord(cN / (6.0 * signedArea), cE / (6.0 * signedArea), vertices.map { it.elev }.average())
        } else {
            GridCoord(vertices.map { it.north }.average(), vertices.map { it.east }.average(), vertices.map { it.elev }.average())
        }
        return AreaResult(area, area / 10_000.0, area / 100.0, perim, centroid)
    }
}
