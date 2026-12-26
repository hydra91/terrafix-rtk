package id.terrafix.rtk.ui.shell

import android.content.Intent
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import id.terrafix.rtk.AppContainer
import id.terrafix.rtk.R
import id.terrafix.rtk.core.gnss.VoiceMode
import id.terrafix.rtk.core.gnss.VoicePack
import id.terrafix.rtk.core.io.BackupManager
import id.terrafix.rtk.core.io.DeploymentSnapshot
import id.terrafix.rtk.ui.theme.AppLanguage
import id.terrafix.rtk.ui.theme.ThemeMode
import id.terrafix.rtk.ui.theme.ThemeStyle
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScreenScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val visuals = id.terrafix.rtk.ui.theme.LocalTerraFixVisuals.current
    Box(Modifier.fillMaxSize()) {
        ThemedBackground(Modifier.fillMaxSize())
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Text(
                                title,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = visuals.headerBg,
                            titleContentColor = visuals.headerFg,
                            navigationIconContentColor = visuals.headerFg
                        )
                    )
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = if (visuals.isDark) Color(0x33FFFFFF) else Color(0x220F172A)
                    )
                }
            }
        ) { pad ->
            Column(
                modifier = Modifier
                    .padding(pad)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}

@Composable
fun SoftwareSettingsScreen(container: AppContainer, onBack: () -> Unit) {
    val s by container.activeSettings.collectAsState()
    val scope = rememberCoroutineScope()
    var opName by remember(s.operatorName) { mutableStateOf(s.operatorName) }
    var prefix by remember(s.pointPrefix) { mutableStateOf(s.pointPrefix) }
    var maxHrms by remember(s.maxHrms) { mutableStateOf(s.maxHrms.toString()) }
    var maxVrms by remember(s.maxVrms) { mutableStateOf(s.maxVrms.toString()) }
    var maxPdop by remember(s.maxPdop) { mutableStateOf(s.maxPdop.toString()) }

    SubScreenScaffold("Pengaturan Aplikasi", onBack) {
        OutlinedTextField(opName, { opName = it }, label = { Text("Nama Operator") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(prefix, { prefix = it }, label = { Text("Prefix Nama Titik (auto-increment)") }, modifier = Modifier.fillMaxWidth())
        Text("Bahasa / Language", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(s.language == AppLanguage.ID, { scope.launch { container.settingsRepo.update { it.copy(language = AppLanguage.ID) } } }, label = { Text("Bahasa Indonesia") })
            FilterChip(s.language == AppLanguage.EN, { scope.launch { container.settingsRepo.update { it.copy(language = AppLanguage.EN) } } }, label = { Text("English") })
        }
        Text("Urutan Koordinat", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("N,E,Z", "E,N,Z", "LAT,LON,H").forEach { ord ->
                FilterChip(s.coordOrder == ord, { scope.launch { container.settingsRepo.update { it.copy(coordOrder = ord) } } }, label = { Text(ord) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Wajib RTK FIXED saat rekam titik", Modifier.weight(1f))
            Switch(s.requireFixedOnly, { v -> scope.launch { container.settingsRepo.update { it.copy(requireFixedOnly = v) } } })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(maxHrms, { maxHrms = it }, label = { Text("Max HRMS (m)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(maxVrms, { maxVrms = it }, label = { Text("Max VRMS (m)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(maxPdop, { maxPdop = it }, label = { Text("Max PDOP") }, modifier = Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Layar tetap menyala saat survei", Modifier.weight(1f))
            Switch(s.keepScreenOn, { v -> scope.launch { container.settingsRepo.update { it.copy(keepScreenOn = v) } } })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tombol Volume Bawah = Ukur Titik", Modifier.weight(1f))
            Switch(s.volumeKeyMeasure, { v -> scope.launch { container.settingsRepo.update { it.copy(volumeKeyMeasure = v) } } })
        }
        Button(
            onClick = {
                scope.launch {
                    container.settingsRepo.update {
                        it.copy(
                            operatorName = opName.ifBlank { "Surveyor" },
                            pointPrefix = prefix.ifBlank { "PT" },
                            maxHrms = maxHrms.toDoubleOrNull() ?: it.maxHrms,
                            maxVrms = maxVrms.toDoubleOrNull() ?: it.maxVrms,
                            maxPdop = maxPdop.toDoubleOrNull() ?: it.maxPdop
                        )
                    }
                }
                onBack()
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Simpan Pengaturan") }
    }
}

@Composable
fun AudioPromptScreen(container: AppContainer, onBack: () -> Unit) {
    val s by container.activeSettings.collectAsState()
    val scope = rememberCoroutineScope()
    val curMode = runCatching { VoiceMode.valueOf(s.voiceMode) }.getOrDefault(VoiceMode.VOICE)
    val curPack = runCatching { VoicePack.valueOf(s.voicePack) }.getOrDefault(VoicePack.SURVEYOR_SHORT)

    SubScreenScaffold("Suara & Audio Prompt", onBack) {
        Text("Mode Audio", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VoiceMode.entries.forEach { m ->
                FilterChip(curMode == m, { scope.launch { container.settingsRepo.update { it.copy(voiceMode = m.name) } } }, label = { Text(m.name) })
            }
        }
        Text("Gaya Suara (Voice Pack)", fontWeight = FontWeight.SemiBold)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                VoicePack.SURVEYOR_SHORT to "Surveyor Short (\"BT Success\", \"Single\", \"Float\", \"Fix\")",
                VoicePack.INDONESIAN to "Bahasa Indonesia (\"Bluetooth tersambung\", \"Fix\", \"Titik tersimpan\")",
                VoicePack.ENGLISH to "English (\"Bluetooth connected\", \"RTK Fixed\", \"Point saved\")"
            ).forEach { (pack, label) ->
                FilterChip(curPack == pack, { scope.launch { container.settingsRepo.update { it.copy(voicePack = pack.name) } } }, label = { Text(label) })
            }
        }
        Text("Filter Anti-Spam Flicker: ${s.voiceDebounceMs} ms", fontWeight = FontWeight.SemiBold)
        Slider(
            value = s.voiceDebounceMs.toFloat(),
            onValueChange = { v -> scope.launch { container.settingsRepo.update { it.copy(voiceDebounceMs = v.toLong()) } } },
            valueRange = 500f..5000f,
            steps = 8
        )
        Button(
            onClick = { container.voiceEngine.testVoice(curPack, curMode) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Tes Suara (BT Success, Single, Float, Fix)") }
    }
}

@Composable
fun InterfaceStyleScreen(container: AppContainer, onBack: () -> Unit) {
    val s by container.activeSettings.collectAsState()
    val scope = rememberCoroutineScope()
    SubScreenScaffold("Gaya & Tema Tampilan", onBack) {
        Text("Pilih Tema & Layout Antarmuka", fontWeight = FontWeight.Bold)
        id.terrafix.rtk.ui.theme.ThemePreset.entries.forEach { preset ->
            val selected = s.themePreset == preset
            val accent = androidx.compose.ui.graphics.Color(preset.previewColors.first())
            val secondary = androidx.compose.ui.graphics.Color(preset.previewColors[1])
            Card(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) accent.copy(alpha = 0.09f) else MaterialTheme.colorScheme.surface
                ),
                border = androidx.compose.foundation.BorderStroke(
                    if (selected) 2.dp else 1.dp,
                    if (selected) accent else MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.fillMaxWidth(),
                onClick = { scope.launch { container.settingsRepo.update { it.copy(themePreset = preset) } } }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ThemePhoneMiniPreview(preset = preset)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(preset.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Surface(
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(99.dp),
                                color = if (preset.isDark) androidx.compose.ui.graphics.Color(0xFF0F2942) else accent.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    preset.badge,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (preset.isDark) androidx.compose.ui.graphics.Color(0xFFBAE6FD) else accent
                                )
                            }
                        }
                        Text(
                            preset.layoutSubtitle,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = secondary
                        )
                        Text(
                            preset.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            preset.previewColors.forEach { hex ->
                                Surface(
                                    color = androidx.compose.ui.graphics.Color(hex),
                                    shape = androidx.compose.foundation.shape.CircleShape,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color.Gray.copy(alpha = 0.35f)),
                                    modifier = Modifier.size(16.dp)
                                ) {}
                            }
                        }
                    }
                    Surface(
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = if (selected) accent else androidx.compose.ui.graphics.Color.Transparent,
                        border = androidx.compose.foundation.BorderStroke(
                            2.dp,
                            if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.size(24.dp)
                    ) {
                        if (selected) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Check, contentDescription = "Dipilih", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemePhoneMiniPreview(preset: id.terrafix.rtk.ui.theme.ThemePreset) {
    val bg = androidx.compose.ui.graphics.Color(preset.previewColors[3])
    val primary = androidx.compose.ui.graphics.Color(preset.previewColors[0])
    val secondary = androidx.compose.ui.graphics.Color(preset.previewColors[1])
    val tertiary = androidx.compose.ui.graphics.Color(preset.previewColors[2])
    val tileBg = if (preset.isDark) androidx.compose.ui.graphics.Color(0xFF1C2433) else androidx.compose.ui.graphics.Color.White
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        color = bg,
        border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color.Gray.copy(alpha = 0.35f)),
        modifier = Modifier.width(56.dp).height(86.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(5.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Mini header
            Surface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(if (preset == id.terrafix.rtk.ui.theme.ThemePreset.IOS_LIQUID_GLASS) 99.dp else 5.dp),
                color = if (preset.isDark) androidx.compose.ui.graphics.Color(0xFF263244) else primary,
                modifier = Modifier.fillMaxWidth().height(16.dp)
            ) {
                Box(Modifier.fillMaxSize().padding(horizontal = 4.dp), contentAlignment = Alignment.CenterEnd) {
                    Surface(shape = androidx.compose.foundation.shape.CircleShape, color = secondary, modifier = Modifier.size(6.dp)) {}
                }
            }
            // Mini layout blocks per theme
            when (preset) {
                id.terrafix.rtk.ui.theme.ThemePreset.KACA_KRISTAL -> {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp), color = tileBg, modifier = Modifier.fillMaxWidth().height(12.dp)) {}
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp), color = tileBg, modifier = Modifier.weight(1f).height(16.dp)) {}
                            Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp), color = tileBg, modifier = Modifier.weight(1f).height(16.dp)) {}
                        }
                    }
                }
                id.terrafix.rtk.ui.theme.ThemePreset.SURVEI_KLASIK -> {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(2) {
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp), color = tileBg, modifier = Modifier.weight(1f).height(14.dp)) {}
                                Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp), color = tileBg, modifier = Modifier.weight(1f).height(14.dp)) {}
                            }
                        }
                    }
                }
                id.terrafix.rtk.ui.theme.ThemePreset.TAKTIS_GELAP -> {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(4) {
                            Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(3.dp), color = tileBg, modifier = Modifier.fillMaxWidth().height(6.dp)) {}
                        }
                    }
                }
                id.terrafix.rtk.ui.theme.ThemePreset.TOPOGRAFI_HANGAT -> {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp), color = primary.copy(alpha = 0.25f), modifier = Modifier.fillMaxWidth().height(10.dp)) {}
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            repeat(3) {
                                Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(3.dp), color = tileBg, modifier = Modifier.weight(1f).height(18.dp)) {}
                            }
                        }
                    }
                }
                id.terrafix.rtk.ui.theme.ThemePreset.IOS_CERAH -> {
                    Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(5.dp), color = tileBg, modifier = Modifier.fillMaxWidth().height(32.dp)) {
                        Column(Modifier.padding(4.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                            listOf(primary, secondary, tertiary).forEach { c ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Surface(shape = androidx.compose.foundation.shape.CircleShape, color = c, modifier = Modifier.size(4.dp)) {}
                                    Surface(color = androidx.compose.ui.graphics.Color(0xFFD1D1D6), modifier = Modifier.fillMaxWidth().height(2.dp)) {}
                                }
                            }
                        }
                    }
                }
                id.terrafix.rtk.ui.theme.ThemePreset.IOS_GELAP -> {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp), color = tileBg, modifier = Modifier.weight(1f).height(15.dp)) {
                                Box(contentAlignment = Alignment.Center) { Surface(shape = androidx.compose.foundation.shape.CircleShape, color = secondary, modifier = Modifier.size(6.dp)) {} }
                            }
                            Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp), color = tileBg, modifier = Modifier.weight(1f).height(15.dp)) {
                                Box(contentAlignment = Alignment.Center) { Surface(shape = androidx.compose.foundation.shape.CircleShape, color = tertiary, modifier = Modifier.size(6.dp)) {} }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp), color = tileBg, modifier = Modifier.weight(1f).height(15.dp)) {
                                Box(contentAlignment = Alignment.Center) { Surface(shape = androidx.compose.foundation.shape.CircleShape, color = primary, modifier = Modifier.size(6.dp)) {} }
                            }
                            Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp), color = tileBg, modifier = Modifier.weight(1f).height(15.dp)) {
                                Box(contentAlignment = Alignment.Center) { Surface(shape = androidx.compose.foundation.shape.CircleShape, color = androidx.compose.ui.graphics.Color(0xFFBF5AF2), modifier = Modifier.size(6.dp)) {} }
                            }
                        }
                    }
                }
                id.terrafix.rtk.ui.theme.ThemePreset.IOS_LIQUID_GLASS -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp), color = tileBg, modifier = Modifier.weight(1f).height(26.dp)) {
                            Box(contentAlignment = Alignment.Center) { Surface(shape = androidx.compose.foundation.shape.CircleShape, color = secondary, modifier = Modifier.size(6.dp)) {} }
                        }
                        Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp), color = tileBg, modifier = Modifier.weight(1f).height(26.dp)) {
                            Box(contentAlignment = Alignment.Center) { Surface(shape = androidx.compose.foundation.shape.CircleShape, color = tertiary, modifier = Modifier.size(6.dp)) {} }
                        }
                    }
                }
            }
            // Mini dock
            Surface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(99.dp),
                color = primary,
                modifier = Modifier.fillMaxWidth().height(5.dp)
            ) {}
        }
    }
}

@Composable
fun BackupRestoreScreen(container: AppContainer, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }

    val exportZip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val snap = DeploymentSnapshot(
                    schemaVersion = 1,
                    exportedAtIso = Instant.now().toString(),
                    projectsJson = container.db.projectDao().getAllOnce().joinToString("\n"),
                    pointsJson = container.db.surveyPointDao().getAllOnce().joinToString("\n"),
                    linesJson = "",
                    codesJson = container.db.featureCodeDao().getAllOnce().joinToString("\n"),
                    ntripJson = container.db.configCatalogDao().getNtripOnce().joinToString("\n"),
                    receiversJson = container.db.configCatalogDao().getReceiversOnce().joinToString("\n"),
                    settingsJson = container.activeSettings.value.toString()
                )
                ctx.contentResolver.openOutputStream(uri)?.use { BackupManager.writeZip(snap, it) }
            }.onSuccess { status = "Backup ZIP berhasil disimpan!" }
                .onFailure { status = "Gagal backup: ${it.message}" }
        }
    }

    val importZip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = runCatching {
                ctx.contentResolver.openInputStream(uri)?.use { BackupManager.readAndValidateZip(it) }
                    ?: Result.failure(IllegalStateException("Cannot open stream"))
            }.getOrElse { Result.failure(it) }
            status = res.fold(
                onSuccess = { "Backup valid (${it.exportedAtIso}) — CRC lolos verifikasi." },
                onFailure = { "Restore dibatalkan (file rusak/tidak valid): ${it.message}" }
            )
        }
    }

    SubScreenScaffold("Backup, Sync & Bagikan Tim", onBack) {
        Text("Simpan seluruh proyek, profil NTRIP, kode fitur, dan profil receiver ke satu file ZIP portabel (bisa dikirim via WhatsApp/USB/Drive tanpa cloud berbayar).")
        Button(onClick = { exportZip.launch("TerraFix_Backup.zip") }, modifier = Modifier.fillMaxWidth()) {
            Text("Ekspor Backup Deployment (.zip)")
        }
        OutlinedButton(onClick = { importZip.launch(arrayOf("application/zip", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
            Text("Validasi & Impor Backup (.zip)")
        }
        OutlinedButton(
            onClick = {
                val p = container.activeProject.value
                val text = "TerraFix Team Share\nProject: ${p?.name}\nCRS: ${container.activeCrs.value.name}"
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Bagikan ke Tim"))
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Bagikan Ringkasan Proyek / CRS ke Tim") }
        if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun LocalizationPackagesScreen(container: AppContainer, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val crs by container.activeCrs.collectAsState()
    var status by remember { mutableStateOf("") }

    val pickGeoid = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val dest = File(ctx.filesDir, "geoid_${System.currentTimeMillis()}.gtx")
                ctx.contentResolver.openInputStream(uri)?.use { inp -> dest.outputStream().use { inp.copyTo(it) } }
                val proj = container.activeProject.value ?: return@launch
                container.projectRepo.updateProjectCrsAndRecompute(proj.id, crs.copy(geoidGridPath = dest.absolutePath))
            }.onSuccess { status = "File Geoid berhasil dimuat & elevasi dihitung ulang." }
                .onFailure { status = "Gagal memuat Geoid: ${it.message}" }
        }
    }

    SubScreenScaffold("Paket Geoid & Lokalisasi", onBack) {
        Text("CRS Aktif: ${crs.name}", fontWeight = FontWeight.SemiBold)
        Text("Geoid Grid: ${crs.geoidGridPath ?: "Tidak aktif (Tinggi Ellipsoid / Kalibrasi BM)"}")
        Button(onClick = { pickGeoid.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
            Text("Impor File Geoid (.gtx INAGEOID2020 / .asc)")
        }
        if (crs.geoidGridPath != null) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val proj = container.activeProject.value ?: return@launch
                        container.projectRepo.updateProjectCrsAndRecompute(proj.id, crs.copy(geoidGridPath = null))
                        status = "Geoid dimatikan (kembali ke tinggi ellipsoid)."
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Hapus Geoid Grid") }
        }
        if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun FieldGuideScreen(onBack: () -> Unit) {
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var activeChapterIdx by remember { mutableStateOf(0) }

    val chapters = remember {
        listOf(
            "1. Pengenalan" to 0,
            "2. Proyek & TM-3°" to 14520,
            "3. Hubungkan Alat" to 28060,
            "4. CORS & Radio UHF" to 40540,
            "5. Survei & Stakeout" to 54370,
            "6. Tema & Aktivasi" to 68820
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    SubScreenScaffold("Panduan & Video Tutorial", onBack) {
        Text("Video Tutorial Penggunaan (100% Offline • Suara Indonesia)", fontWeight = FontWeight.Bold)
        Card(
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF071320)),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { c ->
                            VideoView(c).apply {
                                val uri = Uri.parse("android.resource://${c.packageName}/${R.raw.terrafix_tutorial}")
                                setVideoURI(uri)
                                setOnPreparedListener { mp ->
                                    mp.isLooping = false
                                    seekTo(100)
                                }
                                setOnCompletionListener { isPlaying = false }
                                videoViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val vv = videoViewRef ?: return@Button
                            if (vv.isPlaying) {
                                vv.pause()
                                isPlaying = false
                            } else {
                                vv.start()
                                isPlaying = true
                            }
                        },
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isPlaying) "Jeda Video" else "Putar Video Tutorial", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            val vv = videoViewRef ?: return@OutlinedButton
                            activeChapterIdx = 0
                            vv.seekTo(0)
                            vv.start()
                            isPlaying = true
                        },
                        modifier = Modifier.height(46.dp)
                    ) {
                        Icon(Icons.Default.Replay, contentDescription = "Ulang")
                    }
                }
                Text("Lompat Cepat ke Bab:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    chapters.forEachIndexed { idx, (title, startMs) ->
                        FilterChip(
                            selected = activeChapterIdx == idx,
                            onClick = {
                                activeChapterIdx = idx
                                videoViewRef?.let { vv ->
                                    vv.seekTo(startMs)
                                    vv.start()
                                    isPlaying = true
                                }
                            },
                            label = { Text(title) }
                        )
                    }
                }
            }
        }

        HorizontalDivider()
        Text("Panduan Ringkas Lapangan (Teks Offline)", fontWeight = FontWeight.Bold)
        Text("1. Koneksi CHCNAV (i50 / i73 / i83 / i90 / i93)", fontWeight = FontWeight.Bold)
        Text("• Pasangkan Bluetooth HP dengan receiver CHCNAV lalu pilih di menu Hubungkan Alat (jalur BT SPP).\n• Pilih driver CHCNAV i50+. Jika tidak ada data NMEA setelah dipakai LandStar 8, buka Terminal Raw lalu tekan 'Bangunkan NMEA'.\n• Untuk setting Radio UHF internal / Base / Statik / Hotspot HP, hubungkan Wi-Fi HP ke hotspot CHCNAV lalu buka menu Driver & WebUI -> http://192.168.1.1.")
        HorizontalDivider()
        Text("2. Koneksi SOUTH (Galaxy G1/G3/G7/Inno7)", fontWeight = FontWeight.Bold)
        Text("• Pilih driver SOUTH (#SIC Protocol). Menu GNSS Rover (UHF/NTRIP), GNSS Base, dan Rekam Statik langsung mengirim perintah #SIC ke alat.\n• WebUI Wi-Fi SOUTH tersedia di http://192.168.10.1.")
        HorizontalDivider()
        Text("3. Sistem Koordinat Indonesia (TM-3° DGN95 & UTM)", fontWeight = FontWeight.Bold)
        Text("• Semua zona TM-3° BPN (46.1–54.2) dan UTM (46N–54S) sudah tersedia di Proyek -> Sistem Koordinat.\n• Setiap titik ukur GNSS menyimpan koordinat mentah WGS84, sehingga ubah zona/kalibrasi otomatis menghitung ulang titik ukur tanpa merusak titik patok BM desain.")
    }
}

@Composable
fun DiagnosticsLogScreen(container: AppContainer, onBack: () -> Unit) {
    val s by container.activeSettings.collectAsState()
    val scope = rememberCoroutineScope()
    var url by remember(s.uploadPositionUrl) { mutableStateOf(s.uploadPositionUrl) }
    val fix by container.gnss.fixState.collectAsState()

    SubScreenScaffold("Diagnostik & Log", onBack) {
        Text("Status GNSS: ${if (fix.connected) fix.transportLabel else "Offline"} | Fix: ${fix.fixQuality}")
        Text("Base ID: ${fix.baseStationId.ifEmpty { "-" }} | Sat: ${fix.satUsed}/${fix.satInView}")
        HorizontalDivider()
        Text("Kirim Posisi Opsional (Webhook/TCP)", fontWeight = FontWeight.SemiBold)
        OutlinedTextField(url, { url = it }, label = { Text("URL Endpoint (opsional)") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { scope.launch { container.settingsRepo.update { it.copy(uploadPositionUrl = url) } } }) {
            Text("Simpan URL")
        }
    }
}

@Composable
fun AppUpdateScreen(container: AppContainer, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by container.activeSettings.collectAsState()
    var repo by remember(s.githubRepo) { mutableStateOf(s.githubRepo) }
    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var release by remember { mutableStateOf<id.terrafix.rtk.core.update.ReleaseInfo?>(null) }
    var status by remember { mutableStateOf("Versi terpasang: v${id.terrafix.rtk.BuildConfig.VERSION_NAME}") }

    SubScreenScaffold("Cek Update (GitHub Releases)", onBack) {
        Text("Versi Aplikasi Saat Ini: v${id.terrafix.rtk.BuildConfig.VERSION_NAME}", fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = repo,
            onValueChange = { repo = it },
            label = { Text("Repository GitHub (username/repo)") },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                scope.launch { container.settingsRepo.update { it.copy(githubRepo = repo.trim()) } }
                status = "Repo GitHub disimpan: ${repo.trim()}"
            }) { Text("Simpan Repo") }
            Button(
                enabled = !checking && !downloading,
                onClick = {
                    scope.launch {
                        checking = true
                        container.settingsRepo.update { it.copy(githubRepo = repo.trim()) }
                        status = "Memeriksa rilis terbaru di GitHub..."
                        val res = id.terrafix.rtk.core.update.AppUpdater.checkLatestRelease(repo)
                        checking = false
                        res.onSuccess { rel ->
                            release = rel
                            val newer = id.terrafix.rtk.core.update.AppUpdater.isNewerVersion(rel.tagName, id.terrafix.rtk.BuildConfig.VERSION_NAME)
                            status = if (newer) "Tersedia versi baru ${rel.tagName}!" else "Aplikasi sudah versi terbaru (${rel.tagName})."
                        }.onFailure {
                            release = null
                            status = "Gagal cek update: ${it.message}"
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text(if (checking) "Memeriksa..." else "Cek Update Sekarang") }
        }
        Text(status, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
        release?.let { rel ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Rilis Terbaru: ${rel.tagName} (${rel.apkFileName})", fontWeight = FontWeight.Bold)
                    HorizontalDivider()
                    Text("Catatan Pembaruan (Changelog):", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                    Text(
                        rel.releaseNotes.ifBlank { "• Perbaikan stabilitas dan peningkatan performa aplikasi." },
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (downloading) {
                        LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                        Text("Mengunduh... $progress%")
                    }
                    Button(
                        enabled = !downloading,
                        onClick = {
                            scope.launch {
                                downloading = true; progress = 0
                                val dl = id.terrafix.rtk.core.update.AppUpdater.downloadApk(ctx, rel.apkDownloadUrl) { p -> progress = p }
                                downloading = false
                                dl.onSuccess { file ->
                                    status = "Unduhan selesai! Membuka installer Android..."
                                    id.terrafix.rtk.core.update.AppUpdater.launchInstallIntent(ctx, file)
                                }.onFailure {
                                    status = "Gagal unduh APK: ${it.message}"
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (downloading) "Mengunduh $progress%..." else "Unduh & Install ${rel.tagName}") }
                }
            }
        }
        HorizontalDivider()
        Text("Riwayat Versi Terbaru (TerraFix RTK)", fontWeight = FontWeight.Bold)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("v1.0.20 — Build Release R8 teroptimasi (jauh lebih mulus & ringan), font Plus Jakarta Sans + JetBrains Mono, transisi layar slide+fade, edge-to-edge & isolasi rekomposisi", style = MaterialTheme.typography.bodySmall)
                Text("v1.0.19 — Pemisahan Titik Alat vs Titik Impor & Sudut Bidang DXF (semua bisa dicek koordinatnya & di-stakeout langsung), plus Stakeout Sisi Bidang DXF", style = MaterialTheme.typography.bodySmall)
                Text("v1.0.18 — Zoom peta mulus 120fps (batched path + fallback tile), pilih & cek daftar koordinat titik proyek di Stakeout, pop-up auto-cek update saat buka aplikasi", style = MaterialTheme.typography.bodySmall)
                Text("v1.0.17 — Fix freeze impor DXF (async batch DB), cache geometri + viewport culling, perbaikan cache tile HP layar tinggi & kontras tombol peta", style = MaterialTheme.typography.bodySmall)
                Text("v1.0.16 — Pilihan CRS sebelum impor DXF/CSV/KML + auto-fokus & menu Lacak Peta", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
