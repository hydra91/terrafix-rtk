package id.terrafix.rtk.ui.survey

import id.terrafix.rtk.core.geodesy.CoordinateSystemConfig
import id.terrafix.rtk.core.geodesy.GeodesyEngine
import id.terrafix.rtk.core.geodesy.GridCoord
import id.terrafix.rtk.core.geodesy.ProjectionType
import id.terrafix.rtk.core.io.DxfCodec
import id.terrafix.rtk.data.local.LineArcEntity
import java.util.Locale
import kotlin.math.*

data class ParsedLineGeometry(
    val id: Long,
    val name: String,
    val layerName: String,
    val isClosed: Boolean,
    val vertices: List<GridCoord>,
    val minN: Double,
    val maxN: Double,
    val minE: Double,
    val maxE: Double
) {
    fun intersects(visMinN: Double, visMaxN: Double, visMinE: Double, visMaxE: Double): Boolean =
        maxN >= visMinN && minN <= visMaxN && maxE >= visMinE && minE <= visMaxE

    val center: GridCoord
        get() = GridCoord((minN + maxN) / 2.0, (minE + maxE) / 2.0, vertices.firstOrNull()?.elev ?: 0.0)

    val spanMeters: Double
        get() = max(maxN - minN, maxE - minE).coerceAtLeast(25.0)
}

data class TileGridPlan(
    val zoom: Int,
    val tilePx: Double,
    val txCenter: Double,
    val tyCenter: Double,
    val txMin: Int,
    val txMax: Int,
    val tyMin: Int,
    val tyMax: Int
) {
    val totalTiles: Int
        get() = if (txMax < txMin || tyMax < tyMin) 0 else (txMax - txMin + 1) * (tyMax - tyMin + 1)
}

data class ParentTileCrop(
    val parentZ: Int,
    val parentTx: Int,
    val parentTy: Int,
    val srcX: Int,
    val srcY: Int,
    val srcSize: Int
)

object MapViewportMath {

    private const val EARTH_CIRCUMFERENCE_M = 40075016.68557849
    private const val MAX_TILES_PER_VIEWPORT = 48

    fun parentTileCrop(z: Int, tx: Int, ty: Int, deltaZ: Int, tileSizePx: Int = 256): ParentTileCrop? {
        if (deltaZ <= 0 || z - deltaZ < 0) return null
        val scale = 1 shl deltaZ
        val srcSize = (tileSizePx / scale).coerceAtLeast(1)
        val parentTx = tx shr deltaZ
        val parentTy = ty shr deltaZ
        val subX = tx and (scale - 1)
        val subY = ty and (scale - 1)
        return ParentTileCrop(
            parentZ = z - deltaZ,
            parentTx = parentTx,
            parentTy = parentTy,
            srcX = subX * srcSize,
            srcY = subY * srcSize,
            srcSize = srcSize
        )
    }

    fun latLonToTileDouble(latDeg: Double, lonDeg: Double, zoom: Int): Pair<Double, Double> {
        val n = (1 shl zoom).toDouble()
        val latRad = Math.toRadians(latDeg.coerceIn(-85.0511, 85.0511))
        val x = (lonDeg + 180.0) / 360.0 * n
        val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
        return x to y
    }

    fun tileToLatLon(x: Double, y: Double, zoom: Int): Pair<Double, Double> {
        val n = (1 shl zoom).toDouble()
        val lon = x / n * 360.0 - 180.0
        val latRad = atan(sinh(PI * (1.0 - 2.0 * y / n)))
        return Math.toDegrees(latRad) to lon
    }

    fun parseLines(lines: List<LineArcEntity>): List<ParsedLineGeometry> =
        lines.mapNotNull { line ->
            val verts = DxfCodec.parseVertices(line.verticesSerialized)
            if (verts.size < 2) return@mapNotNull null
            var minN = Double.POSITIVE_INFINITY
            var maxN = Double.NEGATIVE_INFINITY
            var minE = Double.POSITIVE_INFINITY
            var maxE = Double.NEGATIVE_INFINITY
            for (v in verts) {
                if (v.north < minN) minN = v.north
                if (v.north > maxN) maxN = v.north
                if (v.east < minE) minE = v.east
                if (v.east > maxE) maxE = v.east
            }
            ParsedLineGeometry(
                id = line.id,
                name = line.name,
                layerName = line.layerName,
                isClosed = line.isClosedPolygon,
                vertices = verts,
                minN = minN,
                maxN = maxN,
                minE = minE,
                maxE = maxE
            )
        }

    fun computeTileGridPlan(
        latDeg: Double,
        lonDeg: Double,
        scalePxPerMeter: Float,
        widthPx: Float,
        heightPx: Float,
        density: Float = 2f
    ): TileGridPlan {
        val safeScale = scalePxPerMeter.toDouble().coerceAtLeast(0.01)
        val safeW = widthPx.toDouble().coerceAtLeast(100.0)
        val safeH = heightPx.toDouble().coerceAtLeast(100.0)
        val cosLat = cos(Math.toRadians(latDeg.coerceIn(-85.0, 85.0))).coerceAtLeast(0.1)

        // Render 256px tiles scaled for high-DPI screens (~512px) so tall phones need ~15-32 tiles, not 150+
        val targetTilePx = 256.0 * density.coerceIn(1f, 2.2f).toDouble()
        val desiredMetersPerTile = targetTilePx / safeScale
        val rawZoom = ln(EARTH_CIRCUMFERENCE_M * cosLat / desiredMetersPerTile) / ln(2.0)
        var z = rawZoom.roundToInt().coerceIn(5, 19)

        while (true) {
            val maxTile = (1 shl z) - 1
            val metersPerTile = (EARTH_CIRCUMFERENCE_M * cosLat) / (1 shl z).toDouble()
            val tilePx = (metersPerTile * safeScale).coerceAtLeast(32.0)
            val (txCenter, tyCenter) = latLonToTileDouble(latDeg, lonDeg, z)
            val txMin = floor(txCenter - (safeW / 2.0) / tilePx).toInt().coerceIn(0, maxTile)
            val txMax = floor(txCenter + (safeW / 2.0) / tilePx).toInt().coerceIn(0, maxTile)
            val tyMin = floor(tyCenter - (safeH / 2.0) / tilePx).toInt().coerceIn(0, maxTile)
            val tyMax = floor(tyCenter + (safeH / 2.0) / tilePx).toInt().coerceIn(0, maxTile)
            val count = (txMax - txMin + 1) * (tyMax - tyMin + 1)
            if (count <= MAX_TILES_PER_VIEWPORT || z <= 5) {
                val tx0 = floor(txCenter).toInt().coerceIn(0, maxTile)
                val ty0 = floor(tyCenter).toInt().coerceIn(0, maxTile)
                return TileGridPlan(
                    zoom = z,
                    tilePx = tilePx,
                    txCenter = txCenter,
                    tyCenter = tyCenter,
                    txMin = txMin.coerceAtLeast((tx0 - 3).coerceAtLeast(0)),
                    txMax = txMax.coerceAtMost((tx0 + 3).coerceAtMost(maxTile)),
                    tyMin = tyMin.coerceAtLeast((ty0 - 3).coerceAtLeast(0)),
                    tyMax = tyMax.coerceAtMost((ty0 + 3).coerceAtMost(maxTile))
                )
            }
            z--
        }
    }

    fun diagnoseCrsMismatch(center: GridCoord, crs: CoordinateSystemConfig): String? {
        if (center.north == 0.0 && center.east == 0.0) return null
        if (abs(center.north) < 50_000.0 && abs(center.east) < 50_000.0) {
            return "Koordinat lokal CAD (belum georeferensi) — peta satelit tidak bisa cocok."
        }
        if (crs.projectionType == ProjectionType.TM3_INDONESIA && center.north > 3_000_000.0) {
            return "Koordinat terlihat seperti UTM (N > 3 juta), bukan TM-3° — ubah CRS ke UTM."
        }
        if (crs.projectionType == ProjectionType.UTM &&
            center.north in 100_000.0..2_500_000.0 &&
            center.east in 0.0..450_000.0
        ) {
            return "Koordinat terlihat seperti TM-3° BPN, bukan UTM — ubah CRS ke TM-3°."
        }
        val wgs = runCatching { GeodesyEngine.gridToWgs84(center, crs) }.getOrNull()
        if (wgs == null || wgs.latDeg !in -12.0..7.0 || wgs.lonDeg !in 94.0..142.0) {
            val loc = if (wgs != null) String.format(Locale.US, "%.3f, %.3f", wgs.latDeg, wgs.lonDeg) else "tidak valid"
            return "Posisi jatuh di luar Indonesia ($loc) — periksa zona CRS."
        }
        return null
    }
}
