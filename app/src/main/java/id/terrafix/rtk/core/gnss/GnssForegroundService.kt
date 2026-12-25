package id.terrafix.rtk.core.gnss

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.net.Socket

class GnssForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("TerraFix RTK Active")
            .setContentText("GNSS RTK link running in background")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .build()
        startForeground(NOTIF_ID, notif)
        return START_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                mgr.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "TerraFix GNSS RTK", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "terrafix_gnss_rtk"
        private const val NOTIF_ID = 1001

        fun start(context: Context) {
            val i = Intent(context, GnssForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i)
            else context.startService(i)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GnssForegroundService::class.java))
        }
    }
}

/**
 * Central GNSS + NTRIP + Driver + Voice + BaseGuard runtime controller.
 */
class GnssController(
    private val context: Context,
    private val voice: VoicePromptEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val demuxer = StreamDemuxer()
    private val nmeaParser = NmeaParser()
    private val baseMonitor = BaseChangeMonitor(0.05)
    private val mockBridge = MockLocationBridge(context)

    private var activeTransport: GnssTransport? = null
    private var transportJob: Job? = null
    private var ntripJob: Job? = null
    private var baseRelaySocket: Socket? = null
    private var activeDriver: ReceiverDriver = UniversalNmeaDriver()
    @Volatile private var lastRawGga: String? = null

    @Volatile var warnBaseChanges: Boolean = true

    private val _fixState = MutableStateFlow(GnssFixState())
    val fixState: StateFlow<GnssFixState> = _fixState.asStateFlow()

    private val _ntripStatus = MutableStateFlow(NtripStatus())
    val ntripStatus: StateFlow<NtripStatus> = _ntripStatus.asStateFlow()

    private val _terminal = MutableSharedFlow<TerminalEvent>(replay = 120, extraBufferCapacity = 64)
    val terminal: SharedFlow<TerminalEvent> = _terminal.asSharedFlow()

    private val _baseAlerts = MutableSharedFlow<BaseChangeAlert>(extraBufferCapacity = 8)
    val baseAlerts: SharedFlow<BaseChangeAlert> = _baseAlerts.asSharedFlow()

    fun setDriver(driver: ReceiverDriver) {
        activeDriver = driver
    }

    fun getDriver(): ReceiverDriver = activeDriver

    fun setMockLocationEnabled(enable: Boolean): Boolean = mockBridge.setEnabled(enable)

    fun setSimulatedFix(fix: FixQuality) {
        (activeTransport as? SimulatedRtkTransport)?.simulatedFix = fix
    }

    fun connect(transport: GnssTransport, driver: ReceiverDriver = activeDriver, onResult: ((Result<Unit>) -> Unit)? = null) {
        disconnect(silent = true)
        activeTransport = transport
        activeDriver = driver
        baseMonitor.resetBaseline()
        voice.resetFixFilter()

        transportJob = scope.launch {
            try {
                transport.connect()
                GnssForegroundService.start(context)
                _fixState.update { it.copy(connected = true, transportLabel = transport.label) }
                val connectEvent = if (transport.label.startsWith("TCP")) VoiceEvent.WIFI_CONNECTED else VoiceEvent.BT_SUCCESS
                voice.announce(connectEvent)
                emitTerminal(isTx = false, text = "=== CONNECTED: ${transport.label} ===")
                onResult?.invoke(Result.success(Unit))

                transport.incomingBytes().collect { chunk ->
                    // If Base NTRIP relay is active, forward raw RTCM frames upstream
                    val frames = demuxer.feed(chunk)
                    for (frame in frames) {
                        when (frame) {
                            is DemuxFrame.AsciiLine -> {
                                emitTerminal(isTx = false, text = frame.text)
                                if (frame.text.startsWith("$") && frame.text.length > 6 && frame.text.substring(3, 6) == "GGA" && nmeaParser.verifyChecksum(frame.text)) {
                                    lastRawGga = frame.text + "\r\n"
                                }
                                val parsed = nmeaParser.parseLine(frame.text, _fixState.value)
                                val withInfo = parsed.copy(
                                    connected = true,
                                    transportLabel = transport.label,
                                    receiverInfo = activeDriver.parseDeviceInfoLine(frame.text, parsed.receiverInfo)
                                )
                                _fixState.value = withInfo
                                voice.onFixState(withInfo.fixQuality)
                                mockBridge.pushFix(withInfo)
                            }
                            is DemuxFrame.RtcmFrame -> {
                                emitTerminal(isTx = false, text = "[RTCM3 MT=${frame.messageType} len=${frame.raw.size}]")
                                baseRelaySocket?.let { s ->
                                    runCatching {
                                        s.getOutputStream().write(frame.raw)
                                        s.getOutputStream().flush()
                                        _ntripStatus.update { st -> st.copy(bytesTransferred = st.bytesTransferred + frame.raw.size) }
                                    }
                                }
                                Rtcm3Snooper.decodeBaseArp(frame.raw)?.let { arp ->
                                    _fixState.update { it.copy(baseArp = arp, baseStationId = arp.stationId.toString()) }
                                    if (warnBaseChanges) {
                                        baseMonitor.evaluate(arp)?.let { alert ->
                                            voice.announce(VoiceEvent.BASE_CHANGED)
                                            _baseAlerts.tryEmit(alert)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                emitTerminal(isTx = false, text = "ERR: ${e.message}")
                onResult?.invoke(Result.failure(e))
            } finally {
                if (_fixState.value.connected) {
                    _fixState.update { it.copy(connected = false, fixQuality = FixQuality.NONE) }
                    voice.announce(VoiceEvent.BT_DISCONNECTED)
                }
            }
        }
    }

    fun disconnect(silent: Boolean = false) {
        stopNtrip()
        transportJob?.cancel()
        activeTransport?.close()
        activeTransport = null
        GnssForegroundService.stop(context)
        val wasConnected = _fixState.value.connected
        _fixState.value = GnssFixState()
        if (wasConnected && !silent) voice.announce(VoiceEvent.BT_DISCONNECTED)
    }

    fun sendCommands(commands: List<String>) {
        scope.launch {
            for (cmd in commands) {
                val payload = (cmd.trimEnd('\r', '\n') + "\r\n").toByteArray()
                runCatching {
                    activeTransport?.write(payload)
                    emitTerminal(isTx = true, text = cmd)
                }
                delay(120L)
            }
        }
    }

    fun startNtripRover(
        host: String,
        port: Int,
        mountpoint: String,
        user: String,
        pass: String,
        ntripV2: Boolean,
        ggaSec: Int,
        autoReconnect: Boolean = true
    ) {
        stopNtrip()
        ntripJob = scope.launch {
            while (isActive) {
                val ntripDemuxer = StreamDemuxer()
                val seenTypes = linkedSetOf<Int>()
                _ntripStatus.value = NtripStatus(active = true, mode = "ROVER_CLIENT", mountpoint = mountpoint, message = "Menghubungkan ke $host:$port...")
                try {
                    NtripClient.streamRoverCorrections(
                        host = host, port = port, mountpoint = mountpoint, user = user, pass = pass,
                        ntripV2 = ntripV2, ggaIntervalSec = ggaSec,
                        ggaProvider = {
                            val s = _fixState.value
                            if (s.latDeg != 0.0 || s.lonDeg != 0.0) {
                                lastRawGga?.let { nmeaParser.toGpGga(it) } ?: run {
                                    val utc = s.utcTime.ifBlank {
                                        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
                                        String.format(
                                            java.util.Locale.US,
                                            "%02d%02d%02d.00",
                                            cal.get(java.util.Calendar.HOUR_OF_DAY),
                                            cal.get(java.util.Calendar.MINUTE),
                                            cal.get(java.util.Calendar.SECOND)
                                        )
                                    }
                                    nmeaParser.formatGga(s.latDeg, s.lonDeg, s.ellipHeight, utc)
                                }
                            } else null
                        },
                        onConnected = {
                            emitTerminal(isTx = false, text = "=== NTRIP CONNECTED: $host:$port/$mountpoint ===")
                            _ntripStatus.update { it.copy(message = "CORS Terhubung (menunggu RTCM...)") }
                            voice.announce(VoiceEvent.CORS_CONNECTED)
                        },
                        onGgaSent = {
                            emitTerminal(isTx = true, text = "[NTRIP GGA SENT]")
                            _ntripStatus.update { it.copy(message = if (it.bytesTransferred > 0) it.message else "GGA terkirim, menunggu RTCM...") }
                        },
                        onRtcmBytes = { rtcm ->
                            val decoded = ntripDemuxer.feed(rtcm)
                            val validFrames = decoded.filterIsInstance<DemuxFrame.RtcmFrame>()
                            var txAdded = 0L
                            var corsBaseId = _ntripStatus.value.corsBaseId
                            var baselineKm = _ntripStatus.value.baselineKm

                            for (frame in validFrames) {
                                seenTypes += frame.messageType
                                activeTransport?.let { t ->
                                    t.write(frame.raw)
                                    txAdded += frame.raw.size
                                }
                                if (frame.messageType == 1005 || frame.messageType == 1006) {
                                    Rtcm3Snooper.decodeBaseArp(frame.raw)?.let { arp ->
                                        corsBaseId = arp.stationId.toString()
                                        val fix = _fixState.value
                                        if (fix.latDeg != 0.0 || fix.lonDeg != 0.0) {
                                            val roverEcef = id.terrafix.rtk.core.geodesy.DatumTransform.geodeticToEcef(
                                                id.terrafix.rtk.core.geodesy.GeodeticCoord(fix.latDeg, fix.lonDeg, fix.ellipHeight),
                                                id.terrafix.rtk.core.geodesy.Ellipsoid.WGS84
                                            )
                                            val dx = roverEcef.x - arp.ecef.x
                                            val dy = roverEcef.y - arp.ecef.y
                                            val dz = roverEcef.z - arp.ecef.z
                                            baselineKm = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz) / 1000.0
                                        }
                                        if (warnBaseChanges) {
                                            baseMonitor.evaluate(arp)?.let { alert ->
                                                voice.announce(VoiceEvent.BASE_CHANGED)
                                                _baseAlerts.tryEmit(alert)
                                            }
                                        }
                                    }
                                }
                            }
                            _ntripStatus.update {
                                val total = it.bytesTransferred + rtcm.size
                                val btTx = it.btTxBytes + txAdded
                                val frames = it.validRtcmFrames + validFrames.size
                                val mtLabel = if (seenTypes.isNotEmpty()) " MT:${seenTypes.take(8).joinToString(",")}" else ""
                                it.copy(
                                    bytesTransferred = total,
                                    btTxBytes = btTx,
                                    validRtcmFrames = frames,
                                    corsBaseId = corsBaseId,
                                    baselineKm = baselineKm,
                                    message = "$total B (TX $btTx B) | $frames RTCM3$mtLabel"
                                )
                            }
                        }
                    )
                    if (!autoReconnect) break
                    _ntripStatus.update { it.copy(message = "CORS putus, menyambung ulang 5d...") }
                    delay(5000L)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    voice.announce(VoiceEvent.CORS_LOST)
                    if (!autoReconnect) {
                        _ntripStatus.value = NtripStatus(active = false, mode = "IDLE", message = "CORS Error: ${e.message}")
                        break
                    }
                    _ntripStatus.value = NtripStatus(active = true, mode = "ROVER_CLIENT", mountpoint = mountpoint, message = "Error (${e.message}), ulang 5d...")
                    delay(5000L)
                }
            }
        }
    }

    fun startBaseNtripRelay(host: String, port: Int, mountpoint: String, password: String) {
        stopNtrip()
        ntripJob = scope.launch {
            try {
                baseRelaySocket = NtripClient.openBaseRelaySocket(host, port, mountpoint, password)
                _ntripStatus.value = NtripStatus(active = true, mode = "BASE_RELAY", mountpoint = mountpoint, message = "Pushing Base RTCM")
                voice.announce(VoiceEvent.BASE_STARTED)
            } catch (e: Exception) {
                _ntripStatus.value = NtripStatus(active = false, mode = "IDLE", message = "Relay Error: ${e.message}")
            }
        }
    }

    fun stopNtrip() {
        ntripJob?.cancel()
        runCatching { baseRelaySocket?.close() }
        baseRelaySocket = null
        _ntripStatus.value = NtripStatus()
    }

    private fun emitTerminal(isTx: Boolean, text: String) {
        _terminal.tryEmit(TerminalEvent(isTx = isTx, text = text))
    }
}
