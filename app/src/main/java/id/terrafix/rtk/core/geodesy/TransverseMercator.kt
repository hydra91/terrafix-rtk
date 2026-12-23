package id.terrafix.rtk.core.geodesy

import kotlin.math.*

/**
 * 4th-order Krüger / Karney Transverse Mercator projection (accurate < 0.1 mm).
 */
object TransverseMercator {

    private fun atanh(x: Double): Double = 0.5 * ln((1.0 + x) / (1.0 - x))

    fun forward(latDeg: Double, lonDeg: Double, crs: CoordinateSystemConfig): Pair<Double, Double> {
        val ell = crs.ellipsoid
        val n = ell.n
        val n2 = n * n; val n3 = n2 * n; val n4 = n3 * n
        val A = (ell.a / (1.0 + n)) * (1.0 + n2 / 4.0 + n4 / 64.0)

        val alpha1 = 0.5 * n - (2.0 / 3.0) * n2 + (5.0 / 16.0) * n3 + (41.0 / 180.0) * n4
        val alpha2 = (13.0 / 48.0) * n2 - (3.0 / 5.0) * n3 + (557.0 / 1440.0) * n4
        val alpha3 = (61.0 / 240.0) * n3 - (103.0 / 140.0) * n4
        val alpha4 = (49561.0 / 161280.0) * n4

        val phi = Math.toRadians(latDeg)
        val lam = Math.toRadians(lonDeg - crs.centralMeridianDeg)
        val e = ell.e
        val t = sinh(atanh(sin(phi)) - e * atanh(e * sin(phi)))
        val xiP = atan2(t, cos(lam))
        val etaP = atanh(sin(lam) / sqrt(1.0 + t * t))

        val xi = xiP +
            alpha1 * sin(2.0 * xiP) * cosh(2.0 * etaP) +
            alpha2 * sin(4.0 * xiP) * cosh(4.0 * etaP) +
            alpha3 * sin(6.0 * xiP) * cosh(6.0 * etaP) +
            alpha4 * sin(8.0 * xiP) * cosh(8.0 * etaP)

        val eta = etaP +
            alpha1 * cos(2.0 * xiP) * sinh(2.0 * etaP) +
            alpha2 * cos(4.0 * xiP) * sinh(4.0 * etaP) +
            alpha3 * cos(6.0 * xiP) * sinh(6.0 * etaP) +
            alpha4 * cos(8.0 * xiP) * sinh(8.0 * etaP)

        val north = crs.falseNorthing + crs.scaleFactor * A * xi
        val east = crs.falseEasting + crs.scaleFactor * A * eta
        return north to east
    }

    fun inverse(north: Double, east: Double, crs: CoordinateSystemConfig): Pair<Double, Double> {
        val ell = crs.ellipsoid
        val n = ell.n
        val n2 = n * n; val n3 = n2 * n; val n4 = n3 * n
        val A = (ell.a / (1.0 + n)) * (1.0 + n2 / 4.0 + n4 / 64.0)

        val beta1 = 0.5 * n - (2.0 / 3.0) * n2 + (37.0 / 96.0) * n3 - (1.0 / 360.0) * n4
        val beta2 = (1.0 / 48.0) * n2 + (1.0 / 15.0) * n3 - (437.0 / 1440.0) * n4
        val beta3 = (17.0 / 480.0) * n3 - (37.0 / 840.0) * n4
        val beta4 = (4397.0 / 161280.0) * n4

        val xi = (north - crs.falseNorthing) / (crs.scaleFactor * A)
        val eta = (east - crs.falseEasting) / (crs.scaleFactor * A)

        val xiP = xi -
            beta1 * sin(2.0 * xi) * cosh(2.0 * eta) -
            beta2 * sin(4.0 * xi) * cosh(4.0 * eta) -
            beta3 * sin(6.0 * xi) * cosh(6.0 * eta) -
            beta4 * sin(8.0 * xi) * cosh(8.0 * eta)

        val etaP = eta -
            beta1 * cos(2.0 * xi) * sinh(2.0 * eta) -
            beta2 * cos(4.0 * xi) * sinh(4.0 * eta) -
            beta3 * cos(6.0 * xi) * sinh(6.0 * eta) -
            beta4 * cos(8.0 * xi) * sinh(8.0 * eta)

        val chi = asin(sin(xiP) / cosh(etaP))
        val d1 = 2.0 * n - (2.0 / 3.0) * n2 - 2.0 * n3 + (116.0 / 45.0) * n4
        val d2 = (7.0 / 3.0) * n2 - (8.0 / 5.0) * n3 - (227.0 / 45.0) * n4
        val d3 = (56.0 / 15.0) * n3 - (136.0 / 35.0) * n4
        val d4 = (4279.0 / 630.0) * n4

        val phi = chi +
            d1 * sin(2.0 * chi) +
            d2 * sin(4.0 * chi) +
            d3 * sin(6.0 * chi) +
            d4 * sin(8.0 * chi)
        val lam = atan2(sinh(etaP), cos(xiP))

        val latDeg = Math.toDegrees(phi)
        val lonDeg = crs.centralMeridianDeg + Math.toDegrees(lam)
        return latDeg to lonDeg
    }
}
