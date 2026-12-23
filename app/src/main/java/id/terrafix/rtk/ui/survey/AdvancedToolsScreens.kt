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
import id.terrafix.rtk.core.geodesy.*
import id.terrafix.rtk.data.local.SurveyPointEntity
import id.terrafix.rtk.ui.shell.SubScreenScaffold
import id.terrafix.rtk.ui.theme.CoordMonoStyle
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun AreaSubdivisionScreen(container: AppContainer, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val points by remember(proj?.id) { container.projectRepo.observePoints(proj?.id ?: 1L) }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var targetArea by remember { mutableStateOf("500") }
    var cutAz by remember { mutableStateOf("90.0") }
    var result by remember { mutableStateOf<SubdivisionResult?>(null) }
    var msg by remember { mutableStateOf("") }

    SubScreenScaffold("Pecah Bidang (Area Subdivision)", onBack) {
        val poly = points.map { GridCoord(it.north, it.east, it.elev) }
        val total = remember(poly) { AreaCalculator.computePolygon(poly).areaSqMeters }
        Text(String.format(Locale.US, "Poligon dari %d titik proyek aktif | Total Luas: %.2f m²", poly.size, total), fontWeight = FontWeight.SemiBold)
        OutlinedTextField(targetArea, { targetArea = it }, label = { Text("Target Luas Pecahan (m²)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(cutAz, { cutAz = it }, label = { Text("Azimuth Garis Potong (°)") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            result = AdvancedCogo.subdividePolygonParallel(poly, targetArea.toDoubleOrNull() ?: 0.0, cutAz.toDoubleOrNull() ?: 90.0)
            msg = if (result == null) "Gagal: butuh ≥3 titik & target luas di antara 0..luas total." else "Berhasil hitung garis potong!"
        }, modifier = Modifier.fillMaxWidth()) { Text("Hitung Garis Pecah Bidang") }
        result?.let { r ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(String.format(Locale.US, "Luas Tercapai: %.2f m²", r.achievedAreaSqM), style = CoordMonoStyle)
                    Text(String.format(Locale.US, "Titik Potong 1: N=%.3f E=%.3f", r.cutStart.north, r.cutStart.east))
                    Text(String.format(Locale.US, "Titik Potong 2: N=%.3f E=%.3f", r.cutEnd.north, r.cutEnd.east))
                    Button(onClick = {
                        val p = proj ?: return@Button
                        scope.launch {
                            container.projectRepo.savePoints(listOf(
                                SurveyPointEntity(projectId = p.id, name = "SUB_1", pointType = "STAKE", isMeasuredGnss = false, north = r.cutStart.north, east = r.cutStart.east, elev = r.cutStart.elev, code = "SUB", fixQuality = "COGO"),
                                SurveyPointEntity(projectId = p.id, name = "SUB_2", pointType = "STAKE", isMeasuredGnss = false, north = r.cutEnd.north, east = r.cutEnd.east, elev = r.cutEnd.elev, code = "SUB", fixQuality = "COGO")
                            ))
                            msg = "Titik SUB_1 & SUB_2 disimpan ke Daftar Titik!"
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Simpan Titik Potong ke Proyek") }
                }
            }
        }
        if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun PlotDeedScreen(container: AppContainer, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val scope = rememberCoroutineScope()
    var startN by remember { mutableStateOf("1000.0") }; var startE by remember { mutableStateOf("2000.0") }
    var azStr by remember { mutableStateOf("0.0") }; var distStr by remember { mutableStateOf("20.0") }
    val legs = remember { mutableStateListOf<TraverseLeg>() }
    var res by remember { mutableStateOf<TraverseResult?>(null) }
    var msg by remember { mutableStateOf("") }

    SubScreenScaffold("Plot Bidang & Koreksi Bowditch", onBack) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(startN, { startN = it }, label = { Text("Start N") }, modifier = Modifier.weight(1f))
            OutlinedTextField(startE, { startE = it }, label = { Text("Start E") }, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(azStr, { azStr = it }, label = { Text("Azimuth (°)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(distStr, { distStr = it }, label = { Text("Jarak (m)") }, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                legs += TraverseLeg(azStr.toDoubleOrNull() ?: 0.0, distStr.toDoubleOrNull() ?: 0.0)
            }, modifier = Modifier.weight(1f)) { Text("+ Tambah Sisi (${legs.size})") }
            OutlinedButton(onClick = { legs.clear(); res = null }) { Text("Reset") }
        }
        legs.forEachIndexed { i, l -> Text("${i + 1}. Az ${l.azimuthDeg}° | Dist ${l.distance} m", fontSize = 12.sp) }
        if (legs.isNotEmpty()) {
            Button(onClick = {
                res = AdvancedCogo.solvePlotDeedTraverse(GridCoord(startN.toDoubleOrNull() ?: 0.0, startE.toDoubleOrNull() ?: 0.0, 0.0), legs)
            }, modifier = Modifier.fillMaxWidth()) { Text("Hitung Penutupan & Koreksi Bowditch") }
        }
        res?.let { r ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(String.format(Locale.US, "Salah Penutup: %.4f m (1 : %.0f)", r.linearMisclosure, r.relativePrecisionDenominator), fontWeight = FontWeight.Bold)
                    Text(String.format(Locale.US, "ΔN: %+.4f m | ΔE: %+.4f m | Keliling: %.2f m", r.closureDeltaN, r.closureDeltaE, r.totalLength))
                    Button(onClick = {
                        val p = proj ?: return@Button
                        scope.launch {
                            container.projectRepo.savePoints(r.adjustedPoints.mapIndexed { idx, g ->
                                SurveyPointEntity(projectId = p.id, name = "DEED_${idx + 1}", pointType = "INPUT", isMeasuredGnss = false, north = g.north, east = g.east, elev = g.elev, code = "DEED", fixQuality = "COGO")
                            })
                            msg = "${r.adjustedPoints.size} titik Bowditch disimpan!"
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Simpan Titik Terkoreksi ke Proyek") }
                }
            }
        }
        if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun IntersectionScreen(container: AppContainer, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("BB") } // BB, BD, DD, LL
    var n1 by remember { mutableStateOf("0.0") }; var e1 by remember { mutableStateOf("0.0") }; var v1 by remember { mutableStateOf("45.0") }
    var n2 by remember { mutableStateOf("0.0") }; var e2 by remember { mutableStateOf("10.0") }; var v2 by remember { mutableStateOf("315.0") }
    var solutions by remember { mutableStateOf<List<GridCoord>>(emptyList()) }
    var msg by remember { mutableStateOf("") }

    SubScreenScaffold("Perpotongan (Intersection)", onBack) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("BB" to "Az-Az", "BD" to "Az-Jarak", "DD" to "Jarak-Jarak").forEach { (id, lbl) ->
                FilterChip(mode == id, { mode = id; solutions = emptyList() }, label = { Text(lbl) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(n1, { n1 = it }, label = { Text("N1") }, modifier = Modifier.weight(1f))
            OutlinedTextField(e1, { e1 = it }, label = { Text("E1") }, modifier = Modifier.weight(1f))
            OutlinedTextField(v1, { v1 = it }, label = { Text(if (mode == "DD") "R1 (m)" else "Az1 (°)") }, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(n2, { n2 = it }, label = { Text("N2") }, modifier = Modifier.weight(1f))
            OutlinedTextField(e2, { e2 = it }, label = { Text("E2") }, modifier = Modifier.weight(1f))
            OutlinedTextField(v2, { v2 = it }, label = { Text(if (mode == "BB") "Az2 (°)" else "R2 (m)") }, modifier = Modifier.weight(1f))
        }
        Button(onClick = {
            val p1 = GridCoord(n1.toDoubleOrNull() ?: 0.0, e1.toDoubleOrNull() ?: 0.0, 0.0)
            val p2 = GridCoord(n2.toDoubleOrNull() ?: 0.0, e2.toDoubleOrNull() ?: 0.0, 0.0)
            val a = v1.toDoubleOrNull() ?: 0.0; val b = v2.toDoubleOrNull() ?: 0.0
            solutions = when (mode) {
                "BB" -> listOfNotNull(AdvancedCogo.intersectBearingBearing(p1, a, p2, b))
                "BD" -> AdvancedCogo.intersectBearingDistance(p1, a, p2, b)
                else -> AdvancedCogo.intersectDistanceDistance(p1, a, p2, b)
            }
            if (solutions.isEmpty()) msg = "Tidak ada titik potong." else msg = ""
        }, modifier = Modifier.fillMaxWidth()) { Text("Hitung Perpotongan") }
        solutions.forEachIndexed { idx, sol ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(String.format(Locale.US, "Solusi %d: N=%.4f  E=%.4f", idx + 1, sol.north, sol.east), style = CoordMonoStyle)
                    OutlinedButton(onClick = {
                        val p = proj ?: return@OutlinedButton
                        scope.launch {
                            container.projectRepo.savePoint(SurveyPointEntity(projectId = p.id, name = "INT_${idx + 1}", pointType = "STAKE", isMeasuredGnss = false, north = sol.north, east = sol.east, elev = sol.elev, code = "INT", fixQuality = "COGO"))
                            msg = "INT_${idx + 1} disimpan!"
                        }
                    }) { Text("Simpan Solusi ${idx + 1}") }
                }
            }
        }
        if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun PointToLineAndOffsetScreen(container: AppContainer, isOffsetMode: Boolean, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val scope = rememberCoroutineScope()
    var n1 by remember { mutableStateOf("0.0") }; var e1 by remember { mutableStateOf("0.0") }
    var n2 by remember { mutableStateOf("100.0") }; var e2 by remember { mutableStateOf("0.0") }
    var pN by remember { mutableStateOf("50.0") }; var pE by remember { mutableStateOf("10.0") }
    var msg by remember { mutableStateOf("") }

    val start = GridCoord(n1.toDoubleOrNull() ?: 0.0, e1.toDoubleOrNull() ?: 0.0, 0.0)
    val end = GridCoord(n2.toDoubleOrNull() ?: 0.0, e2.toDoubleOrNull() ?: 0.0, 0.0)

    SubScreenScaffold(if (isOffsetMode) "Jarak Offset (STA & Offset)" else "Jarak Titik ke Garis", onBack) {
        Text("Garis Acuan (Start → End)", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(n1, { n1 = it }, label = { Text("N1") }, modifier = Modifier.weight(1f))
            OutlinedTextField(e1, { e1 = it }, label = { Text("E1") }, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(n2, { n2 = it }, label = { Text("N2") }, modifier = Modifier.weight(1f))
            OutlinedTextField(e2, { e2 = it }, label = { Text("E2") }, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(pN, { pN = it }, label = { Text(if (isOffsetMode) "Station (m)" else "Titik N") }, modifier = Modifier.weight(1f))
            OutlinedTextField(pE, { pE = it }, label = { Text(if (isOffsetMode) "Offset (+Kanan/-Kiri)" else "Titik E") }, modifier = Modifier.weight(1f))
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isOffsetMode) {
                    val out = AdvancedCogo.offsetPoint(start, end, pN.toDoubleOrNull() ?: 0.0, pE.toDoubleOrNull() ?: 0.0)
                    Text(String.format(Locale.US, "N: %.4f  E: %.4f", out.north, out.east), style = CoordMonoStyle)
                    Button(onClick = {
                        val p = proj ?: return@Button
                        scope.launch {
                            container.projectRepo.savePoint(SurveyPointEntity(projectId = p.id, name = "OFF_1", pointType = "STAKE", isMeasuredGnss = false, north = out.north, east = out.east, elev = out.elev, code = "OFF", fixQuality = "COGO"))
                            msg = "Titik OFF_1 disimpan!"
                        }
                    }) { Text("Simpan Titik Offset") }
                } else {
                    val d = StakeoutGeometry.lineStakeout(GridCoord(pN.toDoubleOrNull() ?: 0.0, pE.toDoubleOrNull() ?: 0.0, 0.0), start, end)
                    Text(String.format(Locale.US, "Jarak Tegak Lurus: %.4f m (%s)", kotlin.math.abs(d.offsetRight), if (d.offsetRight >= 0) "Kanan" else "Kiri"), style = CoordMonoStyle)
                    Text(String.format(Locale.US, "Station: %.4f m | Kaki: N=%.3f E=%.3f", d.station, d.footPoint.north, d.footPoint.east))
                }
            }
        }
        if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun DeflectionRotationBisectScreen(mode: String, onBack: () -> Unit) {
    var aN by remember { mutableStateOf("0.0") }; var aE by remember { mutableStateOf("0.0") }
    var bN by remember { mutableStateOf("10.0") }; var bE by remember { mutableStateOf("0.0") }
    var cN by remember { mutableStateOf("10.0") }; var cE by remember { mutableStateOf("10.0") }
    var extra by remember { mutableStateOf("90.0") }

    val a = GridCoord(aN.toDoubleOrNull() ?: 0.0, aE.toDoubleOrNull() ?: 0.0, 0.0)
    val b = GridCoord(bN.toDoubleOrNull() ?: 0.0, bE.toDoubleOrNull() ?: 0.0, 0.0)
    val c = GridCoord(cN.toDoubleOrNull() ?: 0.0, cE.toDoubleOrNull() ?: 0.0, 0.0)

    val title = when (mode) { "ROT" -> "Rotasi Titik"; "BISECT" -> "Bagi Sudut (Bisect)"; else -> "Defleksi Sudut (A-B-C)" }
    SubScreenScaffold(title, onBack) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(aN, { aN = it }, label = { Text(if (mode == "ROT") "Titik N" else "A N") }, modifier = Modifier.weight(1f))
            OutlinedTextField(aE, { aE = it }, label = { Text(if (mode == "ROT") "Titik E" else "A E") }, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(bN, { bN = it }, label = { Text(if (mode == "ROT") "Pivot N" else "B (Sudut) N") }, modifier = Modifier.weight(1f))
            OutlinedTextField(bE, { bE = it }, label = { Text(if (mode == "ROT") "Pivot E" else "B (Sudut) E") }, modifier = Modifier.weight(1f))
        }
        if (mode != "ROT") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(cN, { cN = it }, label = { Text("C N") }, modifier = Modifier.weight(1f))
                OutlinedTextField(cE, { cE = it }, label = { Text("C E") }, modifier = Modifier.weight(1f))
            }
        }
        if (mode != "DEFL") {
            OutlinedTextField(extra, { extra = it }, label = { Text(if (mode == "ROT") "Sudut Rotasi Searah Jarum Jam (°)" else "Jarak Proyeksi Garis Bagi (m)") }, modifier = Modifier.fillMaxWidth())
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when (mode) {
                    "DEFL" -> {
                        val r = AdvancedCogo.deflection(a, b, c)
                        Text("Defleksi: ${AngleUtils.formatDms(r.deflectionDeg)} (${r.turnDirection})", style = CoordMonoStyle)
                        Text("Sudut Dalam: ${AngleUtils.formatDms(r.interiorAngleDeg)}")
                    }
                    "ROT" -> {
                        val r = AdvancedCogo.rotatePoint(a, b, extra.toDoubleOrNull() ?: 0.0)
                        Text(String.format(Locale.US, "Hasil: N=%.4f  E=%.4f", r.north, r.east), style = CoordMonoStyle)
                    }
                    "BISECT" -> {
                        val r = AdvancedCogo.bisectAngle(a, b, c, extra.toDoubleOrNull() ?: 10.0)
                        Text("Azimuth Garis Bagi: ${AngleUtils.formatDms(r.bisectorAzimuthDeg)}", style = CoordMonoStyle)
                        Text(String.format(Locale.US, "Titik: N=%.4f  E=%.4f", r.projectedPoint.north, r.projectedPoint.east))
                    }
                }
            }
        }
    }
}

@Composable
fun DivideLineAndAverageScreen(container: AppContainer, isAverage: Boolean, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val points by remember(proj?.id) { container.projectRepo.observePoints(proj?.id ?: 1L) }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf("") }

    if (isAverage) {
        val picked = remember { mutableStateListOf<Long>() }
        val verts = picked.mapNotNull { id -> points.firstOrNull { it.id == id }?.let { GridCoord(it.north, it.east, it.elev) } }
        SubScreenScaffold("Rata-rata Titik (Point Average)", onBack) {
            Text("Pilih titik observasi berulang (${picked.size} dipilih):")
            points.take(12).forEach { p ->
                FilterChip(p.id in picked, { if (p.id in picked) picked.remove(p.id) else picked.add(p.id) }, label = { Text("${p.name} (${String.format(Locale.US, "%.3f, %.3f, %.3f", p.north, p.east, p.elev)})") })
            }
            if (verts.isNotEmpty()) {
                val avg = AdvancedCogo.pointAverage(verts)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(String.format(Locale.US, "Rata-rata: N=%.4f E=%.4f Z=%.4f", avg.mean.north, avg.mean.east, avg.mean.elev), style = CoordMonoStyle)
                        Text(String.format(Locale.US, "RMS H: %.4f m | RMS V: %.4f m", avg.rmsH, avg.rmsV))
                        Button(onClick = {
                            val p = proj ?: return@Button
                            scope.launch {
                                container.projectRepo.savePoint(SurveyPointEntity(projectId = p.id, name = "AVG_1", pointType = "CONTROL", isMeasuredGnss = false, north = avg.mean.north, east = avg.mean.east, elev = avg.mean.elev, code = "AVG", fixQuality = "AVG"))
                                msg = "Titik AVG_1 disimpan!"
                            }
                        }) { Text("Simpan Titik Rata-rata") }
                    }
                }
            }
            if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary)
        }
    } else {
        var n1 by remember { mutableStateOf("0.0") }; var e1 by remember { mutableStateOf("0.0") }
        var n2 by remember { mutableStateOf("100.0") }; var e2 by remember { mutableStateOf("0.0") }
        var segs by remember { mutableStateOf("4") }
        val pts = AdvancedCogo.divideLineByCount(GridCoord(n1.toDoubleOrNull() ?: 0.0, e1.toDoubleOrNull() ?: 0.0, 0.0), GridCoord(n2.toDoubleOrNull() ?: 0.0, e2.toDoubleOrNull() ?: 0.0, 0.0), segs.toIntOrNull() ?: 2)
        SubScreenScaffold("Bagi Garis (Divide Line)", onBack) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(n1, { n1 = it }, label = { Text("N1") }, modifier = Modifier.weight(1f))
                OutlinedTextField(e1, { e1 = it }, label = { Text("E1") }, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(n2, { n2 = it }, label = { Text("N2") }, modifier = Modifier.weight(1f))
                OutlinedTextField(e2, { e2 = it }, label = { Text("E2") }, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(segs, { segs = it }, label = { Text("Jumlah Segmen (N)") }, modifier = Modifier.fillMaxWidth())
            pts.forEachIndexed { idx, g -> Text("${idx + 1}. N=${String.format(Locale.US, "%.3f", g.north)} E=${String.format(Locale.US, "%.3f", g.east)}", fontSize = 12.sp) }
            Button(onClick = {
                val p = proj ?: return@Button
                scope.launch {
                    container.projectRepo.savePoints(pts.mapIndexed { i, g ->
                        SurveyPointEntity(projectId = p.id, name = "DIV_${i + 1}", pointType = "STAKE", isMeasuredGnss = false, north = g.north, east = g.east, elev = g.elev, code = "DIV", fixQuality = "COGO")
                    })
                    msg = "${pts.size} titik bagi garis disimpan!"
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Simpan ${pts.size} Titik ke Proyek") }
            if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun VolumesAndMapAdjScreen(container: AppContainer, mode: String, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val points by remember(proj?.id) { container.projectRepo.observePoints(proj?.id ?: 1L) }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf("") }

    when (mode) {
        "VOL" -> {
            var refZ by remember { mutableStateOf("0.0") }
            val tin = remember(points) { TinAndRoadEngine.buildDelaunayTin(points.map { GridCoord(it.north, it.east, it.elev) }) }
            val vol = remember(tin, refZ) { TinAndRoadEngine.computeVolumeToPlane(tin, refZ.toDoubleOrNull() ?: 0.0) }
            SubScreenScaffold("Hitung Volume (TIN Cut/Fill)", onBack) {
                Text("Permukaan TIN dibangun otomatis dari ${points.size} titik proyek (${tin.size} segitiga).")
                OutlinedTextField(refZ, { refZ = it }, label = { Text("Elevasi Bidang Referensi (m)") }, modifier = Modifier.fillMaxWidth())
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(String.format(Locale.US, "Galian (Cut): %.2f m³", vol.cutVolumeM3), style = CoordMonoStyle)
                        Text(String.format(Locale.US, "Timbunan (Fill): %.2f m³", vol.fillVolumeM3), style = CoordMonoStyle)
                        Text(String.format(Locale.US, "Netto: %+.2f m³", vol.netVolumeM3), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        "PARAM" -> {
            val crs by container.activeCrs.collectAsState()
            SubScreenScaffold("Hitung Parameter Transformasi", onBack) {
                Text("Parameter Kalibrasi Aktif pada Proyek (${crs.name}):", fontWeight = FontWeight.Bold)
                val hc = crs.horizontalCal
                val vc = crs.verticalCal
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (hc != null) {
                            Text(String.format(Locale.US, "ΔN: %+.4f m | ΔE: %+.4f m", hc.shiftN, hc.shiftE))
                            Text(String.format(Locale.US, "Rotasi: %.6f° | Skala: %.8f", Math.toDegrees(hc.rotationRad), hc.scale))
                        } else Text("Belum ada parameter 4-param. Hitung melalui menu Survei -> Kalibrasi Lokasi.")
                        if (vc != null) Text(String.format(Locale.US, "Vertikal ΔH: %+.4f m | Slope N/E: %.6f / %.6f", vc.shiftH, vc.slopeN, vc.slopeE))
                    }
                }
            }
        }
        else -> {
            var dN by remember { mutableStateOf("0.0") }; var dE by remember { mutableStateOf("0.0") }; var rot by remember { mutableStateOf("0.0") }
            SubScreenScaffold("Penyesuaian Peta (Map Adjustment)", onBack) {
                Text("Geser / putar semua titik input/desain (non-GNSS) pada proyek aktif:")
                OutlinedTextField(dN, { dN = it }, label = { Text("Geser ΔN (m)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(dE, { dE = it }, label = { Text("Geser ΔE (m)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(rot, { rot = it }, label = { Text("Rotasi (°)") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    val editable = points.filter { !it.isMeasuredGnss }
                    if (editable.isEmpty()) { msg = "Tidak ada titik input/desain untuk digeser (titik GNSS pakai Kalibrasi/Shift)."; return@Button }
                    val pivot = GridCoord(editable.first().north, editable.first().east, editable.first().elev)
                    val transformed = AdvancedCogo.transformPoints(editable.map { GridCoord(it.north, it.east, it.elev) }, pivot, dN.toDoubleOrNull() ?: 0.0, dE.toDoubleOrNull() ?: 0.0, 0.0, rot.toDoubleOrNull() ?: 0.0, 1.0)
                    scope.launch {
                        container.projectRepo.savePoints(editable.mapIndexed { i, pt -> pt.copy(north = transformed[i].north, east = transformed[i].east) })
                        msg = "${editable.size} titik peta berhasil disesuaikan!"
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Terapkan Penyesuaian Peta") }
                if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
