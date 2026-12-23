package id.terrafix.rtk.core.geodesy

import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Strict 6-step deterministic geodetic pipeline:
 * 1. Antenna reduction (skipped when receiverReducedHeight == true)
 * 2. Base / CORS ECEF shift
 * 3. Optional 3/7-param Bursa-Wolf Helmert datum transform
 * 4. Karney Transverse Mercator projection (UTM / TM-3 DGN95 / Custom TM)
 * 5. Mutually exclusive horizontal calibration (4-param Site Cal OR Single Point Localization)
 * 6. Vertical adjustment (Geoid separation + local vertical calibration)
 */
object GeodesyEngine {

    fun effectiveHeightReduction(antenna: AntennaReduction): Double {
        if (antenna.receiverReducedHeight) return 0.0
        val verticalPole = when (antenna.measureType) {
            AntennaMeasureType.VERTICAL -> antenna.poleHeight
            AntennaMeasureType.SLANT -> {
                val sq = antenna.poleHeight * antenna.poleHeight - antenna.slantRadius * antenna.slantRadius
                if (sq > 0.0) sqrt(sq) else antenna.poleHeight
            }
        }
        return verticalPole + antenna.apcOffset
    }

    private fun projectPreliminary(
        raw: GeodeticCoord,
        crs: CoordinateSystemConfig,
        antenna: AntennaReduction,
        baseOrCorsShiftEcef: EcefCoord,
        geoid: GeoidModel?
    ): GridCoord {
        // Step 1: Antenna height reduction
        val reducedH = raw.ellipHeight - effectiveHeightReduction(antenna)
        val reducedGeo = GeodeticCoord(raw.latDeg, raw.lonDeg, reducedH)

        // Step 2: Base/CORS ECEF shift
        var ecef = DatumTransform.geodeticToEcef(reducedGeo, Ellipsoid.WGS84)
        if (baseOrCorsShiftEcef.x != 0.0 || baseOrCorsShiftEcef.y != 0.0 || baseOrCorsShiftEcef.z != 0.0) {
            ecef = EcefCoord(
                ecef.x + baseOrCorsShiftEcef.x,
                ecef.y + baseOrCorsShiftEcef.y,
                ecef.z + baseOrCorsShiftEcef.z
            )
        }

        // Step 3: Optional Helmert datum transform
        val datumGeo = if (!crs.helmert.isIdentity || crs.ellipsoid != Ellipsoid.WGS84) {
            val shiftedEcef = DatumTransform.applyHelmertForward(ecef, crs.helmert)
            DatumTransform.ecefToGeodetic(shiftedEcef, crs.ellipsoid)
        } else {
            DatumTransform.ecefToGeodetic(ecef, Ellipsoid.WGS84)
        }

        // Step 4: Map projection
        val (n0, e0) = when (crs.projectionType) {
            ProjectionType.LOCAL_GRID -> datumGeo.latDeg to datumGeo.lonDeg
            else -> TransverseMercator.forward(datumGeo.latDeg, datumGeo.lonDeg, crs)
        }

        val geoidN = geoid?.undulation(datumGeo.latDeg, datumGeo.lonDeg) ?: crs.constantGeoidN
        return GridCoord(n0, e0, datumGeo.ellipHeight - geoidN)
    }

    fun wgs84ToGrid(
        raw: GeodeticCoord,
        crs: CoordinateSystemConfig,
        antenna: AntennaReduction = AntennaReduction(),
        baseOrCorsShiftEcef: EcefCoord = EcefCoord(0.0, 0.0, 0.0),
        geoid: GeoidModel? = null
    ): GridCoord {
        val prelim = projectPreliminary(raw, crs, antenna, baseOrCorsShiftEcef, geoid)
        // Step 5: Horizontal calibration
        val (n, e) = CalibrationSolver.applyHorizontal(prelim.north, prelim.east, crs.horizontalCal)
        // Step 6: Vertical calibration stacked over geoid
        val z = CalibrationSolver.applyVertical(prelim.north, prelim.east, prelim.elev, crs.verticalCal)
        return GridCoord(n, e, z)
    }

    fun gridToWgs84(
        grid: GridCoord,
        crs: CoordinateSystemConfig,
        geoid: GeoidModel? = null
    ): GeodeticCoord {
        val (n0, e0) = CalibrationSolver.inverseHorizontal(grid.north, grid.east, crs.horizontalCal)
        val baseElev = CalibrationSolver.inverseVertical(n0, e0, grid.elev, crs.verticalCal)
        val (lat, lon) = when (crs.projectionType) {
            ProjectionType.LOCAL_GRID -> n0 to e0
            else -> TransverseMercator.inverse(n0, e0, crs)
        }
        val geoidN = geoid?.undulation(lat, lon) ?: crs.constantGeoidN
        val ellipH = baseElev + geoidN
        val targetGeo = GeodeticCoord(lat, lon, ellipH)
        return if (!crs.helmert.isIdentity || crs.ellipsoid != Ellipsoid.WGS84) {
            val ecef = DatumTransform.geodeticToEcef(targetGeo, crs.ellipsoid)
            val wgsEcef = DatumTransform.applyHelmertInverse(ecef, crs.helmert)
            DatumTransform.ecefToGeodetic(wgsEcef, Ellipsoid.WGS84)
        } else {
            targetGeo
        }
    }

    fun solveSinglePointLocalization(
        rawMeasured: GeodeticCoord,
        knownBm: GridCoord,
        crs: CoordinateSystemConfig,
        antenna: AntennaReduction = AntennaReduction(),
        geoid: GeoidModel? = null
    ): Pair<HorizontalCal, VerticalCal> {
        val uncalCrs = crs.copy(horizontalCal = null, verticalCal = null)
        val prelim = projectPreliminary(rawMeasured, uncalCrs, antenna, EcefCoord(0.0, 0.0, 0.0), geoid)
        val hCal = HorizontalCal(
            originN = prelim.north,
            originE = prelim.east,
            shiftN = knownBm.north - prelim.north,
            shiftE = knownBm.east - prelim.east,
            rotationRad = 0.0,
            scale = 1.0,
            isSinglePoint = true
        )
        val vCal = VerticalCal(
            originN = prelim.north,
            originE = prelim.east,
            shiftH = knownBm.elev - prelim.elev
        )
        return hCal to vCal
    }

    fun solveSiteCalibration(
        pairs: List<CalibrationPair>,
        crs: CoordinateSystemConfig,
        geoid: GeoidModel? = null
    ): CalibrationResult {
        require(pairs.isNotEmpty()) { "At least 1 calibration pair required" }
        val uncalCrs = crs.copy(horizontalCal = null, verticalCal = null)
        val prelims = pairs.map {
            projectPreliminary(it.rawWgs84, uncalCrs, AntennaReduction(poleHeight = 0.0), EcefCoord(0.0, 0.0, 0.0), geoid)
        }
        val hSrc = mutableListOf<Pair<Double, Double>>()
        val hDst = mutableListOf<Pair<Double, Double>>()
        val vPts = mutableListOf<Triple<Double, Double, Double>>()
        pairs.forEachIndexed { i, p ->
            if (p.useHorizontal) {
                hSrc += prelims[i].north to prelims[i].east
                hDst += p.knownGrid.north to p.knownGrid.east
            }
            if (p.useVertical) {
                vPts += Triple(prelims[i].north, prelims[i].east, p.knownGrid.elev - prelims[i].elev)
            }
        }
        val hCal = if (hSrc.isNotEmpty()) CalibrationSolver.solve4Param(hSrc, hDst) else HorizontalCal()
        val vCal = if (vPts.isNotEmpty()) CalibrationSolver.solveVerticalPlane(vPts) else VerticalCal()

        val residuals = pairs.mapIndexed { i, p ->
            val (cn, ce) = CalibrationSolver.applyHorizontal(prelims[i].north, prelims[i].east, hCal)
            val cz = CalibrationSolver.applyVertical(prelims[i].north, prelims[i].east, prelims[i].elev, vCal)
            val dN = cn - p.knownGrid.north
            val dE = ce - p.knownGrid.east
            val dH = cz - p.knownGrid.elev
            PointResidual(p.name, dN, dE, dH, hypot(dN, dE))
        }
        val hUsed = residuals.filterIndexed { i, _ -> pairs[i].useHorizontal }
        val vUsed = residuals.filterIndexed { i, _ -> pairs[i].useVertical }
        val rmsH = if (hUsed.isNotEmpty()) sqrt(hUsed.sumOf { it.dHz * it.dHz } / hUsed.size) else 0.0
        val rmsV = if (vUsed.isNotEmpty()) sqrt(vUsed.sumOf { it.dH * it.dH } / vUsed.size) else 0.0
        return CalibrationResult(hCal, vCal, residuals, rmsH, rmsV)
    }
}
