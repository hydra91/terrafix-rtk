package id.terrafix.rtk.core.geodesy

import kotlin.math.*

object CalibrationSolver {

    fun applyHorizontal(n: Double, e: Double, cal: HorizontalCal?): Pair<Double, Double> {
        if (cal == null) return n to e
        val dn = n - cal.originN
        val de = e - cal.originE
        val c = cos(cal.rotationRad) * cal.scale
        val s = sin(cal.rotationRad) * cal.scale
        val outN = cal.originN + cal.shiftN + (c * dn - s * de)
        val outE = cal.originE + cal.shiftE + (s * dn + c * de)
        return outN to outE
    }

    fun inverseHorizontal(n: Double, e: Double, cal: HorizontalCal?): Pair<Double, Double> {
        if (cal == null) return n to e
        val dn = n - cal.originN - cal.shiftN
        val de = e - cal.originE - cal.shiftE
        val invScale = if (cal.scale != 0.0) 1.0 / cal.scale else 1.0
        val c = cos(-cal.rotationRad) * invScale
        val s = sin(-cal.rotationRad) * invScale
        val outN = cal.originN + (c * dn - s * de)
        val outE = cal.originE + (s * dn + c * de)
        return outN to outE
    }

    fun applyVertical(n: Double, e: Double, baseElev: Double, cal: VerticalCal?): Double {
        if (cal == null) return baseElev
        return baseElev + cal.shiftH + cal.slopeN * (n - cal.originN) + cal.slopeE * (e - cal.originE)
    }

    fun inverseVertical(n: Double, e: Double, localElev: Double, cal: VerticalCal?): Double {
        if (cal == null) return localElev
        return localElev - (cal.shiftH + cal.slopeN * (n - cal.originN) + cal.slopeE * (e - cal.originE))
    }

    fun solve4Param(src: List<Pair<Double, Double>>, dst: List<Pair<Double, Double>>): HorizontalCal {
        require(src.isNotEmpty() && src.size == dst.size)
        if (src.size == 1) {
            return HorizontalCal(
                originN = src[0].first,
                originE = src[0].second,
                shiftN = dst[0].first - src[0].first,
                shiftE = dst[0].second - src[0].second,
                rotationRad = 0.0,
                scale = 1.0,
                isSinglePoint = true
            )
        }
        val mSrcN = src.map { it.first }.average()
        val mSrcE = src.map { it.second }.average()
        val mDstN = dst.map { it.first }.average()
        val mDstE = dst.map { it.second }.average()

        var numA = 0.0
        var numB = 0.0
        var den = 0.0
        for (i in src.indices) {
            val sn = src[i].first - mSrcN
            val se = src[i].second - mSrcE
            val dn = dst[i].first - mDstN
            val de = dst[i].second - mDstE
            numA += sn * dn + se * de
            numB += sn * de - se * dn
            den += sn * sn + se * se
        }
        val a = if (den > 1e-12) numA / den else 1.0
        val b = if (den > 1e-12) numB / den else 0.0
        val scale = hypot(a, b)
        val rot = atan2(b, a)
        return HorizontalCal(
            originN = mSrcN,
            originE = mSrcE,
            shiftN = mDstN - mSrcN,
            shiftE = mDstE - mSrcE,
            rotationRad = rot,
            scale = scale,
            isSinglePoint = false
        )
    }

    fun solveVerticalPlane(pts: List<Triple<Double, Double, Double>>): VerticalCal {
        if (pts.isEmpty()) return VerticalCal()
        val oN = pts.map { it.first }.average()
        val oE = pts.map { it.second }.average()
        val meanDh = pts.map { it.third }.average()
        if (pts.size < 3) {
            return VerticalCal(originN = oN, originE = oE, shiftH = meanDh)
        }
        var sNN = 0.0; var sNE = 0.0; var sEE = 0.0
        var sNH = 0.0; var sEH = 0.0
        for ((n, e, dh) in pts) {
            val dn = n - oN
            val de = e - oE
            val d = dh - meanDh
            sNN += dn * dn
            sNE += dn * de
            sEE += de * de
            sNH += dn * d
            sEH += de * d
        }
        val det = sNN * sEE - sNE * sNE
        if (abs(det) < 1e-9) {
            return VerticalCal(originN = oN, originE = oE, shiftH = meanDh)
        }
        val slopeN = (sEE * sNH - sNE * sEH) / det
        val slopeE = (-sNE * sNH + sNN * sEH) / det
        return VerticalCal(originN = oN, originE = oE, shiftH = meanDh, slopeN = slopeN, slopeE = slopeE)
    }
}
