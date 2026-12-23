package id.terrafix.rtk.core.io

import id.terrafix.rtk.data.local.SurveyPointEntity
import java.util.Locale

data class CsvFormatConfig(
    val delimiter: Char = ',',
    val hasHeader: Boolean = true,
    val colName: Int = 0,
    val colNorth: Int = 1,
    val colEast: Int = 2,
    val colElev: Int = 3,
    val colCode: Int = 4
)

data class ImportedPoint(
    val name: String,
    val north: Double,
    val east: Double,
    val elev: Double,
    val code: String
)

object CsvCodec {
    fun importPoints(input: String, config: CsvFormatConfig = CsvFormatConfig()): List<ImportedPoint> {
        val cleaned = input.removePrefix("\uFEFF")
        val lines = cleaned.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val start = if (config.hasHeader && lines.isNotEmpty()) 1 else 0
        val out = mutableListOf<ImportedPoint>()
        for (i in start until lines.size) {
            val cols = lines[i].split(config.delimiter).map { it.trim().trim('"') }
            val name = cols.getOrNull(config.colName)?.ifEmpty { "IMP_$i" } ?: continue
            val n = cols.getOrNull(config.colNorth)?.replace(',', '.')?.toDoubleOrNull() ?: continue
            val e = cols.getOrNull(config.colEast)?.replace(',', '.')?.toDoubleOrNull() ?: continue
            val z = cols.getOrNull(config.colElev)?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
            val code = cols.getOrNull(config.colCode) ?: ""
            out += ImportedPoint(name, n, e, z, code)
        }
        return out
    }

    fun exportPoints(points: List<SurveyPointEntity>, config: CsvFormatConfig = CsvFormatConfig()): String {
        val d = config.delimiter
        return buildString {
            if (config.hasHeader) appendLine("Name${d}North${d}East${d}Elev${d}Code${d}Fix${d}HRMS${d}VRMS")
            for (p in points) {
                appendLine(
                    String.format(
                        Locale.US,
                        "%s%c%.4f%c%.4f%c%.4f%c%s%c%s%c%.4f%c%.4f",
                        p.name, d, p.north, d, p.east, d, p.elev, d, p.code, d, p.fixQuality, d, p.hrms, d, p.vrms
                    )
                )
            }
        }
    }
}
