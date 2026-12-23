package id.terrafix.rtk.core.io

import id.terrafix.rtk.data.local.LineArcEntity
import id.terrafix.rtk.data.local.SurveyPointEntity
import id.terrafix.rtk.data.local.TrackLogEntity
import java.util.Locale

data class ImportedWgsPoint(val name: String, val latDeg: Double, val lonDeg: Double, val ellipH: Double)

object KmlGeoJsonCodec {

    fun exportKml(projectName: String, points: List<SurveyPointEntity>, lines: List<LineArcEntity>): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<kml xmlns="http://www.opengis.net/kml/2.2"><Document><name>$projectName</name>""")
        for (p in points) {
            appendLine(
                String.format(
                    Locale.US,
                    "<Placemark><name>%s</name><description>%s</description><Point><coordinates>%.8f,%.8f,%.3f</coordinates></Point></Placemark>",
                    p.name, p.code, p.rawLon, p.rawLat, p.rawEllipH
                )
            )
        }
        appendLine("</Document></kml>")
    }

    fun parseKml(xml: String): List<ImportedWgsPoint> {
        val out = mutableListOf<ImportedWgsPoint>()
        val pmRegex = Regex("<Placemark>(.*?)</Placemark>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val nameRegex = Regex("<name>(.*?)</name>", RegexOption.IGNORE_CASE)
        val coordRegex = Regex("<coordinates>(.*?)</coordinates>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        pmRegex.findAll(xml).forEachIndexed { idx, m ->
            val block = m.groupValues[1]
            val name = nameRegex.find(block)?.groupValues?.get(1)?.trim() ?: "KML_${idx + 1}"
            val c = coordRegex.find(block)?.groupValues?.get(1)?.trim()?.split(Regex("\\s+"))?.firstOrNull() ?: return@forEachIndexed
            val parts = c.split(',')
            if (parts.size >= 2) {
                val lon = parts[0].toDoubleOrNull() ?: return@forEachIndexed
                val lat = parts[1].toDoubleOrNull() ?: return@forEachIndexed
                val h = parts.getOrNull(2)?.toDoubleOrNull() ?: 0.0
                out += ImportedWgsPoint(name, lat, lon, h)
            }
        }
        return out
    }

    fun exportGeoJson(points: List<SurveyPointEntity>, lines: List<LineArcEntity>): String = buildString {
        append("""{"type":"FeatureCollection","features":[""")
        points.forEachIndexed { idx, p ->
            if (idx > 0) append(',')
            append(
                String.format(
                    Locale.US,
                    """{"type":"Feature","properties":{"name":"%s","code":"%s","fix":"%s"},"geometry":{"type":"Point","coordinates":[%.8f,%.8f,%.3f]}}""",
                    p.name.replace("\"", ""), p.code.replace("\"", ""), p.fixQuality, p.rawLon, p.rawLat, p.rawEllipH
                )
            )
        }
        append("]}")
    }

    fun parseGeoJson(json: String): List<ImportedWgsPoint> {
        val out = mutableListOf<ImportedWgsPoint>()
        val featureRegex = Regex(""""name"\s*:\s*"([^"]*)"[^}]*\},"geometry"\s*:\s*\{"type"\s*:\s*"Point"\s*,\s*"coordinates"\s*:\s*\[([^\]]+)\]""")
        featureRegex.findAll(json).forEach { m ->
            val name = m.groupValues[1]
            val parts = m.groupValues[2].split(',').mapNotNull { it.trim().toDoubleOrNull() }
            if (parts.size >= 2) {
                out += ImportedWgsPoint(name, parts[1], parts[0], parts.getOrNull(2) ?: 0.0)
            }
        }
        return out
    }

    fun exportGpxTrack(points: List<TrackLogEntity>): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?><gpx version="1.1" creator="TerraFix RTK"><trk><name>TerraFix Track</name><trkseg>""")
        for (p in points) {
            appendLine(String.format(Locale.US, """<trkpt lat="%.8f" lon="%.8f"><ele>%.3f</ele></trkpt>""", p.latDeg, p.lonDeg, p.ellipH))
        }
        appendLine("</trkseg></trk></gpx>")
    }
}
