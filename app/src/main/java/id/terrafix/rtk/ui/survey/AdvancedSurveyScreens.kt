package id.terrafix.rtk.ui.survey

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.terrafix.rtk.AppContainer
import id.terrafix.rtk.core.cogo.*
import id.terrafix.rtk.core.geodesy.GridCoord
import id.terrafix.rtk.core.gnss.FixQuality
import id.terrafix.rtk.core.gnss.VoiceEvent
import id.terrafix.rtk.data.local.SurveyPointEntity
import id.terrafix.rtk.ui.shell.SubScreenScaffold
import id.terrafix.rtk.ui.theme.CoordMonoStyle
import id.terrafix.rtk.ui.theme.TerraFixColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun CadViewScreen(container: AppContainer, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val points by remember(proj?.id) { container.projectRepo.observePoints(proj?.id ?: 1L) }.collectAsState(emptyList())
    val lines by remember(proj?.id) { container.projectRepo.observeLines(proj?.id ?: 1L) }.collectAsState(emptyList())
    val dxf by container.activeDxfOverlay.collectAsState()
    val fix by container.gnss.fixState.collectAsState()
    val crs by container.activeCrs.collectAsState()
    var basemap by remember { mutableStateOf(BasemapLayer.OFFLINE_GRID) }

    SubScreenScaffold("Tampilan CAD (DXF Viewer)", onBack) {
        Text("DXF Aktif: ${if (dxf == null) "Belum dimuat (Impor DXF di Proyek -> Impor)" else "${dxf!!.points.size} titik, ${dxf!!.lines.size} garis, ${dxf!!.polylines.size} polyline, ${dxf!!.layers.size} layer"}")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(basemap == BasemapLayer.OFFLINE_GRID, { basemap = BasemapLayer.OFFLINE_GRID }, label = { Text("CAD Grid") })
            FilterChip(basemap == BasemapLayer.ESRI_SATELLITE, { basemap = BasemapLayer.ESRI_SATELLITE }, label = { Text("Satelit") })
            FilterChip(basemap == BasemapLayer.GOOGLE_HYBRID, { basemap = BasemapLayer.GOOGLE_HYBRID }, label = { Text("Google Hybrid") })
        }
        SurveyCanvas(
            points = points, lines = lines, dxfOverlay = dxf,
            liveGrid = if (fix.connected) container.computeLiveGrid(fix) else null,
            crs = crs, basemap = basemap,
            modifier = Modifier.fillMaxWidth().height(440.dp)
        )
    }
}

@Composable
fun ControlAndVerifiedSurveyScreen(container: AppContainer, isVerified: Boolean, onBack: () -> Unit) {
    val fix by container.gnss.fixState.collectAsState()
    val proj by container.activeProject.collectAsState()
    val points by remember(proj?.id) { container.projectRepo.observePoints(proj?.id ?: 1L) }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var epochs by remember { mutableStateOf("10") }
    var ptName by remember { mutableStateOf(if (isVerified) "VER_1" else "CTRL_1") }
    var running by remember { mutableStateOf(false) }
    var collected by remember { mutableStateOf(0) }
    var summary by remember { mutableStateOf("") }
    var checkTargetId by remember { mutableStateOf<Long?>(null) }

    SubScreenScaffold(if (isVerified) "Survei Verifikasi (Cek BM)" else "Survei Kontrol (Multi-Epoch)", onBack) {
        if (isVerified && points.isNotEmpty()) {
            Text("Pilih Titik BM / Referensi untuk Diverifikasi:")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                points.take(5).forEach { p -> FilterChip(checkTargetId == p.id, { checkTargetId = p.id }, label = { Text(p.name) }) }
            }
        }
        OutlinedTextField(ptName, { ptName = it }, label = { Text("Nama Titik") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(epochs, { epochs = it }, label = { Text("Jumlah Epoch Rata-rata (detik)") }, modifier = Modifier.fillMaxWidth())
        if (running) LinearProgressIndicator(progress = { (collected / (epochs.toFloatOrNull() ?: 10f)).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        Button(
            enabled = !running,
            onClick = {
                val p = proj ?: return@Button
                val targetEpochs = (epochs.toIntOrNull() ?: 10).coerceIn(2, 120)
                scope.launch {
                    running = true; collected = 0
                    val samples = mutableListOf<GridCoord>()
                    repeat(targetEpochs) {
                        val curFix = container.gnss.fixState.value
                        if (curFix.connected) samples += container.computeLiveGrid(curFix)
                        collected = it + 1
                        delay(1000L)
                    }
                    running = false
                    if (samples.isEmpty()) {
                        summary = "Gagal: alat belum terhubung."
                    } else {
                        val avg = AdvancedCogo.pointAverage(samples)
                        val ref = points.firstOrNull { it.id == checkTargetId }
                        summary = if (isVerified && ref != null) {
                            val dN = avg.mean.north - ref.north; val dE = avg.mean.east - ref.east; val dZ = avg.mean.elev - ref.elev
                            val dHz = hypot(dN, dE)
                            String.format(Locale.US, "Cek vs %s: dHz=%.4fm dZ=%+.4fm (%s)", ref.name, dHz, dZ, if (dHz <= 0.03) "LOLOS" else "PERLU CEK")
                        } else {
                            container.projectRepo.savePoint(
                                SurveyPointEntity(projectId = p.id, name = ptName, pointType = "CONTROL", isMeasuredGnss = true, rawLat = fix.latDeg, rawLon = fix.lonDeg, rawEllipH = fix.ellipHeight, north = avg.mean.north, east = avg.mean.east, elev = avg.mean.elev, fixQuality = fix.fixQuality.name, code = "CTRL")
                            )
                            container.voiceEngine.announce(VoiceEvent.POINT_STORED)
                            String.format(Locale.US, "Tersimpan %s (%d epoch) | RMS H=%.4fm V=%.4fm", ptName, samples.size, avg.rmsH, avg.rmsV)
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (running) "Mengukur $collected / $epochs..." else "Mulai Observasi") }
        if (summary.isNotEmpty()) Text(summary, color = TerraFixColors.PrimaryTeal, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun VisualSurveyScreen(container: AppContainer, onBack: () -> Unit) {
    val fix by container.gnss.fixState.collectAsState()
    val proj by container.activeProject.collectAsState()
    val scope = rememberCoroutineScope()
    var azDeg by remember { mutableStateOf("0.0") }
    var distM by remember { mutableStateOf("5.0") }
    var dZ by remember { mutableStateOf("0.0") }
    var ptName by remember { mutableStateOf("VIS_1") }
    var msg by remember { mutableStateOf("") }

    SubScreenScaffold("Survei Visual / Offset Azimuth-Jarak", onBack) {
        Text("Ukur titik sulit dijangkau (sudut bangunan/tiang) dari posisi RTK saat ini memakai Azimuth kompas + jarak meteran/laser (tanpa butuh ARCore).")
        val base = if (fix.connected) container.computeLiveGrid(fix) else GridCoord(0.0, 0.0, 0.0)
        Text(String.format(Locale.US, "Posisi Stasiun: N=%.3f E=%.3f Z=%.3f (%s)", base.north, base.east, base.elev, fix.fixQuality), fontSize = 12.sp)
        OutlinedTextField(ptName, { ptName = it }, label = { Text("Nama Titik Target") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(azDeg, { azDeg = it }, label = { Text("Azimuth (°)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(distM, { distM = it }, label = { Text("Jarak (m)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(dZ, { dZ = it }, label = { Text("ΔZ (m)") }, modifier = Modifier.weight(1f))
        }
        val r = Math.toRadians(azDeg.toDoubleOrNull() ?: 0.0)
        val d = distM.toDoubleOrNull() ?: 0.0
        val out = GridCoord(base.north + d * cos(r), base.east + d * sin(r), base.elev + (dZ.toDoubleOrNull() ?: 0.0))
        Text(String.format(Locale.US, "Target: N=%.4f E=%.4f Z=%.4f", out.north, out.east, out.elev), style = CoordMonoStyle)
        Button(onClick = {
            val p = proj ?: return@Button
            scope.launch {
                container.projectRepo.savePoint(SurveyPointEntity(projectId = p.id, name = ptName, pointType = "SURVEY", isMeasuredGnss = false, north = out.north, east = out.east, elev = out.elev, code = "VIS", fixQuality = "OFFSET"))
                container.voiceEngine.announce(VoiceEvent.POINT_STORED)
                msg = "Titik offset $ptName disimpan!"
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Simpan Titik Offset") }
        if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun SurfacesAndStakeoutScreen(container: AppContainer, isStakeout: Boolean, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val points by remember(proj?.id) { container.projectRepo.observePoints(proj?.id ?: 1L) }.collectAsState(emptyList())
    val fix by container.gnss.fixState.collectAsState()
    val tin = remember(points) { TinAndRoadEngine.buildDelaunayTin(points.map { GridCoord(it.north, it.east, it.elev) }) }
    val live = if (fix.connected) container.computeLiveGrid(fix) else null
    val designZ = live?.let { TinAndRoadEngine.queryTinElevation(tin, it.north, it.east) }

    SubScreenScaffold(if (isStakeout) "Stakeout Permukaan (TIN)" else "Permukaan (TIN / DTM)", onBack) {
        Text("Model TIN dari ${points.size} titik proyek → ${tin.size} segitiga Delaunay.", fontWeight = FontWeight.Bold)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (live != null && designZ != null) {
                    val cf = designZ - live.elev
                    Text(String.format(Locale.US, "Elevasi Desain TIN: %.3f m", designZ), style = CoordMonoStyle)
                    Text(String.format(Locale.US, "Elevasi Saat Ini: %.3f m", live.elev))
                    Text(String.format(Locale.US, "Cut/Fill: %+.3f m (%s)", cf, if (cf >= 0) "Timbun/Fill" else "Gali/Cut"), fontWeight = FontWeight.Bold, color = TerraFixColors.AccentAmber)
                } else {
                    Text("Hubungkan alat & berdiri di dalam cakupan titik proyek (≥3 titik) untuk melihat Cut/Fill elevasi TIN.")
                }
            }
        }
    }
}

@Composable
fun RoadsAndSideslopeScreen(container: AppContainer, mode: String, onBack: () -> Unit) {
    val fix by container.gnss.fixState.collectAsState()
    var sN by remember { mutableStateOf("0.0") }; var sE by remember { mutableStateOf("0.0") }; var sZ by remember { mutableStateOf("10.0") }
    var eN by remember { mutableStateOf("200.0") }; var eE by remember { mutableStateOf("0.0") }; var eZ by remember { mutableStateOf("12.0") }
    var halfW by remember { mutableStateOf("3.5") }; var cutS by remember { mutableStateOf("1.0") }; var fillS by remember { mutableStateOf("1.5") }

    val road = RoadDesign(
        name = "Jalan_1",
        start = GridCoord(sN.toDoubleOrNull() ?: 0.0, sE.toDoubleOrNull() ?: 0.0, sZ.toDoubleOrNull() ?: 0.0),
        end = GridCoord(eN.toDoubleOrNull() ?: 0.0, eE.toDoubleOrNull() ?: 0.0, eZ.toDoubleOrNull() ?: 0.0),
        halfWidthMeters = halfW.toDoubleOrNull() ?: 3.5,
        cutSlopeRatio = cutS.toDoubleOrNull() ?: 1.0,
        fillSlopeRatio = fillS.toDoubleOrNull() ?: 1.5
    )
    val live = if (fix.connected) container.computeLiveGrid(fix) else null

    val title = when (mode) { "SIDE" -> "Stakeout Lereng (Sideslope)"; "STAKE" -> "Stakeout Jalan"; else -> "Desain Alignment Jalan" }
    SubScreenScaffold(title, onBack) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(sN, { sN = it }, label = { Text("Start N") }, modifier = Modifier.weight(1f))
            OutlinedTextField(sE, { sE = it }, label = { Text("Start E") }, modifier = Modifier.weight(1f))
            OutlinedTextField(sZ, { sZ = it }, label = { Text("Z1") }, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(eN, { eN = it }, label = { Text("End N") }, modifier = Modifier.weight(1f))
            OutlinedTextField(eE, { eE = it }, label = { Text("End E") }, modifier = Modifier.weight(1f))
            OutlinedTextField(eZ, { eZ = it }, label = { Text("Z2") }, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(halfW, { halfW = it }, label = { Text("1/2 Lebar (m)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(cutS, { cutS = it }, label = { Text("Cut 1:x") }, modifier = Modifier.weight(1f))
            OutlinedTextField(fillS, { fillS = it }, label = { Text("Fill 1:x") }, modifier = Modifier.weight(1f))
        }
        if (live != null) {
            val ss = TinAndRoadEngine.computeSideslope(live, road)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(String.format(Locale.US, "STA: %.3f m | Offset: %+.3f m", ss.station, ss.offsetFromCenter), style = CoordMonoStyle)
                    Text(String.format(Locale.US, "Mode: %s | Cut/Fill: %+.3f m", if (ss.isCut) "GALIAN (CUT)" else "TIMBUNAN (FILL)", ss.cutFillAtCurrent))
                    Text(String.format(Locale.US, "Jarak ke Catch Point (Toe/Top): %+.3f m", ss.distToCatchPoint), fontWeight = FontWeight.Bold)
                }
            }
        } else {
            Text("Hubungkan alat / Simulator untuk panduan Stakeout Jalan & Lereng real-time.")
        }
    }
}

@Composable
fun FoundationStakeoutScreen(container: AppContainer, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val scope = rememberCoroutineScope()
    var oN by remember { mutableStateOf("1000.0") }; var oE by remember { mutableStateOf("2000.0") }; var oZ by remember { mutableStateOf("10.0") }
    var az by remember { mutableStateOf("0.0") }
    var xSp by remember { mutableStateOf("4.0,4.0") }; var ySp by remember { mutableStateOf("5.0,5.0") }
    var msg by remember { mutableStateOf("") }

    val gridPts = TinAndRoadEngine.generateFoundationGrid(
        origin = GridCoord(oN.toDoubleOrNull() ?: 0.0, oE.toDoubleOrNull() ?: 0.0, oZ.toDoubleOrNull() ?: 0.0),
        baselineAzimuthDeg = az.toDoubleOrNull() ?: 0.0,
        xSpacings = xSp.split(',').mapNotNull { it.trim().toDoubleOrNull() },
        ySpacings = ySp.split(',').mapNotNull { it.trim().toDoubleOrNull() }
    )

    SubScreenScaffold("Stakeout Pondasi (Grid As Bangunan)", onBack) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(oN, { oN = it }, label = { Text("Origin N") }, modifier = Modifier.weight(1f))
            OutlinedTextField(oE, { oE = it }, label = { Text("Origin E") }, modifier = Modifier.weight(1f))
            OutlinedTextField(az, { az = it }, label = { Text("Azimuth °") }, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(xSp, { xSp = it }, label = { Text("Jarak Kolom X (m, koma)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(ySp, { ySp = it }, label = { Text("Jarak Baris Y (m, koma)") }, modifier = Modifier.weight(1f))
        }
        Text("Dihasilkan ${gridPts.size} titik as pondasi:", fontWeight = FontWeight.SemiBold)
        gridPts.take(12).forEach { (lbl, g) ->
            Text("• $lbl: N=${String.format(Locale.US, "%.3f", g.north)} E=${String.format(Locale.US, "%.3f", g.east)}", fontSize = 12.sp)
        }
        Button(onClick = {
            val p = proj ?: return@Button
            scope.launch {
                container.projectRepo.savePoints(gridPts.map { (lbl, g) ->
                    SurveyPointEntity(projectId = p.id, name = lbl, pointType = "STAKE", isMeasuredGnss = false, north = g.north, east = g.east, elev = g.elev, code = "FND", fixQuality = "COGO")
                })
                msg = "${gridPts.size} titik pondasi disimpan — langsung siap di Stakeout Titik!"
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Simpan Semua Titik Pondasi ke Proyek") }
        if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary)
    }
}
