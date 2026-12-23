package id.terrafix.rtk.core.cogo

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

data class DmsAngle(val degrees: Int, val minutes: Int, val seconds: Double, val negative: Boolean = false)

object AngleUtils {
    fun normalizeAzimuth(deg: Double): Double {
        var a = deg % 360.0
        if (a < 0.0) a += 360.0
        return a
    }

    fun degToDms(deg: Double): DmsAngle {
        val neg = deg < 0.0
        val a = abs(deg)
        val d = floor(a).toInt()
        val mFull = (a - d) * 60.0
        val m = floor(mFull).toInt()
        val s = (mFull - m) * 60.0
        return DmsAngle(d, m, s, neg)
    }

    fun dmsToDeg(dms: DmsAngle): Double {
        val v = abs(dms.degrees) + dms.minutes / 60.0 + dms.seconds / 3600.0
        return if (dms.negative) -v else v
    }

    fun degToRad(deg: Double): Double = Math.toRadians(deg)
    fun radToDeg(rad: Double): Double = Math.toDegrees(rad)
    fun degToGon(deg: Double): Double = deg * (400.0 / 360.0)
    fun gonToDeg(gon: Double): Double = gon * (360.0 / 400.0)

    fun formatDms(deg: Double): String {
        val d = degToDms(deg)
        val sign = if (d.negative) "-" else ""
        return String.format(Locale.US, "%s%d°%02d'%05.2f\"", sign, d.degrees, d.minutes, d.seconds)
    }

    fun azimuthToQuadrantBearing(azDeg: Double): String {
        val az = normalizeAzimuth(azDeg)
        return when {
            az <= 90.0 -> "N ${formatDms(az)} E"
            az <= 180.0 -> "S ${formatDms(180.0 - az)} E"
            az <= 270.0 -> "S ${formatDms(az - 180.0)} W"
            else -> "N ${formatDms(360.0 - az)} W"
        }
    }
}
