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
                Text(
                    if (transportTab == "BT_SPP") "BT SPP (Bluetooth Classic): standar stabil untuk CHCNAV & SOUTH RTK — pilih ini."
                    else "BLE (Low Energy): khusus receiver mini/pocket yang memakai Bluetooth GATT UART.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Perangkat Bluetooth Terpasang (Paired):", fontWeight = FontWeight.Medium)
                if (pairedDevices.isEmpty()) {
                    Text("Belum ada perangkat Bluetooth terpasang atau izin Bluetooth belum aktif. Pasangkan SOUTH/CHCNAV di Pengaturan Bluetooth HP dulu.")
                } else {
                    pairedDevices.forEach { (name, addr) ->
                        ElevatedCard(
                            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 4.dp, pressedElevation = 1.dp),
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
    GnssRoverProfileManagerScreen(container, onBack)
}

@Composable
fun GnssBaseScreen(container: AppContainer, onBack: () -> Unit) {
    GnssBaseProfileManagerScreen(container, onBack)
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
