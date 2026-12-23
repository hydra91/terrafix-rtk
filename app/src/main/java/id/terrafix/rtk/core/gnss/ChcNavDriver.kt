package id.terrafix.rtk.core.gnss

import java.util.Locale

/**
 * Configurable ASCII/OEM driver for CHC / CHCNAV i50+ receivers.
 * Works alongside the built-in Receiver WebUI Bridge (http://192.168.1.1) for binary-locked settings.
 */
class ChcNavDriver(
    private val wakeNmeaTemplate: String = "LOG GPGGA ONTIME 1\nLOG GPGST ONTIME 1\nLOG GPGSV ONTIME 2\nLOG GPGSA ONTIME 1",
    private val roverUhfTemplate: String = "SET,ROVER,UHF,{CH},{FREQ},{PROTO}",
    private val baseUhfTemplate: String = "SET,BASE,UHF,{CH},{FREQ},{PROTO},{RTCM}",
    private val staticStartTemplate: String = "SET,STATIC,START,{NAME},{INTERVAL}",
    private val staticStopTemplate: String = "SET,STATIC,STOP"
) : ReceiverDriver {
    override val name = "CHC / CHCNAV (i50+)"
    override val defaultWebUiUrl = "http://192.168.1.1"

    private fun expand(tpl: String, vars: Map<String, String>): List<String> =
        tpl.lines().map { line ->
            var s = line.trim()
            vars.forEach { (k, v) -> s = s.replace("{$k}", v) }
            s
        }.filter { it.isNotEmpty() }

    override fun buildRoverNtripCommands(cfg: RoverConfig): List<String> = buildWakeNmeaCommands()

    override fun buildRoverUhfCommands(cfg: RoverConfig): List<String> = expand(
        roverUhfTemplate,
        mapOf("CH" to cfg.uhfChannel.toString(), "FREQ" to String.format(Locale.US, "%.3f", cfg.uhfFreqMhz), "PROTO" to cfg.uhfProtocol)
    )

    override fun buildBaseUhfCommands(cfg: BaseConfig): List<String> = expand(
        baseUhfTemplate,
        mapOf(
            "CH" to cfg.uhfChannel.toString(),
            "FREQ" to String.format(Locale.US, "%.3f", cfg.uhfFreqMhz),
            "PROTO" to cfg.uhfProtocol,
            "RTCM" to cfg.rtcmFormat
        )
    )

    override fun buildStaticStartCommands(cfg: StaticConfig): List<String> = expand(
        staticStartTemplate,
        mapOf("NAME" to cfg.pointName, "INTERVAL" to cfg.intervalSec.toString())
    )

    override fun buildStaticStopCommands(): List<String> = expand(staticStopTemplate, emptyMap())

    override fun buildDeviceInfoCommands(): List<String> = listOf("LOG VERSIONA ONCE")

    override fun buildWakeNmeaCommands(): List<String> = expand(wakeNmeaTemplate, emptyMap())

    override fun parseDeviceInfoLine(line: String, current: ReceiverDeviceInfo): ReceiverDeviceInfo {
        if (line.contains("CHC", ignoreCase = true) && current.brand.isEmpty()) {
            return current.copy(brand = "CHCNAV")
        }
        return current
    }
}
