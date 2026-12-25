package id.terrafix.rtk.core.io

import id.terrafix.rtk.core.geodesy.GridCoord
import id.terrafix.rtk.data.local.LineArcEntity
import id.terrafix.rtk.data.local.SurveyPointEntity
import java.util.Locale

data class DxfPoint(val east: Double, val north: Double, val elev: Double, val layer: String)
data class DxfLine(val start: GridCoord, val end: GridCoord, val layer: String)
data class DxfPolyline(val vertices: List<GridCoord>, val closed: Boolean, val layer: String)
data class DxfArc(val center: GridCoord, val radius: Double, val startDeg: Double, val endDeg: Double, val layer: String)
data class DxfCircle(val center: GridCoord, val radius: Double, val layer: String)
data class DxfText(val pos: GridCoord, val text: String, val layer: String)

data class DxfDocument(
    val layers: List<String> = emptyList(),
    val points: List<DxfPoint> = emptyList(),
    val lines: List<DxfLine> = emptyList(),
    val polylines: List<DxfPolyline> = emptyList(),
    val arcs: List<DxfArc> = emptyList(),
    val circles: List<DxfCircle> = emptyList(),
    val texts: List<DxfText> = emptyList()
)

object DxfCodec {

    fun parseVertices(serialized: String): List<GridCoord> =
        serialized.split(';').mapNotNull { seg ->
            val p = seg.trim().split(',')
            if (p.size >= 2) {
                val n = p[0].toDoubleOrNull() ?: return@mapNotNull null
                val e = p[1].toDoubleOrNull() ?: return@mapNotNull null
                val z = p.getOrNull(2)?.toDoubleOrNull() ?: 0.0
                GridCoord(n, e, z)
            } else null
        }

    fun serializeVertices(vertices: List<GridCoord>): String =
        vertices.joinToString(";") { String.format(Locale.US, "%.4f,%.4f,%.4f", it.north, it.east, it.elev) }

    fun export(points: List<SurveyPointEntity>, lines: List<LineArcEntity>): String = buildString {
        appendLine("0\nSECTION\n2\nHEADER\n9\n\$ACADVER\n1\nAC1015\n0\nENDSEC")
        appendLine("0\nSECTION\n2\nENTITIES")
        for (p in points) {
            appendLine("0\nPOINT\n8\n${p.layerName.ifBlank { "0" }}")
            appendLine(String.format(Locale.US, "10\n%.4f\n20\n%.4f\n30\n%.4f", p.east, p.north, p.elev))
            appendLine("0\nTEXT\n8\n${p.layerName.ifBlank { "0" }}")
            appendLine(String.format(Locale.US, "10\n%.4f\n20\n%.4f\n30\n%.4f\n40\n0.5\n1\n%s", p.east + 0.2, p.north + 0.2, p.elev, p.name))
        }
        for (l in lines) {
            val verts = parseVertices(l.verticesSerialized)
            if (verts.size < 2) continue
            appendLine("0\nLWPOLYLINE\n8\n${l.layerName.ifBlank { "0" }}\n90\n${verts.size}\n70\n${if (l.isClosedPolygon) 1 else 0}")
            for (v in verts) {
                appendLine(String.format(Locale.US, "10\n%.4f\n20\n%.4f", v.east, v.north))
            }
        }
        appendLine("0\nENDSEC\n0\nEOF")
    }

    fun parse(dxfText: String): DxfDocument {
        val raw = dxfText.lines().map { it.trim() }
        val layers = linkedSetOf<String>()
        val points = mutableListOf<DxfPoint>()
        val lines = mutableListOf<DxfLine>()
        val polylines = mutableListOf<DxfPolyline>()
        val arcs = mutableListOf<DxfArc>()
        val circles = mutableListOf<DxfCircle>()
        val texts = mutableListOf<DxfText>()

        var i = 0
        var inEntities = false
        var activePolyLayer: String? = null
        var activePolyClosed = false
        var activePolyVerts: MutableList<GridCoord>? = null

        while (i + 1 < raw.size) {
            val code = raw[i].toIntOrNull()
            val value = raw[i + 1]
            i += 2
            if (code == 2 && value == "ENTITIES") { inEntities = true; continue }
            if (code == 0 && value == "ENDSEC" && inEntities) {
                activePolyVerts?.takeIf { it.isNotEmpty() }?.let {
                    polylines += DxfPolyline(it, activePolyClosed, activePolyLayer ?: "0")
                }
                activePolyVerts = null
                inEntities = false
                continue
            }
            if (!inEntities || code != 0) continue

            val entityType = value
            val pairs = mutableListOf<Pair<Int, String>>()
            while (i + 1 < raw.size) {
                val c = raw[i].toIntOrNull() ?: break
                if (c == 0) break
                pairs += c to raw[i + 1]
                i += 2
            }
            val layer = pairs.firstOrNull { it.first == 8 }?.second ?: "0"
            layers += layer
            fun d(c: Int) = pairs.firstOrNull { it.first == c }?.second?.toDoubleOrNull() ?: 0.0

            when (entityType) {
                "POINT" -> points += DxfPoint(d(10), d(20), d(30), layer)
                "LINE" -> lines += DxfLine(GridCoord(d(20), d(10), d(30)), GridCoord(d(21), d(11), d(31)), layer)
                "CIRCLE" -> circles += DxfCircle(GridCoord(d(20), d(10), d(30)), d(40), layer)
                "ARC" -> arcs += DxfArc(GridCoord(d(20), d(10), d(30)), d(40), d(50), d(51), layer)
                "TEXT" -> texts += DxfText(GridCoord(d(20), d(10), d(30)), pairs.firstOrNull { it.first == 1 }?.second.orEmpty(), layer)
                "POLYLINE" -> {
                    activePolyVerts?.takeIf { it.isNotEmpty() }?.let {
                        polylines += DxfPolyline(it, activePolyClosed, activePolyLayer ?: "0")
                    }
                    activePolyLayer = layer
                    activePolyClosed = ((pairs.firstOrNull { it.first == 70 }?.second?.toIntOrNull() ?: 0) and 1) == 1
                    activePolyVerts = mutableListOf()
                }
                "VERTEX" -> {
                    activePolyVerts?.add(GridCoord(d(20), d(10), d(30)))
                }
                "SEQEND" -> {
                    activePolyVerts?.takeIf { it.isNotEmpty() }?.let {
                        polylines += DxfPolyline(it, activePolyClosed, activePolyLayer ?: "0")
                    }
                    activePolyVerts = null
                }
                "LWPOLYLINE" -> {
                    val closed = ((pairs.firstOrNull { it.first == 70 }?.second?.toIntOrNull() ?: 0) and 1) == 1
                    val verts = mutableListOf<GridCoord>()
                    var curE: Double? = null
                    for ((c, v) in pairs) {
                        if (c == 10) curE = v.toDoubleOrNull()
                        else if (c == 20 && curE != null) {
                            verts += GridCoord(v.toDoubleOrNull() ?: 0.0, curE!!, 0.0)
                            curE = null
                        }
                    }
                    if (verts.isNotEmpty()) polylines += DxfPolyline(verts, closed, layer)
                }
            }
        }
        return DxfDocument(layers.toList(), points, lines, polylines, arcs, circles, texts)
    }
}
