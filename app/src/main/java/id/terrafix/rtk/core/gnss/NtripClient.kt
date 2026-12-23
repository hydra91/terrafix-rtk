package id.terrafix.rtk.core.gnss

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Base64

object NtripClient {

    fun parseSourceTable(raw: String): List<MountpointInfo> = raw.lines().mapNotNull { line ->
        if (!line.startsWith("STR;")) return@mapNotNull null
        val p = line.split(';')
        if (p.size < 11) return@mapNotNull null
        MountpointInfo(
            mountpoint = p[1].trim(),
            identifier = p[2].trim(),
            format = p[3].trim(),
            carrier = p[5].trim(),
            navSystem = p[6].trim(),
            latDeg = p[9].toDoubleOrNull() ?: 0.0,
            lonDeg = p[10].toDoubleOrNull() ?: 0.0
        )
    }

    fun buildClientRequest(
        host: String,
        mountpoint: String,
        user: String,
        pass: String,
        ntripV2: Boolean
    ): String {
        val mp = mountpoint.removePrefix("/")
        val ver = if (ntripV2) "HTTP/1.1" else "HTTP/1.0"
        return buildString {
            append("GET /$mp $ver\r\n")
            append("Host: $host\r\n")
            if (ntripV2) append("Ntrip-Version: Ntrip/2.0\r\n")
            append("User-Agent: NTRIP TerraFixRTK/1.0\r\n")
            if (user.isNotBlank() || pass.isNotBlank()) {
                val token = Base64.getEncoder().encodeToString("$user:$pass".toByteArray())
                append("Authorization: Basic $token\r\n")
            }
            append("Accept: */*\r\n\r\n")
        }
    }

    fun buildBaseSourceRequest(mountpoint: String, password: String): String {
        val mp = mountpoint.removePrefix("/")
        return "SOURCE $password /$mp\r\nSource-Agent: NTRIP TerraFixRTK/1.0\r\n\r\n"
    }

    suspend fun fetchSourceTable(host: String, port: Int): Result<List<MountpointInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { s ->
                s.connect(InetSocketAddress(host, port), 8000)
                s.soTimeout = 8000
                s.getOutputStream().write("GET / HTTP/1.0\r\nUser-Agent: NTRIP TerraFixRTK/1.0\r\n\r\n".toByteArray())
                s.getOutputStream().flush()
                val text = BufferedReader(InputStreamReader(s.getInputStream())).readText()
                parseSourceTable(text)
            }
        }
    }

    fun isHandshakeSuccess(header: String): Boolean {
        val firstLine = header.lineSequence().firstOrNull()?.trim().orEmpty()
        if (firstLine.contains("SOURCETABLE", ignoreCase = true)) return false
        return firstLine.contains("200")
    }

    suspend fun streamRoverCorrections(
        host: String,
        port: Int,
        mountpoint: String,
        user: String,
        pass: String,
        ntripV2: Boolean,
        ggaIntervalSec: Int,
        ggaProvider: () -> String?,
        onConnected: () -> Unit,
        onGgaSent: () -> Unit = {},
        onRtcmBytes: suspend (ByteArray) -> Unit
    ) = withContext(Dispatchers.IO) {
        Socket().use { s ->
            s.connect(InetSocketAddress(host, port), 10_000)
            s.soTimeout = 20_000
            val out = s.getOutputStream()
            val inp = s.getInputStream()
            val writeLock = Any()
            out.write(buildClientRequest(host, mountpoint, user, pass, ntripV2).toByteArray())
            out.flush()

            // Read full HTTP/ICY response headers (handle both "ICY 200 OK\r\n" and multi-line HTTP headers ending in \r\n\r\n)
            val headerBuf = StringBuilder()
            val single = ByteArray(1)
            s.soTimeout = 4000
            while (headerBuf.length < 4096) {
                val r = try { inp.read(single) } catch (_: java.net.SocketTimeoutException) { break }
                if (r <= 0) error("NTRIP closed during handshake")
                headerBuf.append(single[0].toInt().toChar())
                if (headerBuf.endsWith("\r\n\r\n")) break
                // Pure NTRIP 1.0 casters sometimes send only "ICY 200 OK\r\n" followed directly by 0xD3 RTCM
                if (headerBuf.toString() == "ICY 200 OK\r\n" && inp.available() == 0) break
            }
            s.soTimeout = 20_000
            val hdr = headerBuf.toString()
            if (!isHandshakeSuccess(hdr)) {
                val reason = if (hdr.contains("SOURCETABLE", ignoreCase = true)) {
                    "Mountpoint '$mountpoint' tidak ditemukan (Caster kirim SourceTable)"
                } else {
                    "NTRIP ditolak: ${hdr.lines().firstOrNull()}"
                }
                error(reason)
            }
            onConnected()

            // Dedicated GGA uplink coroutine so VRS/Nearest casters receive GGA immediately without waiting on inp.read()
            val ggaJob = kotlinx.coroutines.CoroutineScope(currentCoroutineContext()).launch(Dispatchers.IO) {
                var sentFirst = false
                while (isActive) {
                    val gga = ggaProvider()
                    if (gga != null) {
                        synchronized(writeLock) {
                            out.write(gga.toByteArray())
                            out.flush()
                        }
                        onGgaSent()
                        sentFirst = true
                        kotlinx.coroutines.delay(ggaIntervalSec.coerceAtLeast(1) * 1000L)
                    } else {
                        kotlinx.coroutines.delay(if (sentFirst) 1000L else 400L)
                    }
                }
            }

            try {
                val buf = ByteArray(2048)
                while (currentCoroutineContext().isActive) {
                    val n = try {
                        inp.read(buf)
                    } catch (_: java.net.SocketTimeoutException) {
                        continue // keep waiting while GGA uplink refreshes VRS/Nearest stream
                    }
                    if (n <= 0) break
                    onRtcmBytes(buf.copyOf(n))
                }
            } finally {
                ggaJob.cancel()
            }
        }
    }

    suspend fun openBaseRelaySocket(
        host: String,
        port: Int,
        mountpoint: String,
        password: String
    ): Socket = withContext(Dispatchers.IO) {
        val s = Socket()
        s.connect(InetSocketAddress(host, port), 10_000)
        s.soTimeout = 10_000
        s.getOutputStream().write(buildBaseSourceRequest(mountpoint, password).toByteArray())
        s.getOutputStream().flush()
        val resp = ByteArray(64)
        val n = s.getInputStream().read(resp)
        val txt = if (n > 0) String(resp, 0, n) else ""
        if (!txt.contains("200")) {
            s.close()
            error("Base NTRIP Caster rejected: $txt")
        }
        s
    }
}
