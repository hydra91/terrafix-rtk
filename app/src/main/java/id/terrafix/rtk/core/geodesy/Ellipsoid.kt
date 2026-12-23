package id.terrafix.rtk.core.geodesy

data class Ellipsoid(
    val name: String,
    val a: Double,
    val invF: Double
) {
    val f: Double get() = 1.0 / invF
    val b: Double get() = a * (1.0 - f)
    val e2: Double get() = 2.0 * f - f * f
    val e: Double get() = kotlin.math.sqrt(e2)
    val n: Double get() = f / (2.0 - f)

    companion object {
        val WGS84 = Ellipsoid("WGS 84", 6378137.0, 298.257223563)
        val GRS80 = Ellipsoid("GRS 80", 6378137.0, 298.257222101)
        val BESSEL_1841 = Ellipsoid("Bessel 1841", 6377397.155, 299.1528128)
        val CLARKE_1866 = Ellipsoid("Clarke 1866", 6378206.4, 294.9786982)
        val ALL = listOf(WGS84, GRS80, BESSEL_1841, CLARKE_1866)
        fun byName(name: String): Ellipsoid = ALL.firstOrNull { it.name == name } ?: WGS84
    }
}
