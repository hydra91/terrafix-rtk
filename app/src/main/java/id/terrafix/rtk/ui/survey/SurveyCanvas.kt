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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import id.terrafix.rtk.MapFocusRequest
import id.terrafix.rtk.core.geodesy.*
import id.terrafix.rtk.core.io.DxfDocument
import id.terrafix.rtk.data.local.LineArcEntity
import id.terrafix.rtk.data.local.SurveyPointEntity
import id.terrafix.rtk.ui.theme.TerraFixColors
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
    val density = LocalDensity.current.density
    var canvasWidthPx by remember { mutableStateOf(1080f) }
    var canvasHeightPx by remember { mutableStateOf(1800f) }
    var focusAnchor by remember { mutableStateOf(focusRequest?.center) }
    var scalePxPerMeter by remember {
        mutableStateOf(
            if (focusRequest != null) {
                (900f * 0.72f / focusRequest.spanMeters.coerceAtLeast(15.0)).toFloat().coerceIn(0.05f, 120f)
            } else 4f
        )
    }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var tileVersion by remember { mutableStateOf(0) }
    val reusablePath = remember { Path() }

    // Pre-parse all project lines ONCE when `lines` changes — zero String.split during 60fps draw
    val parsedLines = remember(lines) { MapViewportMath.parseLines(lines) }
    val hasPersistedDxf = remember(lines) { lines.any { it.name.startsWith("DXF_") } }

    LaunchedEffect(focusRequest?.seq) {
        if (focusRequest != null) {
            focusAnchor = focusRequest.center
            panOffset = Offset.Zero
            val minDim = min(canvasWidthPx, canvasHeightPx).coerceAtLeast(300f)
            val fitPx = (minDim * 0.72f / focusRequest.spanMeters.coerceAtLeast(15.0)).toFloat()
            scalePxPerMeter = fitPx.coerceIn(0.05f, 120f)
        }
    }

    LaunchedEffect(recenterTrigger) {
        if (recenterTrigger > 0) {
            focusAnchor = null
            panOffset = Offset.Zero
            scalePxPerMeter = 6f
        }
    }

    val anchor = remember(focusAnchor, liveGrid, points.size, parsedLines.size, dxfOverlay) {
        when {
            focusAnchor != null && (focusAnchor!!.north != 0.0 || focusAnchor!!.east != 0.0) -> focusAnchor!!
            liveGrid != null && (liveGrid.north != 0.0 || liveGrid.east != 0.0) -> liveGrid
            points.isNotEmpty() -> GridCoord(points.first().north, points.first().east, points.first().elev)
            parsedLines.isNotEmpty() -> parsedLines.first().center
            dxfOverlay != null -> dxfOverlay.polylines.firstOrNull()?.vertices?.firstOrNull()
                ?: dxfOverlay.lines.firstOrNull()?.start
                ?: dxfOverlay.points.firstOrNull()?.let { GridCoord(it.north, it.east, it.elev) }
                ?: GridCoord(0.0, 0.0, 0.0)
            else -> GridCoord(0.0, 0.0, 0.0)
        }
    }

    val centerWgs = remember(anchor, panOffset, scalePxPerMeter, crs) {
        if (crs != null && (anchor.north != 0.0 || anchor.east != 0.0)) {
            val centerGrid = GridCoord(
                anchor.north + (panOffset.y / scalePxPerMeter),
                anchor.east - (panOffset.x / scalePxPerMeter),
                anchor.elev
            )
            runCatching { GeodesyEngine.gridToWgs84(centerGrid, crs) }.getOrNull()
                ?.takeIf { it.latDeg in -85.0..85.0 && it.lonDeg in -180.0..180.0 }
        } else null
    }

    val tilePlan = remember(basemap, centerWgs, scalePxPerMeter, canvasWidthPx, canvasHeightPx, density) {
        if (basemap != BasemapLayer.OFFLINE_GRID && centerWgs != null) {
            MapViewportMath.computeTileGridPlan(
                latDeg = centerWgs.latDeg,
                lonDeg = centerWgs.lonDeg,
                scalePxPerMeter = scalePxPerMeter,
                widthPx = canvasWidthPx,
                heightPx = canvasHeightPx,
                density = density
            )
        } else null
    }

    // Fetch missing visible tiles OUTSIDE the draw pass; cancels stale requests automatically on pan/zoom
    LaunchedEffect(basemap, tilePlan?.zoom, tilePlan?.txMin, tilePlan?.txMax, tilePlan?.tyMin, tilePlan?.tyMax) {
        val plan = tilePlan ?: return@LaunchedEffect
        val missing = buildList {
            for (tx in plan.txMin..plan.txMax) {
                for (ty in plan.tyMin..plan.tyMax) {
                    if (TileCacheManager.getMemory(basemap, plan.zoom, tx, ty) == null) {
                        add(tx to ty)
                    }
                }
            }
        }
        if (missing.isEmpty()) return@LaunchedEffect
        coroutineScope {
            missing.chunked(6).forEach { batch ->
                val loadedAny = batch.map { (tx, ty) ->
                    async { TileCacheManager.loadTile(ctx, basemap, plan.zoom, tx, ty) != null }
                }.awaitAll().any { it }
                if (loadedAny) tileVersion++
            }
        }
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { sz ->
                if (sz.width > 100 && sz.height > 100) {
                    canvasWidthPx = sz.width.toFloat()
                    canvasHeightPx = sz.height.toFloat()
                }
            }
            .background(Color(0xFFF1F5F9))
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scalePxPerMeter = (scalePxPerMeter * zoom).coerceIn(0.05f, 250f)
                    panOffset += pan
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize().clipToBounds()) {
            @Suppress("UNUSED_VARIABLE")
            val v = tileVersion

            val cx = size.width / 2f + panOffset.x
            val cy = size.height / 2f + panOffset.y
            fun toScreen(g: GridCoord): Offset {
                val dx = ((g.east - anchor.east) * scalePxPerMeter).toFloat()
                val dy = -((g.north - anchor.north) * scalePxPerMeter).toFloat()
                return Offset(cx + dx, cy + dy)
            }

            // Visible world bounds for O(1) parcel/point viewport culling
            val halfWorldE = (size.width / 2.0 + 40.0) / scalePxPerMeter.toDouble()
            val halfWorldN = (size.height / 2.0 + 40.0) / scalePxPerMeter.toDouble()
            val centerWorldE = anchor.east - (panOffset.x / scalePxPerMeter.toDouble())
            val centerWorldN = anchor.north + (panOffset.y / scalePxPerMeter.toDouble())
            val visMinN = centerWorldN - halfWorldN
            val visMaxN = centerWorldN + halfWorldN
            val visMinE = centerWorldE - halfWorldE
            val visMaxE = centerWorldE + halfWorldE

            // Online/Cached Basemap Tiles (pure synchronous draw from memory cache)
            if (tilePlan != null) {
                val screenMidX = size.width / 2.0
                val screenMidY = size.height / 2.0
                for (tx in tilePlan.txMin..tilePlan.txMax) {
                    for (ty in tilePlan.tyMin..tilePlan.tyMax) {
                        val bmp = TileCacheManager.getMemory(basemap, tilePlan.zoom, tx, ty) ?: continue
                        val left = (screenMidX + (tx - tilePlan.txCenter) * tilePlan.tilePx).roundToInt()
                        val top = (screenMidY + (ty - tilePlan.tyCenter) * tilePlan.tilePx).roundToInt()
                        val right = (screenMidX + (tx + 1 - tilePlan.txCenter) * tilePlan.tilePx).roundToInt()
                        val bottom = (screenMidY + (ty + 1 - tilePlan.tyCenter) * tilePlan.tilePx).roundToInt()
                        val w = (right - left).coerceAtLeast(1)
                        val h = (bottom - top).coerceAtLeast(1)
                        if (right < 0 || left > size.width || bottom < 0 || top > size.height) continue
                        drawImage(
                            image = bmp,
                            dstOffset = IntOffset(left, top),
                            dstSize = IntSize(w, h)
                        )
                    }
                }
            }

            // Metric offline coordinate grid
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

            // DXF vector underlay (skip polylines/lines if already persisted to project lines to prevent 2x redraw)
            if (dxfOverlay != null && !hasPersistedDxf) {
                val dxfColor = if (basemap == BasemapLayer.OFFLINE_GRID) Color(0xFF475569) else Color(0xFFFDE047)
                dxfOverlay.lines.forEach { l ->
                    if (max(l.start.north, l.end.north) >= visMinN && min(l.start.north, l.end.north) <= visMaxN &&
                        max(l.start.east, l.end.east) >= visMinE && min(l.start.east, l.end.east) <= visMaxE
                    ) {
                        drawLine(dxfColor, toScreen(l.start), toScreen(l.end), 2f)
                    }
                }
                dxfOverlay.polylines.forEach { pl ->
                    if (pl.vertices.size >= 2) {
                        reusablePath.reset()
                        pl.vertices.forEachIndexed { idx, p ->
                            val pt = toScreen(p)
                            if (idx == 0) reusablePath.moveTo(pt.x, pt.y) else reusablePath.lineTo(pt.x, pt.y)
                        }
                        if (pl.closed) reusablePath.close()
                        drawPath(reusablePath, dxfColor, style = Stroke(2.2f))
                    }
                }
                dxfOverlay.points.forEach { p ->
                    if (p.north in visMinN..visMaxN && p.east in visMinE..visMaxE) {
                        drawCircle(dxfColor, 4.5f, toScreen(GridCoord(p.north, p.east, p.elev)))
                    }
                }
            }

            // Project Lines/Arcs (pre-parsed + viewport-culled + zero per-frame Path allocation)
            val lineColor = if (basemap == BasemapLayer.OFFLINE_GRID) TerraFixColors.PrimaryTealDark else Color(0xFF2DD4BF)
            for (pl in parsedLines) {
                if (!pl.intersects(visMinN, visMaxN, visMinE, visMaxE)) continue
                reusablePath.reset()
                val verts = pl.vertices
                for (idx in verts.indices) {
                    val pt = toScreen(verts[idx])
                    if (idx == 0) reusablePath.moveTo(pt.x, pt.y) else reusablePath.lineTo(pt.x, pt.y)
                }
                if (pl.isClosed) reusablePath.close()
                drawPath(reusablePath, lineColor, style = Stroke(3.0f))
            }

            // Active Area Polygon preview
            if (areaPolygon.size >= 2) {
                reusablePath.reset()
                areaPolygon.forEachIndexed { idx, p ->
                    val pt = toScreen(p)
                    if (idx == 0) reusablePath.moveTo(pt.x, pt.y) else reusablePath.lineTo(pt.x, pt.y)
                }
                if (areaPolygon.size >= 3) reusablePath.close()
                drawPath(reusablePath, TerraFixColors.PrimaryTealDark.copy(alpha = 0.25f))
                drawPath(reusablePath, TerraFixColors.PrimaryTealDark, style = Stroke(3f))
            }

            // Surveyed & Control Points (viewport-culled)
            for (p in points) {
                if (p.north !in visMinN..visMaxN || p.east !in visMinE..visMaxE) continue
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
