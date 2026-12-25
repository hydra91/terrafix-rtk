package id.terrafix.rtk.ui.project

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.terrafix.rtk.AppContainer
import id.terrafix.rtk.core.geodesy.*
import id.terrafix.rtk.core.io.DxfCodec
import id.terrafix.rtk.data.local.*
import id.terrafix.rtk.ui.shell.SubScreenScaffold
import id.terrafix.rtk.ui.survey.MapViewportMath
import id.terrafix.rtk.ui.survey.PointOrigin
import id.terrafix.rtk.ui.theme.CoordMonoStyle
import id.terrafix.rtk.ui.theme.TerraFixColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun ProjectsScreen(container: AppContainer, onBack: () -> Unit) {
    val projects by container.projectRepo.observeProjects().collectAsState(emptyList())
    val active by container.activeProject.collectAsState()
    val settings by container.activeSettings.collectAsState()
    val scope = rememberCoroutineScope()
    var newName by remember { mutableStateOf("") }

    SubScreenScaffold("Daftar Proyek", onBack) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(newName, { newName = it }, label = { Text("Nama Proyek Baru") }, modifier = Modifier.weight(1f))
            Button(onClick = {
                if (newName.isNotBlank()) {
                    scope.launch {
                        val id = container.projectRepo.createProject(newName.trim(), settings.operatorName, CrsPresets.tm3Indonesia("48.2"))
                        container.settingsRepo.update { it.copy(activeProjectId = id) }
                        newName = ""
                    }
                }
            }) { Text("Buat") }
        }
        HorizontalDivider()
        projects.forEach { p ->
            val isAct = p.id == active?.id
            val crs = remember(p.crsSerialized) { CrsSerializer.decode(p.crsSerialized) }
            Card(
                colors = CardDefaults.cardColors(containerColor = if (isAct) TerraFixColors.PrimaryTeal.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth().clickable {
                    scope.launch { container.settingsRepo.update { it.copy(activeProjectId = p.id) } }
                }
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name + if (isAct) " (AKTIF)" else "", fontWeight = FontWeight.Bold)
                        Text("${crs.name} • ${p.operatorName}", fontSize = 12.sp)
                    }
                    if (!isAct && projects.size > 1) {
                        IconButton(onClick = { scope.launch { container.projectRepo.deleteProject(p) } }) {
                            Icon(Icons.Default.Delete, contentDescription = "Hapus")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CoordinateSystemScreen(container: AppContainer, onBack: () -> Unit) {
    val crs by container.activeCrs.collectAsState()
    val activeProj by container.activeProject.collectAsState()
    val scope = rememberCoroutineScope()
    val presets = remember { CrsPresets.allIndonesianPresets() }
    var filter by remember { mutableStateOf("TM3") } // TM3 | UTM
    var geoidN by remember(crs.constantGeoidN) { mutableStateOf(crs.constantGeoidN.toString()) }
    var status by remember { mutableStateOf("") }

    SubScreenScaffold("Sistem Koordinat (CRS)", onBack) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("CRS Aktif: ${crs.name}", fontWeight = FontWeight.Bold)
                Text("CM: ${crs.centralMeridianDeg}° | k0: ${crs.scaleFactor} | FE: ${crs.falseEasting} | FN: ${crs.falseNorthing}", fontSize = 12.sp)
                Text("Kalibrasi H: ${if (crs.horizontalCal != null) (if (crs.horizontalCal!!.isSinglePoint) "1-Titik" else "4-Param") else "Tidak ada"} | Geoid N: ${crs.constantGeoidN}m", fontSize = 12.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(geoidN, { geoidN = it }, label = { Text("Offset Geoid Konstan N (m)") }, modifier = Modifier.weight(1f))
            Button(onClick = {
                val proj = activeProj ?: return@Button
                scope.launch {
                    container.projectRepo.updateProjectCrsAndRecompute(proj.id, crs.copy(constantGeoidN = geoidN.toDoubleOrNull() ?: 0.0))
                    status = "Geoid N diperbarui & titik ukur dihitung ulang."
                }
            }) { Text("Terapkan") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(filter == "TM3", { filter = "TM3" }, label = { Text("Indonesia TM-3° DGN95") })
            FilterChip(filter == "UTM", { filter = "UTM" }, label = { Text("UTM 46N–54S") })
        }
        if (status.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = TerraFixColors.FixGreen.copy(alpha = 0.14f))) {
                Text(status, modifier = Modifier.padding(10.dp), color = TerraFixColors.PrimaryTeal, fontWeight = FontWeight.SemiBold)
            }
        }
        val filtered = presets.filter { if (filter == "TM3") it.projectionType == ProjectionType.TM3_INDONESIA else it.projectionType == ProjectionType.UTM }
        filtered.forEach { preset ->
            val isSelected = preset.id == crs.id
            if (isSelected) {
                Button(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth()
                ) { Text("✓ ${preset.name} (CM ${preset.centralMeridianDeg}°)") }
            } else {
                OutlinedButton(
                    onClick = {
                        val proj = activeProj ?: return@OutlinedButton
                        scope.launch {
                            container.projectRepo.updateProjectCrsAndRecompute(proj.id, preset.copy(constantGeoidN = crs.constantGeoidN))
                            status = "CRS diubah ke ${preset.name} & titik ukur dihitung ulang."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("${preset.name} (CM ${preset.centralMeridianDeg}°)") }
            }
        }
    }
}

@Composable
fun SinglePointLocScreen(container: AppContainer, onBack: () -> Unit) {
    val fix by container.gnss.fixState.collectAsState()
    val crs by container.activeCrs.collectAsState()
    val proj by container.activeProject.collectAsState()
    val scope = rememberCoroutineScope()
    var knownN by remember { mutableStateOf("") }
    var knownE by remember { mutableStateOf("") }
    var knownZ by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }

    SubScreenScaffold("Lokalisasi 1 Titik (BM)", onBack) {
        Text("Berdiri di atas patok BM yang diketahui koordinat lokalnya, masukkan N/E/Z BM lalu tekan Terapkan. Semua titik ukur GNSS akan otomatis digeser dinamis.")
        Text(String.format(Locale.US, "Posisi GNSS Saat Ini: Lat %.7f, Lon %.7f, H %.3f (%s)", fix.latDeg, fix.lonDeg, fix.ellipHeight, fix.fixQuality), fontSize = 12.sp)
        OutlinedTextField(knownN, { knownN = it }, label = { Text("Northing BM Diketahui (m)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(knownE, { knownE = it }, label = { Text("Easting BM Diketahui (m)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(knownZ, { knownZ = it }, label = { Text("Elevasi BM Diketahui (m)") }, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = {
                val p = proj ?: return@Button
                val n = knownN.toDoubleOrNull() ?: return@Button
                val e = knownE.toDoubleOrNull() ?: return@Button
                val z = knownZ.toDoubleOrNull() ?: 0.0
                val (hCal, vCal) = GeodesyEngine.solveSinglePointLocalization(
                    rawMeasured = GeodeticCoord(fix.latDeg, fix.lonDeg, fix.ellipHeight),
                    knownBm = GridCoord(n, e, z),
                    crs = crs,
                    antenna = container.currentAntennaReduction(),
                    geoid = container.activeGeoidModel.value
                )
                scope.launch {
                    container.projectRepo.updateProjectCrsAndRecompute(p.id, crs.copy(horizontalCal = hCal, verticalCal = vCal))
                    msg = String.format(Locale.US, "Lokalisasi diterapkan! ΔN=%.3fm, ΔE=%.3fm, ΔH=%.3fm", hCal.shiftN, hCal.shiftE, vCal.shiftH)
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Hitung & Terapkan Lokalisasi 1 Titik") }
        if (crs.horizontalCal != null) {
            OutlinedButton(
                onClick = {
                    val p = proj ?: return@OutlinedButton
                    scope.launch {
                        container.projectRepo.updateProjectCrsAndRecompute(p.id, crs.copy(horizontalCal = null, verticalCal = null))
                        msg = "Lokalisasi dihapus."
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Reset Lokalisasi") }
        }
        if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun PointsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onStakeout: (Long) -> Unit,
    onStakeoutCoord: (GridCoord, String) -> Unit = { _, _ -> }
) {
    val proj by container.activeProject.collectAsState()
    val crs by container.activeCrs.collectAsState()
    val points by remember(proj?.id) { container.projectRepo.observePoints(proj?.id ?: 1L) }.collectAsState(emptyList())
    val lines by remember(proj?.id) { container.projectRepo.observeLines(proj?.id ?: 1L) }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf("ALL") } // ALL | ALAT | IMPOR | SUDUT
    var showAdd by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }
    var extractMsg by remember { mutableStateOf("") }
    var isExtracting by remember { mutableStateOf(false) }

    var addName by remember { mutableStateOf("BM01") }
    var addN by remember { mutableStateOf("") }
    var addE by remember { mutableStateOf("") }
    var addZ by remember { mutableStateOf("0.0") }
    var addCode by remember { mutableStateOf("BM") }

    val measuredPoints = remember(points) { points.filter { MapViewportMath.classifyPointOrigin(it) == PointOrigin.MEASURED_GNSS } }
    val importedPoints = remember(points) { points.filter { MapViewportMath.classifyPointOrigin(it) != PointOrigin.MEASURED_GNSS } }
    val parsedLines = remember(lines) { MapViewportMath.parseLines(lines) }
    val parcelCorners = remember(parsedLines) { MapViewportMath.extractUniqueParcelCorners(parsedLines) }
    val hasSavedDxfCorners = remember(importedPoints) { importedPoints.any { it.code == "DXF_SUDUT" } }

    SubScreenScaffold("Daftar Titik (${points.size})", onBack) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Proyek Aktif: ${proj?.name ?: "Proyek_Default"}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(
                    "CRS: ${crs.id} • Alat: ${measuredPoints.size} | Impor: ${importedPoints.size} | Sudut Bidang: ${parcelCorners.size}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Separate filter tabs: Semua | Titik Alat | Titik Impor | Sudut Bidang DXF
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(activeTab == "ALL", { activeTab = "ALL"; showAll = false }, label = { Text("Semua (${points.size})", fontSize = 11.sp) })
            FilterChip(activeTab == "ALAT", { activeTab = "ALAT"; showAll = false }, label = { Text("Titik Alat (${measuredPoints.size})", fontSize = 11.sp) })
            FilterChip(activeTab == "IMPOR", { activeTab = "IMPOR"; showAll = false }, label = { Text("Titik Impor (${importedPoints.size})", fontSize = 11.sp) })
            FilterChip(activeTab == "SUDUT", { activeTab = "SUDUT"; showAll = false }, label = { Text("Sudut Bidang (${parcelCorners.size})", fontSize = 11.sp) })
        }

        if (parcelCorners.isNotEmpty() && !hasSavedDxfCorners && (activeTab == "IMPOR" || activeTab == "SUDUT")) {
            OutlinedButton(
                enabled = !isExtracting,
                onClick = {
                    val activeProj = proj ?: return@OutlinedButton
                    scope.launch {
                        isExtracting = true
                        val savedCount = withContext(Dispatchers.IO) {
                            val batch = parcelCorners.map { c ->
                                SurveyPointEntity(
                                    projectId = activeProj.id,
                                    name = c.name,
                                    pointType = "IMPORT",
                                    isMeasuredGnss = false,
                                    north = c.coord.north,
                                    east = c.coord.east,
                                    elev = c.coord.elev,
                                    code = "DXF_SUDUT",
                                    layerName = c.layerName,
                                    fixQuality = "IMPORT"
                                )
                            }
                            container.projectRepo.savePoints(batch)
                            batch.size
                        }
                        isExtracting = false
                        extractMsg = "$savedCount sudut bidang DXF berhasil disimpan ke Titik Impor!"
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (isExtracting) "Mengekstrak sudut bidang..." else "Simpan ${parcelCorners.size} Sudut Bidang DXF ke Titik Impor",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (extractMsg.isNotEmpty()) {
            Text(extractMsg, color = TerraFixColors.PrimaryTeal, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(query, { query = it }, label = { Text("Cari nama / kode / bidang") }, modifier = Modifier.weight(1f))
            Button(onClick = { showAdd = !showAdd }) { Text("+ Input") }
        }
        if (showAdd) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Tambah Titik Desain / Kontrol (Grid Tetap)", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(addName, { addName = it }, label = { Text("Nama") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(addCode, { addCode = it }, label = { Text("Kode") }, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(addN, { addN = it }, label = { Text("North") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(addE, { addE = it }, label = { Text("East") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(addZ, { addZ = it }, label = { Text("Elev") }, modifier = Modifier.weight(1f))
                    }
                    Button(onClick = {
                        val p = proj ?: return@Button
                        val n = addN.toDoubleOrNull() ?: return@Button
                        val e = addE.toDoubleOrNull() ?: return@Button
                        val z = addZ.toDoubleOrNull() ?: 0.0
                        scope.launch {
                            container.projectRepo.savePoint(
                                SurveyPointEntity(
                                    projectId = p.id, name = addName, pointType = "CONTROL",
                                    isMeasuredGnss = false, north = n, east = e, elev = z, code = addCode, fixQuality = "INPUT"
                                )
                            )
                            showAdd = false
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Simpan Titik") }
                }
            }
        }

        if (activeTab == "SUDUT") {
            val filteredCorners = remember(parcelCorners, query) {
                parcelCorners.filter {
                    query.isBlank() || it.name.contains(query, true) || it.parcelName.contains(query, true) || it.layerName.contains(query, true)
                }
            }
            if (filteredCorners.isEmpty()) {
                Text("Belum ada bidang DXF/KML yang diimpor di proyek ini.", style = MaterialTheme.typography.bodySmall)
            } else {
                val visibleCorners = if (showAll) filteredCorners else filteredCorners.take(100)
                visibleCorners.forEach { c ->
                    val wgs = remember(c.idKey, crs.id) { runCatching { GeodesyEngine.gridToWgs84(c.coord, crs) }.getOrNull() }
                    val warn = remember(c.idKey, crs.id) { MapViewportMath.diagnoseCrsMismatch(c.coord, crs) }
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF0F766E).copy(alpha = 0.16f)) {
                                        Text("BIDANG", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F766E), modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                                    }
                                    Text(c.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                                Text(String.format(Locale.US, "N: %.3f  E: %.3f  Z: %.3f", c.coord.north, c.coord.east, c.coord.elev), style = CoordMonoStyle, fontSize = 12.sp)
                                wgs?.let { w ->
                                    Text(String.format(Locale.US, "WGS84: %.6f°, %.6f° • Layer: %s", w.latDeg, w.lonDeg, c.layerName), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (warn != null) {
                                    Text("⚠ $warn", fontSize = 10.sp, color = TerraFixColors.AccentAmber, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            IconButton(onClick = { onStakeoutCoord(c.coord, c.name) }) {
                                Icon(Icons.Default.Flag, contentDescription = "Stakeout Sudut", tint = TerraFixColors.AccentAmber)
                            }
                        }
                    }
                }
                if (!showAll && filteredCorners.size > 100) {
                    OutlinedButton(onClick = { showAll = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Tampilkan Semua (${filteredCorners.size} sudut bidang)")
                    }
                }
            }
        } else {
            val baseList = when (activeTab) {
                "ALAT" -> measuredPoints
                "IMPOR" -> importedPoints
                else -> points
            }
            val filtered = remember(baseList, query) {
                baseList.filter { query.isBlank() || it.name.contains(query, true) || it.code.contains(query, true) || it.layerName.contains(query, true) }
            }
            if (filtered.isEmpty()) {
                Text(
                    when (activeTab) {
                        "ALAT" -> "Belum ada titik yang diambil menggunakan alat GNSS di proyek ini."
                        "IMPOR" -> "Belum ada titik impor di proyek ini. Impor CSV/DXF/KML atau klik tombol Ekstrak Sudut Bidang di atas."
                        else -> "Belum ada titik tersimpan di proyek ini."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
            val visible = if (showAll) filtered else filtered.take(100)
            visible.forEach { pt ->
                val origin = MapViewportMath.classifyPointOrigin(pt)
                val badgeText = when (origin) {
                    PointOrigin.MEASURED_GNSS -> "ALAT"
                    PointOrigin.IMPORTED -> "IMPOR"
                    PointOrigin.MANUAL -> "INPUT"
                }
                val badgeColor = when (origin) {
                    PointOrigin.MEASURED_GNSS -> TerraFixColors.FixGreen
                    PointOrigin.IMPORTED -> Color(0xFF2563EB)
                    PointOrigin.MANUAL -> Color(0xFF7C3AED)
                }
                val g = GridCoord(pt.north, pt.east, pt.elev)
                val wgs = remember(pt.id, pt.north, pt.east, crs.id) {
                    runCatching { GeodesyEngine.gridToWgs84(g, crs) }.getOrNull()
                }
                val warn = remember(pt.id, pt.north, pt.east, crs.id) {
                    MapViewportMath.diagnoseCrsMismatch(g, crs)
                }
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(shape = RoundedCornerShape(6.dp), color = badgeColor.copy(alpha = 0.16f)) {
                                    Text(badgeText, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = badgeColor, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                                }
                                Text("${pt.name}  [${pt.code.ifEmpty { pt.pointType }} • ${pt.fixQuality}]", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            Text(String.format(Locale.US, "N: %.3f  E: %.3f  Z: %.3f", pt.north, pt.east, pt.elev), style = CoordMonoStyle, fontSize = 12.sp)
                            wgs?.let { w ->
                                Text(
                                    String.format(Locale.US, "WGS84: %.6f°, %.6f°", w.latDeg, w.lonDeg),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (warn != null) {
                                Text("⚠ $warn", fontSize = 10.sp, color = TerraFixColors.AccentAmber, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        IconButton(onClick = { onStakeout(pt.id) }) {
                            Icon(Icons.Default.Flag, contentDescription = "Stakeout", tint = TerraFixColors.AccentAmber)
                        }
                        IconButton(onClick = { scope.launch { container.projectRepo.deletePoint(pt) } }) {
                            Icon(Icons.Default.Delete, contentDescription = "Hapus")
                        }
                    }
                }
            }
            if (!showAll && filtered.size > 100) {
                OutlinedButton(onClick = { showAll = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Tampilkan Semua (${filtered.size} titik)")
                }
            }
        }
    }
}

@Composable
fun LinesArcsScreen(container: AppContainer, onBack: () -> Unit, onStakeout: (Long) -> Unit) {
    val proj by container.activeProject.collectAsState()
    val lines by remember(proj?.id) { container.projectRepo.observeLines(proj?.id ?: 1L) }.collectAsState(emptyList())
    val points by remember(proj?.id) { container.projectRepo.observePoints(proj?.id ?: 1L) }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var lineName by remember { mutableStateOf("L1") }

    SubScreenScaffold("Garis & Busur (${lines.size})", onBack) {
        if (points.size >= 2) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(lineName, { lineName = it }, label = { Text("Nama Garis Baru") }, modifier = Modifier.weight(1f))
                Button(onClick = {
                    val p = proj ?: return@Button
                    val verts = points.take(2).map { GridCoord(it.north, it.east, it.elev) }
                    scope.launch {
                        container.projectRepo.saveLine(
                            LineArcEntity(projectId = p.id, name = lineName, verticesSerialized = DxfCodec.serializeVertices(verts))
                        )
                    }
                }) { Text("Buat dari 2 Titik") }
            }
        } else {
            Text("Minimal butuh 2 titik di Daftar Titik untuk membuat garis cepat.")
        }
        lines.forEach { l ->
            val verts = remember(l.verticesSerialized) { DxfCodec.parseVertices(l.verticesSerialized) }
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${l.name} (${if (l.isArc) "Arc" else if (l.isClosedPolygon) "Polygon" else "Polyline"})", fontWeight = FontWeight.Bold)
                        Text("${verts.size} simpul • Layer: ${l.layerName}", fontSize = 12.sp)
                    }
                    IconButton(onClick = { onStakeout(l.id) }) {
                        Icon(Icons.Default.Flag, contentDescription = "Stakeout", tint = TerraFixColors.AccentAmber)
                    }
                    IconButton(onClick = { scope.launch { container.projectRepo.deleteLine(l) } }) {
                        Icon(Icons.Default.Delete, contentDescription = "Hapus")
                    }
                }
            }
        }
    }
}
