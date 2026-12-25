package id.terrafix.rtk.ui.survey

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.terrafix.rtk.AppContainer
import id.terrafix.rtk.core.cogo.AreaCalculator
import id.terrafix.rtk.core.cogo.StakeoutGeometry
import id.terrafix.rtk.core.geodesy.*
import id.terrafix.rtk.core.gnss.FixQuality
import id.terrafix.rtk.core.gnss.VoiceEvent
import id.terrafix.rtk.core.io.DxfCodec
import id.terrafix.rtk.data.local.*
import id.terrafix.rtk.ui.shell.SubScreenScaffold
import id.terrafix.rtk.ui.theme.CoordMonoStyle
import id.terrafix.rtk.ui.theme.TerraFixColors
import kotlinx.coroutines.launch
import java.util.Locale

private suspend fun storeMeasuredPoint(
    container: AppContainer,
    name: String,
    code: String,
    pointType: String = "SURVEY"
): Result<SurveyPointEntity> {
    val fix = container.gnss.fixState.value
    val s = container.activeSettings.value
    val proj = container.activeProject.value ?: return Result.failure(IllegalStateException("No active project"))
    if (!fix.connected) return Result.failure(IllegalStateException("Alat belum terhubung"))
    if (s.requireFixedOnly && fix.fixQuality != FixQuality.FIXED) {
        container.voiceEngine.announce(VoiceEvent.TOLERANCE_WARN)
        return Result.failure(IllegalStateException("Status ${fix.fixQuality} — wajib RTK FIXED (ubah di Pengaturan jika ingin izinkan Float/Single)"))
    }
    val grid = container.computeLiveGrid(fix)
    val entity = SurveyPointEntity(
        projectId = proj.id,
        name = name,
        pointType = pointType,
        isMeasuredGnss = true,
        rawLat = fix.latDeg,
        rawLon = fix.lonDeg,
        rawEllipH = fix.ellipHeight,
        north = grid.north,
        east = grid.east,
        elev = grid.elev,
        poleHeight = s.poleHeightMeters,
        measureType = s.measureType,
        apcOffset = s.apcOffsetMeters,
        slantRadius = s.slantRadiusMeters,
        receiverReducedHeight = s.receiverReducedHeight,
        fixQuality = fix.fixQuality.name,
        hrms = fix.hrms,
        vrms = fix.vrms,
        pdop = fix.pdop,
        satCount = fix.satUsed,
        diffAge = fix.diffAgeSec,
        diffSource = if (container.gnss.ntripStatus.value.active) "CORS" else "BASE",
        baseSessionId = fix.baseStationId.ifEmpty { "GLOBAL" },
        code = code
    )
    container.projectRepo.savePoint(entity)
    container.settingsRepo.update { it.copy(nextPointNumber = it.nextPointNumber + 1) }
    container.voiceEngine.announce(VoiceEvent.POINT_STORED)
    return Result.success(entity)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapSurveyScreen(container: AppContainer, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val points by remember(proj?.id) { container.projectRepo.observePoints(proj?.id ?: 1L) }.collectAsState(emptyList())
    val lines by remember(proj?.id) { container.projectRepo.observeLines(proj?.id ?: 1L) }.collectAsState(emptyList())
    val dxf by container.activeDxfOverlay.collectAsState()
    val fix by container.gnss.fixState.collectAsState()
    val s by container.activeSettings.collectAsState()
    val crs by container.activeCrs.collectAsState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val visuals = id.terrafix.rtk.ui.theme.LocalTerraFixVisuals.current
    var code by remember { mutableStateOf("PTK") }
    var feedback by remember { mutableStateOf("") }
    var basemap by remember { mutableStateOf(BasemapLayer.ESRI_SATELLITE) }
    var recenterCount by remember { mutableStateOf(0) }

    val liveGrid = remember(fix, s.poleHeightMeters, s.apcOffsetMeters, s.receiverReducedHeight) {
        if (fix.connected) container.computeLiveGrid(fix) else null
    }

    LaunchedEffect(Unit) {
        container.volumeKeyMeasure.collect {
            val ptName = "${s.pointPrefix}${s.nextPointNumber}"
            val res = storeMeasuredPoint(container, ptName, code)
            feedback = res.fold(onSuccess = { "Tersimpan: ${it.name}" }, onFailure = { it.message.orEmpty() })
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Survei Peta (${fix.fixQuality})", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = visuals.headerBg, titleContentColor = visuals.headerFg, navigationIconContentColor = visuals.headerFg)
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch {
                        val ptName = "${s.pointPrefix}${s.nextPointNumber}"
                        val res = storeMeasuredPoint(container, ptName, code)
                        feedback = res.fold(onSuccess = { "Tersimpan: ${it.name}" }, onFailure = { it.message.orEmpty() })
                    }
                },
                containerColor = visuals.accentPrimary,
                contentColor = Color.White,
                icon = { Icon(Icons.Default.AddLocationAlt, null) },
                text = { Text("Ukur ${s.pointPrefix}${s.nextPointNumber}", fontWeight = FontWeight.Bold) }
            )
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            SurveyCanvas(
                points = points,
                lines = lines,
                dxfOverlay = dxf,
                liveGrid = liveGrid,
                crs = crs,
                basemap = basemap,
                recenterTrigger = recenterCount,
                modifier = Modifier.fillMaxSize()
            )
            Column(Modifier.align(Alignment.TopStart).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val fixColor = when {
                    !fix.connected -> TerraFixColors.OfflineGray
                    fix.fixQuality == FixQuality.FIXED -> TerraFixColors.FixGreen
                    fix.fixQuality == FixQuality.FLOAT -> TerraFixColors.FloatAmber
                    else -> TerraFixColors.SingleRed
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, fixColor.copy(alpha = 0.6f)),
                    shadowElevation = 4.dp
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(fixColor).padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(if (fix.connected) fix.fixQuality.name else "OFFLINE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            if (liveGrid != null) {
                                Text(String.format(Locale.US, "H:%.3fm  V:%.3fm  Sat:%d", fix.hrms.coerceAtMost(99.9), fix.vrms.coerceAtMost(99.9), fix.satUsed), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            } else {
                                Text("Hubungkan alat / Simulator di Konfigurasi", fontSize = 11.sp)
                            }
                        }
                        if (liveGrid != null) {
                            Text(String.format(Locale.US, "N: %.3f  E: %.3f  Z: %.3f", liveGrid.north, liveGrid.east, liveGrid.elev), style = CoordMonoStyle, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("CRS: ${crs.id} | Pole: ${s.poleHeightMeters}m | ${feedback.ifEmpty { basemap.label }}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !s.requireFixedOnly,
                        onClick = { scope.launch { container.settingsRepo.update { it.copy(requireFixedOnly = !it.requireFixedOnly) } } },
                        label = { Text(if (s.requireFixedOnly) "Mode: Wajib FIXED" else "Mode: Boleh FLOAT/SINGLE", fontSize = 11.sp) }
                    )
                    BasemapLayer.entries.forEach { layer ->
                        FilterChip(
                            selected = basemap == layer,
                            onClick = { basemap = layer },
                            label = { Text(layer.label, fontSize = 11.sp) }
                        )
                    }
                }
            }
            FloatingActionButton(
                onClick = { recenterCount++ },
                modifier = Modifier.align(Alignment.BottomStart).padding(16.dp).size(48.dp),
                containerColor = visuals.headerBg,
                contentColor = visuals.headerFg
            ) { Icon(Icons.Default.MyLocation, contentDescription = "Pusatkan") }
        }
    }
}

@Composable
fun PointSurveyScreen(container: AppContainer, onBack: () -> Unit) {
    val fix by container.gnss.fixState.collectAsState()
    val s by container.activeSettings.collectAsState()
    val codes by container.projectRepo.observeCodes().collectAsState(emptyList())
    val scope = rememberCoroutineScope()

    var ptName by remember(s.nextPointNumber, s.pointPrefix) { mutableStateOf("${s.pointPrefix}${s.nextPointNumber}") }
    var code by remember { mutableStateOf("PTK") }
    var status by remember { mutableStateOf("") }
    val liveGrid = remember(fix, s.poleHeightMeters, s.apcOffsetMeters, s.receiverReducedHeight) {
        if (fix.connected) container.computeLiveGrid(fix) else GridCoord(0.0, 0.0, 0.0)
    }

    LaunchedEffect(Unit) {
        container.volumeKeyMeasure.collect {
            val res = storeMeasuredPoint(container, ptName, code)
            status = res.fold(onSuccess = { "Titik ${it.name} tersimpan!" }, onFailure = { it.message.orEmpty() })
        }
    }

    SubScreenScaffold("Survei Titik", onBack) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Status: ${fix.fixQuality} | HRMS: ${String.format(Locale.US, "%.3fm", fix.hrms)} | VRMS: ${String.format(Locale.US, "%.3fm", fix.vrms)}", fontWeight = FontWeight.Bold)
                Text(String.format(Locale.US, "N : %.4f m", liveGrid.north), style = CoordMonoStyle)
                Text(String.format(Locale.US, "E : %.4f m", liveGrid.east), style = CoordMonoStyle)
                Text(String.format(Locale.US, "Z : %.4f m", liveGrid.elev), style = CoordMonoStyle)
                Text("Antena: ${s.selectedAntennaModel} • Pole ${s.poleHeightMeters}m (${if (s.receiverReducedHeight) "IMU On" else "Tegak"})", fontSize = 12.sp)
            }
        }
        OutlinedTextField(ptName, { ptName = it }, label = { Text("Nama Titik") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(code, { code = it }, label = { Text("Kode Fitur") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            codes.take(5).forEach { c -> FilterChip(code == c.code, { code = c.code }, label = { Text(c.code) }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (s.requireFixedOnly) "Syarat Rekam: Wajib RTK FIXED" else "Syarat Rekam: Izinkan FLOAT / SINGLE",
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = !s.requireFixedOnly,
                onCheckedChange = { allowFloat ->
                    scope.launch { container.settingsRepo.update { it.copy(requireFixedOnly = !allowFloat) } }
                }
            )
        }
        Button(
            onClick = {
                scope.launch {
                    val res = storeMeasuredPoint(container, ptName, code)
                    status = res.fold(onSuccess = { "Titik ${it.name} tersimpan!" }, onFailure = { it.message.orEmpty() })
                }
            },
            modifier = Modifier.fillMaxWidth().height(54.dp)
        ) { Text("UKUR & SIMPAN TITIK (atau Volume Bawah)", fontWeight = FontWeight.Bold) }
        if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun AreaSurveyScreen(container: AppContainer, onBack: () -> Unit) {
    val fix by container.gnss.fixState.collectAsState()
    val proj by container.activeProject.collectAsState()
    val crs by container.activeCrs.collectAsState()
    val scope = rememberCoroutineScope()
    val vertices = remember { mutableStateListOf<GridCoord>() }
    var polyName by remember { mutableStateOf("BIDANG_1") }
    var msg by remember { mutableStateOf("") }
    val area = remember(vertices.size) { AreaCalculator.computePolygon(vertices) }
    val liveGrid = if (fix.connected) container.computeLiveGrid(fix) else null

    SubScreenScaffold("Survei Luas Bidang", onBack) {
        SurveyCanvas(points = emptyList(), lines = emptyList(), liveGrid = liveGrid, areaPolygon = vertices, crs = crs, basemap = BasemapLayer.ESRI_SATELLITE, modifier = Modifier.fillMaxWidth().height(230.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("Simpul: ${vertices.size} titik", fontWeight = FontWeight.Bold)
                Text(String.format(Locale.US, "Luas: %.2f m²  |  %.4f Ha  |  %.2f Are", area.areaSqMeters, area.areaHectares, area.areaAres), fontWeight = FontWeight.Bold, color = TerraFixColors.PrimaryTeal)
                Text(String.format(Locale.US, "Keliling: %.2f m", area.perimeterMeters))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (liveGrid != null) {
                        vertices.add(liveGrid)
                        container.voiceEngine.announce(VoiceEvent.POINT_STORED)
                    } else msg = "Hubungkan alat / Simulator dulu."
                },
                modifier = Modifier.weight(1f)
            ) { Text("+ Tambah Sudut") }
            OutlinedButton(onClick = { if (vertices.isNotEmpty()) vertices.removeAt(vertices.lastIndex) }) { Text("Undo") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(polyName, { polyName = it }, label = { Text("Nama Poligon") }, modifier = Modifier.weight(1f))
            Button(onClick = {
                val p = proj ?: return@Button
                if (vertices.size >= 3) {
                    scope.launch {
                        container.projectRepo.saveLine(
                            LineArcEntity(projectId = p.id, name = polyName, isClosedPolygon = true, verticesSerialized = DxfCodec.serializeVertices(vertices))
                        )
                        msg = "Poligon $polyName disimpan ke Garis/Busur!"
                    }
                }
            }) { Text("Simpan") }
        }
        if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun PointStakeoutScreen(container: AppContainer, initialPointId: Long?, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val points by remember(proj?.id) { container.projectRepo.observePoints(proj?.id ?: 1L) }.collectAsState(emptyList())
    val fix by container.gnss.fixState.collectAsState()
    val crs by container.activeCrs.collectAsState()
    val scope = rememberCoroutineScope()
    var targetId by remember(initialPointId, points) { mutableStateOf(initialPointId ?: points.firstOrNull()?.id) }
    val target = points.firstOrNull { it.id == targetId }
    val liveGrid = if (fix.connected) container.computeLiveGrid(fix) else GridCoord(0.0, 0.0, 0.0)
    var msg by remember { mutableStateOf("") }

    val delta = remember(liveGrid, target) {
        if (target != null && fix.connected) {
            StakeoutGeometry.pointStakeout(liveGrid, GridCoord(target.north, target.east, target.elev), fix.headingDeg)
        } else null
    }
    LaunchedEffect(delta?.horizontalDist) {
        delta?.let { container.voiceEngine.playStakeoutProximity(it.horizontalDist) }
    }

    SubScreenScaffold("Stakeout Titik", onBack) {
        if (points.isEmpty()) {
            Text("Belum ada titik target. Tambahkan titik dulu di Proyek -> Daftar Titik.")
        } else {
            val haptic = LocalHapticFeedback.current
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                points.take(15).forEach { p ->
                    FilterChip(p.id == targetId, { targetId = p.id }, label = { Text(p.name) })
                }
            }
            if (target != null) {
                SurveyCanvas(
                    points = points, lines = emptyList(), liveGrid = if (fix.connected) liveGrid else null,
                    stakeTarget = GridCoord(target.north, target.east, target.elev),
                    crs = crs,
                    basemap = BasemapLayer.ESRI_SATELLITE,
                    modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp))
                )
                // Bullseye Radar
                Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(130.dp)) {
                        val r = size.minDimension / 2f - 4f
                        drawCircle(TerraFixColors.PrimaryTeal.copy(alpha = 0.25f), r, style = Stroke(2f))
                        drawCircle(TerraFixColors.PrimaryTeal.copy(alpha = 0.5f), r * 0.5f, style = Stroke(2f))
                        drawCircle(TerraFixColors.FixGreen, 6f, center)
                        delta?.let { d ->
                            val scale = (r / 2f).coerceAtLeast(10f)
                            val dx = (d.deltaE * scale).toFloat().coerceIn(-r, r)
                            val dy = -(d.deltaN * scale).toFloat().coerceIn(-r, r)
                            drawLine(TerraFixColors.AccentAmber, center, Offset(center.x + dx, center.y + dy), 4f)
                            drawCircle(TerraFixColors.AccentAmber, 8f, Offset(center.x + dx, center.y + dy))
                        }
                    }
                }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Target: ${target.name}", fontWeight = FontWeight.Bold)
                        if (delta != null) {
                            Text(String.format(Locale.US, "Jarak: %.3f m  |  Azimuth: %.1f°", delta.horizontalDist, delta.azimuthToTargetDeg), style = CoordMonoStyle, color = if (delta.horizontalDist <= 0.05) TerraFixColors.FixGreen else TerraFixColors.AccentAmber)
                            Text(String.format(Locale.US, "ΔN: %+.3fm (%s)  |  ΔE: %+.3fm (%s)", delta.deltaN, if (delta.deltaN >= 0) "Utara" else "Selatan", delta.deltaE, if (delta.deltaE >= 0) "Timur" else "Barat"))
                            Text(String.format(Locale.US, "Cut/Fill ΔZ: %+.3fm (%s)", delta.cutFillZ, if (delta.cutFillZ >= 0) "Timbun/Fill" else "Gali/Cut"))
                        } else {
                            Text("Hubungkan alat / Simulator untuk panduan real-time.")
                        }
                    }
                }
                Button(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch {
                        val res = storeMeasuredPoint(container, "${target.name}_STK", "STK", "STAKE")
                        msg = res.fold(onSuccess = { "As-Staked ${it.name} tersimpan!" }, onFailure = { it.message.orEmpty() })
                    }
                }, modifier = Modifier.fillMaxWidth().height(50.dp)) { Text("Simpan Hasil Stakeout", fontWeight = FontWeight.Bold) }
            }
        }
        if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun LineArcStakeoutScreen(container: AppContainer, initialLineId: Long?, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val lines by remember(proj?.id) { container.projectRepo.observeLines(proj?.id ?: 1L) }.collectAsState(emptyList())
    val fix by container.gnss.fixState.collectAsState()
    var lineId by remember(initialLineId, lines) { mutableStateOf(initialLineId ?: lines.firstOrNull()?.id) }
    val selected = lines.firstOrNull { it.id == lineId }
    val liveGrid = if (fix.connected) container.computeLiveGrid(fix) else null

    SubScreenScaffold("Stakeout Garis / Busur", onBack) {
        if (lines.isEmpty()) {
            Text("Belum ada garis/busur. Buat dulu di Proyek -> Garis / Busur.")
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                lines.take(15).forEach { l -> FilterChip(l.id == lineId, { lineId = l.id }, label = { Text(l.name) }) }
            }
            selected?.let { l ->
                val verts = remember(l.verticesSerialized) { DxfCodec.parseVertices(l.verticesSerialized) }
                SurveyCanvas(points = emptyList(), lines = listOf(l), liveGrid = liveGrid, modifier = Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(16.dp)))
                if (verts.size >= 2 && liveGrid != null) {
                    val d = if (l.isArc && verts.size >= 3) {
                        StakeoutGeometry.arcStakeout(liveGrid, verts[0], verts[1], verts[2])
                    } else {
                        StakeoutGeometry.lineStakeout(liveGrid, verts.first(), verts.last())
                    }
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(String.format(Locale.US, "Station (STA): %.3f m", d.station), style = CoordMonoStyle)
                            Text(String.format(Locale.US, "Offset: %.3f m (%s)", kotlin.math.abs(d.offsetRight), if (d.offsetRight >= 0) "Kanan" else "Kiri"), fontWeight = FontWeight.Bold)
                            Text(String.format(Locale.US, "Cut/Fill ΔZ: %+.3f m", d.cutFillZ))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SiteCalibrationScreen(container: AppContainer, onBack: () -> Unit) {
    val fix by container.gnss.fixState.collectAsState()
    val crs by container.activeCrs.collectAsState()
    val proj by container.activeProject.collectAsState()
    val scope = rememberCoroutineScope()
    val pairs = remember { mutableStateListOf<CalibrationPair>() }
    var bmName by remember { mutableStateOf("BM1") }
    var bmN by remember { mutableStateOf("") }
    var bmE by remember { mutableStateOf("") }
    var bmZ by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<CalibrationResult?>(null) }
    var msg by remember { mutableStateOf("") }

    SubScreenScaffold("Kalibrasi Lokasi (Multi-BM)", onBack) {
        Text("Tambahkan minimal 3–4 pasangan titik (WGS84 terukur ↔ BM lokal) untuk kalibrasi 4-param horizontal + bidang miring vertikal.")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(bmName, { bmName = it }, label = { Text("Nama") }, modifier = Modifier.weight(1f))
            OutlinedTextField(bmN, { bmN = it }, label = { Text("BM North") }, modifier = Modifier.weight(1.5f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(bmE, { bmE = it }, label = { Text("BM East") }, modifier = Modifier.weight(1f))
            OutlinedTextField(bmZ, { bmZ = it }, label = { Text("BM Elev") }, modifier = Modifier.weight(1f))
        }
        Button(onClick = {
            val n = bmN.toDoubleOrNull() ?: return@Button
            val e = bmE.toDoubleOrNull() ?: return@Button
            val z = bmZ.toDoubleOrNull() ?: 0.0
            pairs.add(CalibrationPair(bmName, GeodeticCoord(fix.latDeg, fix.lonDeg, fix.ellipHeight), GridCoord(n, e, z)))
            bmName = "BM${pairs.size + 1}"; bmN = ""; bmE = ""; bmZ = ""
        }, modifier = Modifier.fillMaxWidth()) { Text("+ Tambah Pasangan BM dari Posisi GNSS Saat Ini (${pairs.size})") }

        if (pairs.isNotEmpty()) {
            Button(onClick = { result = GeodesyEngine.solveSiteCalibration(pairs, crs, container.activeGeoidModel.value) }, modifier = Modifier.fillMaxWidth()) {
                Text("Hitung Parameter & Residual")
            }
        }
        result?.let { r ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(String.format(Locale.US, "RMS H: %.4f m | RMS V: %.4f m | Skala: %.7f", r.rmsH, r.rmsV, r.horizontalCal.scale), fontWeight = FontWeight.Bold)
                    r.residuals.forEach { res ->
                        Text(String.format(Locale.US, "• %s: dN=%+.3f dE=%+.3f dH=%+.3f (Hz=%.3fm)", res.name, res.dN, res.dE, res.dH, res.dHz), fontSize = 11.sp)
                    }
                    Button(onClick = {
                        val p = proj ?: return@Button
                        scope.launch {
                            container.projectRepo.updateProjectCrsAndRecompute(p.id, crs.copy(horizontalCal = r.horizontalCal, verticalCal = r.verticalCal))
                            msg = "Kalibrasi lokasi diterapkan & semua titik ukur dihitung ulang!"
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Terapkan ke Proyek") }
                }
            }
        }
        if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun BaseCorsShiftScreen(container: AppContainer, isCors: Boolean, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val fix by container.gnss.fixState.collectAsState()
    val crs by container.activeCrs.collectAsState()
    val scope = rememberCoroutineScope()
    var dx by remember { mutableStateOf("0.0") }
    var dy by remember { mutableStateOf("0.0") }
    var dz by remember { mutableStateOf("0.0") }
    var msg by remember { mutableStateOf("") }

    SubScreenScaffold(if (isCors) "Geser CORS (CORS Shift)" else "Geser Base (Base Shift)", onBack) {
        Text("Masukkan pergeseran ECEF (ΔX, ΔY, ΔZ dalam meter) untuk ${if (isCors) "CORS proyek aktif" else "sesi Base aktif (${fix.baseStationId.ifEmpty { "GLOBAL" }})"}. Semua titik ukur GNSS akan dihitung ulang dinamis.")
        OutlinedTextField(dx, { dx = it }, label = { Text("ΔX (m)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(dy, { dy = it }, label = { Text("ΔY (m)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(dz, { dz = it }, label = { Text("ΔZ (m)") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            val p = proj ?: return@Button
            val shift = EcefCoord(dx.toDoubleOrNull() ?: 0.0, dy.toDoubleOrNull() ?: 0.0, dz.toDoubleOrNull() ?: 0.0)
            scope.launch {
                if (isCors) {
                    container.projectRepo.updateCorsShiftAndRecompute(p.id, shift, container.activeGeoidModel.value)
                    msg = "CORS Shift diterapkan & titik ukur dihitung ulang."
                } else {
                    container.projectRepo.upsertBaseShiftAndRecompute(
                        BaseSessionEntity(
                            sessionId = fix.baseStationId.ifEmpty { "GLOBAL" },
                            projectId = p.id,
                            baseStationId = fix.baseStationId.ifEmpty { "GLOBAL" },
                            shiftX = shift.x, shiftY = shift.y, shiftZ = shift.z
                        ),
                        container.activeGeoidModel.value
                    )
                    msg = "Base Shift diterapkan & titik ukur dihitung ulang."
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Terapkan Shift") }
        if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary)
    }
}
