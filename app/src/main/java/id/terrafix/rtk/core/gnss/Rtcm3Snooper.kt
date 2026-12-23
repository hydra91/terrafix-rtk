package id.terrafix.rtk.core.gnss

import id.terrafix.rtk.core.geodesy.EcefCoord

/**
 * RTCM3 CRC-24Q validator and Message 1005 / 1006 Base ARP ECEF decoder.
 */
object Rtcm3Snooper {
    private const val POLY_24Q = 0x1864CFB

    fun computeCrc24Q(data: ByteArray, offset: Int, length: Int): Int {
        var crc = 0
        for (i in offset until offset + length) {
            crc = crc xor ((data[i].toInt() and 0xFF) shl 16)
            repeat(8) {
                crc = crc shl 1
                if ((crc and 0x1000000) != 0) crc = crc xor POLY_24Q
            }
        }
        return crc and 0xFFFFFF
    }

    fun verifyCrc24Q(frame: ByteArray): Boolean {
        if (frame.size < 6 || (frame[0].toInt() and 0xFF) != 0xD3) return false
        val len = ((frame[1].toInt() and 0x03) shl 8) or (frame[2].toInt() and 0xFF)
        if (frame.size != 3 + len + 3) return false
        val expected = computeCrc24Q(frame, 0, 3 + len)
        val actual = ((frame[3 + len].toInt() and 0xFF) shl 16) or
            ((frame[3 + len + 1].toInt() and 0xFF) shl 8) or
            (frame[3 + len + 2].toInt() and 0xFF)
        return expected == actual
    }

    private fun readBitsUnsigned(payload: ByteArray, bitPos: Int, count: Int): Long {
        var v = 0L
        for (k in 0 until count) {
            val idx = bitPos + k
            val byteVal = payload[idx / 8].toInt() and 0xFF
            val bit = (byteVal ushr (7 - (idx % 8))) and 1
            v = (v shl 1) or bit.toLong()
        }
        return v
    }

    private fun readBitsSigned(payload: ByteArray, bitPos: Int, count: Int): Long {
        val raw = readBitsUnsigned(payload, bitPos, count)
        val signBit = 1L shl (count - 1)
        return if ((raw and signBit) != 0L) raw - (1L shl count) else raw
    }

    fun decodeBaseArp(frame: ByteArray): BaseArpInfo? {
        if (!verifyCrc24Q(frame)) return null
        val payloadLen = ((frame[1].toInt() and 0x03) shl 8) or (frame[2].toInt() and 0xFF)
        if (payloadLen < 19) return null
        val payload = frame.copyOfRange(3, 3 + payloadLen)
        val msgType = readBitsUnsigned(payload, 0, 12).toInt()
        if (msgType != 1005 && msgType != 1006) return null
        val stationId = readBitsUnsigned(payload, 12, 12).toInt()
        // Bits: 0..11 msgType, 12..23 stId, 24..29 ITRF, 30..33 flags, 34..71 X(38), 72..73 osc, 74..111 Y(38), 112..113 qr, 114..151 Z(38)
        val x = readBitsSigned(payload, 34, 38) * 0.0001
        val y = readBitsSigned(payload, 74, 38) * 0.0001
        val z = readBitsSigned(payload, 114, 38) * 0.0001
        val antH = if (msgType == 1006 && payloadLen >= 21) {
            readBitsUnsigned(payload, 152, 16) * 0.0001
        } else 0.0
        return BaseArpInfo(stationId, EcefCoord(x, y, z), antH)
    }
}
