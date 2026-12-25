package id.terrafix.rtk.ui.config

import org.json.JSONArray
import org.json.JSONObject

enum class RoverDatalinkType(val title: String, val subtitle: String) {
    NTRIP("NTRIP", "Layanan NTRIP / CORS (Internet HP / Receiver)"),
    INTERNAL_RADIO("Radio Internal", "Terima koreksi lewat Radio UHF internal"),
    TCP("TCP", "Terima koreksi lewat koneksi TCP / Hotspot"),
    PPP("PPP", "Layanan koreksi berbasis satelit (PPP)")
}

enum class BaseDatalinkType(val title: String, val subtitle: String) {
    INTERNAL_RADIO("Radio Internal", "Pemancar Radio UHF internal receiver"),
    EXTERNAL_RADIO("Radio Eksternal", "Pemancar Radio UHF eksternal (port serial)"),
    CELL_NETWORK("Jaringan Seluler Receiver", "Kirim koreksi via GSM / NTRIP Caster"),
    CELL_AND_EXT_RADIO("Seluler + Radio Eksternal", "Gabungan GSM internal & radio eksternal"),
    UAV_BASE("UAV Base", "Kirim data diferensial ke controller UAV via Wi-Fi")
}

object RadioOptionLists {
    val diffFormats = listOf("AUTO", "RTCM2.3", "CHC516", "RTCM3.0", "RTCM3.2", "CMR", "CMR+", "sCMRx", "RTD")
    val protocols = listOf("SATEL_3AS", "CHC", "Transparent", "TT450", "PCC4FSK", "TRIMTALK", "SOUTH")
    val bandwidths = listOf("12.5 KHz", "25 KHz")
    val bauds = listOf("4800", "9600", "19200")
    val channels = listOf("User defined", "CH 1", "CH 2", "CH 3", "CH 4", "CH 5", "CH 6", "CH 7", "CH 8")
    val networkModes = listOf("PDA network (Internet HP)", "Receiver GSM / Wi-Fi")
}

data class RoverWorkProfile(
    val id: String,
    val name: String,
    val datalink: RoverDatalinkType,
    // NTRIP / TCP
    val networkMode: String = "PDA network (Internet HP)",
    val host: String = "nrtk.big.go.id",
    val port: Int = 2001,
    val mountpoint: String = "Nearest-rtcm3",
    val username: String = "",
    val password: String = "",
    val ntripV2: Boolean = false,
    val ggaIntervalSec: Int = 5,
    val autoReconnect: Boolean = true,
    // Radio UHF
    val diffFormat: String = "AUTO",
    val protocol: String = "SATEL_3AS",
    val bandwidth: String = "12.5 KHz",
    val baud: Int = 9600,
    val channel: String = "User defined",
    val freqMhz: Double = 461.0500,
    val elevationMask: Int = 10
)

data class BaseWorkProfile(
    val id: String,
    val name: String,
    val datalink: BaseDatalinkType,
    val diffFormat: String = "RTCM3.2",
    val protocol: String = "SATEL_3AS",
    val bandwidth: String = "12.5 KHz",
    val baud: Int = 9600,
    val channel: String = "User defined",
    val freqMhz: Double = 461.0500,
    val highPower: Boolean = false,
    val elevationMask: Int = 10,
    val startAtKnownPosition: Boolean = false,
    val knownLat: Double = 0.0,
    val knownLon: Double = 0.0,
    val knownHeight: Double = 0.0,
    val startStaticLogging: Boolean = false,
    // NTRIP / Cell Caster
    val casterHost: String = "192.168.1.100",
    val casterPort: Int = 2101,
    val casterMountpoint: String = "MYBASE",
    val casterPassword: String = "password"
)

object WorkProfileCodec {
    fun defaultRoverProfiles(): List<RoverWorkProfile> = listOf(
        RoverWorkProfile(
            id = "rover_ntrip_1",
            name = "NTRIP_1",
            datalink = RoverDatalinkType.NTRIP,
            networkMode = "PDA network (Internet HP)",
            host = "nrtk.big.go.id",
            port = 2001,
            mountpoint = "Nearest-rtcm3"
        ),
        RoverWorkProfile(
            id = "rover_radio_1",
            name = "Internal radio_1",
            datalink = RoverDatalinkType.INTERNAL_RADIO,
            diffFormat = "AUTO",
            protocol = "SATEL_3AS",
            freqMhz = 461.0500
        )
    )

    fun defaultBaseProfiles(): List<BaseWorkProfile> = listOf(
        BaseWorkProfile(
            id = "base_radio_1",
            name = "Internal radio_1",
            datalink = BaseDatalinkType.INTERNAL_RADIO,
            diffFormat = "RTCM3.2",
            protocol = "SATEL_3AS",
            freqMhz = 461.0500
        ),
        BaseWorkProfile(
            id = "base_cell_1",
            name = "Base_NTRIP_1",
            datalink = BaseDatalinkType.CELL_NETWORK,
            casterHost = "192.168.1.100",
            casterPort = 2101,
            casterMountpoint = "MYBASE"
        )
    )

    fun encodeRoverList(list: List<RoverWorkProfile>): String {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id); put("name", p.name); put("datalink", p.datalink.name)
                put("networkMode", p.networkMode); put("host", p.host); put("port", p.port)
                put("mountpoint", p.mountpoint); put("username", p.username); put("password", p.password)
                put("ntripV2", p.ntripV2); put("ggaIntervalSec", p.ggaIntervalSec); put("autoReconnect", p.autoReconnect)
                put("diffFormat", p.diffFormat); put("protocol", p.protocol); put("bandwidth", p.bandwidth)
                put("baud", p.baud); put("channel", p.channel); put("freqMhz", p.freqMhz); put("elevationMask", p.elevationMask)
            })
        }
        return arr.toString()
    }

    fun decodeRoverList(json: String): List<RoverWorkProfile> {
        if (json.isBlank()) return defaultRoverProfiles()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                RoverWorkProfile(
                    id = o.optString("id", "rover_$i"),
                    name = o.optString("name", "Rover_${i + 1}"),
                    datalink = runCatching { RoverDatalinkType.valueOf(o.optString("datalink", "NTRIP")) }.getOrDefault(RoverDatalinkType.NTRIP),
                    networkMode = o.optString("networkMode", "PDA network (Internet HP)"),
                    host = o.optString("host", "nrtk.big.go.id"),
                    port = o.optInt("port", 2001),
                    mountpoint = o.optString("mountpoint", "Nearest-rtcm3"),
                    username = o.optString("username", ""),
                    password = o.optString("password", ""),
                    ntripV2 = o.optBoolean("ntripV2", false),
                    ggaIntervalSec = o.optInt("ggaIntervalSec", 5),
                    autoReconnect = o.optBoolean("autoReconnect", true),
                    diffFormat = o.optString("diffFormat", "AUTO"),
                    protocol = o.optString("protocol", "SATEL_3AS"),
                    bandwidth = o.optString("bandwidth", "12.5 KHz"),
                    baud = o.optInt("baud", 9600),
                    channel = o.optString("channel", "User defined"),
                    freqMhz = o.optDouble("freqMhz", 461.0500),
                    elevationMask = o.optInt("elevationMask", 10)
                )
            }
        }.getOrDefault(defaultRoverProfiles()).ifEmpty { defaultRoverProfiles() }
    }

    fun encodeBaseList(list: List<BaseWorkProfile>): String {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id); put("name", p.name); put("datalink", p.datalink.name)
                put("diffFormat", p.diffFormat); put("protocol", p.protocol); put("bandwidth", p.bandwidth)
                put("baud", p.baud); put("channel", p.channel); put("freqMhz", p.freqMhz)
                put("highPower", p.highPower); put("elevationMask", p.elevationMask)
                put("startAtKnownPosition", p.startAtKnownPosition)
                put("knownLat", p.knownLat); put("knownLon", p.knownLon); put("knownHeight", p.knownHeight)
                put("startStaticLogging", p.startStaticLogging)
                put("casterHost", p.casterHost); put("casterPort", p.casterPort)
                put("casterMountpoint", p.casterMountpoint); put("casterPassword", p.casterPassword)
            })
        }
        return arr.toString()
    }

    fun decodeBaseList(json: String): List<BaseWorkProfile> {
        if (json.isBlank()) return defaultBaseProfiles()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                BaseWorkProfile(
                    id = o.optString("id", "base_$i"),
                    name = o.optString("name", "Base_${i + 1}"),
                    datalink = runCatching { BaseDatalinkType.valueOf(o.optString("datalink", "INTERNAL_RADIO")) }.getOrDefault(BaseDatalinkType.INTERNAL_RADIO),
                    diffFormat = o.optString("diffFormat", "RTCM3.2"),
                    protocol = o.optString("protocol", "SATEL_3AS"),
                    bandwidth = o.optString("bandwidth", "12.5 KHz"),
                    baud = o.optInt("baud", 9600),
                    channel = o.optString("channel", "User defined"),
                    freqMhz = o.optDouble("freqMhz", 461.0500),
                    highPower = o.optBoolean("highPower", false),
                    elevationMask = o.optInt("elevationMask", 10),
                    startAtKnownPosition = o.optBoolean("startAtKnownPosition", false),
                    knownLat = o.optDouble("knownLat", 0.0),
                    knownLon = o.optDouble("knownLon", 0.0),
                    knownHeight = o.optDouble("knownHeight", 0.0),
                    startStaticLogging = o.optBoolean("startStaticLogging", false),
                    casterHost = o.optString("casterHost", "192.168.1.100"),
                    casterPort = o.optInt("casterPort", 2101),
                    casterMountpoint = o.optString("casterMountpoint", "MYBASE"),
                    casterPassword = o.optString("casterPassword", "password")
                )
            }
        }.getOrDefault(defaultBaseProfiles()).ifEmpty { defaultBaseProfiles() }
    }
}
