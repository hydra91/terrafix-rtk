package id.terrafix.rtk.core.gnss

interface ReceiverDriver {
    val name: String
    val defaultWebUiUrl: String
    fun buildRoverNtripCommands(cfg: RoverConfig): List<String>
    fun buildRoverUhfCommands(cfg: RoverConfig): List<String>
    fun buildBaseUhfCommands(cfg: BaseConfig): List<String>
    fun buildStaticStartCommands(cfg: StaticConfig): List<String>
    fun buildStaticStopCommands(): List<String>
    fun buildDeviceInfoCommands(): List<String>
    fun buildWakeNmeaCommands(): List<String>
    fun parseDeviceInfoLine(line: String, current: ReceiverDeviceInfo): ReceiverDeviceInfo
}

class UniversalNmeaDriver : ReceiverDriver {
    override val name = "Universal NMEA + NTRIP"
    override val defaultWebUiUrl = "http://192.168.1.1"
    override fun buildRoverNtripCommands(cfg: RoverConfig) = emptyList<String>()
    override fun buildRoverUhfCommands(cfg: RoverConfig) = emptyList<String>()
    override fun buildBaseUhfCommands(cfg: BaseConfig) = emptyList<String>()
    override fun buildStaticStartCommands(cfg: StaticConfig) = emptyList<String>()
    override fun buildStaticStopCommands() = emptyList<String>()
    override fun buildDeviceInfoCommands() = emptyList<String>()
    override fun buildWakeNmeaCommands() = emptyList<String>()
    override fun parseDeviceInfoLine(line: String, current: ReceiverDeviceInfo) = current
}
