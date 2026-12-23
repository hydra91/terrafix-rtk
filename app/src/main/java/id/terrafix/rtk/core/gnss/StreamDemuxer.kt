package id.terrafix.rtk.core.gnss

import java.io.ByteArrayOutputStream

sealed interface DemuxFrame {
    data class AsciiLine(val text: String) : DemuxFrame
    data class RtcmFrame(val raw: ByteArray, val messageType: Int) : DemuxFrame
}

/**
 * Demultiplexes mixed Bluetooth/TCP byte chunks into complete ASCII NMEA/response lines
 * and CRC24Q-validated RTCM3 binary frames (0xD3 preamble).
 */
class StreamDemuxer {
    private val buf = ByteArrayOutputStream()

    fun feed(chunk: ByteArray): List<DemuxFrame> {
        if (chunk.isEmpty()) return emptyList()
        buf.write(chunk)
        val data = buf.toByteArray()
        val out = mutableListOf<DemuxFrame>()
        var i = 0
        val ascii = StringBuilder()

        fun flushAsciiLine() {
            val s = ascii.toString().trim()
            ascii.setLength(0)
            if (s.isNotEmpty()) out += DemuxFrame.AsciiLine(s)
        }

        while (i < data.size) {
            val b = data[i].toInt() and 0xFF
            if (b == 0xD3) {
                // Need at least 3 header bytes to know RTCM3 payload length
                if (i + 3 > data.size) break
                val b1 = data[i + 1].toInt() and 0xFF
                if ((b1 and 0xFC) == 0) {
                    val payloadLen = ((b1 and 0x03) shl 8) or (data[i + 2].toInt() and 0xFF)
                    val totalLen = 3 + payloadLen + 3
                    if (payloadLen in 1..1023) {
                        if (i + totalLen > data.size) break // wait for remaining bytes
                        val candidate = data.copyOfRange(i, i + totalLen)
                        if (Rtcm3Snooper.verifyCrc24Q(candidate)) {
                            flushAsciiLine()
                            val msgType = if (payloadLen >= 2) {
                                ((candidate[3].toInt() and 0xFF) shl 4) or ((candidate[4].toInt() and 0xF0) ushr 4)
                            } else 0
                            out += DemuxFrame.RtcmFrame(candidate, msgType)
                            i += totalLen
                            continue
                        }
                    }
                }
            }
            if (b == '\n'.code || b == '\r'.code) {
                flushAsciiLine()
                i++
                continue
            }
            if (b in 0x20..0x7E) {
                ascii.append(b.toChar())
            }
            i++
        }

        buf.reset()
        // Preserve any incomplete ASCII line or trailing incomplete RTCM3 frame
        if (ascii.isNotEmpty()) {
            buf.write(ascii.toString().toByteArray())
        }
        if (i < data.size) {
            buf.write(data, i, data.size - i)
        }
        return out
    }
}
