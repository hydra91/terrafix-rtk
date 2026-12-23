package id.terrafix.rtk.data.local

object SeedData {
    fun defaultFeatureCodes(): List<FeatureCodeEntity> = listOf(
        FeatureCodeEntity(code = "BM", description = "Bench Mark / Patok Kontrol", colorHex = "#DC2626", layerName = "Kontrol"),
        FeatureCodeEntity(code = "PTK", description = "Patok Batas Bidang", colorHex = "#0F766E", layerName = "Batas", autoLinework = true),
        FeatureCodeEntity(code = "JLN", description = "As / Tepi Jalan", colorHex = "#334155", layerName = "Jalan", autoLinework = true),
        FeatureCodeEntity(code = "BGN", description = "Sudut Bangunan", colorHex = "#D97706", layerName = "Bangunan", autoLinework = true),
        FeatureCodeEntity(code = "SNG", description = "Tepi Sungai / Saluran", colorHex = "#2563EB", layerName = "Hidrologi", autoLinework = true),
        FeatureCodeEntity(code = "TL", description = "Tiang Listrik / Utilitas", colorHex = "#7C3AED", layerName = "Utilitas"),
        FeatureCodeEntity(code = "PHN", description = "Pohon / Vegetasi", colorHex = "#16A34A", layerName = "Vegetasi")
    )

    fun defaultAntennaCatalog(): List<AntennaCatalogEntity> = listOf(
        // CHCNAV i50 and above (standard ARP-to-L1 APC vertical offsets & slant radii in meters)
        AntennaCatalogEntity(brand = "CHCNAV", model = "CHCNAV i50", apcOffsetMeters = 0.0890, slantRadiusMeters = 0.0760),
        AntennaCatalogEntity(brand = "CHCNAV", model = "CHCNAV i73", apcOffsetMeters = 0.0846, slantRadiusMeters = 0.0595),
        AntennaCatalogEntity(brand = "CHCNAV", model = "CHCNAV i73+", apcOffsetMeters = 0.0846, slantRadiusMeters = 0.0595),
        AntennaCatalogEntity(brand = "CHCNAV", model = "CHCNAV i83", apcOffsetMeters = 0.0955, slantRadiusMeters = 0.0760),
        AntennaCatalogEntity(brand = "CHCNAV", model = "CHCNAV i89", apcOffsetMeters = 0.0955, slantRadiusMeters = 0.0760),
        AntennaCatalogEntity(brand = "CHCNAV", model = "CHCNAV i90", apcOffsetMeters = 0.0920, slantRadiusMeters = 0.0795),
        AntennaCatalogEntity(brand = "CHCNAV", model = "CHCNAV i93", apcOffsetMeters = 0.0955, slantRadiusMeters = 0.0760),
        // SOUTH Galaxy & S-series
        AntennaCatalogEntity(brand = "SOUTH", model = "SOUTH Galaxy G1", apcOffsetMeters = 0.0820, slantRadiusMeters = 0.0645),
        AntennaCatalogEntity(brand = "SOUTH", model = "SOUTH Galaxy G1 Plus", apcOffsetMeters = 0.0840, slantRadiusMeters = 0.0645),
        AntennaCatalogEntity(brand = "SOUTH", model = "SOUTH Galaxy G3", apcOffsetMeters = 0.0880, slantRadiusMeters = 0.0650),
        AntennaCatalogEntity(brand = "SOUTH", model = "SOUTH Galaxy G6", apcOffsetMeters = 0.0860, slantRadiusMeters = 0.0650),
        AntennaCatalogEntity(brand = "SOUTH", model = "SOUTH Galaxy G7", apcOffsetMeters = 0.0900, slantRadiusMeters = 0.0650),
        AntennaCatalogEntity(brand = "SOUTH", model = "SOUTH Inno7", apcOffsetMeters = 0.0890, slantRadiusMeters = 0.0645),
        AntennaCatalogEntity(brand = "SOUTH", model = "SOUTH S82 / S86", apcOffsetMeters = 0.1010, slantRadiusMeters = 0.0920),
        AntennaCatalogEntity(brand = "CUSTOM", model = "Custom / Manual (0.000m)", apcOffsetMeters = 0.0, slantRadiusMeters = 0.0)
    )

    fun defaultNtripProfiles(): List<NtripProfileEntity> = listOf(
        NtripProfileEntity(
            name = "InaCORS BIG (VRS-RTCM32)",
            host = "nrtk.big.go.id",
            port = 2001,
            mountpoint = "VRS-RTCM32",
            username = "",
            password = "",
            ntripV2 = false,
            ggaIntervalSec = 5
        ),
        NtripProfileEntity(
            name = "Custom NTRIP Caster",
            host = "192.168.1.100",
            port = 2101,
            mountpoint = "BASE1",
            username = "",
            password = "",
            ntripV2 = false,
            ggaIntervalSec = 5
        )
    )

    fun defaultReceiverProfiles(): List<ReceiverProfileEntity> = listOf(
        ReceiverProfileEntity(
            name = "CHCNAV i50+ (BT + WebUI)",
            brandType = "CHCNAV",
            webUiUrl = "http://192.168.1.1",
            wakeNmeaCmd = "LOG GPGGA ONTIME 1\r\nLOG GPGST ONTIME 1\r\nLOG GPGSV ONTIME 1\r\nLOG GPGSA ONTIME 1",
            roverUhfTemplate = "SET,ROVER,UHF,{CH},{FREQ},{PROTO}",
            baseUhfTemplate = "SET,BASE,UHF,{CH},{FREQ},{PROTO},{RTCM}",
            staticStartTemplate = "SET,STATIC,START,{NAME},{INTERVAL}",
            staticStopTemplate = "SET,STATIC,STOP"
        ),
        ReceiverProfileEntity(
            name = "SOUTH Galaxy (#SIC + WebUI)",
            brandType = "SOUTH_SIC",
            webUiUrl = "http://192.168.10.1",
            wakeNmeaCmd = "#SIC,,SET,GNSS.NMEA,GGA,1\r\n#SIC,,SET,GNSS.NMEA,GST,1\r\n#SIC,,SET,GNSS.NMEA,GSV,1",
            roverUhfTemplate = "#SIC,,SET,DEVICE.WORKMODE,ROVER\r\n#SIC,,SET,DEVICE.DATALINK,UHF",
            baseUhfTemplate = "#SIC,,SET,DEVICE.WORKMODE,BASE\r\n#SIC,,SET,DEVICE.DATALINK,UHF",
            staticStartTemplate = "#SIC,,SET,RECORD.START,{NAME}",
            staticStopTemplate = "#SIC,,SET,RECORD.STOP"
        ),
        ReceiverProfileEntity(
            name = "Universal NMEA + NTRIP",
            brandType = "UNIVERSAL",
            webUiUrl = "http://192.168.1.1"
        )
    )
}
