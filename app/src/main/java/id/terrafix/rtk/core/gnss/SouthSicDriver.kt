package id.terrafix.rtk.core.gnss

import java.util.Locale

class SouthSicDriver : ReceiverDriver {
    override val name = "SOUTH (#SIC Protocol)"
    override val defaultWebUiUrl = "http://192.168.10.1"

    override fun buildRoverNtripCommands(cfg: RoverConfig): List<String> = listOf(
        "#SIC,,SET,DEVICE.WORKMODE,ROVER",
        "#SIC,,SET,DEVICE.DATALINK,BLUETOOTH",
        "#SIC,,SET,GNSS.CUTANGLE,${cfg.elevationMaskDeg}",
        "#SIC,,SET,GNSS.NMEA,GGA,${cfg.outputRateHz}",
        "#SIC,,SET,GNSS.NMEA,GST,${cfg.outputRateHz}",
        "#SIC,,SET,GNSS.NMEA,GSA,1",
        "#SIC,,SET,GNSS.NMEA,GSV,2"
    )

    override fun buildRoverUhfCommands(cfg: RoverConfig): List<String> = listOf(
        "#SIC,,SET,DEVICE.WORKMODE,ROVER",
        "#SIC,,SET,DEVICE.DATALINK,UHF",
        "#SIC,,SET,UHF.CUR_CHANNEL,${cfg.uhfChannel}",
        String.format(Locale.US, "#SIC,,SET,UHF.FREQ,%.3f", cfg.uhfFreqMhz),
        "#SIC,,SET,UHF.PROTOCOL,${cfg.uhfProtocol}",
        "#SIC,,SET,GNSS.CUTANGLE,${cfg.elevationMaskDeg}"
    )

    override fun buildBaseUhfCommands(cfg: BaseConfig): List<String> {
        val cmds = mutableListOf(
            "#SIC,,SET,DEVICE.WORKMODE,BASE",
            "#SIC,,SET,DEVICE.DATALINK,${if (cfg.useUhf) "UHF" else "BLUETOOTH"}",
            "#SIC,,SET,BASE.DIFF_TYPE,${cfg.rtcmFormat}",
            "#SIC,,SET,BASE.STATION_ID,${cfg.stationId}"
        )
        if (cfg.useUhf) {
            cmds += "#SIC,,SET,UHF.CUR_CHANNEL,${cfg.uhfChannel}"
            cmds += String.format(Locale.US, "#SIC,,SET,UHF.FREQ,%.3f", cfg.uhfFreqMhz)
            cmds += "#SIC,,SET,UHF.PROTOCOL,${cfg.uhfProtocol}"
            cmds += "#SIC,,SET,UHF.POWER,${if (cfg.uhfPowerHigh) "HIGH" else "LOW"}"
        }
        cmds += if (cfg.useKnownPoint) {
            String.format(Locale.US, "#SIC,,SET,BASE.START,FIX,%.8f,%.8f,%.4f", cfg.latDeg, cfg.lonDeg, cfg.ellipH)
        } else {
            "#SIC,,SET,BASE.START,AUTO"
        }
        return cmds
    }

    override fun buildStaticStartCommands(cfg: StaticConfig): List<String> = listOf(
        "#SIC,,SET,RECORD.INTERVAL,${cfg.intervalSec}",
        "#SIC,,SET,GNSS.CUTANGLE,${cfg.elevationMaskDeg}",
        "#SIC,,SET,RECORD.START,${cfg.pointName}"
    )

    override fun buildStaticStopCommands(): List<String> = listOf("#SIC,,SET,RECORD.STOP")

    override fun buildDeviceInfoCommands(): List<String> = listOf(
        "#SIC,,GET,DEVICE.INFO.SN",
        "#SIC,,GET,DEVICE.INFO.MODEL",
        "#SIC,,GET,DEVICE.INFO.FIRMWARE",
        "#SIC,,GET,DEVICE.BATTERY"
    )

    override fun buildWakeNmeaCommands(): List<String> = listOf(
        "#SIC,,SET,GNSS.NMEA,GGA,1",
        "#SIC,,SET,GNSS.NMEA,GST,1",
        "#SIC,,SET,GNSS.NMEA,GSV,2",
        "#SIC,,SET,GNSS.NMEA,GSA,1"
    )

    override fun parseDeviceInfoLine(line: String, current: ReceiverDeviceInfo): ReceiverDeviceInfo {
        if (!line.startsWith("#SIC")) return current
        val parts = line.split(',')
        if (parts.size < 6 || parts[4] != "OK") return current
        val value = parts[5].trim()
        return when (parts[3]) {
            "DEVICE.INFO.SN" -> current.copy(brand = "SOUTH", serialNumber = value)
            "DEVICE.INFO.MODEL" -> current.copy(brand = "SOUTH", model = value)
            "DEVICE.INFO.FIRMWARE" -> current.copy(brand = "SOUTH", firmwareVersion = value)
            "DEVICE.BATTERY" -> current.copy(batteryPercent = value.replace("%", "").toIntOrNull() ?: current.batteryPercent)
            else -> current
        }
    }
}
