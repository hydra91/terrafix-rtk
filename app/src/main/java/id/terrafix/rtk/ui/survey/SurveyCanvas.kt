package id.terrafix.rtk.ui.survey

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import id.terrafix.rtk.MapFocusRequest
import id.terrafix.rtk.core.geodesy.*
import id.terrafix.rtk.core.io.DxfCodec
import id.terrafix.rtk.core.io.DxfDocument
import id.terrafix.rtk.data.local.LineArcEntity
import id.terrafix.rtk.data.local.SurveyPointEntity
import id.terrafix.rtk.ui.theme.TerraFixColors
import kotlinx.coroutines.launch
import kotlin.math.*

@Composable
fun SurveyCanvas(
    points: List<SurveyPointEntity>,
    lines: List<LineArcEntity>,
    dxfOverlay: DxfDocument? = null,
    liveGrid: GridCoord? = null,
    stakeTarget: GridCoord? = null,
    trackTarget: GridCoord? = null,
    focusRequest: MapFocusRequest? = null,
    areaPolygon: List<GridCoord> = emptyList(),
    crs: CoordinateSystemConfig? = null,
    basemap: BasemapLayer = BasemapLayer.ESRI_SATELLITE,
    recenterTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var scalePxPerMeter by remember { mutableStateOf(4f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var tileVersion by remember { mutableStateOf(0) }
    var focusAnchor by remember { mutableStateOf<GridCoord?>(null) }
    var canvasMinPx by remember { mutableStateOf(900f) }

    LaunchedEffect(focusRequest?.seq) {
        if (focusRequest != null) {
            focusAnchor = focusRequest.center
            panOffset = Offset.Zero
            val fitPx = (canvasMinPx * 0.72f / focusRequest.spanMeters.coerceAtLeast(15.0)).toFloat()
            scalePxPerMeter = fitPx.coerceIn(0.15f, 120f)
        }
    }

    LaunchedEffect(recenterTrigger) {
        if (recenterTrigger > 0) {
            focusAnchor = null
            panOffset = Offset.Zero
            scalePxPerMeter = 6f
        }
    }

    val anchor = remember(focusAnchor, liveGrid, points.size, lines.size, dxfOverlay) {
        when {
            focusAnchor != null && (focusAnchor!!.north != 0.0 || focusAnchor!!.east != 0.0) -> focusAnchor!!
            liveGrid != null && (liveGrid.north != 0.0 || liveGrid.east != 0.0) -> liveGrid
            points.isNotEmpty() -> GridCoord(points.first().north, points.first().east, points.first().elev)
            lines.isNotEmpty() -> DxfCodec.parseVertices(lines.first().verticesSerialized).firstOrNull() ?: GridCoord(0.0, 0.0, 0.0)
            dxfOverlay != null -> dxfOverlay.polylines.firstOrNull()?.vertices?.firstOrNull()
                ?: dxfOverlay.lines.firstOrNull()?.start
                ?: dxfOverlay.points.firstOrNull()?.let { GridCoord(it.north, it.east, it.elev) }
                ?: GridCoord(0.0, 0.0, 0.0)
            else -> GridCoord(0.0, 0.0, 0.0)
        }
    }

    val anchorWgs = remember(anchor, crs) {
        if (crs != null && (anchor.north != 0.0 || anchor.east != 0.0)) {
            runCatching { GeodesyEngine.gridToWgs84(anchor, crs) }.getOrNull()
                ?.takeIf { it.latDeg in -85.0..85.0 && it.lonDeg in -180.0..180.0 }
        } else null
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { sz ->
                val m = min(sz.width, sz.height).toFloat()
                if (m > 100f) canvasMinPx = m
            }
            .background(Color(0xFFF1F5F9))
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scalePxPerMeter = (scalePxPerMeter * zoom).coerceIn(0.15f, 250f)
                    panOffset += pan
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize().clipToBounds()) {
            // Read tileVersion so newly fetched tiles trigger redraw
            @Suppress("UNUSED_VARIABLE")
            val v = tileVersion

            val cx = size.width / 2f + panOffset.x
            val cy = size.height / 2f + panOffset.y
            fun toScreen(g: GridCoord): Offset {
                val dx = ((g.east - anchor.east) * scalePxPerMeter).toFloat()
                val dy = -((g.north - anchor.north) * scalePxPerMeter).toFloat()
                return Offset(cx + dx, cy + dy)
            }

            // Online/Cached Basemap Tiles (pixel-exact Web Mercator grid, zero seams/stair-stepping)
            if (basemap != BasemapLayer.OFFLINE_GRID && anchorWgs != null && crs != null) {
                val cosLat = cos(Math.toRadians(anchorWgs.latDeg)).coerceAtLeast(0.1)
                val targetMetersPerPx = 1.0 / scalePxPerMeter.toDouble()
                val rawZoom = ln(156543.03392 * cosLat / targetMetersPerPx) / ln(2.0)
                val z = rawZoom.roundToInt().coerceIn(11, 19)
                val maxTile = (1 shl z) - 1

                val centerGrid = GridCoord(
                    anchor.north + (panOffset.y / scalePxPerMeter),
                    anchor.east - (panOffset.x / scalePxPerMeter),
                    anchor.elev
                )
                val centerWgs = runCatching { GeodesyEngine.gridToWgs84(centerGrid, crs) }.getOrNull() ?: anchorWgs
                val centerCosLat = cos(Math.toRadians(centerWgs.latDeg)).coerceAtLeast(0.1)
                val metersPerTile = (40075016.68557849 * centerCosLat) / (1 shl z).toDouble()
                val tilePx = (metersPerTile * scalePxPerMeter.toDouble()).coerceAtLeast(16.0)

                val (txCenter, tyCenter) = TileCacheManager.latLonToTileDouble(centerWgs.latDeg, centerWgs.lonDeg, z)
                val halfCols = ceil((size.width / 2.0) / tilePx).toInt() + 1
                val halfRows = ceil((size.height / 2.0) / tilePx).toInt() + 1
                val tx0 = floor(txCenter).toInt()
                val ty0 = floor(tyCenter).toInt()
                val screenMidX = size.width / 2.0
                val screenMidY = size.height / 2.0

                for (tx in (tx0 - halfCols)..(tx0 + halfCols)) {
                    for (ty in (ty0 - halfRows)..(ty0 + halfRows)) {
                        if (tx !in 0..maxTile || ty !in 0..maxTile) continue
                        val left = (screenMidX + (tx - txCenter) * tilePx).roundToInt()
                        val top = (screenMidY + (ty - tyCenter) * tilePx).roundToInt()
                        val right = (screenMidX + (tx + 1 - txCenter) * tilePx).roundToInt()
                        val bottom = (screenMidY + (ty + 1 - tyCenter) * tilePx).roundToInt()
                        val w = (right - left).coerceAtLeast(1)
                        val h = (bottom - top).coerceAtLeast(1)
                        if (right < 0 || left > size.width || bottom < 0 || top > size.height) continue

                        val bmp = TileCacheManager.getMemory(basemap, z, tx, ty)
                        if (bmp != null) {
                            drawImage(
                                image = bmp,
                                dstOffset = IntOffset(left, top),
                                dstSize = IntSize(w, h)
                            )
                        } else {
                            scope.launch {
                                if (TileCacheManager.loadTile(ctx, basemap, z, tx, ty) != null) {
                                    tileVersion++
                                }
                            }
                        }
                    }
                }
            }

            // Metric offline coordinate grid (subtle over satellite, crisp in offline mode)
            val gridColor = if (basemap == BasemapLayer.OFFLINE_GRID) Color(0xFFCBD5E1) else Color.White.copy(alpha = 0.22f)
            val stepPx = (25f * scalePxPerMeter).coerceIn(40f, 160f)
            var gx = cx % stepPx
            while (gx < size.width) {
                drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), 1f)
                gx += stepPx
            }
            var gy = cy % stepPx
            while (gy < size.height) {
                drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), 1f)
                gy += stepPx
            }

            // DXF vector underlay
            dxfOverlay?.let { dxf ->
                val dxfColor = if (basemap == BasemapLayer.OFFLINE_GRID) Color(0xFF475569) else Color(0xFFFDE047)
                dxf.lines.forEach { l -> drawLine(dxfColor, toScreen(l.start), toScreen(l.end), 2f) }
                dxf.polylines.forEach { pl ->
                    if (pl.vertices.size >= 2) {
                        val path = Path()
                        pl.vertices.forEachIndexed { idx, p ->
                            val pt = toScreen(p)
                            if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                        }
                        if (pl.closed) path.close()
                        drawPath(path, dxfColor, style = Stroke(2.2f))
                    }
                }
                dxf.points.forEach { p -> drawCircle(dxfColor, 4.5f, toScreen(GridCoord(p.north, p.east, p.elev))) }
            }

            // Project Lines/Arcs
            lines.forEach { l ->
                val verts = DxfCodec.parseVertices(l.verticesSerialized)
                if (verts.size >= 2) {
                    val path = Path()
                    verts.forEachIndexed { idx, p ->
                        val pt = toScreen(p)
                        if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                    }
                    if (l.isClosedPolygon) path.close()
                    drawPath(path, TerraFixColors.PrimaryTealDark, style = Stroke(3.5f))
                }
            }

            // Active Area Polygon preview
            if (areaPolygon.size >= 2) {
                val path = Path()
                areaPolygon.forEachIndexed { idx, p ->
                    val pt = toScreen(p)
                    if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                }
                if (areaPolygon.size >= 3) path.close()
                drawPath(path, TerraFixColors.PrimaryTealDark.copy(alpha = 0.25f))
                drawPath(path, TerraFixColors.PrimaryTealDark, style = Stroke(3f))
            }

            // Surveyed & Control Points
            points.forEach { p ->
                val pos = toScreen(GridCoord(p.north, p.east, p.elev))
                val col = if (p.pointType == "CONTROL") TerraFixColors.SingleRed else Color(0xFF0EA5E9)
                drawCircle(Color.White, 8f, pos)
                drawCircle(col, 5.5f, pos)
            }

            // Tracked Object / Parcel Vector (Lacak Peta)
            if (trackTarget != null) {
                val trPos = toScreen(trackTarget)
                drawCircle(Color(0xFF06B6D4).copy(alpha = 0.22f), 26f, trPos)
                drawCircle(Color(0xFF06B6D4), 14f, trPos, style = Stroke(3.5f))
                drawCircle(Color.White, 5f, trPos)
                if (liveGrid != null && (liveGrid.north != 0.0 || liveGrid.east != 0.0)) {
                    drawLine(Color(0xFF06B6D4), toScreen(liveGrid), trPos, 3.5f)
                }
            }

            // Stakeout target & guidance vector
            if (stakeTarget != null) {
                val tPos = toScreen(stakeTarget)
                drawCircle(TerraFixColors.FloatAmber, 15f, tPos, style = Stroke(3.5f))
                drawCircle(TerraFixColors.FloatAmber, 5.5f, tPos)
                if (liveGrid != null) {
                    drawLine(TerraFixColors.FloatAmber, toScreen(liveGrid), tPos, 3.5f)
                }
            }

            // Live Rover Crosshair
            if (liveGrid != null && (liveGrid.north != 0.0 || liveGrid.east != 0.0)) {
                val r = toScreen(liveGrid)
                drawCircle(TerraFixColors.FixGreen.copy(alpha = 0.30f), 22f, r)
                drawCircle(Color.White, 10f, r)
                drawCircle(TerraFixColors.FixGreen, 7f, r)
                drawLine(Color.White, Offset(r.x - 18f, r.y), Offset(r.x + 18f, r.y), 2.5f)
                drawLine(Color.White, Offset(r.x, r.y - 18f), Offset(r.x, r.y + 18f), 2.5f)
            }
        }
    }
}
