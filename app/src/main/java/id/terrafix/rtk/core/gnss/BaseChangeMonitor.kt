package id.terrafix.rtk.core.gnss

import kotlin.math.sqrt

data class BaseChangeAlert(
    val oldStationId: Int,
    val newStationId: Int,
    val shiftMeters: Double,
    val message: String
)

class BaseChangeMonitor(private val thresholdMeters: Double = 0.05) {
    private var baseline: BaseArpInfo? = null

    fun resetBaseline() {
        baseline = null
    }

    fun evaluate(current: BaseArpInfo): BaseChangeAlert? {
        val base = baseline
        if (base == null) {
            baseline = current
            return null
        }
        val dx = current.ecef.x - base.ecef.x
        val dy = current.ecef.y - base.ecef.y
        val dz = current.ecef.z - base.ecef.z
        val dist = sqrt(dx * dx + dy * dy + dz * dz)
        if (current.stationId != base.stationId || dist > thresholdMeters) {
            baseline = current
            val reason = if (current.stationId != base.stationId) {
                "Base ID changed ${base.stationId} -> ${current.stationId}"
            } else {
                String.format(java.util.Locale.US, "Base ARP shifted %.3f m", dist)
            }
            return BaseChangeAlert(base.stationId, current.stationId, dist, reason)
        }
        return null
    }
}
