package id.terrafix.rtk.ui.config

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.terrafix.rtk.AppContainer
import id.terrafix.rtk.core.gnss.*
import id.terrafix.rtk.data.local.NtripProfileEntity
import id.terrafix.rtk.ui.shell.SubScreenScaffold
import id.terrafix.rtk.ui.theme.TerraFixColors
import kotlinx.coroutines.launch

@SuppressLint("MissingPermission")
@Composable
fun ConnectInstrumentScreen(container: AppContainer, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.activeSettings.collectAsState()
    val fix by container.gnss.fixState.collectAsState()

    var transportTab by remember { mutableStateOf("BT_SPP") } // BT_SPP, BLE, TCP, GPS, SIM
    var selectedBrand by remember(settings.lastDriverBrand) { mutableStateOf(settings.lastDriverBrand) }
    var tcpHost by remember { mutableStateOf("192.168.1.1") }
    var tcpPort by remember { mutableStateOf("9000") }
    var statusMsg by remember { mutableStateOf("") }

    val pairedDevices = remember(transportTab) {
        runCatching {
            val mgr = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
            mgr.adapter?.bondedDevices?.map { (it.name ?: "Unknown") to it.address } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    SubScreenScaffold("Hubungkan Alat GNSS", onBack) {
        if (fix.connected) {
            Card(colors = CardDefaults.cardColors(containerColor = TerraFixColors.FixGreen.copy(alpha = 0.12f))) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Terhubung: ${fix.transportLabel}", fontWeight = FontWeight.Bold)
                        Text("Fix: ${fix.fixQuality} | Sat: ${fix.satUsed}/${fix.satInView}")
                    }
                    Button(onClick = { container.gnss.disconnect() }, colors = ButtonDefaults.buttonColors(containerColor = TerraFixColors.SingleRed)) {
                        Text("Putuskan")
                    }
                }
            }
        }

        Text("Driver Merek Receiver", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("CHCNAV" to "CHCNAV i50+", "SOUTH_SIC" to "SOUTH #SIC", "UNIVERSAL" to "Universal").forEach { (id, label) ->
                FilterChip(selectedBrand == id, {
                    selectedBrand = id
                    scope.launch { container.settingsRepo.update { it.copy(lastDriverBrand = id) } }
                }, label = { Text(label) })
            }
        }

        Text("Jalur Koneksi", fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("BT_SPP" to "BT SPP", "BLE" to "BLE", "TCP" to "Wi-Fi/Hotspot", "GPS" to "GPS HP", "SIM" to "Simulator").forEach { (id, label) ->
                FilterChip(transportTab == id, { transportTab = id }, label = { Text(label) })
            }
        }

        when (transportTab) {
            "BT_SPP", "BLE" -> {
                Text("Perangkat Bluetooth Terpasang (Paired):", fontWeight = FontWeight.Medium)
                if (pairedDevices.isEmpty()) {
                    Text("Belum ada perangkat Bluetooth terpasang atau izin Bluetooth belum aktif. Pasangkan SOUTH/CHCNAV di Pengaturan Bluetooth HP dulu.")
                } else {
                    pairedDevices.forEach { (name, addr) ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                val driver = container.driverForBrand(selectedBrand)
                                val t = if (transportTab == "BT_SPP") BluetoothSppTransport(ctx, addr, name) else BleUartTransport(ctx, addr, name)
                                statusMsg = "Menghubungkan ke $name..."
                                scope.launch { container.settingsRepo.update { it.copy(lastDeviceName = name, lastDeviceAddress = addr, lastDriverBrand = selectedBrand) } }
                                container.gnss.connect(t, driver) { res ->
                                    statusMsg = res.fold(onSuccess = { "Terhubung ke $name!" }, onFailure = { "Gagal: ${it.message}" })
                                }
                            }
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(name, fontWeight = FontWeight.Bold)
                                Text(addr, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            "TCP" -> {
                Text("Koneksi Wi-Fi / Hotspot HP (TCP Socket):", fontWeight = FontWeight.Medium)
                OutlinedTextField(tcpHost, { tcpHost = it }, label = { Text("IP Receiver (CHCNAV: 192.168.1.1 / SOUTH: 192.168.10.1)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(tcpPort, { tcpPort = it }, label = { Text("Port TCP (mis. 9000 / 8000)") }, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        val driver = container.driverForBrand(selectedBrand)
                        statusMsg = "Menghubungkan TCP $tcpHost:$tcpPort..."
                        container.gnss.connect(TcpSocketTransport(tcpHost, tcpPort.toIntOrNull() ?: 9000), driver) { res ->
                            statusMsg = res.fold(onSuccess = { "TCP Terhubung!" }, onFailure = { "Gagal TCP: ${it.message}" })
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Hubungkan Wi-Fi TCP") }
            }
            "GPS" -> {
                Button(
                    onClick = {
                        container.gnss.connect(InternalGpsTransport(ctx), UniversalNmeaDriver())
                        statusMsg = "Menggunakan GPS Internal HP."
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Aktifkan GPS Internal HP") }
            }
            "SIM" -> {
                Text("Mode Simulator RTK Offline (Jakarta -6.20, 106.82) untuk tes peta, stakeout, dan suara Single/Float/Fix tanpa alat fisik.")
                Button(
                    onClick = {
                        container.gnss.connect(SimulatedRtkTransport(), container.driverForBrand(selectedBrand))
                        statusMsg = "RTK Simulator aktif!"
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Mulai RTK Simulator") }
                if (fix.connected && fix.transportLabel == "RTK Simulator") {
                    Text("Uji Transisi Suara & Status Fix:", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(FixQuality.SINGLE, FixQuality.FLOAT, FixQuality.FIXED).forEach { q ->
                            OutlinedButton(onClick = { container.gnss.setSimulatedFix(q) }) { Text(q.name) }
                        }
                    }
                }
            }
        }
        if (statusMsg.isNotEmpty()) Text(statusMsg, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun OneClickFixedScreen(container: AppContainer, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val settings by container.activeSettings.collectAsState()
    val fix by container.gnss.fixState.collectAsState()
    val ntrip by container.gnss.ntripStatus.collectAsState()
    val profiles by container.projectRepo.observeNtripProfiles().collectAsState(emptyList())
    var log by remember { mutableStateOf("Siap menjalankan koneksi cepat ke receiver & CORS tersimpan.") }

    SubScreenScaffold("Sekali Klik Fixed", onBack) {
        Text("Alat Terakhir: ${settings.lastDeviceName.ifEmpty { "Belum dipilih (pakai Simulator / pilih di Hubungkan Alat)" }}")
        val prof = profiles.firstOrNull { it.id == settings.lastNtripProfileId } ?: profiles.firstOrNull()
        Text("Profil CORS: ${prof?.name ?: "-"} (${prof?.host ?: ""}:${prof?.port ?: ""}/${prof?.mountpoint ?: ""})")
        HorizontalDivider()
        Text("1. Koneksi Alat: ${if (fix.connected) "OK (${fix.transportLabel})" else "Menunggu"}")
        Text("2. Aliran CORS/RTCM: ${if (ntrip.active) ntrip.message else ntrip.message.ifEmpty { "Menunggu" }}")
        val baseLabel = if (ntrip.corsBaseId.isNotEmpty()) {
            val distTxt = if (ntrip.baselineKm >= 0) String.format(java.util.Locale.US, " (%.1f km)", ntrip.baselineKm) else ""
            "CORS Base #${ntrip.corsBaseId}$distTxt"
        } else fix.baseStationId.ifEmpty { "-" }
        Text("3. Diff Age / Base: ${if (fix.diffAgeSec >= 0) "${fix.diffAgeSec}s" else "-"} | $baseLabel")
        Text("4. Status RTK: ${fix.fixQuality} (Sat: ${fix.satUsed})", fontWeight = FontWeight.Bold, color = if (fix.fixQuality == FixQuality.FIXED) TerraFixColors.FixGreen else MaterialTheme.colorScheme.onSurface)

        Button(
            onClick = {
                val alreadyConnected = fix.connected && settings.lastDeviceName.isNotBlank() && fix.transportLabel == "BT: ${settings.lastDeviceName}"
                if (alreadyConnected && prof != null && prof.username.isNotBlank()) {
                    container.gnss.startNtripRover(prof.host, prof.port, prof.mountpoint, prof.username, prof.password, prof.ntripV2, prof.ggaIntervalSec)
                    log = "Memakai BT aktif & memulai NTRIP ${prof.mountpoint}"
                    return@Button
                }
                val driver = container.driverForBrand(settings.lastDriverBrand)
                val transport = if (settings.lastDeviceAddress.isNotBlank()) {
                    BluetoothSppTransport(ctx, settings.lastDeviceAddress, settings.lastDeviceName)
                } else {
                    SimulatedRtkTransport()
                }
                log = "Menghubungkan ${transport.label}..."
                container.gnss.connect(transport, driver) { res ->
                    if (res.isSuccess && prof != null && prof.username.isNotBlank()) {
                        container.gnss.startNtripRover(prof.host, prof.port, prof.mountpoint, prof.username, prof.password, prof.ntripV2, prof.ggaIntervalSec)
                        log = "Terhubung & memulai NTRIP ${prof.mountpoint}"
                    } else if (res.isSuccess) {
                        log = "Terhubung! (Isi username/password di GNSS Rover untuk auto-NTRIP)"
                    } else {
                        log = "Gagal: ${res.exceptionOrNull()?.message}"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("JALANKAN SEKALI KLIK FIXED") }
        Text(log, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun GnssRoverScreen(container: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val settings by container.activeSettings.collectAsState()
    val fix by container.gnss.fixState.collectAsState()
    val ntrip by container.gnss.ntripStatus.collectAsState()
    val profiles by container.projectRepo.observeNtripProfiles().collectAsState(emptyList())
    val antennas by container.projectRepo.observeAntennaCatalog().collectAsState(emptyList())

    var datalink by remember { mutableStateOf("NTRIP") } // NTRIP | UHF
    var selectedProfileId by remember(settings.lastNtripProfileId) { mutableStateOf(settings.lastNtripProfileId) }
    var profName by remember { mutableStateOf("InaCORS BIG") }
    var host by remember { mutableStateOf("nrtk.big.go.id") }
    var port by remember { mutableStateOf("2001") }
    var mount by remember { mutableStateOf("VRS-RTCM32") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var ntripV2 by remember { mutableStateOf(false) }
    var ggaSec by remember { mutableStateOf(5) }
    var autoReconnect by remember { mutableStateOf(true) }
    var mounts by remember { mutableStateOf<List<MountpointInfo>>(emptyList()) }

    var uhfCh by remember { mutableStateOf("1") }
    var uhfFreq by remember { mutableStateOf("463.125") }
    var uhfProto by remember { mutableStateOf("TRIMTALK") }
    var poleH by remember(settings.poleHeightMeters) { mutableStateOf(settings.poleHeightMeters.toString()) }
    var msg by remember { mutableStateOf("") }

    LaunchedEffect(profiles, selectedProfileId) {
        val p = profiles.firstOrNull { it.id == selectedProfileId } ?: profiles.firstOrNull()
        p?.let {
            selectedProfileId = it.id
            profName = it.name; host = it.host; port = it.port.toString()
            mount = it.mountpoint; user = it.username; pass = it.password
            ntripV2 = it.ntripV2; ggaSec = it.ggaIntervalSec
        }
    }

    SubScreenScaffold("Konfigurasi GNSS Rover & CORS", onBack) {
        // Live CORS / RTK Status Dashboard Card
        val statusColor = when {
            ntrip.active && ntrip.validRtcmFrames > 0 -> TerraFixColors.FixGreen
            ntrip.active -> TerraFixColors.FloatAmber
            else -> TerraFixColors.OfflineGray
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = statusColor.copy(alpha = 0.12f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (ntrip.active) "CORS AKTIF • ${ntrip.mountpoint}" else "CORS NONAKTIF",
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier.weight(1f)
                    )
                    Text("RTK: ${fix.fixQuality} (${fix.satUsed} sat)", fontWeight = FontWeight.Bold)
                }
                val baseTxt = if (ntrip.corsBaseId.isNotEmpty()) {
                    val dist = if (ntrip.baselineKm >= 0) String.format(java.util.Locale.US, " • %.1f km", ntrip.baselineKm) else ""
                    "Base #${ntrip.corsBaseId}$dist"
                } else "Base: -"
                Text(
                    text = String.format(
                        java.util.Locale.US,
                        "RX: %.1f KB | TX BT: %.1f KB | Frame: %d | %s",
                        ntrip.bytesTransferred / 1024.0,
                        ntrip.btTxBytes / 1024.0,
                        ntrip.validRtcmFrames,
                        baseTxt
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
                if (ntrip.message.isNotEmpty()) {
                    Text(ntrip.message, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Text("Datalink Rover", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(datalink == "NTRIP", { datalink = "NTRIP" }, label = { Text("Internet HP (NTRIP/CORS)") })
            FilterChip(datalink == "UHF", { datalink = "UHF" }, label = { Text("Radio UHF Internal") })
        }

        if (datalink == "NTRIP") {
            // Multi-profile CORS selector
            Text("Profil CORS Tersimpan (${profiles.size})", fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                profiles.forEach { p ->
                    FilterChip(
                        selected = p.id == selectedProfileId,
                        onClick = {
                            selectedProfileId = p.id
                            scope.launch { container.settingsRepo.update { it.copy(lastNtripProfileId = p.id) } }
                        },
                        label = { Text(p.name) }
                    )
                }
                AssistChip(
                    onClick = {
                        selectedProfileId = 0L
                        profName = "CORS Baru"
                        host = "nrtk.big.go.id"; port = "2001"; mount = "VRS-RTCM32"; user = ""; pass = ""
                    },
                    label = { Text("+ Profil Baru") }
                )
            }

            OutlinedTextField(profName, { profName = it }, label = { Text("Nama Profil CORS") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(host, { host = it }, label = { Text("Server CORS / Caster IP") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(port, { port = it }, label = { Text("Port") }, modifier = Modifier.weight(1f))
                OutlinedTextField(mount, { mount = it }, label = { Text("Mountpoint") }, modifier = Modifier.weight(2f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(user, { user = it }, label = { Text("Username") }, modifier = Modifier.weight(1f))
                OutlinedTextField(pass, { pass = it }, label = { Text("Password") }, modifier = Modifier.weight(1f))
            }

            // NTRIP Protocol & GGA Settings
            Text("Pengaturan NTRIP & GGA", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!ntripV2, { ntripV2 = false }, label = { Text("NTRIP 1.0") })
                FilterChip(ntripV2, { ntripV2 = true }, label = { Text("NTRIP 2.0") })
            }
            Text("Interval Kirim GGA: ${ggaSec} detik", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1, 2, 5, 10).forEach { sec ->
                    FilterChip(ggaSec == sec, { ggaSec = sec }, label = { Text("${sec}d") })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Auto-Reconnect CORS jika sinyal putus", Modifier.weight(1f))
                Switch(autoReconnect, { autoReconnect = it })
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    scope.launch {
                        msg = "Mengambil Source Table..."
                        val res = NtripClient.fetchSourceTable(host, port.toIntOrNull() ?: 2101)
                        res.onSuccess { mounts = it; msg = "Ditemukan ${it.size} mountpoint" }
                            .onFailure { msg = "Gagal ambil tabel: ${it.message}" }
                    }
                }) { Text("Mountpoint") }
                OutlinedButton(onClick = {
                    scope.launch {
                        val savedId = container.projectRepo.saveNtrip(
                            NtripProfileEntity(
                                id = selectedProfileId,
                                name = profName.ifBlank { "$host/$mount" },
                                host = host, port = port.toIntOrNull() ?: 2101,
                                mountpoint = mount, username = user, password = pass,
                                ntripV2 = ntripV2, ggaIntervalSec = ggaSec
                            )
                        )
                        selectedProfileId = savedId
                        container.settingsRepo.update { it.copy(lastNtripProfileId = savedId) }
                        msg = "Profil '$profName' disimpan!"
                    }
                }) { Text("Simpan") }
                Button(onClick = {
                    scope.launch {
                        val savedId = container.projectRepo.saveNtrip(
                            NtripProfileEntity(
                                id = selectedProfileId,
                                name = profName.ifBlank { "$host/$mount" },
                                host = host, port = port.toIntOrNull() ?: 2101,
                                mountpoint = mount, username = user, password = pass,
                                ntripV2 = ntripV2, ggaIntervalSec = ggaSec
                            )
                        )
                        selectedProfileId = savedId
                        container.settingsRepo.update { it.copy(lastNtripProfileId = savedId) }
                    }
                    container.gnss.sendCommands(container.gnss.getDriver().buildRoverNtripCommands(RoverConfig(useNtrip = true)))
                    container.gnss.startNtripRover(host, port.toIntOrNull() ?: 2101, mount, user, pass, ntripV2, ggaSec, autoReconnect)
                    msg = "NTRIP Rover dimulai..."
                }) { Text(if (ntrip.active) "Restart" else "Mulai CORS") }
            }
            if (ntrip.active) {
                Button(
                    onClick = { container.gnss.stopNtrip(); msg = "CORS dihentikan." },
                    colors = ButtonDefaults.buttonColors(containerColor = TerraFixColors.SingleRed),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Hentikan Aliran CORS") }
            }
            if (mounts.isNotEmpty()) {
                var mpSearch by remember { mutableStateOf("") }
                OutlinedTextField(mpSearch, { mpSearch = it }, label = { Text("Cari Mountpoint (mis. VRS, Nearest, CBIM)") }, modifier = Modifier.fillMaxWidth())
                val shown = mounts.filter { mpSearch.isBlank() || it.mountpoint.contains(mpSearch, true) || it.identifier.contains(mpSearch, true) }.take(15)
                shown.forEach { mp ->
                    Card(modifier = Modifier.fillMaxWidth().clickable { mount = mp.mountpoint; msg = "Mountpoint dipilih: ${mp.mountpoint}" }) {
                        Column(Modifier.padding(10.dp)) {
                            Text(mp.mountpoint, fontWeight = FontWeight.Bold)
                            Text("${mp.format} • ${mp.navSystem} • ${mp.identifier}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(uhfCh, { uhfCh = it }, label = { Text("Channel") }, modifier = Modifier.weight(1f))
                OutlinedTextField(uhfFreq, { uhfFreq = it }, label = { Text("Frekuensi (MHz)") }, modifier = Modifier.weight(2f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("TRIMTALK", "SOUTH", "SATEL", "CSS").forEach { p ->
                    FilterChip(uhfProto == p, { uhfProto = p }, label = { Text(p) })
                }
            }
            Button(
                onClick = {
                    val cfg = RoverConfig(useNtrip = false, uhfChannel = uhfCh.toIntOrNull() ?: 1, uhfFreqMhz = uhfFreq.toDoubleOrNull() ?: 463.125, uhfProtocol = uhfProto)
                    container.gnss.stopNtrip()
                    container.gnss.sendCommands(container.gnss.getDriver().buildRoverUhfCommands(cfg))
                    container.voiceEngine.announce(VoiceEvent.ROVER_READY)
                    msg = "Perintah Rover UHF dikirim (${container.gnss.getDriver().name}). Untuk CHCNAV biner, gunakan tab Driver & WebUI."
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Terapkan Rover Radio UHF") }
        }

        HorizontalDivider()
        Text("Tinggi Antena & Katalog (CHCNAV i50+ / SOUTH)", fontWeight = FontWeight.SemiBold)
        OutlinedTextField(poleH, { poleH = it }, label = { Text("Tinggi Pole (meter)") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(settings.measureType == "VERTICAL", { scope.launch { container.settingsRepo.update { it.copy(measureType = "VERTICAL") } } }, label = { Text("Vertikal") })
            FilterChip(settings.measureType == "SLANT", { scope.launch { container.settingsRepo.update { it.copy(measureType = "SLANT") } } }, label = { Text("Miring (Slant)") })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Alat sudah kurangi tinggi pole (IMU aktif)", Modifier.weight(1f))
            Switch(settings.receiverReducedHeight, { v -> scope.launch { container.settingsRepo.update { it.copy(receiverReducedHeight = v) } } })
        }
        Text("Model Antena Aktif: ${settings.selectedAntennaModel} (APC +${settings.apcOffsetMeters}m)", style = MaterialTheme.typography.bodySmall)
        antennas.take(6).forEach { ant ->
            TextButton(onClick = {
                scope.launch {
                    container.settingsRepo.update {
                        it.copy(
                            poleHeightMeters = poleH.toDoubleOrNull() ?: it.poleHeightMeters,
                            selectedAntennaModel = ant.model,
                            apcOffsetMeters = ant.apcOffsetMeters,
                            slantRadiusMeters = ant.slantRadiusMeters
                        )
                    }
                    msg = "Antena diset ke ${ant.model} (Pole ${poleH}m)"
                }
            }) { Text("${ant.model} (APC: ${ant.apcOffsetMeters}m)") }
        }
        Button(onClick = {
            scope.launch { container.settingsRepo.update { it.copy(poleHeightMeters = poleH.toDoubleOrNull() ?: it.poleHeightMeters) } }
            msg = "Tinggi pole ${poleH}m disimpan."
        }, modifier = Modifier.fillMaxWidth()) { Text("Simpan Tinggi Antena") }
        if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun GnssBaseScreen(container: AppContainer, onBack: () -> Unit) {
    val fix by container.gnss.fixState.collectAsState()
    var mode by remember { mutableStateOf("UHF") } // UHF | NTRIP_RELAY
    var useKnown by remember { mutableStateOf(false) }
    var lat by remember { mutableStateOf(fix.latDeg.toString()) }
    var lon by remember { mutableStateOf(fix.lonDeg.toString()) }
    var h by remember { mutableStateOf(fix.ellipHeight.toString()) }
    var uhfCh by remember { mutableStateOf("1") }
    var uhfFreq by remember { mutableStateOf("463.125") }
    var uhfProto by remember { mutableStateOf("TRIMTALK") }
    var highPower by remember { mutableStateOf(false) }
    var casterHost by remember { mutableStateOf("192.168.1.100") }
    var casterPort by remember { mutableStateOf("2101") }
    var casterMp by remember { mutableStateOf("MYBASE") }
    var casterPass by remember { mutableStateOf("password") }
    var status by remember { mutableStateOf("") }

    SubScreenScaffold("Konfigurasi GNSS Base", onBack) {
        Text("Datalink Base", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(mode == "UHF", { mode = "UHF" }, label = { Text("Radio UHF Internal") })
            FilterChip(mode == "NTRIP_RELAY", { mode = "NTRIP_RELAY" }, label = { Text("Relay Base ke NTRIP") })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Mulai Base di Titik Diketahui (Known Point)", Modifier.weight(1f))
            Switch(useKnown, { useKnown = it })
        }
        if (useKnown) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(lat, { lat = it }, label = { Text("Lat") }, modifier = Modifier.weight(1f))
                OutlinedTextField(lon, { lon = it }, label = { Text("Lon") }, modifier = Modifier.weight(1f))
                OutlinedTextField(h, { h = it }, label = { Text("H") }, modifier = Modifier.weight(1f))
            }
        }
        if (mode == "UHF") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(uhfCh, { uhfCh = it }, label = { Text("Channel") }, modifier = Modifier.weight(1f))
                OutlinedTextField(uhfFreq, { uhfFreq = it }, label = { Text("Freq (MHz)") }, modifier = Modifier.weight(2f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("TRIMTALK", "SOUTH", "SATEL", "CSS").forEach { p ->
                    FilterChip(uhfProto == p, { uhfProto = p }, label = { Text(p) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Daya Radio Tinggi (High Power)", Modifier.weight(1f))
                Switch(highPower, { highPower = it })
            }
            Button(
                onClick = {
                    val cfg = BaseConfig(
                        useKnownPoint = useKnown,
                        latDeg = lat.toDoubleOrNull() ?: fix.latDeg,
                        lonDeg = lon.toDoubleOrNull() ?: fix.lonDeg,
                        ellipH = h.toDoubleOrNull() ?: fix.ellipHeight,
                        useUhf = true,
                        uhfChannel = uhfCh.toIntOrNull() ?: 1,
                        uhfFreqMhz = uhfFreq.toDoubleOrNull() ?: 463.125,
                        uhfProtocol = uhfProto,
                        uhfPowerHigh = highPower
                    )
                    container.gnss.sendCommands(container.gnss.getDriver().buildBaseUhfCommands(cfg))
                    container.voiceEngine.announce(VoiceEvent.BASE_STARTED)
                    status = "Perintah Base UHF RTCM3.2 dikirim! (Untuk CHCNAV i50+ biner, gunakan juga menu Driver & WebUI)."
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Mulai Base Radio UHF") }
        } else {
            OutlinedTextField(casterHost, { casterHost = it }, label = { Text("Host Caster") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(casterPort, { casterPort = it }, label = { Text("Port") }, modifier = Modifier.weight(1f))
                OutlinedTextField(casterMp, { casterMp = it }, label = { Text("Mountpoint") }, modifier = Modifier.weight(2f))
            }
            OutlinedTextField(casterPass, { casterPass = it }, label = { Text("Source Password") }, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    container.gnss.startBaseNtripRelay(casterHost, casterPort.toIntOrNull() ?: 2101, casterMp, casterPass)
                    status = "Relay Base RTCM ke $casterHost/$casterMp dimulai."
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Mulai Relay Base NTRIP") }
        }
        if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun GnssStaticScreen(container: AppContainer, onBack: () -> Unit) {
    var ptName by remember { mutableStateOf("ST01") }
    var interval by remember { mutableStateOf("1") }
    var mask by remember { mutableStateOf("10") }
    var recording by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }

    SubScreenScaffold("Rekam Data Statik", onBack) {
        Text("Memicu rekam data statik di memori internal receiver (.sth/.hcn). Untuk unduh file statik CHCNAV/SOUTH lewat Wi-Fi/Hotspot, buka menu Driver & WebUI.")
        OutlinedTextField(ptName, { ptName = it }, label = { Text("Nama Titik Statik") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(interval, { interval = it }, label = { Text("Interval (detik)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(mask, { mask = it }, label = { Text("Elev. Mask (°)") }, modifier = Modifier.weight(1f))
        }
        Button(
            onClick = {
                if (!recording) {
                    val cfg = StaticConfig(ptName, interval.toIntOrNull() ?: 1, mask.toIntOrNull() ?: 10)
                    container.gnss.sendCommands(container.gnss.getDriver().buildStaticStartCommands(cfg))
                    container.voiceEngine.announce(VoiceEvent.STATIC_STARTED)
                    recording = true
                    msg = "Perintah Mulai Statik '$ptName' dikirim."
                } else {
                    container.gnss.sendCommands(container.gnss.getDriver().buildStaticStopCommands())
                    recording = false
                    msg = "Perintah Stop Statik dikirim."
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = if (recording) TerraFixColors.SingleRed else TerraFixColors.PrimaryTeal),
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (recording) "Hentikan Rekam Statik" else "Mulai Rekam Statik") }
        if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary)
    }
}
