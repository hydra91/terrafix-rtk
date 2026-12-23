package id.terrafix.rtk.core.gnss

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot

class NmeaParser {
    private val gsvBuffer = mutableMapOf<String, MutableList<SatelliteInfo>>()
    private val usedPrns = mutableSetOf<Int>()

    fun verifyChecksum(line: String): Boolean {
        if (!line.startsWith("$")) return false
        val star = line.indexOf('*')
        if (star < 0 || star + 3 > line.length) return false
        val expected = line.substring(star + 1, star + 3).toIntOrNull(16) ?: return false
        var xor = 0
        for (i in 1 until star) xor = xor xor line[i].code
        return xor == expected
    }

    fun parseLine(rawLine: String, current: GnssFixState): GnssFixState {
        val line = rawLine.trim()
        if (!line.startsWith("$") || !verifyChecksum(line)) return current
        val body = line.substring(1, line.indexOf('*'))
        val parts = body.split(',')
        if (parts.isEmpty() || parts[0].length < 5) return current
        val talker = parts[0].substring(0, 2)
        val type = parts[0].substring(2)

        return when (type) {
            "GGA" -> parseGga(parts, current)
            "GST" -> parseGst(parts, current)
            "GSA" -> parseGsa(parts, current)
            "GSV" -> parseGsv(talker, parts, current)
            "RMC" -> parseRmc(parts, current)
            "VTG" -> parseVtg(parts, current)
            else -> current
        }
    }

    private fun parseCoord(value: String, hemi: String): Double? {
        if (value.isBlank()) return null
        val dot = value.indexOf('.')
        val degLen = if (dot >= 4) dot - 2 else return null
        val deg = value.substring(0, degLen).toDoubleOrNull() ?: return null
        val min = value.substring(degLen).toDoubleOrNull() ?: return null
        var res = deg + min / 60.0
        if (hemi == "S" || hemi == "W") res = -res
        return res
    }

    private fun parseGga(p: List<String>, cur: GnssFixState): GnssFixState {
        if (p.size < 14) return cur
        val lat = parseCoord(p[2], p[3]) ?: cur.latDeg
        val lon = parseCoord(p[4], p[5]) ?: cur.lonDeg
        val fix = when (p[6].toIntOrNull() ?: 0) {
            1 -> FixQuality.SINGLE
            2 -> FixQuality.DGPS
            4 -> FixQuality.FIXED
            5 -> FixQuality.FLOAT
            else -> FixQuality.NONE
        }
        val sats = p[7].toIntOrNull() ?: cur.satUsed
        val hdop = p[8].toDoubleOrNull() ?: cur.hdop
        val orthoH = p[9].toDoubleOrNull() ?: 0.0
        val geoidSep = p[11].toDoubleOrNull() ?: 0.0
        val ellipH = orthoH + geoidSep
        val diffAge = p.getOrNull(13)?.toDoubleOrNull() ?: -1.0
        val baseId = p.getOrNull(14)?.trim().orEmpty()
        return cur.copy(
            latDeg = lat,
            lonDeg = lon,
            ellipHeight = ellipH,
            geoidSep = geoidSep,
            fixQuality = fix,
            satUsed = sats,
            hdop = hdop,
            diffAgeSec = diffAge,
            baseStationId = baseId.ifEmpty { cur.baseStationId },
            utcTime = p[1]
        )
    }

    private fun parseGst(p: List<String>, cur: GnssFixState): GnssFixState {
        if (p.size < 9) return cur
        val latStd = p[6].toDoubleOrNull() ?: return cur
        val lonStd = p[7].toDoubleOrNull() ?: return cur
        val altStd = p[8].toDoubleOrNull() ?: cur.vrms
        return cur.copy(hrms = hypot(latStd, lonStd), vrms = altStd)
    }

    private fun parseGsa(p: List<String>, cur: GnssFixState): GnssFixState {
        if (p.size < 18) return cur
        for (i in 3..14) p[i].toIntOrNull()?.let { usedPrns.add(it) }
        val pdop = p[15].toDoubleOrNull() ?: cur.pdop
        val hdop = p[16].toDoubleOrNull() ?: cur.hdop
        val vdop = p[17].toDoubleOrNull() ?: cur.vdop
        return cur.copy(pdop = pdop, hdop = hdop, vdop = vdop)
    }

    private fun parseGsv(talker: String, p: List<String>, cur: GnssFixState): GnssFixState {
        if (p.size < 4) return cur
        val totalMsgs = p[1].toIntOrNull() ?: return cur
        val msgNum = p[2].toIntOrNull() ?: return cur
        val constellation = when (talker) {
            "GP" -> "GPS"
            "GL" -> "GLO"
            "GB", "BD" -> "BDS"
            "GA" -> "GAL"
            "GQ" -> "QZSS"
            else -> talker
        }
        val list = if (msgNum == 1) mutableListOf<SatelliteInfo>().also { gsvBuffer[constellation] = it }
        else gsvBuffer.getOrPut(constellation) { mutableListOf() }

        var idx = 4
        while (idx + 3 < p.size) {
            val prn = p[idx].toIntOrNull()
            val elev = p[idx + 1].toIntOrNull() ?: 0
            val az = p[idx + 2].toIntOrNull() ?: 0
            val snr = p[idx + 3].toIntOrNull() ?: 0
            if (prn != null) {
                list += SatelliteInfo(prn, constellation, elev, az, snr, prn in usedPrns)
            }
            idx += 4
        }
        return if (msgNum == totalMsgs) {
            val all = gsvBuffer.values.flatten()
            cur.copy(satInView = all.size, satellites = all)
        } else cur
    }

    private fun parseRmc(p: List<String>, cur: GnssFixState): GnssFixState {
        if (p.size < 9) return cur
        val knots = p[7].toDoubleOrNull()
        val course = p[8].toDoubleOrNull()
        return cur.copy(
            speedMps = if (knots != null) knots * 0.514444 else cur.speedMps,
            headingDeg = course ?: cur.headingDeg
        )
    }

    private fun parseVtg(p: List<String>, cur: GnssFixState): GnssFixState {
        if (p.size < 8) return cur
        val course = p[1].toDoubleOrNull()
        val kmh = p[7].toDoubleOrNull()
        return cur.copy(
            headingDeg = course ?: cur.headingDeg,
            speedMps = if (kmh != null) kmh / 3.6 else cur.speedMps
        )
    }

    /**
     * Converts any valid $xxGGA sentence (e.g. $GNGGA) into $GPGGA with fresh XOR checksum,
     * required by older NTRIP casters (including BIG InaCORS Nearest/VRS).
     */
    fun toGpGga(rawGga: String): String? {
        val clean = rawGga.trim()
        if (!clean.startsWith("$") || !clean.contains("*")) return null
        val body = clean.substring(1, clean.indexOf('*'))
        if (body.length < 6 || body.substring(2, 5) != "GGA") return null
        val gpBody = "GP" + body.substring(2)
        var xor = 0
        for (c in gpBody) xor = xor xor c.code
        return String.format(Locale.US, "$%s*%02X\r\n", gpBody, xor)
    }

    fun formatGga(latDeg: Double, lonDeg: Double, ellipH: Double, utcHhMmSs: String = "000000.00"): String {
        val latAbs = abs(latDeg)
        val latD = floor(latAbs).toInt()
        val latM = (latAbs - latD) * 60.0
        val latH = if (latDeg < 0) "S" else "N"

        val lonAbs = abs(lonDeg)
        val lonD = floor(lonAbs).toInt()
        val lonM = (lonAbs - lonD) * 60.0
        val lonH = if (lonDeg < 0) "W" else "E"

        val body = String.format(
            Locale.US,
            "GPGGA,%s,%02d%07.4f,%s,%03d%07.4f,%s,1,08,1.0,%.3f,M,0.0,M,,",
            utcHhMmSs, latD, latM, latH, lonD, lonM, lonH, ellipH
        )
        var xor = 0
        for (c in body) xor = xor xor c.code
        return String.format(Locale.US, "$%s*%02X\r\n", body, xor)
    }
}
