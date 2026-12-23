package id.terrafix.rtk.ui.config

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import id.terrafix.rtk.AppContainer
import id.terrafix.rtk.core.gnss.TerminalEvent
import id.terrafix.rtk.ui.shell.SubScreenScaffold
import id.terrafix.rtk.ui.theme.TerraFixColors
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun InstrumentInfoScreen(container: AppContainer, onBack: () -> Unit) {
    val fix by container.gnss.fixState.collectAsState()
    val ntrip by container.gnss.ntripStatus.collectAsState()

    SubScreenScaffold("Info Alat & Skyplot Satelit", onBack) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Koneksi: ${if (fix.connected) fix.transportLabel else "Offline"}", fontWeight = FontWeight.Bold)
                Text("Merek/SN: ${fix.receiverInfo.brand.ifEmpty { "-" }} ${fix.receiverInfo.model} | SN: ${fix.receiverInfo.serialNumber.ifEmpty { "-" }}")
                Text("FW: ${fix.receiverInfo.firmwareVersion.ifEmpty { "-" }} | Baterai: ${if (fix.receiverInfo.batteryPercent >= 0) "${fix.receiverInfo.batteryPercent}%" else "-"}")
                Text(String.format(Locale.US, "Fix: %s | HRMS: %.3fm | VRMS: %.3fm | PDOP: %.2f", fix.fixQuality, fix.hrms, fix.vrms, fix.pdop))
                Text("Base ID: ${fix.baseStationId.ifEmpty { "-" }} | Diff Age: ${if (fix.diffAgeSec >= 0) "${fix.diffAgeSec}s" else "-"} | NTRIP: ${ntrip.bytesTransferred} B")
                OutlinedButton(onClick = { container.gnss.sendCommands(container.gnss.getDriver().buildDeviceInfoCommands()) }) {
                    Text("Query Info Receiver")
                }
            }
        }

        Text("Skyplot Satelit (${fix.satUsed} dipakai / ${fix.satInView} terlihat)", fontWeight = FontWeight.SemiBold)
        Box(modifier = Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(210.dp)) {
                val r = size.minDimension / 2f - 8f
                val c = center
                listOf(1f, 0.66f, 0.33f).forEach { f ->
                    drawCircle(Color.Gray.copy(alpha = 0.4f), radius = r * f, center = c, style = Stroke(1.5f))
                }
                drawLine(Color.Gray.copy(alpha = 0.4f), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1f)
                drawLine(Color.Gray.copy(alpha = 0.4f), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1f)
                fix.satellites.forEach { sat ->
                    val dist = r * (1f - sat.elevationDeg.coerceIn(0, 90) / 90f)
                    val azRad = Math.toRadians(sat.azimuthDeg.toDouble())
                    val x = c.x + (dist * sin(azRad)).toFloat()
                    val y = c.y - (dist * cos(azRad)).toFloat()
                    val color = when (sat.constellation) {
                        "GPS" -> TerraFixColors.FixGreen
                        "BDS" -> TerraFixColors.AccentAmber
                        "GLO" -> TerraFixColors.DgpsBlue
                        else -> TerraFixColors.PrimaryTeal
                    }
                    drawCircle(color, radius = 7f, center = Offset(x, y))
                }
            }
        }

        Text("SNR Satelit (dB-Hz)", fontWeight = FontWeight.SemiBold)
        fix.satellites.take(12).forEach { sat ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("${sat.constellation} ${sat.prn}", modifier = Modifier.width(72.dp), fontSize = 12.sp)
                LinearProgressIndicator(
                    progress = { (sat.snrDb / 55f).coerceIn(0f, 1f) },
                    modifier = Modifier.weight(1f).height(8.dp)
                )
                Text(" ${sat.snrDb}", fontSize = 12.sp, modifier = Modifier.width(34.dp))
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DriversCatalogWebUiScreen(container: AppContainer, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var webUrl by remember { mutableStateOf("http://192.168.1.1") }
    var activeUrl by remember { mutableStateOf<String?>(null) }
    var lastLoadedUrl by remember { mutableStateOf<String?>(null) }
    val antennas by container.projectRepo.observeAntennaCatalog().collectAsState(emptyList())

    SubScreenScaffold("Driver, Katalog Antena & WebUI", onBack) {
        Text("Jembatan WebUI Receiver (CHCNAV i50+ / SOUTH / Hotspot HP)", fontWeight = FontWeight.Bold)
        Text("Hubungkan Wi-Fi HP ke receiver, lalu buka WebUI di sini (atau buka di Chrome jika form butuh popup). Untuk mode CORS HP lewat Bluetooth, pastikan di CHCNAV WebUI Data link bukan UHF/SIM yang mengunci port.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { webUrl = "http://192.168.1.1"; activeUrl = webUrl }) { Text("CHCNAV 192.168.1.1") }
            OutlinedButton(onClick = { webUrl = "http://192.168.10.1"; activeUrl = webUrl }) { Text("SOUTH 192.168.10.1") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(webUrl, { webUrl = it }, label = { Text("URL / IP WebUI") }, modifier = Modifier.weight(1f))
            Button(onClick = { activeUrl = webUrl; lastLoadedUrl = null }) { Text("Buka") }
        }
        OutlinedButton(
            onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(webUrl))) } },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Buka WebUI di Browser Chrome HP") }
        activeUrl?.let { target ->
            AndroidView(
                factory = { c ->
                    WebView(c).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        settings.allowContentAccess = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        CookieManager.getInstance().setAcceptCookie(true)
                        webChromeClient = WebChromeClient()
                        webViewClient = WebViewClient()
                        loadUrl(target)
                        lastLoadedUrl = target
                    }
                },
                update = { wv ->
                    if (lastLoadedUrl != target) {
                        wv.loadUrl(target)
                        lastLoadedUrl = target
                    }
                },
                modifier = Modifier.fillMaxWidth().height(500.dp)
            )
        }
        HorizontalDivider()
        Text("Katalog Antena Bawaan (${antennas.size} model)", fontWeight = FontWeight.Bold)
        antennas.forEach { a ->
            Text("• ${a.model}: APC = ${a.apcOffsetMeters} m, Slant R = ${a.slantRadiusMeters} m", fontSize = 12.sp)
        }
    }
}

@Composable
fun RawTerminalScreen(container: AppContainer, onBack: () -> Unit) {
    val lines = remember { mutableStateListOf<TerminalEvent>() }
    var cmdInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        container.gnss.terminal.collect { ev ->
            lines.add(ev)
            if (lines.size > 200) lines.removeAt(0)
        }
    }

    SubScreenScaffold("Terminal Raw NMEA / RTCM", onBack) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { container.gnss.sendCommands(container.gnss.getDriver().buildWakeNmeaCommands()) }) {
                Text("Bangunkan NMEA")
            }
            OutlinedButton(onClick = { lines.clear() }) { Text("Bersihkan") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(cmdInput, { cmdInput = it }, label = { Text("Kirim perintah ASCII (#SIC / LOG)") }, modifier = Modifier.weight(1f))
            Button(onClick = {
                if (cmdInput.isNotBlank()) {
                    container.gnss.sendCommands(listOf(cmdInput))
                    cmdInput = ""
                }
            }) { Text("Kirim") }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
                .background(Color(0xFF0F172A))
                .padding(8.dp)
        ) {
            LazyColumn {
                items(lines) { ev ->
                    Text(
                        text = "${if (ev.isTx) "TX> " else "RX< "}${ev.text}",
                        color = if (ev.isTx) Color(0xFFFBBF24) else Color(0xFF4ADE80),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
fun AdvancedConfigScreen(container: AppContainer, onBack: () -> Unit) {
    val s by container.activeSettings.collectAsState()
    val scope = rememberCoroutineScope()
    var mockStatus by remember { mutableStateOf("") }

    SubScreenScaffold("Pengaturan Lanjutan GNSS", onBack) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Mock Location Bridge (Kirim RTK ke Aplikasi Lain)", fontWeight = FontWeight.SemiBold)
                Text("Aktifkan TerraFix RTK sebagai Mock Location App di Developer Options HP agar Google Maps / QField / Geotaggingku memakai koordinat RTK Fixed.", style = MaterialTheme.typography.bodySmall)
            }
            Switch(s.mockLocationEnabled, { v ->
                val ok = container.gnss.setMockLocationEnabled(v)
                scope.launch { container.settingsRepo.update { it.copy(mockLocationEnabled = v && ok) } }
                mockStatus = if (ok) (if (v) "Mock Location aktif." else "Mock Location dimatikan.") else "Gagal: Pilih TerraFix RTK di Developer Options -> Mock Location App."
            })
        }
        if (mockStatus.isNotEmpty()) Text(mockStatus, color = MaterialTheme.colorScheme.primary)
        HorizontalDivider()
        Text("Reset / Perintah Cepat Receiver", fontWeight = FontWeight.SemiBold)
        OutlinedButton(onClick = { container.gnss.sendCommands(listOf("#SIC,,SET,DEVICE.RESET")) }) {
            Text("Restart Receiver (SOUTH #SIC)")
        }
    }
}
