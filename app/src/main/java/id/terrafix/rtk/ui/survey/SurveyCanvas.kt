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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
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

    // Pre-parse all project lines ONCE when `lines` changes — zero String.split during draw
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

    // Debounced tile fetcher: pauses disk/HTTP decodes while fingers are actively zooming/panning
    LaunchedEffect(basemap, anchor, crs, density) {
        if (basemap == BasemapLayer.OFFLINE_GRID || crs == null || (anchor.north == 0.0 && anchor.east == 0.0)) {
            return@LaunchedEffect
        }
        snapshotFlow {
            Triple(scalePxPerMeter, panOffset, canvasWidthPx to canvasHeightPx)
        }.collectLatest { (scale, pan, dims) ->
            delay(110L)
            val centerGrid = GridCoord(
                anchor.north + (pan.y / scale),
                anchor.east - (pan.x / scale),
                anchor.elev
            )
            val wgs = runCatching { GeodesyEngine.gridToWgs84(centerGrid, crs) }.getOrNull()
                ?.takeIf { it.latDeg in -85.0..85.0 && it.lonDeg in -180.0..180.0 }
                ?: return@collectLatest
            val plan = MapViewportMath.computeTileGridPlan(
                latDeg = wgs.latDeg,
                lonDeg = wgs.lonDeg,
                scalePxPerMeter = scale,
                widthPx = dims.first,
                heightPx = dims.second,
                density = density
            )
            val missing = buildList {
                for (tx in plan.txMin..plan.txMax) {
                    for (ty in plan.tyMin..plan.tyMax) {
                        if (TileCacheManager.getMemory(basemap, plan.zoom, tx, ty) == null) {
                            add(tx to ty)
                        }
                    }
                }
            }
            if (missing.isEmpty()) return@collectLatest
            coroutineScope {
                missing.chunked(6).forEach { batch ->
                    val loadedAny = batch.map { (tx, ty) ->
                        async { TileCacheManager.loadTile(ctx, basemap, plan.zoom, tx, ty) != null }
                    }.awaitAll().any { it }
                    if (loadedAny) tileVersion++
                }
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
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val oldScale = scalePxPerMeter
                    val newScale = (oldScale * zoom).coerceIn(0.05f, 250f)
                    val ratio = newScale / oldScale
                    val cx0 = canvasWidthPx / 2f
                    val cy0 = canvasHeightPx / 2f
                    panOffset = Offset(
                        x = (panOffset.x + cx0 - centroid.x) * ratio - (cx0 - centroid.x) + pan.x,
                        y = (panOffset.y + cy0 - centroid.y) * ratio - (cy0 - centroid.y) + pan.y
                    )
                    scalePxPerMeter = newScale
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize().clipToBounds()) {
            // Read zoom/pan/tileVersion ONLY in Draw phase -> zero Compose recomposition during pinch-zoom
            @Suppress("UNUSED_VARIABLE")
            val v = tileVersion
            val curScale = scalePxPerMeter
            val curPan = panOffset

            val cx = size.width / 2f + curPan.x
            val cy = size.height / 2f + curPan.y
            fun toScreen(g: GridCoord): Offset {
                val dx = ((g.east - anchor.east) * curScale).toFloat()
                val dy = -((g.north - anchor.north) * curScale).toFloat()
                return Offset(cx + dx, cy + dy)
            }

            // Visible world bounds for O(1) parcel/point viewport culling
            val halfWorldE = (size.width / 2.0 + 40.0) / curScale.toDouble()
            val halfWorldN = (size.height / 2.0 + 40.0) / curScale.toDouble()
            val centerWorldE = anchor.east - (curPan.x / curScale.toDouble())
            val centerWorldN = anchor.north + (curPan.y / curScale.toDouble())
            val visMinN = centerWorldN - halfWorldN
            val visMaxN = centerWorldN + halfWorldN
            val visMinE = centerWorldE - halfWorldE
            val visMaxE = centerWorldE + halfWorldE

            // Basemap tiles with instant parent-tile (z-1/z-2) fallback during pinch-zoom
            if (basemap != BasemapLayer.OFFLINE_GRID && crs != null && (anchor.north != 0.0 || anchor.east != 0.0)) {
                val centerWgs = runCatching {
                    GeodesyEngine.gridToWgs84(GridCoord(centerWorldN, centerWorldE, anchor.elev), crs)
                }.getOrNull()?.takeIf { it.latDeg in -85.0..85.0 && it.lonDeg in -180.0..180.0 }

                if (centerWgs != null) {
                    val plan = MapViewportMath.computeTileGridPlan(
                        latDeg = centerWgs.latDeg,
                        lonDeg = centerWgs.lonDeg,
                        scalePxPerMeter = curScale,
                        widthPx = size.width,
                        heightPx = size.height,
                        density = density
                    )
                    val screenMidX = size.width / 2.0
                    val screenMidY = size.height / 2.0
                    for (tx in plan.txMin..plan.txMax) {
                        for (ty in plan.tyMin..plan.tyMax) {
                            val left = (screenMidX + (tx - plan.txCenter) * plan.tilePx).roundToInt()
                            val top = (screenMidY + (ty - plan.tyCenter) * plan.tilePx).roundToInt()
                            val right = (screenMidX + (tx + 1 - plan.txCenter) * plan.tilePx).roundToInt()
                            val bottom = (screenMidY + (ty + 1 - plan.tyCenter) * plan.tilePx).roundToInt()
                            val w = (right - left).coerceAtLeast(1)
                            val h = (bottom - top).coerceAtLeast(1)
                            if (right < 0 || left > size.width || bottom < 0 || top > size.height) continue

                            val bmp = TileCacheManager.getMemory(basemap, plan.zoom, tx, ty)
                            if (bmp != null) {
                                drawImage(
                                    image = bmp,
                                    dstOffset = IntOffset(left, top),
                                    dstSize = IntSize(w, h)
                                )
                            } else {
                                // Smooth fallback to cached parent zoom tile while new zoom loads
                                for (deltaZ in 1..2) {
                                    val probeCrop = MapViewportMath.parentTileCrop(plan.zoom, tx, ty, deltaZ, 256) ?: continue
                                    val parentBmp = TileCacheManager.getMemory(basemap, probeCrop.parentZ, probeCrop.parentTx, probeCrop.parentTy)
                                    if (parentBmp != null) {
                                        val exactCrop = if (parentBmp.width == 256) probeCrop else {
                                            MapViewportMath.parentTileCrop(plan.zoom, tx, ty, deltaZ, parentBmp.width) ?: break
                                        }
                                        drawImage(
                                            image = parentBmp,
                                            srcOffset = IntOffset(exactCrop.srcX, exactCrop.srcY),
                                            srcSize = IntSize(exactCrop.srcSize, exactCrop.srcSize),
                                            dstOffset = IntOffset(left, top),
                                            dstSize = IntSize(w, h)
                                        )
                                        break
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Metric offline coordinate grid
            val gridColor = if (basemap == BasemapLayer.OFFLINE_GRID) Color(0xFFCBD5E1) else Color.White.copy(alpha = 0.22f)
            val stepPx = (25f * curScale).coerceIn(40f, 160f)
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

            // DXF vector underlay (skip when already persisted to project lines)
            if (dxfOverlay != null && !hasPersistedDxf) {
                val dxfColor = if (basemap == BasemapLayer.OFFLINE_GRID) Color(0xFF475569) else Color(0xFFFDE047)
                dxfOverlay.lines.forEach { l ->
                    if (max(l.start.north, l.end.north) >= visMinN && min(l.start.north, l.end.north) <= visMaxN &&
                        max(l.start.east, l.end.east) >= visMinE && min(l.start.east, l.end.east) <= visMaxE
                    ) {
                        drawLine(dxfColor, toScreen(l.start), toScreen(l.end), 2f)
                    }
                }
                reusablePath.reset()
                var hasDxfPoly = false
                dxfOverlay.polylines.forEach { pl ->
                    if (pl.vertices.size >= 2) {
                        hasDxfPoly = true
                        pl.vertices.forEachIndexed { idx, p ->
                            val pt = toScreen(p)
                            if (idx == 0) reusablePath.moveTo(pt.x, pt.y) else reusablePath.lineTo(pt.x, pt.y)
                        }
                        if (pl.closed) reusablePath.close()
                    }
                }
                if (hasDxfPoly) drawPath(reusablePath, dxfColor, style = Stroke(2.2f))
                dxfOverlay.points.forEach { p ->
                    if (p.north in visMinN..visMaxN && p.east in visMinE..visMaxE) {
                        drawCircle(dxfColor, 4.5f, toScreen(GridCoord(p.north, p.east, p.elev)))
                    }
                }
            }

            // Project Lines/Arcs: single batched GPU drawPath + 1.5px screen-space vertex LOD decimation
            val lineColor = if (basemap == BasemapLayer.OFFLINE_GRID) TerraFixColors.PrimaryTealDark else Color(0xFF2DD4BF)
            reusablePath.reset()
            var hasVisibleLines = false
            for (pl in parsedLines) {
                if (!pl.intersects(visMinN, visMaxN, visMinE, visMaxE)) continue
                val verts = pl.vertices
                val lastIdx = verts.lastIndex
                if (lastIdx < 1) continue
                hasVisibleLines = true
                val firstPt = toScreen(verts[0])
                reusablePath.moveTo(firstPt.x, firstPt.y)
                var prevX = firstPt.x
                var prevY = firstPt.y
                for (idx in 1..lastIdx) {
                    val pt = toScreen(verts[idx])
                    if (idx == lastIdx || abs(pt.x - prevX) + abs(pt.y - prevY) >= 1.5f) {
                        reusablePath.lineTo(pt.x, pt.y)
                        prevX = pt.x
                        prevY = pt.y
                    }
                }
                if (pl.isClosed) reusablePath.close()
            }
            if (hasVisibleLines) {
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
