package id.terrafix.rtk.ui.survey

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import id.terrafix.rtk.core.geodesy.GridCoord
import id.terrafix.rtk.core.io.DxfCodec
import id.terrafix.rtk.core.io.DxfDocument
import id.terrafix.rtk.data.local.LineArcEntity
import id.terrafix.rtk.data.local.SurveyPointEntity
import id.terrafix.rtk.ui.theme.TerraFixColors

@Composable
fun SurveyCanvas(
    points: List<SurveyPointEntity>,
    lines: List<LineArcEntity>,
    dxfOverlay: DxfDocument? = null,
    liveGrid: GridCoord? = null,
    stakeTarget: GridCoord? = null,
    areaPolygon: List<GridCoord> = emptyList(),
    modifier: Modifier = Modifier
) {
    var scalePxPerMeter by remember { mutableStateOf(6f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    val anchor = remember(liveGrid, points.size) {
        when {
            liveGrid != null && (liveGrid.north != 0.0 || liveGrid.east != 0.0) -> liveGrid
            points.isNotEmpty() -> GridCoord(points.first().north, points.first().east, points.first().elev)
            else -> GridCoord(0.0, 0.0, 0.0)
        }
    }

    Box(
        modifier = modifier
            .background(Color(0xFFF1F5F9))
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scalePxPerMeter = (scalePxPerMeter * zoom).coerceIn(0.2f, 250f)
                    panOffset += pan
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f + panOffset.x
            val cy = size.height / 2f + panOffset.y
            fun toScreen(g: GridCoord): Offset {
                val dx = ((g.east - anchor.east) * scalePxPerMeter).toFloat()
                val dy = -((g.north - anchor.north) * scalePxPerMeter).toFloat()
                return Offset(cx + dx, cy + dy)
            }

            // Metric offline coordinate grid
            val stepPx = (25f * scalePxPerMeter).coerceIn(40f, 160f)
            var gx = cx % stepPx
            while (gx < size.width) {
                drawLine(Color(0xFFCBD5E1), Offset(gx, 0f), Offset(gx, size.height), 1f)
                gx += stepPx
            }
            var gy = cy % stepPx
            while (gy < size.height) {
                drawLine(Color(0xFFCBD5E1), Offset(0f, gy), Offset(size.width, gy), 1f)
                gy += stepPx
            }

            // DXF vector underlay
            dxfOverlay?.let { dxf ->
                dxf.lines.forEach { l ->
                    drawLine(Color(0xFF64748B), toScreen(l.start), toScreen(l.end), 1.5f)
                }
                dxf.polylines.forEach { pl ->
                    if (pl.vertices.size >= 2) {
                        val path = Path()
                        pl.vertices.forEachIndexed { idx, v ->
                            val pt = toScreen(v)
                            if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                        }
                        if (pl.closed) path.close()
                        drawPath(path, Color(0xFF475569), style = Stroke(2f))
                    }
                }
                dxf.points.forEach { p ->
                    drawCircle(Color(0xFF64748B), 4f, toScreen(GridCoord(p.north, p.east, p.elev)))
                }
            }

            // Project Lines/Arcs
            lines.forEach { l ->
                val verts = DxfCodec.parseVertices(l.verticesSerialized)
                if (verts.size >= 2) {
                    val path = Path()
                    verts.forEachIndexed { idx, v ->
                        val pt = toScreen(v)
                        if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                    }
                    if (l.isClosedPolygon) path.close()
                    drawPath(path, TerraFixColors.PrimaryTeal, style = Stroke(3f))
                }
            }

            // Active Area Polygon preview
            if (areaPolygon.size >= 2) {
                val path = Path()
                areaPolygon.forEachIndexed { idx, v ->
                    val pt = toScreen(v)
                    if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                }
                if (areaPolygon.size >= 3) path.close()
                drawPath(path, TerraFixColors.PrimaryTeal.copy(alpha = 0.2f))
                drawPath(path, TerraFixColors.PrimaryTeal, style = Stroke(3f))
            }

            // Surveyed & Control Points
            points.forEach { p ->
                val pos = toScreen(GridCoord(p.north, p.east, p.elev))
                val col = if (p.pointType == "CONTROL") TerraFixColors.SingleRed else TerraFixColors.SlateNavy
                drawCircle(col, 6f, pos)
                drawCircle(Color.White, 2.5f, pos)
            }

            // Stakeout target & guidance vector
            if (stakeTarget != null) {
                val tPos = toScreen(stakeTarget)
                drawCircle(TerraFixColors.AccentAmber, 14f, tPos, style = Stroke(3f))
                drawCircle(TerraFixColors.AccentAmber, 5f, tPos)
                if (liveGrid != null) {
                    drawLine(TerraFixColors.AccentAmber, toScreen(liveGrid), tPos, 3f)
                }
            }

            // Live Rover Crosshair
            if (liveGrid != null && (liveGrid.north != 0.0 || liveGrid.east != 0.0)) {
                val r = toScreen(liveGrid)
                drawCircle(TerraFixColors.FixGreen.copy(alpha = 0.25f), 20f, r)
                drawCircle(TerraFixColors.FixGreen, 8f, r)
                drawLine(TerraFixColors.SlateNavy, Offset(r.x - 16f, r.y), Offset(r.x + 16f, r.y), 2f)
                drawLine(TerraFixColors.SlateNavy, Offset(r.x, r.y - 16f), Offset(r.x, r.y + 16f), 2f)
            }
        }
    }
}
