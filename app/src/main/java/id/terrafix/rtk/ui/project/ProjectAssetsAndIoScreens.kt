package id.terrafix.rtk.ui.project

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import id.terrafix.rtk.AppContainer
import id.terrafix.rtk.MapFocusRequest
import id.terrafix.rtk.core.geodesy.*
import id.terrafix.rtk.core.io.*
import id.terrafix.rtk.data.local.*
import id.terrafix.rtk.ui.shell.SubScreenScaffold
import id.terrafix.rtk.ui.survey.MapViewportMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

@Composable
fun ImagesScreen(container: AppContainer, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val proj by container.activeProject.collectAsState()
    val images by remember(proj?.id) { container.projectRepo.observeImages(proj?.id ?: 1L) }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var pendingFile by remember { mutableStateOf<File?>(null) }
    var ptLabel by remember { mutableStateOf("PT01") }

    val takePic = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = pendingFile
        val p = proj
        if (ok && f != null && p != null) {
            scope.launch {
                container.projectRepo.saveImage(PointImageEntity(projectId = p.id, pointId = 0L, pointName = ptLabel, filePath = f.absolutePath))
            }
        }
    }

    SubScreenScaffold("Foto Lapangan (${images.size})", onBack) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(ptLabel, { ptLabel = it }, label = { Text("Label Titik") }, modifier = Modifier.weight(1f))
            Button(onClick = {
                val f = File(ctx.filesDir, "img_${System.currentTimeMillis()}.jpg")
                pendingFile = f
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
                takePic.launch(uri)
            }) { Text("Ambil Foto") }
        }
        images.forEach { img ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(img.pointName, fontWeight = FontWeight.Bold)
                    Text(img.filePath, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun CodesScreen(container: AppContainer, onBack: () -> Unit) {
    val codes by container.projectRepo.observeCodes().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var newCode by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }

    SubScreenScaffold("Kode Fitur (${codes.size})", onBack) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(newCode, { newCode = it }, label = { Text("Kode") }, modifier = Modifier.weight(1f))
            OutlinedTextField(newDesc, { newDesc = it }, label = { Text("Deskripsi") }, modifier = Modifier.weight(2f))
        }
        Button(onClick = {
            if (newCode.isNotBlank()) {
                scope.launch {
                    container.projectRepo.saveCode(FeatureCodeEntity(code = newCode.trim().uppercase(), description = newDesc.trim()))
                    newCode = ""; newDesc = ""
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Tambah Kode") }
        codes.forEach { c ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${c.code} — ${c.description}", fontWeight = FontWeight.Bold)
                        Text("Layer: ${c.layerName}", fontSize = 12.sp)
                    }
                    IconButton(onClick = { scope.launch { container.projectRepo.deleteCode(c) } }) {
                        Icon(Icons.Default.Delete, contentDescription = "Hapus")
                    }
                }
            }
        }
    }
}

@Composable
fun LayersScreen(container: AppContainer, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val layers by remember(proj?.id) { container.projectRepo.observeLayers(proj?.id ?: 1L) }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }

    SubScreenScaffold("Manajer Layer", onBack) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(name, { name = it }, label = { Text("Layer Baru") }, modifier = Modifier.weight(1f))
            Button(onClick = {
                val p = proj ?: return@Button
                if (name.isNotBlank()) {
                    scope.launch { container.projectRepo.saveLayer(LayerEntity(projectId = p.id, name = name.trim())); name = "" }
                }
            }) { Text("Tambah") }
        }
        layers.forEach { l ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(l.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Switch(l.visible, { v -> scope.launch { container.projectRepo.updateLayer(l.copy(visible = v)) } })
                }
            }
        }
    }
}

private fun computeBoundsFocus(coords: List<GridCoord>, label: String): MapFocusRequest? {
    val valid = coords.filter { it.north.isFinite() && it.east.isFinite() && (it.north != 0.0 || it.east != 0.0) }
    if (valid.isEmpty()) return null
    val minN = valid.minOf { it.north }
    val maxN = valid.maxOf { it.north }
    val minE = valid.minOf { it.east }
    val maxE = valid.maxOf { it.east }
    val avgZ = valid.map { it.elev }.average()
    val span = max(maxN - minN, maxE - minE).coerceAtLeast(25.0)
    return MapFocusRequest(
        center = GridCoord((minN + maxN) / 2.0, (minE + maxE) / 2.0, avgZ),
        spanMeters = span * 1.25,
        label = label,
        seq = System.currentTimeMillis()
    )
}

private fun reprojectPoint(g: GridCoord, src: CoordinateSystemConfig, dst: CoordinateSystemConfig): GridCoord {
    if (src.id == dst.id) return g
    val wgs = GeodesyEngine.gridToWgs84(g, src)
    return GeodesyEngine.wgs84ToGrid(wgs, dst, AntennaReduction(poleHeight = 0.0))
}

@Composable
fun ImportExportScreen(
    container: AppContainer,
    isExport: Boolean,
    onBack: () -> Unit,
    onOpenMap: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val proj by container.activeProject.collectAsState()
    val crs by container.activeCrs.collectAsState()
    val scope = rememberCoroutineScope()
    var format by remember { mutableStateOf("DXF") } // DXF | CSV | KML | GEOJSON
    var csvDelim by remember { mutableStateOf(",") }
    var importCrs by remember(crs.id) { mutableStateOf(crs) }
    var applyImportCrsToProject by remember { mutableStateOf(true) }
    var autoJumpToMap by remember { mutableStateOf(true) }
    var showCrsPicker by remember { mutableStateOf(false) }
    var crsQuery by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var isImporting by remember { mutableStateOf(false) }

    val allPresets = remember { CrsPresets.allIndonesianPresets() }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val activeProj = proj
        if (uri == null || activeProj == null || isImporting) return@rememberLauncherForActivityResult
        scope.launch {
            isImporting = true
            status = "Membaca & memproses file $format..."
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val rawBytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("File kosong")
                    val header = String(rawBytes.take(6).toByteArray(), Charsets.ISO_8859_1)
                    if (header.startsWith("AC10")) {
                        error("File ini berformat DWG biner ($header). Simpan dulu sebagai AutoCAD .DXF (R12/2000/2018) di AutoCAD/QGIS lalu impor kembali.")
                    }
                    val text = rawBytes.toString(Charsets.UTF_8)

                    val targetCrs = if (importCrs.id != crs.id && applyImportCrsToProject) {
                        container.projectRepo.updateProjectCrsAndRecompute(activeProj.id, importCrs)
                        container.activeCrs.value = importCrs
                        importCrs
                    } else {
                        crs
                    }

                    var focusReq: MapFocusRequest? = null
                    val msg = when (format) {
                        "CSV" -> {
                            val pts = CsvCodec.importPoints(text, CsvFormatConfig(delimiter = csvDelim.firstOrNull() ?: ','))
                            val entities = pts.map {
                                val g = reprojectPoint(GridCoord(it.north, it.east, it.elev), importCrs, targetCrs)
                                SurveyPointEntity(
                                    projectId = activeProj.id, name = it.name, pointType = "INPUT", isMeasuredGnss = false,
                                    north = g.north, east = g.east, elev = g.elev, code = it.code, fixQuality = "IMPORT"
                                )
                            }
                            if (entities.isNotEmpty()) container.projectRepo.savePoints(entities)
                            focusReq = computeBoundsFocus(entities.map { GridCoord(it.north, it.east, it.elev) }, "Impor CSV (${entities.size} titik)")
                            "Berhasil impor ${entities.size} titik CSV (${targetCrs.id})."
                        }
                        "DXF" -> {
                            val rawDoc = DxfCodec.parse(text)
                            val repPoints = rawDoc.points.map { p ->
                                val g = reprojectPoint(GridCoord(p.north, p.east, p.elev), importCrs, targetCrs)
                                p.copy(north = g.north, east = g.east, elev = g.elev)
                            }
                            val repLines = rawDoc.lines.map { l ->
                                l.copy(
                                    start = reprojectPoint(l.start, importCrs, targetCrs),
                                    end = reprojectPoint(l.end, importCrs, targetCrs)
                                )
                            }
                            val repPolys = rawDoc.polylines.map { pl ->
                                pl.copy(vertices = pl.vertices.map { v -> reprojectPoint(v, importCrs, targetCrs) })
                            }
                            val finalDoc = rawDoc.copy(points = repPoints, lines = repLines, polylines = repPolys)
                            container.activeDxfOverlay.value = finalDoc

                            // Single batch Room transaction instead of N per-polyline inserts
                            val lineBatch = buildList {
                                repPolys.forEachIndexed { idx, pl ->
                                    if (pl.vertices.size >= 2) {
                                        add(
                                            LineArcEntity(
                                                projectId = activeProj.id,
                                                name = "DXF_${pl.layer.ifBlank { "BIDANG" }}_${idx + 1}",
                                                layerName = pl.layer.ifBlank { "DXF" },
                                                isClosedPolygon = pl.closed,
                                                verticesSerialized = DxfCodec.serializeVertices(pl.vertices)
                                            )
                                        )
                                    }
                                }
                                if (isEmpty() && repLines.isNotEmpty()) {
                                    repLines.take(200).forEachIndexed { idx, l ->
                                        add(
                                            LineArcEntity(
                                                projectId = activeProj.id,
                                                name = "DXF_LINE_${idx + 1}",
                                                layerName = l.layer.ifBlank { "DXF" },
                                                verticesSerialized = DxfCodec.serializeVertices(listOf(l.start, l.end))
                                            )
                                        )
                                    }
                                }
                            }
                            if (lineBatch.isNotEmpty()) container.projectRepo.saveLines(lineBatch)
                            val importedPts = buildList {
                                repPoints.take(500).forEachIndexed { idx, p ->
                                    add(
                                        SurveyPointEntity(
                                            projectId = activeProj.id, name = "DXF_PT${idx + 1}", pointType = "IMPORT", isMeasuredGnss = false,
                                            north = p.north, east = p.east, elev = p.elev, code = "DXF", layerName = p.layer, fixQuality = "IMPORT"
                                        )
                                    )
                                }
                                // Also extract unique parcel corner vertices so cadastral DXFs appear in Daftar Titik & Stakeout
                                if (lineBatch.isNotEmpty() && repPoints.size < 20) {
                                    val corners = MapViewportMath.extractUniqueParcelCorners(
                                        MapViewportMath.parseLines(lineBatch),
                                        toleranceMeters = 0.02,
                                        maxPoints = 2000
                                    )
                                    corners.forEach { c ->
                                        add(
                                            SurveyPointEntity(
                                                projectId = activeProj.id, name = c.name, pointType = "IMPORT", isMeasuredGnss = false,
                                                north = c.coord.north, east = c.coord.east, elev = c.coord.elev,
                                                code = "DXF_SUDUT", layerName = c.layerName, fixQuality = "IMPORT"
                                            )
                                        )
                                    }
                                }
                            }
                            if (importedPts.isNotEmpty()) container.projectRepo.savePoints(importedPts)

                            val allCoords = buildList {
                                repPoints.forEach { add(GridCoord(it.north, it.east, it.elev)) }
                                repLines.forEach { add(it.start); add(it.end) }
                                repPolys.forEach { addAll(it.vertices) }
                            }
                            focusReq = computeBoundsFocus(allCoords, "Bidang DXF (${repPolys.size} bidang, ${repLines.size} garis)")
                            "DXF berhasil dimuat (${repPolys.size} bidang, ${repLines.size} garis, ${importedPts.size} titik impor • ${targetCrs.id})."
                        }
                        "KML", "GEOJSON" -> {
                            val pts = if (format == "KML") KmlGeoJsonCodec.parseKml(text) else KmlGeoJsonCodec.parseGeoJson(text)
                            val entities = pts.map {
                                val g = GeodesyEngine.wgs84ToGrid(GeodeticCoord(it.latDeg, it.lonDeg, it.ellipH), targetCrs)
                                SurveyPointEntity(
                                    projectId = activeProj.id, name = it.name, pointType = "INPUT", isMeasuredGnss = true,
                                    rawLat = it.latDeg, rawLon = it.lonDeg, rawEllipH = it.ellipH,
                                    north = g.north, east = g.east, elev = g.elev, fixQuality = "IMPORT"
                                )
                            }
                            if (entities.isNotEmpty()) container.projectRepo.savePoints(entities)
                            if (entities.size >= 3) {
                                container.projectRepo.saveLine(
                                    LineArcEntity(
                                        projectId = activeProj.id,
                                        name = "${format}_BIDANG",
                                        layerName = format,
                                        isClosedPolygon = true,
                                        verticesSerialized = DxfCodec.serializeVertices(entities.map { GridCoord(it.north, it.east, it.elev) })
                                    )
                                )
                            }
                            focusReq = computeBoundsFocus(entities.map { GridCoord(it.north, it.east, it.elev) }, "Bidang $format (${entities.size} titik)")
                            "Berhasil impor ${entities.size} titik $format (${targetCrs.id})."
                        }
                        else -> ""
                    }

                    if (focusReq != null) {
                        container.mapFocusRequest.value = focusReq
                    }
                    msg to (focusReq != null)
                }
            }
            isImporting = false
            result.onSuccess { (msg, hasFocus) ->
                status = msg
                if (hasFocus && autoJumpToMap) {
                    onOpenMap()
                }
            }.onFailure { status = "Gagal impor: ${it.message}" }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val activeProj = proj
        if (uri == null || activeProj == null || isImporting) return@rememberLauncherForActivityResult
        scope.launch {
            isImporting = true
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val pts = container.db.surveyPointDao().getByProjectOnce(activeProj.id)
                    val lines = container.db.lineArcDao().getByProjectOnce(activeProj.id)
                    val content = when (format) {
                        "CSV" -> CsvCodec.exportPoints(pts, CsvFormatConfig(delimiter = csvDelim.firstOrNull() ?: ','))
                        "DXF" -> DxfCodec.export(pts, lines)
                        "KML" -> KmlGeoJsonCodec.exportKml(activeProj.name, pts, lines)
                        "GEOJSON" -> KmlGeoJsonCodec.exportGeoJson(pts, lines)
                        else -> ""
                    }
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
                    "Ekspor $format berhasil (${pts.size} titik, ${lines.size} garis/bidang)."
                }
            }
            isImporting = false
            res.onSuccess { status = it }.onFailure { status = "Gagal ekspor: ${it.message}" }
        }
    }

    SubScreenScaffold(if (isExport) "Ekspor Data Proyek" else "Impor Data Proyek", onBack) {
        Text("Format File", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("DXF", "CSV", "KML", "GEOJSON").forEach { f ->
                FilterChip(format == f, { format = f }, label = { Text(f) })
            }
        }

        if (!isExport) {
            if (format == "DXF") {
                Text(
                    "Mendukung AutoCAD .DXF (Polyline, Garis, Titik). Jika file masih .DWG, simpan dulu sebagai .DXF (R12/2000/2018).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (format == "CSV") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(csvDelim == ",", { csvDelim = "," }, label = { Text("Koma (,)") })
                    FilterChip(csvDelim == ";", { csvDelim = ";" }, label = { Text("Titik Koma (;)") })
                }
            }

            HorizontalDivider()
            Text("Sistem Koordinat File Impor (CRS)", fontWeight = FontWeight.Bold)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().clickable { showCrsPicker = true }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(importCrs.name, fontWeight = FontWeight.Bold)
                        Text(
                            if (importCrs.id == crs.id) "Sama dengan CRS proyek aktif" else "Berbeda dari proyek (${crs.id})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
                }
            }
            if (importCrs.id != crs.id) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Gunakan CRS ini sebagai CRS Proyek aktif", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Switch(applyImportCrsToProject, { applyImportCrsToProject = it })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Langsung buka & fokuskan Peta ke bidang setelah impor", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                Switch(autoJumpToMap, { autoJumpToMap = it })
            }
        } else if (format == "CSV") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(csvDelim == ",", { csvDelim = "," }, label = { Text("Koma (,)") })
                FilterChip(csvDelim == ";", { csvDelim = ";" }, label = { Text("Titik Koma (;)") })
            }
        }

        Button(
            enabled = !isImporting,
            onClick = {
                if (isExport) {
                    val ext = format.lowercase()
                    exportLauncher.launch("${proj?.name ?: "TerraFix"}.$ext")
                } else {
                    importLauncher.launch(arrayOf("*/*"))
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            if (isImporting) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(10.dp))
                Text(if (isExport) "Menyimpan..." else "Memproses Impor...", fontWeight = FontWeight.Bold)
            } else {
                Text(if (isExport) "Simpan File $format" else "Pilih File $format & Impor", fontWeight = FontWeight.Bold)
            }
        }

        if (status.isNotEmpty()) {
            Text(status, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
            if (!isExport) {
                OutlinedButton(
                    onClick = onOpenMap,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Default.Map, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Buka Peta & Lacak Bidang Impor")
                }
            }
        }
    }

    if (showCrsPicker) {
        AlertDialog(
            onDismissRequest = { showCrsPicker = false },
            title = { Text("Pilih Sistem Koordinat File", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = crsQuery,
                        onValueChange = { crsQuery = it },
                        label = { Text("Cari zona (mis. 50.2, 48.2, 50S)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                        allPresets.filter {
                            crsQuery.isBlank() || it.name.contains(crsQuery, true) || it.id.contains(crsQuery, true)
                        }.forEach { preset ->
                            val active = preset.id == importCrs.id
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable {
                                    importCrs = preset
                                    showCrsPicker = false
                                }
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(preset.name + if (active) " ✓" else "", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text("CM: ${preset.centralMeridianDeg}° • FE: ${preset.falseEasting.toInt()} • FN: ${preset.falseNorthing.toInt()}", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCrsPicker = false }) { Text("Tutup") } }
        )
    }
}
