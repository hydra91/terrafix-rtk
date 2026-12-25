package id.terrafix.rtk.ui.survey

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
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
import id.terrafix.rtk.MapFocusRequest
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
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

private fun compassDirection(from: GridCoord, to: GridCoord): String {
    val dN = to.north - from.north
    val dE = to.east - from.east
    val az = (Math.toDegrees(atan2(dE, dN)) + 360.0) % 360.0
    val dirs = listOf("Utara", "Timur Laut", "Timur", "Tenggara", "Selatan", "Barat Daya", "Barat", "Barat Laut")
    return dirs[((az + 22.5) / 45.0).toInt() % 8]
}

private fun formatDistAndDir(from: GridCoord?, to: GridCoord): String {
    if (from == null || (from.north == 0.0 && from.east == 0.0)) return ""
    val d = hypot(to.north - from.north, to.east - from.east)
    val dTxt = if (d >= 1000.0) String.format(Locale.US, "%.2f km", d / 1000.0) else String.format(Locale.US, "%.1f m", d)
    return "$dTxt • ${compassDirection(from, to)}"
}

private fun fitCoordsRequest(coords: List<GridCoord>, label: String): MapFocusRequest? {
    val valid = coords.filter { it.north.isFinite() && it.east.isFinite() && (it.north != 0.0 || it.east != 0.0) }
    if (valid.isEmpty()) return null
    val minN = valid.minOf { it.north }
    val maxN = valid.maxOf { it.north }
    val minE = valid.minOf { it.east }
    val maxE = valid.maxOf { it.east }
    val span = max(maxN - minN, maxE - minE).coerceAtLeast(25.0)
    return MapFocusRequest(
        center = GridCoord((minN + maxN) / 2.0, (minE + maxE) / 2.0, valid.map { it.elev }.average()),
        spanMeters = span * 1.25,
        label = label,
        seq = System.currentTimeMillis()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapSurveyScreen(container: AppContainer, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val points by remember(proj?.id) { container.projectRepo.observePoints(proj?.id ?: 1L) }.collectAsState(emptyList())
    val lines by remember(proj?.id) { container.projectRepo.observeLines(proj?.id ?: 1L) }.collectAsState(emptyList())
    val dxf by container.activeDxfOverlay.collectAsState()
    val focusReq by container.mapFocusRequest.collectAsState()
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
    var showTrackerSheet by remember { mutableStateOf(false) }
    var trackerSearch by remember { mutableStateOf("") }
    var trackedTarget by remember(focusReq?.seq) { mutableStateOf(focusReq?.center) }
    var trackedLabel by remember(focusReq?.seq) { mutableStateOf(focusReq?.label.orEmpty()) }

    val liveGrid = remember(fix, s.poleHeightMeters, s.apcOffsetMeters, s.receiverReducedHeight) {
        if (fix.connected) container.computeLiveGrid(fix) else null
    }
    val parsedLines = remember(lines) { MapViewportMath.parseLines(lines) }
    val diagnosticCenter = trackedTarget ?: liveGrid ?: parsedLines.firstOrNull()?.center
    val crsWarning = remember(diagnosticCenter, crs) {
        diagnosticCenter?.let { MapViewportMath.diagnoseCrsMismatch(it, crs) }
    }
    val trackedWgs = remember(trackedTarget, crs) {
        trackedTarget?.let { runCatching { GeodesyEngine.gridToWgs84(it, crs) }.getOrNull() }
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
                actions = {
                    TextButton(onClick = { showTrackerSheet = true }) {
                        Icon(Icons.Default.Search, contentDescription = "Lacak Peta", tint = visuals.headerFg, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Lacak", color = visuals.headerFg, fontWeight = FontWeight.Bold)
                    }
                },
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
                trackTarget = trackedTarget,
                focusRequest = focusReq,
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
                if (trackedTarget != null && trackedLabel.isNotEmpty()) {
                    val distInfo = formatDistAndDir(liveGrid, trackedTarget!!)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xEC083344),
                        border = BorderStroke(1.dp, Color(0xFF06B6D4))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(Modifier.weight(1f, fill = false)) {
                                Text("Lacak: $trackedLabel", color = Color(0xFF67E8F9), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                if (distInfo.isNotEmpty()) {
                                    Text("Jarak dari alat: $distInfo", color = Color.White, fontSize = 11.sp)
                                } else if (trackedWgs != null) {
                                    Text(
                                        String.format(Locale.US, "WGS84: %.5f°, %.5f°", trackedWgs.latDeg, trackedWgs.lonDeg),
                                        color = Color.White.copy(alpha = 0.9f),
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            IconButton(
                                onClick = { trackedTarget = null; trackedLabel = "" },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Tutup Lacak", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                if (crsWarning != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xF078350F),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B))
                    ) {
                        Text(
                            "⚠ $crsWarning",
                            color = Color(0xFFFEF3C7),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                val chipBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                val chipFg = MaterialTheme.colorScheme.onSurface
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = { showTrackerSheet = true },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp), tint = visuals.accentPrimary) },
                        label = { Text("Lacak Bidang/Titik", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = chipBg,
                            labelColor = chipFg
                        )
                    )
                    FilterChip(
                        selected = !s.requireFixedOnly,
                        onClick = { scope.launch { container.settingsRepo.update { it.copy(requireFixedOnly = !it.requireFixedOnly) } } },
                        label = { Text(if (s.requireFixedOnly) "Mode: Wajib FIXED" else "Mode: Boleh FLOAT/SINGLE", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = chipBg,
                            labelColor = chipFg,
                            selectedContainerColor = TerraFixColors.FloatAmber,
                            selectedLabelColor = Color.Black
                        )
                    )
                    BasemapLayer.entries.forEach { layer ->
                        FilterChip(
                            selected = basemap == layer,
                            onClick = { basemap = layer },
                            label = { Text(layer.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = chipBg,
                                labelColor = chipFg,
                                selectedContainerColor = visuals.accentPrimary,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
            }
            FloatingActionButton(
                onClick = {
                    trackedTarget = null
                    trackedLabel = ""
                    recenterCount++
                },
                modifier = Modifier.align(Alignment.BottomStart).padding(16.dp).size(48.dp),
                containerColor = visuals.headerBg,
                contentColor = visuals.headerFg
            ) { Icon(Icons.Default.MyLocation, contentDescription = "Pusatkan ke Alat") }
        }
    }

    if (showTrackerSheet) {
        AlertDialog(
            onDismissRequest = { showTrackerSheet = false },
            title = { Text("Lacak Peta (Bidang & Titik)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Quick 1-tap camera jumps
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                trackedTarget = null; trackedLabel = ""
                                recenterCount++
                                showTrackerSheet = false
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) { Text("Posisi Alat", fontSize = 11.sp, maxLines = 1) }
                        OutlinedButton(
                            onClick = {
                                val dxfCoords = buildList {
                                    dxf?.points?.forEach { add(GridCoord(it.north, it.east, it.elev)) }
                                    dxf?.lines?.forEach { add(it.start); add(it.end) }
                                    dxf?.polylines?.forEach { addAll(it.vertices) }
                                    if (isEmpty()) parsedLines.forEach { addAll(it.vertices) }
                                }
                                fitCoordsRequest(dxfCoords, "Bidang Impor")?.let { req ->
                                    container.mapFocusRequest.value = req
                                    trackedTarget = req.center; trackedLabel = req.label
                                } ?: run { feedback = "Belum ada bidang DXF/garis di proyek ini." }
                                showTrackerSheet = false
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) { Text("Bidang Impor", fontSize = 11.sp, maxLines = 1) }
                        OutlinedButton(
                            onClick = {
                                val all = buildList {
                                    points.forEach { add(GridCoord(it.north, it.east, it.elev)) }
                                    parsedLines.forEach { addAll(it.vertices) }
                                    dxf?.polylines?.forEach { addAll(it.vertices) }
                                }
                                fitCoordsRequest(all, "Semua Data (${points.size} titik, ${lines.size} bidang)")?.let { req ->
                                    container.mapFocusRequest.value = req
                                    trackedTarget = req.center; trackedLabel = req.label
                                }
                                showTrackerSheet = false
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) { Text("Semua", fontSize = 11.sp, maxLines = 1) }
                    }

                    OutlinedTextField(
                        value = trackerSearch,
                        onValueChange = { trackerSearch = it },
                        label = { Text("Cari bidang, garis, atau titik...") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    val matchLines = remember(parsedLines, trackerSearch) {
                        parsedLines.filter { trackerSearch.isBlank() || it.name.contains(trackerSearch, true) || it.layerName.contains(trackerSearch, true) }
                    }
                    val matchPts = remember(points, trackerSearch) {
                        points.filter { trackerSearch.isBlank() || it.name.contains(trackerSearch, true) || it.code.contains(trackerSearch, true) }.take(60)
                    }
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 310.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (matchLines.isNotEmpty()) {
                            item {
                                Text("Bidang & Garis (${matchLines.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                            }
                            items(matchLines, key = { "L_${it.id}_${it.name}" }) { pl ->
                                val dist = formatDistAndDir(liveGrid, pl.center)
                                Card(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        container.mapFocusRequest.value = MapFocusRequest(
                                            center = pl.center,
                                            spanMeters = pl.spanMeters * 1.25,
                                            label = pl.name,
                                            seq = System.currentTimeMillis()
                                        )
                                        trackedTarget = pl.center; trackedLabel = pl.name
                                        showTrackerSheet = false
                                    }
                                ) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text("📐 ${pl.name} (${pl.vertices.size} simpul)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text(
                                            "Layer: ${pl.layerName}" + if (dist.isNotEmpty()) " • $dist" else "",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (matchPts.isNotEmpty()) {
                            item {
                                Text("Titik Lapangan & Impor (${matchPts.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                            }
                            items(matchPts, key = { "P_${it.id}_${it.name}" }) { p ->
                                val g = GridCoord(p.north, p.east, p.elev)
                                val dist = formatDistAndDir(liveGrid, g)
                                Card(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        container.mapFocusRequest.value = MapFocusRequest(g, spanMeters = 35.0, label = p.name, seq = System.currentTimeMillis())
                                        trackedTarget = g; trackedLabel = p.name
                                        showTrackerSheet = false
                                    }
                                ) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text("📍 ${p.name} [${p.code.ifEmpty { p.fixQuality }}]", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text(
                                            String.format(Locale.US, "N:%.2f E:%.2f", p.north, p.east) + if (dist.isNotEmpty()) " • $dist" else "",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (matchLines.isEmpty() && matchPts.isEmpty()) {
                            item { Text("Belum ada bidang atau titik yang cocok.", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTrackerSheet = false }) { Text("Tutup") } }
        )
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

private data class StakeoutTargetItem(
    val key: String,
    val name: String,
    val meta: String,
    val badge: String,
    val badgeColor: Color,
    val group: String, // ALAT | IMPOR | SUDUT
    val coord: GridCoord
)

@Composable
fun PointStakeoutScreen(
    container: AppContainer,
    initialPointId: Long? = null,
    initialCoord: GridCoord? = null,
    initialLabel: String? = null,
    onBack: () -> Unit
) {
    val proj by container.activeProject.collectAsState()
    val points by remember(proj?.id) { container.projectRepo.observePoints(proj?.id ?: 1L) }.collectAsState(emptyList())
    val lines by remember(proj?.id) { container.projectRepo.observeLines(proj?.id ?: 1L) }.collectAsState(emptyList())
    val fix by container.gnss.fixState.collectAsState()
    val crs by container.activeCrs.collectAsState()
    val scope = rememberCoroutineScope()

    val parsedLines = remember(lines) { MapViewportMath.parseLines(lines) }
    val parcelCorners = remember(parsedLines) { MapViewportMath.extractUniqueParcelCorners(parsedLines) }

    val allTargets = remember(points, parcelCorners, initialCoord, initialLabel) {
        val list = mutableListOf<StakeoutTargetItem>()
        points.forEach { p ->
            val origin = MapViewportMath.classifyPointOrigin(p)
            val (group, badge, col) = when (origin) {
                PointOrigin.MEASURED_GNSS -> Triple("ALAT", "ALAT", TerraFixColors.FixGreen)
                PointOrigin.IMPORTED -> Triple("IMPOR", "IMPOR", Color(0xFF2563EB))
                PointOrigin.MANUAL -> Triple("IMPOR", "INPUT", Color(0xFF7C3AED))
            }
            list += StakeoutTargetItem(
                key = "PT_${p.id}",
                name = p.name,
                meta = "${p.code.ifEmpty { p.pointType }} • ${p.fixQuality}",
                badge = badge,
                badgeColor = col,
                group = group,
                coord = GridCoord(p.north, p.east, p.elev)
            )
        }
        val hasSavedCorners = points.any { it.code == "DXF_SUDUT" }
        parcelCorners.forEach { c ->
            if (!hasSavedCorners) {
                list += StakeoutTargetItem(
                    key = c.idKey,
                    name = c.name,
                    meta = "Sudut ${c.parcelName} • Layer ${c.layerName}",
                    badge = "BIDANG",
                    badgeColor = Color(0xFF0F766E),
                    group = "SUDUT",
                    coord = c.coord
                )
            }
        }
        if (initialCoord != null && list.none { it.name == initialLabel }) {
            list.add(
                0,
                StakeoutTargetItem(
                    key = "INIT_COORD",
                    name = initialLabel ?: "Target Bidang",
                    meta = "Titik Bidang Impor",
                    badge = "BIDANG",
                    badgeColor = Color(0xFF0F766E),
                    group = "SUDUT",
                    coord = initialCoord
                )
            )
        }
        list
    }

    val alatCount = remember(allTargets) { allTargets.count { it.group == "ALAT" } }
    val imporCount = remember(allTargets) { allTargets.count { it.group == "IMPOR" } }
    val sudutCount = remember(allTargets) { allTargets.count { it.group == "SUDUT" } }

    var selectedKey by remember(initialPointId, initialLabel, proj?.id) {
        mutableStateOf(
            when {
                initialPointId != null -> "PT_$initialPointId"
                initialCoord != null -> allTargets.firstOrNull { it.name == initialLabel }?.key ?: "INIT_COORD"
                else -> null
            }
        )
    }
    LaunchedEffect(allTargets) {
        if (selectedKey == null || allTargets.none { it.key == selectedKey }) {
            selectedKey = when {
                initialPointId != null && allTargets.any { it.key == "PT_$initialPointId" } -> "PT_$initialPointId"
                initialLabel != null && allTargets.any { it.name == initialLabel } -> allTargets.first { it.name == initialLabel }.key
                else -> allTargets.firstOrNull()?.key
            }
        }
    }

    val targetIdx = allTargets.indexOfFirst { it.key == selectedKey }
    val target = allTargets.getOrNull(targetIdx)
    val liveGrid = if (fix.connected) container.computeLiveGrid(fix) else GridCoord(0.0, 0.0, 0.0)
    var msg by remember { mutableStateOf("") }
    var showPointListDialog by remember { mutableStateOf(false) }
    var pointSearch by remember { mutableStateOf("") }
    var pickerTab by remember { mutableStateOf("ALL") } // ALL | ALAT | IMPOR | SUDUT

    val targetCoord = target?.coord
    val targetWgs = remember(targetCoord, crs) {
        targetCoord?.let { runCatching { GeodesyEngine.gridToWgs84(it, crs) }.getOrNull() }
    }
    val targetCrsWarn = remember(targetCoord, crs) {
        targetCoord?.let { MapViewportMath.diagnoseCrsMismatch(it, crs) }
    }
    val stakeFocus = remember(target?.key) {
        targetCoord?.let { MapFocusRequest(center = it, spanMeters = 45.0, label = target?.name.orEmpty(), seq = target?.key.hashCode().toLong()) }
    }

    val delta = remember(liveGrid, target) {
        if (target != null && fix.connected) {
            StakeoutGeometry.pointStakeout(liveGrid, target.coord, fix.headingDeg)
        } else null
    }
    LaunchedEffect(delta?.horizontalDist) {
        delta?.let { container.voiceEngine.playStakeoutProximity(it.horizontalDist) }
    }

    SubScreenScaffold("Stakeout Titik", onBack) {
        // Active project context & point list launcher
        Card(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Proyek Aktif: ${proj?.name ?: "Proyek_Default"}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(
                        "CRS: ${crs.id} • Alat: $alatCount | Impor: $imporCount | Sudut Bidang: $sudutCount",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { showPointListDialog = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Pilih / Cek Titik", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (allTargets.isEmpty()) {
            Text("Belum ada titik atau bidang impor di proyek aktif (${proj?.name ?: "-"}). Ukur titik dulu atau impor DXF/CSV/KML.")
        } else {
            val haptic = LocalHapticFeedback.current
            // Prev / Select Target / Next bar for active project points & DXF corners
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    enabled = targetIdx > 0,
                    onClick = { selectedKey = allTargets[targetIdx - 1].key },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) { Text("◀") }
                Button(
                    onClick = { showPointListDialog = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        if (target != null) "[${target.badge}] ${target.name} (${targetIdx + 1}/${allTargets.size})" else "Pilih Titik Target",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    enabled = targetIdx in 0 until allTargets.lastIndex,
                    onClick = { selectedKey = allTargets[targetIdx + 1].key },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) { Text("▶") }
            }

            if (target != null && targetCoord != null) {
                if (targetCrsWarn != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xF078350F),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "⚠ $targetCrsWarn",
                            color = Color(0xFFFEF3C7),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                SurveyCanvas(
                    points = points,
                    lines = lines,
                    liveGrid = if (fix.connected) liveGrid else null,
                    stakeTarget = targetCoord,
                    focusRequest = if (!fix.connected) stakeFocus else null,
                    crs = crs,
                    basemap = BasemapLayer.ESRI_SATELLITE,
                    modifier = Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(16.dp))
                )
                // Bullseye Radar
                Box(Modifier.fillMaxWidth().height(132.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(124.dp)) {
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
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(shape = RoundedCornerShape(6.dp), color = target.badgeColor.copy(alpha = 0.16f)) {
                                Text(target.badge, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = target.badgeColor, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                            Text("Target: ${target.name} (${target.meta})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Text(
                            String.format(Locale.US, "N: %.3f  E: %.3f  Z: %.3f", targetCoord.north, targetCoord.east, targetCoord.elev),
                            style = CoordMonoStyle,
                            fontSize = 12.sp
                        )
                        targetWgs?.let { w ->
                            Text(
                                String.format(Locale.US, "WGS84: %.6f°, %.6f°", w.latDeg, w.lonDeg),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        if (delta != null) {
                            Text(String.format(Locale.US, "Jarak: %.3f m  |  Azimuth: %.1f°", delta.horizontalDist, delta.azimuthToTargetDeg), style = CoordMonoStyle, color = if (delta.horizontalDist <= 0.05) TerraFixColors.FixGreen else TerraFixColors.AccentAmber)
                            Text(String.format(Locale.US, "ΔN: %+.3fm (%s)  |  ΔE: %+.3fm (%s)", delta.deltaN, if (delta.deltaN >= 0) "Utara" else "Selatan", delta.deltaE, if (delta.deltaE >= 0) "Timur" else "Barat"))
                            Text(String.format(Locale.US, "Cut/Fill ΔZ: %+.3fm (%s)", delta.cutFillZ, if (delta.cutFillZ >= 0) "Timbun/Fill" else "Gali/Cut"))
                        } else {
                            Text("Hubungkan alat / Simulator untuk panduan real-time.", fontSize = 12.sp)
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

    if (showPointListDialog) {
        val matchedItems = remember(allTargets, pickerTab, pointSearch) {
            allTargets.filter { item ->
                val tabOk = pickerTab == "ALL" || item.group == pickerTab
                val searchOk = pointSearch.isBlank() ||
                    item.name.contains(pointSearch, true) ||
                    item.meta.contains(pointSearch, true)
                tabOk && searchOk
            }
        }
        AlertDialog(
            onDismissRequest = { showPointListDialog = false },
            title = {
                Column {
                    Text("Pilih Target Stakeout (${allTargets.size})", fontWeight = FontWeight.Bold)
                    Text("${proj?.name ?: "-"} • CRS: ${crs.id}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(pickerTab == "ALL", { pickerTab = "ALL" }, label = { Text("Semua (${allTargets.size})", fontSize = 11.sp) })
                        FilterChip(pickerTab == "ALAT", { pickerTab = "ALAT" }, label = { Text("Titik Alat ($alatCount)", fontSize = 11.sp) })
                        FilterChip(pickerTab == "IMPOR", { pickerTab = "IMPOR" }, label = { Text("Titik Impor ($imporCount)", fontSize = 11.sp) })
                        if (sudutCount > 0) {
                            FilterChip(pickerTab == "SUDUT", { pickerTab = "SUDUT" }, label = { Text("Sudut Bidang ($sudutCount)", fontSize = 11.sp) })
                        }
                    }
                    OutlinedTextField(
                        value = pointSearch,
                        onValueChange = { pointSearch = it },
                        label = { Text("Cari nama titik / bidang / kode...") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (matchedItems.isEmpty()) {
                        Text("Tidak ada titik yang cocok di kategori ini.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 330.dp).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(matchedItems, key = { it.key }) { item ->
                                val isSel = item.key == selectedKey
                                val wgs = remember(item.key, crs.id) {
                                    runCatching { GeodesyEngine.gridToWgs84(item.coord, crs) }.getOrNull()
                                }
                                val dist = if (fix.connected) formatDistAndDir(liveGrid, item.coord) else ""
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSel) TerraFixColors.PrimaryTeal.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface
                                    ),
                                    border = if (isSel) BorderStroke(1.dp, TerraFixColors.PrimaryTeal) else null,
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        selectedKey = item.key
                                        showPointListDialog = false
                                    }
                                ) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Surface(shape = RoundedCornerShape(6.dp), color = item.badgeColor.copy(alpha = 0.16f)) {
                                                Text(item.badge, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = item.badgeColor, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                                            }
                                            Text(
                                                item.name + if (isSel) " ✓" else "",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (dist.isNotEmpty()) {
                                                Text(dist, fontSize = 10.sp, color = TerraFixColors.PrimaryTeal, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                        Text(
                                            String.format(Locale.US, "N: %.3f  E: %.3f  Z: %.3f", item.coord.north, item.coord.east, item.coord.elev),
                                            style = CoordMonoStyle,
                                            fontSize = 11.sp
                                        )
                                        wgs?.let { w ->
                                            Text(
                                                String.format(Locale.US, "WGS84: %.6f°, %.6f° • %s", w.latDeg, w.lonDeg, item.meta),
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPointListDialog = false }) { Text("Tutup") } }
        )
    }
}

@Composable
fun LineArcStakeoutScreen(container: AppContainer, initialLineId: Long?, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val lines by remember(proj?.id) { container.projectRepo.observeLines(proj?.id ?: 1L) }.collectAsState(emptyList())
    val fix by container.gnss.fixState.collectAsState()
    val crs by container.activeCrs.collectAsState()
    val parsedLines = remember(lines) { MapViewportMath.parseLines(lines) }
    var lineId by remember(initialLineId, proj?.id) { mutableStateOf(initialLineId) }
    LaunchedEffect(parsedLines) {
        if (lineId == null || parsedLines.none { it.id == lineId }) {
            lineId = initialLineId?.takeIf { id -> parsedLines.any { it.id == id } } ?: parsedLines.firstOrNull()?.id
        }
    }
    val selectedIdx = parsedLines.indexOfFirst { it.id == lineId }
    val selectedParsed = parsedLines.getOrNull(selectedIdx)
    val selectedRaw = lines.firstOrNull { it.id == lineId }
    val segments = remember(selectedParsed) { selectedParsed?.let { MapViewportMath.parcelSegments(it) } ?: emptyList() }
    var segIdx by remember(lineId) { mutableStateOf(0) }
    val activeSeg = segments.getOrNull(segIdx.coerceIn(0, (segments.size - 1).coerceAtLeast(0)))
    val liveGrid = if (fix.connected) container.computeLiveGrid(fix) else null
    var showLinePicker by remember { mutableStateOf(false) }
    var lineSearch by remember { mutableStateOf("") }

    SubScreenScaffold("Stakeout Garis / Bidang", onBack) {
        Card(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Proyek Aktif: ${proj?.name ?: "Proyek_Default"}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("CRS: ${crs.id} • ${parsedLines.size} bidang / garis impor", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(
                    onClick = { showLinePicker = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Pilih Bidang", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (parsedLines.isEmpty()) {
            Text("Belum ada garis atau bidang impor. Impor DXF/KML atau buat garis dulu di Proyek -> Garis / Busur.")
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    enabled = selectedIdx > 0,
                    onClick = { lineId = parsedLines[selectedIdx - 1].id },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) { Text("◀") }
                Button(
                    onClick = { showLinePicker = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        if (selectedParsed != null) "${selectedParsed.name} (${selectedIdx + 1}/${parsedLines.size})" else "Pilih Bidang / Garis",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    enabled = selectedIdx in 0 until parsedLines.lastIndex,
                    onClick = { lineId = parsedLines[selectedIdx + 1].id },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) { Text("▶") }
            }

            if (selectedParsed != null && selectedRaw != null) {
                if (segments.size > 1) {
                    Text("Pilih Sisi / Batas Bidang (${segments.size} sisi):", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        segments.forEachIndexed { idx, seg ->
                            FilterChip(
                                selected = segIdx == idx,
                                onClick = { segIdx = idx },
                                label = { Text("${seg.label} (${String.format(Locale.US, "%.1fm", seg.lengthMeters)})", fontSize = 11.sp) }
                            )
                        }
                    }
                }
                val focusReq = remember(selectedParsed.id) {
                    MapFocusRequest(selectedParsed.center, spanMeters = selectedParsed.spanMeters * 1.3, label = selectedParsed.name, seq = selectedParsed.id)
                }
                SurveyCanvas(
                    points = emptyList(),
                    lines = listOf(selectedRaw),
                    liveGrid = liveGrid,
                    stakeTarget = activeSeg?.end,
                    focusRequest = focusReq,
                    crs = crs,
                    basemap = BasemapLayer.ESRI_SATELLITE,
                    modifier = Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(16.dp))
                )
                activeSeg?.let { seg ->
                    val wgsStart = remember(seg, crs.id) { runCatching { GeodesyEngine.gridToWgs84(seg.start, crs) }.getOrNull() }
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("${selectedParsed.name} • ${seg.label} (Panjang ${String.format(Locale.US, "%.3f m", seg.lengthMeters)})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(String.format(Locale.US, "Awal : N %.3f  E %.3f", seg.start.north, seg.start.east), style = CoordMonoStyle, fontSize = 11.sp)
                            Text(String.format(Locale.US, "Akhir: N %.3f  E %.3f", seg.end.north, seg.end.east), style = CoordMonoStyle, fontSize = 11.sp)
                            wgsStart?.let { w ->
                                Text(String.format(Locale.US, "WGS84 Awal: %.6f°, %.6f°", w.latDeg, w.lonDeg), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (liveGrid != null) {
                                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                                val d = if (selectedRaw.isArc && selectedParsed.vertices.size >= 3) {
                                    StakeoutGeometry.arcStakeout(liveGrid, selectedParsed.vertices[0], selectedParsed.vertices[1], selectedParsed.vertices[2])
                                } else {
                                    StakeoutGeometry.lineStakeout(liveGrid, seg.start, seg.end)
                                }
                                Text(String.format(Locale.US, "Station (STA): %.3f m", d.station), style = CoordMonoStyle)
                                Text(String.format(Locale.US, "Offset: %.3f m (%s)", kotlin.math.abs(d.offsetRight), if (d.offsetRight >= 0) "Kanan" else "Kiri"), fontWeight = FontWeight.Bold, color = TerraFixColors.AccentAmber)
                                Text(String.format(Locale.US, "Cut/Fill ΔZ: %+.3f m", d.cutFillZ))
                            } else {
                                Text("Hubungkan alat / Simulator untuk panduan STA & Offset real-time.", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLinePicker) {
        val matched = remember(parsedLines, lineSearch) {
            parsedLines.filter { lineSearch.isBlank() || it.name.contains(lineSearch, true) || it.layerName.contains(lineSearch, true) }
        }
        AlertDialog(
            onDismissRequest = { showLinePicker = false },
            title = { Text("Pilih Bidang / Garis (${parsedLines.size})", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = lineSearch,
                        onValueChange = { lineSearch = it },
                        label = { Text("Cari nama bidang / layer...") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 330.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(matched, key = { it.id }) { pl ->
                            val isSel = pl.id == lineId
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSel) TerraFixColors.PrimaryTeal.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    lineId = pl.id
                                    showLinePicker = false
                                }
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("📐 ${pl.name} (${pl.vertices.size} simpul)" + if (isSel) " ✓" else "", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(
                                        String.format(Locale.US, "Pusat: N %.2f  E %.2f • Layer: %s", pl.center.north, pl.center.east, pl.layerName),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLinePicker = false }) { Text("Tutup") } }
        )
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
