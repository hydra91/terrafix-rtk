package id.terrafix.rtk.core.gnss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DriverAndNtripTest {

    @Test
    fun southSicDriverBuildsUhfBaseRoverAndStaticCommands() {
        val driver = SouthSicDriver()
        val roverCmds = driver.buildRoverUhfCommands(RoverConfig(uhfChannel = 3, uhfFreqMhz = 463.125, uhfProtocol = "TRIMTALK"))
        assertTrue(roverCmds.any { it.contains("#SIC,,SET,DEVICE.WORKMODE,ROVER") })
        assertTrue(roverCmds.any { it.contains("#SIC,,SET,DEVICE.DATALINK,UHF") })
        assertTrue(roverCmds.any { it.contains("463.125") || it.contains("UHF.CUR_CHANNEL,3") })

        val baseCmds = driver.buildBaseUhfCommands(BaseConfig(useKnownPoint = true, latDeg = -6.2, lonDeg = 106.8, ellipH = 50.0, uhfChannel = 3))
        assertTrue(baseCmds.any { it.contains("#SIC,,SET,DEVICE.WORKMODE,BASE") })
        assertTrue(baseCmds.any { it.contains("#SIC,,SET,BASE.START") })

        val staticCmds = driver.buildStaticStartCommands(StaticConfig(pointName = "BM01", intervalSec = 1))
        assertTrue(staticCmds.any { it.contains("RECORD.START") })

        val info = driver.parseDeviceInfoLine("#SIC,,GET,DEVICE.INFO.SN,OK,SG998877", ReceiverDeviceInfo())
        assertEquals("SG998877", info.serialNumber)
    }

    @Test
    fun ntripClientParsesInaCorsSourceTableAndBuildsRequests() {
        val rawTable = """
            SOURCETABLE 200 OK
            STR;VRS-RTCM32;VRS Jakarta;RTCM 3.2;1005(5),1074(1);2;GPS+GLO+BDS;BIG;IDN;-6.20;106.82;1;1;NTRIP;none;B;N;9600;
            STR;NEAR-RTCM32;Nearest;RTCM 3.2;1005(5);2;GPS+GLO;BIG;IDN;-6.20;106.82;1;0;NTRIP;none;B;N;9600;
            ENDSOURCETABLE
        """.trimIndent()
        val mounts = NtripClient.parseSourceTable(rawTable)
        assertEquals(2, mounts.size)
        assertEquals("VRS-RTCM32", mounts[0].mountpoint)
        assertEquals("RTCM 3.2", mounts[0].format)

        val req = NtripClient.buildClientRequest("nrtk.big.go.id", "VRS-RTCM32", "user1", "pass1", ntripV2 = false)
        assertTrue(req.startsWith("GET /VRS-RTCM32 HTTP/1.0\r\n"))
        assertTrue(req.contains("Authorization: Basic "))

        val srcReq = NtripClient.buildBaseSourceRequest("MYBASE", "secret")
        assertTrue(srcReq.startsWith("SOURCE secret /MYBASE\r\n"))

        assertTrue(NtripClient.isHandshakeSuccess("ICY 200 OK\r\n"))
        assertTrue(NtripClient.isHandshakeSuccess("HTTP/1.1 200 OK\r\n\r\n"))
        assertTrue(!NtripClient.isHandshakeSuccess("SOURCETABLE 200 OK\r\n"))
        assertTrue(!NtripClient.isHandshakeSuccess("HTTP/1.0 401 Unauthorized\r\n"))
    }
}
