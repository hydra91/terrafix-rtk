package id.terrafix.rtk.core.gnss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NmeaAndRtcmTest {

    private fun nmea(body: String): String {
        var xor = 0
        for (c in body) xor = xor xor c.code
        return "$$body*${xor.toString(16).uppercase().padStart(2, '0')}\r\n"
    }

    private fun buildRtcm1005(stationId: Int, xMeters: Double, yMeters: Double, zMeters: Double): ByteArray {
        // 19 bytes payload (152 bits): msgType(12)=1005, stId(12), itrf(6)=0, flags(4)=0, x(38), osc(2)=0, y(38), qr(2)=0, z(38)
        val bits = StringBuilder()
        fun appendUnsigned(v: Long, n: Int) {
            for (i in n - 1 downTo 0) bits.append(((v ushr i) and 1L).toInt())
        }
        fun appendSigned(v: Long, n: Int) {
            val mask = (1L shl n) - 1L
            appendUnsigned(v and mask, n)
        }
        appendUnsigned(1005, 12)
        appendUnsigned(stationId.toLong(), 12)
        appendUnsigned(0, 6)
        appendUnsigned(0, 4)
        appendSigned(kotlin.math.round(xMeters * 10000.0).toLong(), 38)
        appendUnsigned(0, 2)
        appendSigned(kotlin.math.round(yMeters * 10000.0).toLong(), 38)
        appendUnsigned(0, 2)
        appendSigned(kotlin.math.round(zMeters * 10000.0).toLong(), 38)

        val payload = ByteArray(19)
        for (i in 0 until 19) {
            payload[i] = bits.substring(i * 8, i * 8 + 8).toInt(2).toByte()
        }
        val frameNoCrc = ByteArray(3 + payload.size)
        frameNoCrc[0] = 0xD3.toByte()
        frameNoCrc[1] = ((payload.size shr 8) and 0x03).toByte()
        frameNoCrc[2] = (payload.size and 0xFF).toByte()
        System.arraycopy(payload, 0, frameNoCrc, 3, payload.size)
        val crc = Rtcm3Snooper.computeCrc24Q(frameNoCrc, 0, frameNoCrc.size)
        return frameNoCrc + byteArrayOf(
            ((crc shr 16) and 0xFF).toByte(),
            ((crc shr 8) and 0xFF).toByte(),
            (crc and 0xFF).toByte()
        )
    }

    @Test
    fun demuxesFragmentedNmeaInterleavedWithRtcm1005AndRejectsBadChecksum() {
        val gga = nmea("GNGGA,051230.00,0612.000000,S,10649.000000,E,4,18,0.7,42.500,M,22.100,M,1.2,0042")
        val gst = nmea("GPGST,051230.00,0.012,0.015,0.010,45.0,0.006,0.008,0.014")
        val bad = "\$GNGGA,051231.00,0000.0000,N,00000.0000,E,1,05,5.0,0.0,M,0.0,M,,*00\r\n"
        val rtcm = buildRtcm1005(stationId = 42, xMeters = -1836500.1234, yMeters = 6062300.5678, zMeters = -685400.2500)

        val combined = gga.toByteArray() + rtcm + gst.toByteArray() + bad.toByteArray()
        val demuxer = StreamDemuxer()
        val frames = mutableListOf<DemuxFrame>()
        // Feed in 3 arbitrary split chunks
        val c1 = combined.size / 3
        val c2 = (combined.size * 2) / 3
        frames += demuxer.feed(combined.copyOfRange(0, c1))
        frames += demuxer.feed(combined.copyOfRange(c1, c2))
        frames += demuxer.feed(combined.copyOfRange(c2, combined.size))

        val rtcmFrames = frames.filterIsInstance<DemuxFrame.RtcmFrame>()
        assertEquals(1, rtcmFrames.size)
        val arp = Rtcm3Snooper.decodeBaseArp(rtcmFrames.first().raw)
        assertNotNull(arp)
        assertEquals(42, arp!!.stationId)
        assertEquals(-1836500.1234, arp.ecef.x, 1e-3)
        assertEquals(6062300.5678, arp.ecef.y, 1e-3)
        assertEquals(-685400.2500, arp.ecef.z, 1e-3)

        val parser = NmeaParser()
        var state = GnssFixState(connected = true)
        frames.filterIsInstance<DemuxFrame.AsciiLine>().forEach {
            state = parser.parseLine(it.text, state)
        }
        assertEquals(FixQuality.FIXED, state.fixQuality)
        assertEquals(-6.2, state.latDeg, 1e-5)
        assertEquals(106.8166667, state.lonDeg, 1e-5)
        assertEquals(64.6, state.ellipHeight, 1e-3) // 42.5 + 22.1
        assertEquals(18, state.satUsed)
        assertEquals("0042", state.baseStationId)
        assertEquals(0.010, state.hrms, 1e-4) // hypot(0.006, 0.008)
        assertEquals(0.014, state.vrms, 1e-4)
        assertTrue(state.fixQuality == FixQuality.FIXED) // bad checksum GGA did not overwrite FIXED with SINGLE

        val gp = parser.toGpGga("\$GNGGA,081012.00,0833.57222386,S,11840.42146315,E,1,22,0.6,42.7547,M,0.0000,M,,*6F")
        assertNotNull(gp)
        assertTrue(gp!!.startsWith("\$GPGGA,081012.00,"))
        assertTrue(parser.verifyChecksum(gp.trim()))
    }
}
