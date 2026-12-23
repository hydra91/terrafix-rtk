package id.terrafix.rtk.core.geodesy

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.floor

interface GeoidModel {
    fun undulation(latDeg: Double, lonDeg: Double): Double
}

class ConstantGeoidModel(private val nMeters: Double) : GeoidModel {
    override fun undulation(latDeg: Double, lonDeg: Double): Double = nMeters
}

class GridGeoidModel(
    private val latMin: Double,
    private val lonMin: Double,
    private val dLat: Double,
    private val dLon: Double,
    private val nLat: Int,
    private val nLon: Int,
    private val values: FloatArray,
    private val noData: Double = -88.8888
) : GeoidModel {
    override fun undulation(latDeg: Double, lonDeg: Double): Double {
        val r = (latDeg - latMin) / dLat
        val c = (lonDeg - lonMin) / dLon
        val r0 = floor(r).toInt().coerceIn(0, (nLat - 2).coerceAtLeast(0))
        val c0 = floor(c).toInt().coerceIn(0, (nLon - 2).coerceAtLeast(0))
        val r1 = (r0 + 1).coerceAtMost(nLat - 1)
        val c1 = (c0 + 1).coerceAtMost(nLon - 1)
        val fr = (r - r0).coerceIn(0.0, 1.0)
        val fc = (c - c0).coerceIn(0.0, 1.0)

        fun v(row: Int, col: Int): Double {
            val x = values[row * nLon + col].toDouble()
            return if (kotlin.math.abs(x - noData) < 1e-3 || x.isNaN()) 0.0 else x
        }
        val v00 = v(r0, c0); val v01 = v(r0, c1)
        val v10 = v(r1, c0); val v11 = v(r1, c1)
        val b0 = v00 + fc * (v01 - v00)
        val b1 = v10 + fc * (v11 - v10)
        return b0 + fr * (b1 - b0)
    }
}

object GtxGeoidGrid {
    fun parse(bytes: ByteArray): GridGeoidModel {
        require(bytes.size >= 40) { "GTX file too small" }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        val latMin = buf.double
        val lonMin = buf.double
        val dLat = buf.double
        val dLon = buf.double
        val nLat = buf.int
        val nLon = buf.int
        require(nLat > 0 && nLon > 0 && bytes.size >= 40 + nLat * nLon * 4) { "Invalid GTX dimensions" }
        val values = FloatArray(nLat * nLon) { buf.float }
        return GridGeoidModel(latMin, lonMin, dLat, dLon, nLat, nLon, values)
    }
}

object EsriAsciiGeoidGrid {
    fun parse(text: String): GridGeoidModel {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var ncols = 0; var nrows = 0
        var xll = 0.0; var yll = 0.0; var cell = 1.0; var noData = -9999.0
        var dataStart = 0
        for (i in lines.indices) {
            val parts = lines[i].split(Regex("\\s+"))
            if (parts.size == 2 && parts[0].lowercase() in setOf("ncols", "nrows", "xllcorner", "xllcenter", "yllcorner", "yllcenter", "cellsize", "nodata_value")) {
                when (parts[0].lowercase()) {
                    "ncols" -> ncols = parts[1].toInt()
                    "nrows" -> nrows = parts[1].toInt()
                    "xllcorner", "xllcenter" -> xll = parts[1].toDouble()
                    "yllcorner", "yllcenter" -> yll = parts[1].toDouble()
                    "cellsize" -> cell = parts[1].toDouble()
                    "nodata_value" -> noData = parts[1].toDouble()
                }
                dataStart = i + 1
            } else break
        }
        require(ncols > 0 && nrows > 0) { "Invalid ESRI ASCII header" }
        val values = FloatArray(nrows * ncols)
        val tokens = lines.drop(dataStart).flatMap { it.split(Regex("\\s+")) }.filter { it.isNotEmpty() }
        require(tokens.size >= nrows * ncols) { "Incomplete ESRI ASCII grid" }
        // ESRI ASCII row 0 is northmost; flip vertically so row 0 = latMin
        for (fileRow in 0 until nrows) {
            val gridRow = nrows - 1 - fileRow
            for (col in 0 until ncols) {
                values[gridRow * ncols + col] = tokens[fileRow * ncols + col].toFloat()
            }
        }
        return GridGeoidModel(yll, xll, cell, cell, nrows, ncols, values, noData)
    }
}
