package id.terrafix.rtk.ui.project

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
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
import id.terrafix.rtk.core.geodesy.GeodesyEngine
import id.terrafix.rtk.core.geodesy.GeodeticCoord
import id.terrafix.rtk.core.io.*
import id.terrafix.rtk.data.local.*
import id.terrafix.rtk.ui.shell.SubScreenScaffold
import kotlinx.coroutines.launch
import java.io.File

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

@Composable
fun ImportExportScreen(container: AppContainer, isExport: Boolean, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val proj by container.activeProject.collectAsState()
    val crs by container.activeCrs.collectAsState()
    val scope = rememberCoroutineScope()
    var format by remember { mutableStateOf("CSV") } // CSV | DXF | KML | GEOJSON
    var csvDelim by remember { mutableStateOf(",") }
    var status by remember { mutableStateOf("") }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null || proj == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Empty")
                when (format) {
                    "CSV" -> {
                        val pts = CsvCodec.importPoints(text, CsvFormatConfig(delimiter = csvDelim.firstOrNull() ?: ','))
                        container.projectRepo.savePoints(pts.map {
                            SurveyPointEntity(projectId = proj!!.id, name = it.name, pointType = "INPUT", isMeasuredGnss = false, north = it.north, east = it.east, elev = it.elev, code = it.code, fixQuality = "IMPORT")
                        })
                        "Berhasil impor ${pts.size} titik CSV."
                    }
                    "DXF" -> {
                        val doc = DxfCodec.parse(text)
                        container.activeDxfOverlay.value = doc
                        "DXF dimuat ke overlay peta (${doc.points.size} titik, ${doc.lines.size} garis, ${doc.polylines.size} polyline)."
                    }
                    "KML", "GEOJSON" -> {
                        val pts = if (format == "KML") KmlGeoJsonCodec.parseKml(text) else KmlGeoJsonCodec.parseGeoJson(text)
                        container.projectRepo.savePoints(pts.map {
                            val g = GeodesyEngine.wgs84ToGrid(GeodeticCoord(it.latDeg, it.lonDeg, it.ellipH), crs)
                            SurveyPointEntity(projectId = proj!!.id, name = it.name, pointType = "INPUT", isMeasuredGnss = true, rawLat = it.latDeg, rawLon = it.lonDeg, rawEllipH = it.ellipH, north = g.north, east = g.east, elev = g.elev, fixQuality = "IMPORT")
                        })
                        "Berhasil impor ${pts.size} titik $format."
                    }
                    else -> ""
                }
            }.onSuccess { status = it }.onFailure { status = "Gagal impor: ${it.message}" }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri == null || proj == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val pts = container.db.surveyPointDao().getByProjectOnce(proj!!.id)
                val lines = container.db.lineArcDao().getByProjectOnce(proj!!.id)
                val content = when (format) {
                    "CSV" -> CsvCodec.exportPoints(pts, CsvFormatConfig(delimiter = csvDelim.firstOrNull() ?: ','))
                    "DXF" -> DxfCodec.export(pts, lines)
                    "KML" -> KmlGeoJsonCodec.exportKml(proj!!.name, pts, lines)
                    "GEOJSON" -> KmlGeoJsonCodec.exportGeoJson(pts, lines)
                    else -> ""
                }
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
                "Ekspor $format berhasil (${pts.size} titik)."
            }.onSuccess { status = it }.onFailure { status = "Gagal ekspor: ${it.message}" }
        }
    }

    SubScreenScaffold(if (isExport) "Ekspor Data Proyek" else "Impor Data Proyek", onBack) {
        Text("Format File", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("CSV", "DXF", "KML", "GEOJSON").forEach { f ->
                FilterChip(format == f, { format = f }, label = { Text(f) })
            }
        }
        if (format == "CSV") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(csvDelim == ",", { csvDelim = "," }, label = { Text("Koma (,)") })
                FilterChip(csvDelim == ";", { csvDelim = ";" }, label = { Text("Titik Koma (;)") })
            }
        }
        Button(
            onClick = {
                if (isExport) {
                    val ext = format.lowercase()
                    exportLauncher.launch("${proj?.name ?: "TerraFix"}.$ext")
                } else {
                    importLauncher.launch(arrayOf("*/*"))
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (isExport) "Simpan File $format" else "Pilih File $format") }
        if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.primary)
    }
}
