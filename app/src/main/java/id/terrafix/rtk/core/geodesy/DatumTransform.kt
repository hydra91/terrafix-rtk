package id.terrafix.rtk.core.geodesy

import kotlin.math.*

object DatumTransform {
    private const val ARCSEC_TO_RAD = Math.PI / (180.0 * 3600.0)

    fun geodeticToEcef(g: GeodeticCoord, ell: Ellipsoid): EcefCoord {
        val phi = Math.toRadians(g.latDeg)
        val lam = Math.toRadians(g.lonDeg)
        val sinP = sin(phi)
        val cosP = cos(phi)
        val nu = ell.a / sqrt(1.0 - ell.e2 * sinP * sinP)
        val x = (nu + g.ellipHeight) * cosP * cos(lam)
        val y = (nu + g.ellipHeight) * cosP * sin(lam)
        val z = (nu * (1.0 - ell.e2) + g.ellipHeight) * sinP
        return EcefCoord(x, y, z)
    }

    fun ecefToGeodetic(e: EcefCoord, ell: Ellipsoid): GeodeticCoord {
        val p = hypot(e.x, e.y)
        val lam = atan2(e.y, e.x)
        var phi = atan2(e.z, p * (1.0 - ell.e2))
        var h = 0.0
        repeat(10) {
            val sinP = sin(phi)
            val nu = ell.a / sqrt(1.0 - ell.e2 * sinP * sinP)
            h = p / cos(phi) - nu
            val nextPhi = atan2(e.z, p * (1.0 - ell.e2 * nu / (nu + h)))
            if (abs(nextPhi - phi) < 1e-13) {
                phi = nextPhi
                return@repeat
            }
            phi = nextPhi
        }
        val sinP = sin(phi)
        val nu = ell.a / sqrt(1.0 - ell.e2 * sinP * sinP)
        h = if (abs(cos(phi)) > 1e-10) p / cos(phi) - nu else abs(e.z) / abs(sinP) - nu * (1.0 - ell.e2)
        return GeodeticCoord(Math.toDegrees(phi), Math.toDegrees(lam), h)
    }

    fun applyHelmertForward(e: EcefCoord, p: HelmertParams): EcefCoord {
        if (p.isIdentity) return e
        val s = 1.0 + p.scalePpm * 1e-6
        val rx = p.rxArcSec * ARCSEC_TO_RAD
        val ry = p.ryArcSec * ARCSEC_TO_RAD
        val rz = p.rzArcSec * ARCSEC_TO_RAD
        val x = p.dx + s * (e.x - rz * e.y + ry * e.z)
        val y = p.dy + s * (rz * e.x + e.y - rx * e.z)
        val z = p.dz + s * (-ry * e.x + rx * e.y + e.z)
        return EcefCoord(x, y, z)
    }

    fun applyHelmertInverse(e: EcefCoord, p: HelmertParams): EcefCoord {
        if (p.isIdentity) return e
        val inv = HelmertParams(
            dx = -p.dx, dy = -p.dy, dz = -p.dz,
            rxArcSec = -p.rxArcSec, ryArcSec = -p.ryArcSec, rzArcSec = -p.rzArcSec,
            scalePpm = -p.scalePpm
        )
        return applyHelmertForward(e, inv)
    }
}
