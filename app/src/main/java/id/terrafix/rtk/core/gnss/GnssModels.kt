package id.terrafix.rtk.core.gnss

import id.terrafix.rtk.core.geodesy.EcefCoord

enum class FixQuality { NONE, SINGLE, DGPS, FLOAT, FIXED }

data class SatelliteInfo(
    val prn: Int,
    val constellation: String,
    val elevationDeg: Int,
    val azimuthDeg: Int,
    val snrDb: Int,
    val usedInFix: Boolean = false
)

data class BaseArpInfo(
    val stationId: Int,
    val ecef: EcefCoord,
    val antennaHeight: Double = 0.0
)

data class ReceiverDeviceInfo(
    val brand: String = "",
    val model: String = "",
    val serialNumber: String = "",
    val firmwareVersion: String = "",
    val batteryPercent: Int = -1
)

data class GnssFixState(
    val connected: Boolean = false,
    val transportLabel: String = "",
    val latDeg: Double = 0.0,
    val lonDeg: Double = 0.0,
    val ellipHeight: Double = 0.0,
    val geoidSep: Double = 0.0,
    val fixQuality: FixQuality = FixQuality.NONE,
    val satUsed: Int = 0,
    val satInView: Int = 0,
    val satellites: List<SatelliteInfo> = emptyList(),
    val hdop: Double = 99.9,
    val vdop: Double = 99.9,
    val pdop: Double = 99.9,
    val hrms: Double = 99.9,
    val vrms: Double = 99.9,
    val diffAgeSec: Double = -1.0,
    val baseStationId: String = "",
    val baseArp: BaseArpInfo? = null,
    val speedMps: Double = 0.0,
    val headingDeg: Double = 0.0,
    val utcTime: String = "",
    val receiverInfo: ReceiverDeviceInfo = ReceiverDeviceInfo()
)

data class TerminalEvent(
    val timestampMs: Long = System.currentTimeMillis(),
    val isTx: Boolean,
    val text: String,
    val rawHex: String = ""
)

data class MountpointInfo(
    val mountpoint: String,
    val identifier: String,
    val format: String,
    val navSystem: String,
    val carrier: String,
    val latDeg: Double,
    val lonDeg: Double
)

data class NtripStatus(
    val active: Boolean = false,
    val mode: String = "IDLE", // IDLE, ROVER_CLIENT, BASE_RELAY
    val mountpoint: String = "",
    val bytesTransferred: Long = 0L,
    val btTxBytes: Long = 0L,
    val validRtcmFrames: Int = 0,
    val corsBaseId: String = "",
    val baselineKm: Double = -1.0,
    val message: String = ""
)

data class RoverConfig(
    val useNtrip: Boolean = true,
    val uhfChannel: Int = 1,
    val uhfFreqMhz: Double = 463.125,
    val uhfProtocol: String = "TRIMTALK",
    val elevationMaskDeg: Int = 10,
    val outputRateHz: Int = 1
)

data class BaseConfig(
    val useKnownPoint: Boolean = false,
    val latDeg: Double = 0.0,
    val lonDeg: Double = 0.0,
    val ellipH: Double = 0.0,
    val rtcmFormat: String = "RTCM32",
    val useUhf: Boolean = true,
    val uhfChannel: Int = 1,
    val uhfFreqMhz: Double = 463.125,
    val uhfProtocol: String = "TRIMTALK",
    val uhfPowerHigh: Boolean = false,
    val stationId: Int = 1
)

data class StaticConfig(
    val pointName: String = "ST01",
    val intervalSec: Int = 1,
    val elevationMaskDeg: Int = 10,
    val antennaHeight: Double = 2.0
)
