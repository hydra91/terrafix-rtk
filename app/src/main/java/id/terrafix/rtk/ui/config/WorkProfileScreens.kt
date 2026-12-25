package id.terrafix.rtk.ui.config

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.terrafix.rtk.AppContainer
import id.terrafix.rtk.core.gnss.*
import id.terrafix.rtk.data.local.NtripProfileEntity
import id.terrafix.rtk.ui.theme.TerraFixColors
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
private fun OptionPickerField(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth().clickable { open = true }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(value, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    options.forEach { opt ->
                        val selected = opt == value
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                                .clickable { onSelect(opt); open = false }
                                .padding(horizontal = 12.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                opt,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Tutup") } }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
        Box(Modifier.width(4.dp).height(16.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        Spacer(Modifier.width(8.dp))
        Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GnssRoverProfileManagerScreen(container: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val settings by container.activeSettings.collectAsState()
    val fix by container.gnss.fixState.collectAsState()
    val ntrip by container.gnss.ntripStatus.collectAsState()
    val antennas by container.projectRepo.observeAntennaCatalog().collectAsState(emptyList())

    val profiles = remember(settings.roverProfilesJson) { WorkProfileCodec.decodeRoverList(settings.roverProfilesJson) }
    var selectedId by remember(settings.activeRoverProfileId, profiles) {
        mutableStateOf(profiles.firstOrNull { it.id == settings.activeRoverProfileId }?.id ?: profiles.first().id)
    }
    var editingProfile by remember { mutableStateOf<RoverWorkProfile?>(null) }
    var showNewTypeDialog by remember { mutableStateOf(false) }
    var showAntennaDialog by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf("") }

    fun persistProfiles(updated: List<RoverWorkProfile>, activeId: String) {
        scope.launch {
            container.settingsRepo.update {
                it.copy(
                    roverProfilesJson = WorkProfileCodec.encodeRoverList(updated),
                    activeRoverProfileId = activeId
                )
            }
        }
    }

    fun applyRoverProfile(p: RoverWorkProfile) {
        selectedId = p.id
        scope.launch {
            container.settingsRepo.update { it.copy(activeRoverProfileId = p.id) }
            if (p.datalink == RoverDatalinkType.NTRIP) {
                val savedNtripId = container.projectRepo.saveNtrip(
                    NtripProfileEntity(
                        id = settings.lastNtripProfileId,
                        name = p.name,
                        host = p.host,
                        port = p.port,
                        mountpoint = p.mountpoint,
                        username = p.username,
                        password = p.password,
                        ntripV2 = p.ntripV2,
                        ggaIntervalSec = p.ggaIntervalSec
                    )
                )
                container.settingsRepo.update { it.copy(lastNtripProfileId = savedNtripId) }
                container.gnss.sendCommands(container.gnss.getDriver().buildRoverNtripCommands(RoverConfig(useNtrip = true)))
                container.gnss.startNtripRover(p.host, p.port, p.mountpoint, p.username, p.password, p.ntripV2, p.ggaIntervalSec, p.autoReconnect)
                statusMsg = "Profil '${p.name}' diterapkan — NTRIP ${p.mountpoint} dimulai."
            } else if (p.datalink == RoverDatalinkType.INTERNAL_RADIO) {
                val chNum = p.channel.removePrefix("CH ").toIntOrNull() ?: 1
                val cfg = RoverConfig(useNtrip = false, uhfChannel = chNum, uhfFreqMhz = p.freqMhz, uhfProtocol = p.protocol)
                container.gnss.stopNtrip()
                container.gnss.sendCommands(container.gnss.getDriver().buildRoverUhfCommands(cfg))
                container.voiceEngine.announce(VoiceEvent.ROVER_READY)
                statusMsg = "Profil '${p.name}' diterapkan — Radio UHF ${String.format(Locale.US, "%.4f", p.freqMhz)} MHz (${p.protocol})."
            } else {
                container.gnss.stopNtrip()
                statusMsg = "Profil '${p.name}' (${p.datalink.title}) aktif."
            }
        }
    }

    // If editing a profile, render the Editor screen!
    editingProfile?.let { prof ->
        RoverProfileEditorScreen(
            initial = prof,
            onBack = { editingProfile = null },
            onSave = { updated, acceptNow ->
                val list = profiles.toMutableList()
                val idx = list.indexOfFirst { it.id == updated.id }
                if (idx >= 0) list[idx] = updated else list.add(updated)
                persistProfiles(list, updated.id)
                selectedId = updated.id
                editingProfile = null
                if (acceptNow) applyRoverProfile(updated) else statusMsg = "Profil '${updated.name}' disimpan."
            }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("GNSS Rover", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    TextButton(onClick = { showAntennaDialog = true }) {
                        Text("Antena ${settings.poleHeightMeters}m", color = MaterialTheme.colorScheme.onSecondary, fontSize = 12.sp)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    titleContentColor = MaterialTheme.colorScheme.onSecondary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSecondary
                )
            )
        },
        bottomBar = {
            Surface(shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showNewTypeDialog = true },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("+ Baru", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            profiles.firstOrNull { it.id == selectedId }?.let(::applyRoverProfile)
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Terapkan", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact Live CORS / RTK Status Card
            val statusColor = when {
                ntrip.active && ntrip.validRtcmFrames > 0 -> TerraFixColors.FixGreen
                ntrip.active -> TerraFixColors.FloatAmber
                else -> TerraFixColors.OfflineGray
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = statusColor.copy(alpha = 0.12f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (ntrip.active) "CORS AKTIF • ${ntrip.mountpoint}" else "RTK ROVER • ${fix.fixQuality}",
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            modifier = Modifier.weight(1f)
                        )
                        if (ntrip.active) {
                            TextButton(onClick = { container.gnss.stopNtrip(); statusMsg = "CORS dihentikan." }) {
                                Text("Stop", color = TerraFixColors.SingleRed, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Text("Sat: ${fix.satUsed}", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        }
                    }
                    if (ntrip.active || ntrip.bytesTransferred > 0) {
                        Text(
                            String.format(
                                Locale.US,
                                "RX: %.1f KB | TX BT: %.1f KB | RTCM: %d | %s",
                                ntrip.bytesTransferred / 1024.0,
                                ntrip.btTxBytes / 1024.0,
                                ntrip.validRtcmFrames,
                                ntrip.message.ifEmpty { "Aktif" }
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Text("Profil Rover (NTRIP / Radio / Network)", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

            profiles.forEach { p ->
                val isSelected = p.id == selectedId
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) TerraFixColors.FloatAmber.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(
                        if (isSelected) 1.5.dp else 1.dp,
                        if (isSelected) TerraFixColors.AccentAmber else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth().clickable { selectedId = p.id }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(p.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            when (p.datalink) {
                                RoverDatalinkType.NTRIP -> {
                                    Text("Network: ${p.networkMode}", style = MaterialTheme.typography.bodySmall)
                                    Text("Mountpoint: ${p.mountpoint}", style = MaterialTheme.typography.bodySmall)
                                    Text("Server: ${p.host}:${p.port}", style = MaterialTheme.typography.bodySmall)
                                }
                                RoverDatalinkType.INTERNAL_RADIO -> {
                                    Text("Datalink: Radio Internal (${p.diffFormat})", style = MaterialTheme.typography.bodySmall)
                                    Text("Protocol: ${p.protocol} • ${p.bandwidth} • ${p.baud}", style = MaterialTheme.typography.bodySmall)
                                    Text("Freq: ${String.format(Locale.US, "%.4f MHz", p.freqMhz)} (${p.channel})", style = MaterialTheme.typography.bodySmall)
                                }
                                RoverDatalinkType.TCP -> {
                                    Text("Datalink: TCP (${p.host}:${p.port})", style = MaterialTheme.typography.bodySmall)
                                }
                                RoverDatalinkType.PPP -> {
                                    Text("Datalink: PPP Satelit", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        IconButton(onClick = { editingProfile = p }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Profil", tint = MaterialTheme.colorScheme.primary)
                        }
                        if (profiles.size > 1) {
                            IconButton(onClick = {
                                val next = profiles.filterNot { it.id == p.id }
                                persistProfiles(next, next.first().id)
                                selectedId = next.first().id
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Hapus", tint = TerraFixColors.SingleRed)
                            }
                        }
                        if (isSelected) {
                            Box(
                                modifier = Modifier.size(26.dp).clip(CircleShape).background(TerraFixColors.AccentAmber),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            if (statusMsg.isNotEmpty()) {
                Text(statusMsg, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (showNewTypeDialog) {
        AlertDialog(
            onDismissRequest = { showNewTypeDialog = false },
            title = { Text("Pilih Jenis Datalink Rover", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    RoverDatalinkType.entries.forEach { type ->
                        val icon = when (type) {
                            RoverDatalinkType.NTRIP -> Icons.Default.Hub
                            RoverDatalinkType.INTERNAL_RADIO -> Icons.Default.Radio
                            RoverDatalinkType.TCP -> Icons.Default.Lan
                            RoverDatalinkType.PPP -> Icons.Default.SatelliteAlt
                        }
                        DatalinkOptionRow(icon, type.title, type.subtitle) {
                            showNewTypeDialog = false
                            val num = profiles.count { it.datalink == type } + 1
                            editingProfile = RoverWorkProfile(
                                id = "rover_${System.currentTimeMillis()}",
                                name = "${type.title}_$num",
                                datalink = type
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showNewTypeDialog = false }) { Text("Batal") } }
        )
    }

    if (showAntennaDialog) {
        var poleH by remember(settings.poleHeightMeters) { mutableStateOf(settings.poleHeightMeters.toString()) }
        AlertDialog(
            onDismissRequest = { showAntennaDialog = false },
            title = { Text("Tinggi Antena & Pole", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(poleH, { poleH = it }, label = { Text("Tinggi Pole (meter)") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(settings.measureType == "VERTICAL", { scope.launch { container.settingsRepo.update { it.copy(measureType = "VERTICAL") } } }, label = { Text("Vertikal") })
                        FilterChip(settings.measureType == "SLANT", { scope.launch { container.settingsRepo.update { it.copy(measureType = "SLANT") } } }, label = { Text("Miring") })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("IMU alat sudah kurangi tinggi", Modifier.weight(1f), fontSize = 13.sp)
                        Switch(settings.receiverReducedHeight, { v -> scope.launch { container.settingsRepo.update { it.copy(receiverReducedHeight = v) } } })
                    }
                    Text("Model: ${settings.selectedAntennaModel} (APC +${settings.apcOffsetMeters}m)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    antennas.take(6).forEach { ant ->
                        TextButton(onClick = {
                            scope.launch {
                                container.settingsRepo.update {
                                    it.copy(
                                        poleHeightMeters = poleH.toDoubleOrNull() ?: it.poleHeightMeters,
                                        selectedAntennaModel = ant.model,
                                        apcOffsetMeters = ant.apcOffsetMeters,
                                        slantRadiusMeters = ant.slantRadiusMeters
                                    )
                                }
                            }
                        }) { Text("${ant.model} (APC: ${ant.apcOffsetMeters}m)") }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch { container.settingsRepo.update { it.copy(poleHeightMeters = poleH.toDoubleOrNull() ?: it.poleHeightMeters) } }
                    showAntennaDialog = false
                }) { Text("Simpan") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoverProfileEditorScreen(
    initial: RoverWorkProfile,
    onBack: () -> Unit,
    onSave: (RoverWorkProfile, acceptNow: Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial.name) }
    var networkMode by remember { mutableStateOf(initial.networkMode) }
    var host by remember { mutableStateOf(initial.host) }
    var port by remember { mutableStateOf(initial.port.toString()) }
    var mount by remember { mutableStateOf(initial.mountpoint) }
    var user by remember { mutableStateOf(initial.username) }
    var pass by remember { mutableStateOf(initial.password) }
    var ntripV2 by remember { mutableStateOf(initial.ntripV2) }
    var ggaSec by remember { mutableStateOf(initial.ggaIntervalSec) }
    var autoRec by remember { mutableStateOf(initial.autoReconnect) }

    var diffFormat by remember { mutableStateOf(initial.diffFormat) }
    var protocol by remember { mutableStateOf(initial.protocol) }
    var bandwidth by remember { mutableStateOf(initial.bandwidth) }
    var baud by remember { mutableStateOf(initial.baud.toString()) }
    var channel by remember { mutableStateOf(initial.channel) }
    var freq by remember { mutableStateOf(String.format(Locale.US, "%.4f", initial.freqMhz)) }
    var elevMask by remember { mutableStateOf(initial.elevationMask.toString()) }

    var mounts by remember { mutableStateOf<List<MountpointInfo>>(emptyList()) }
    var mpSearch by remember { mutableStateOf("") }
    var mpMsg by remember { mutableStateOf("") }

    fun buildResult(): RoverWorkProfile = initial.copy(
        name = name.ifBlank { initial.datalink.title },
        networkMode = networkMode,
        host = host.trim(),
        port = port.toIntOrNull() ?: 2001,
        mountpoint = mount.trim(),
        username = user.trim(),
        password = pass,
        ntripV2 = ntripV2,
        ggaIntervalSec = ggaSec,
        autoReconnect = autoRec,
        diffFormat = diffFormat,
        protocol = protocol,
        bandwidth = bandwidth,
        baud = baud.toIntOrNull() ?: 9600,
        channel = channel,
        freqMhz = freq.toDoubleOrNull() ?: 461.0500,
        elevationMask = elevMask.toIntOrNull() ?: 10
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Edit ${initial.datalink.title}", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    titleContentColor = MaterialTheme.colorScheme.onSecondary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSecondary
                )
            )
        },
        bottomBar = {
            Surface(shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(onClick = { onSave(buildResult(), false) }, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Simpan", fontWeight = FontWeight.Bold)
                    }
                    Button(onClick = { onSave(buildResult(), true) }, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Simpan & Terapkan", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(name, { name = it }, label = { Text("Nama Profil") }, modifier = Modifier.fillMaxWidth())

            SectionHeader("Parameter Datalink (${initial.datalink.title})")

            when (initial.datalink) {
                RoverDatalinkType.NTRIP -> {
                    OptionPickerField("Mode Jaringan", networkMode, RadioOptionLists.networkModes) { networkMode = it }
                    OutlinedTextField(host, { host = it }, label = { Text("Server CORS / Caster IP") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(port, { port = it }, label = { Text("Port") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(mount, { mount = it }, label = { Text("Mountpoint") }, modifier = Modifier.weight(2f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(user, { user = it }, label = { Text("Username") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(pass, { pass = it }, label = { Text("Password") }, modifier = Modifier.weight(1f))
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                mpMsg = "Mengambil Source Table..."
                                val res = NtripClient.fetchSourceTable(host.trim(), port.toIntOrNull() ?: 2001)
                                res.onSuccess { mounts = it; mpMsg = "Ditemukan ${it.size} mountpoint" }
                                    .onFailure { mpMsg = "Gagal: ${it.message}" }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Ambil Daftar Mountpoint (Sourcetable)") }
                    if (mpMsg.isNotEmpty()) Text(mpMsg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    if (mounts.isNotEmpty()) {
                        OutlinedTextField(mpSearch, { mpSearch = it }, label = { Text("Cari Mountpoint") }, modifier = Modifier.fillMaxWidth())
                        mounts.filter { mpSearch.isBlank() || it.mountpoint.contains(mpSearch, true) }.take(12).forEach { mp ->
                            Card(Modifier.fillMaxWidth().clickable { mount = mp.mountpoint; mpMsg = "Dipilih: ${mp.mountpoint}" }) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(mp.mountpoint, fontWeight = FontWeight.Bold)
                                    Text("${mp.format} • ${mp.navSystem} • ${mp.identifier}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!ntripV2, { ntripV2 = false }, label = { Text("NTRIP 1.0") })
                        FilterChip(ntripV2, { ntripV2 = true }, label = { Text("NTRIP 2.0") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("GGA:", fontWeight = FontWeight.SemiBold)
                        listOf(1, 2, 5, 10).forEach { sec ->
                            FilterChip(ggaSec == sec, { ggaSec = sec }, label = { Text("${sec}d") })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Auto-Reconnect saat putus", Modifier.weight(1f))
                        Switch(autoRec, { autoRec = it })
                    }
                }
                RoverDatalinkType.INTERNAL_RADIO -> {
                    OptionPickerField("Differential Format", diffFormat, RadioOptionLists.diffFormats) { diffFormat = it }
                    OptionPickerField("Protocol", protocol, RadioOptionLists.protocols) { protocol = it }
                    OptionPickerField("Channel Bandwidth", bandwidth, RadioOptionLists.bandwidths) { bandwidth = it }
                    OptionPickerField("Baud", baud, RadioOptionLists.bauds) { baud = it }
                    OptionPickerField("Channel", channel, RadioOptionLists.channels) { channel = it }
                    OutlinedTextField(freq, { freq = it }, label = { Text("Frequency (MHz)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(elevMask, { elevMask = it }, label = { Text("Elevation Mask (°)") }, modifier = Modifier.fillMaxWidth())
                }
                RoverDatalinkType.TCP -> {
                    OutlinedTextField(host, { host = it }, label = { Text("Host / IP Address") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(port, { port = it }, label = { Text("Port TCP") }, modifier = Modifier.fillMaxWidth())
                }
                RoverDatalinkType.PPP -> {
                    OutlinedTextField(elevMask, { elevMask = it }, label = { Text("Elevation Mask (°)") }, modifier = Modifier.fillMaxWidth())
                    Text("Mode PPP satelit (L-Band) mengikuti dukungan firmware receiver aktif.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GnssBaseProfileManagerScreen(container: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val settings by container.activeSettings.collectAsState()
    val fix by container.gnss.fixState.collectAsState()

    val profiles = remember(settings.baseProfilesJson) { WorkProfileCodec.decodeBaseList(settings.baseProfilesJson) }
    var selectedId by remember(settings.activeBaseProfileId, profiles) {
        mutableStateOf(profiles.firstOrNull { it.id == settings.activeBaseProfileId }?.id ?: profiles.first().id)
    }
    var editingProfile by remember { mutableStateOf<BaseWorkProfile?>(null) }
    var showNewTypeDialog by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf("") }

    fun persistProfiles(updated: List<BaseWorkProfile>, activeId: String) {
        scope.launch {
            container.settingsRepo.update {
                it.copy(
                    baseProfilesJson = WorkProfileCodec.encodeBaseList(updated),
                    activeBaseProfileId = activeId
                )
            }
        }
    }

    fun applyBaseProfile(p: BaseWorkProfile) {
        selectedId = p.id
        scope.launch { container.settingsRepo.update { it.copy(activeBaseProfileId = p.id) } }
        when (p.datalink) {
            BaseDatalinkType.INTERNAL_RADIO, BaseDatalinkType.EXTERNAL_RADIO -> {
                val chNum = p.channel.removePrefix("CH ").toIntOrNull() ?: 1
                val cfg = BaseConfig(
                    useKnownPoint = p.startAtKnownPosition,
                    latDeg = if (p.startAtKnownPosition) p.knownLat else fix.latDeg,
                    lonDeg = if (p.startAtKnownPosition) p.knownLon else fix.lonDeg,
                    ellipH = if (p.startAtKnownPosition) p.knownHeight else fix.ellipHeight,
                    useUhf = true,
                    uhfChannel = chNum,
                    uhfFreqMhz = p.freqMhz,
                    uhfProtocol = p.protocol,
                    uhfPowerHigh = p.highPower
                )
                container.gnss.sendCommands(container.gnss.getDriver().buildBaseUhfCommands(cfg))
                if (p.startStaticLogging) {
                    container.gnss.sendCommands(container.gnss.getDriver().buildStaticStartCommands(StaticConfig(pointName = "BASE_${System.currentTimeMillis() % 10000}", elevationMaskDeg = p.elevationMask)))
                }
                container.voiceEngine.announce(VoiceEvent.BASE_STARTED)
                statusMsg = "Base '${p.name}' aktif — ${p.datalink.title} ${String.format(Locale.US, "%.4f MHz", p.freqMhz)} (${p.protocol} / ${p.diffFormat})."
            }
            BaseDatalinkType.CELL_NETWORK, BaseDatalinkType.CELL_AND_EXT_RADIO, BaseDatalinkType.UAV_BASE -> {
                container.gnss.startBaseNtripRelay(p.casterHost, p.casterPort, p.casterMountpoint, p.casterPassword)
                container.voiceEngine.announce(VoiceEvent.BASE_STARTED)
                statusMsg = "Base '${p.name}' aktif — Relay ${p.casterHost}:${p.casterPort}/${p.casterMountpoint}."
            }
        }
    }

    editingProfile?.let { prof ->
        BaseProfileEditorScreen(
            initial = prof,
            liveFix = fix,
            onBack = { editingProfile = null },
            onSave = { updated, acceptNow ->
                val list = profiles.toMutableList()
                val idx = list.indexOfFirst { it.id == updated.id }
                if (idx >= 0) list[idx] = updated else list.add(updated)
                persistProfiles(list, updated.id)
                selectedId = updated.id
                editingProfile = null
                if (acceptNow) applyBaseProfile(updated) else statusMsg = "Profil Base '${updated.name}' disimpan."
            }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("GNSS Base", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    titleContentColor = MaterialTheme.colorScheme.onSecondary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSecondary
                )
            )
        },
        bottomBar = {
            Surface(shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(onClick = { showNewTypeDialog = true }, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("+ Baru", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { profiles.firstOrNull { it.id == selectedId }?.let(::applyBaseProfile) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Terapkan", fontWeight = FontWeight.Bold) }
                }
            }
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Profil Base (Radio / Network)", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            profiles.forEach { p ->
                val isSelected = p.id == selectedId
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) TerraFixColors.FloatAmber.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(
                        if (isSelected) 1.5.dp else 1.dp,
                        if (isSelected) TerraFixColors.AccentAmber else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth().clickable { selectedId = p.id }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(p.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("Mode: ${p.datalink.title} • ${p.diffFormat}", style = MaterialTheme.typography.bodySmall)
                            if (p.datalink == BaseDatalinkType.INTERNAL_RADIO || p.datalink == BaseDatalinkType.EXTERNAL_RADIO) {
                                Text("Protocol: ${p.protocol} • ${String.format(Locale.US, "%.4f MHz", p.freqMhz)} (${p.bandwidth})", style = MaterialTheme.typography.bodySmall)
                            } else {
                                Text("Caster: ${p.casterHost}:${p.casterPort}/${p.casterMountpoint}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                if (p.startAtKnownPosition) "Posisi: Titik Diketahui (Known)" else "Posisi: Rata-rata Otomatis (Auto)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        IconButton(onClick = { editingProfile = p }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Profil", tint = MaterialTheme.colorScheme.primary)
                        }
                        if (profiles.size > 1) {
                            IconButton(onClick = {
                                val next = profiles.filterNot { it.id == p.id }
                                persistProfiles(next, next.first().id)
                                selectedId = next.first().id
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Hapus", tint = TerraFixColors.SingleRed)
                            }
                        }
                        if (isSelected) {
                            Box(
                                modifier = Modifier.size(26.dp).clip(CircleShape).background(TerraFixColors.AccentAmber),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            if (statusMsg.isNotEmpty()) {
                Text(statusMsg, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (showNewTypeDialog) {
        AlertDialog(
            onDismissRequest = { showNewTypeDialog = false },
            title = { Text("Pilih Jenis Datalink Base", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BaseDatalinkType.entries.forEach { type ->
                        val icon = when (type) {
                            BaseDatalinkType.INTERNAL_RADIO -> Icons.Default.Radio
                            BaseDatalinkType.EXTERNAL_RADIO -> Icons.Default.SettingsInputAntenna
                            BaseDatalinkType.CELL_NETWORK -> Icons.Default.SimCard
                            BaseDatalinkType.CELL_AND_EXT_RADIO -> Icons.Default.Public
                            BaseDatalinkType.UAV_BASE -> Icons.Default.WifiTethering
                        }
                        DatalinkOptionRow(icon, type.title, type.subtitle) {
                            showNewTypeDialog = false
                            val num = profiles.count { it.datalink == type } + 1
                            editingProfile = BaseWorkProfile(
                                id = "base_${System.currentTimeMillis()}",
                                name = "${type.title}_$num",
                                datalink = type
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showNewTypeDialog = false }) { Text("Batal") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BaseProfileEditorScreen(
    initial: BaseWorkProfile,
    liveFix: GnssFixState,
    onBack: () -> Unit,
    onSave: (BaseWorkProfile, acceptNow: Boolean) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var diffFormat by remember { mutableStateOf(initial.diffFormat) }
    var protocol by remember { mutableStateOf(initial.protocol) }
    var bandwidth by remember { mutableStateOf(initial.bandwidth) }
    var baud by remember { mutableStateOf(initial.baud.toString()) }
    var channel by remember { mutableStateOf(initial.channel) }
    var freq by remember { mutableStateOf(String.format(Locale.US, "%.4f", initial.freqMhz)) }
    var highPower by remember { mutableStateOf(initial.highPower) }
    var elevMask by remember { mutableStateOf(initial.elevationMask.toString()) }
    var useKnown by remember { mutableStateOf(initial.startAtKnownPosition) }
    var lat by remember { mutableStateOf(if (initial.knownLat != 0.0) initial.knownLat.toString() else liveFix.latDeg.toString()) }
    var lon by remember { mutableStateOf(if (initial.knownLon != 0.0) initial.knownLon.toString() else liveFix.lonDeg.toString()) }
    var h by remember { mutableStateOf(if (initial.knownHeight != 0.0) initial.knownHeight.toString() else liveFix.ellipHeight.toString()) }
    var startLogging by remember { mutableStateOf(initial.startStaticLogging) }
    var casterHost by remember { mutableStateOf(initial.casterHost) }
    var casterPort by remember { mutableStateOf(initial.casterPort.toString()) }
    var casterMp by remember { mutableStateOf(initial.casterMountpoint) }
    var casterPass by remember { mutableStateOf(initial.casterPassword) }

    fun buildResult(): BaseWorkProfile = initial.copy(
        name = name.ifBlank { initial.datalink.title },
        diffFormat = diffFormat,
        protocol = protocol,
        bandwidth = bandwidth,
        baud = baud.toIntOrNull() ?: 9600,
        channel = channel,
        freqMhz = freq.toDoubleOrNull() ?: 461.0500,
        highPower = highPower,
        elevationMask = elevMask.toIntOrNull() ?: 10,
        startAtKnownPosition = useKnown,
        knownLat = lat.toDoubleOrNull() ?: 0.0,
        knownLon = lon.toDoubleOrNull() ?: 0.0,
        knownHeight = h.toDoubleOrNull() ?: 0.0,
        startStaticLogging = startLogging,
        casterHost = casterHost.trim(),
        casterPort = casterPort.toIntOrNull() ?: 2101,
        casterMountpoint = casterMp.trim(),
        casterPassword = casterPass
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Edit Base • ${initial.datalink.title}", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    titleContentColor = MaterialTheme.colorScheme.onSecondary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSecondary
                )
            )
        },
        bottomBar = {
            Surface(shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(onClick = { onSave(buildResult(), false) }, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Simpan", fontWeight = FontWeight.Bold)
                    }
                    Button(onClick = { onSave(buildResult(), true) }, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Simpan & Terapkan", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(name, { name = it }, label = { Text("Nama Profil Base") }, modifier = Modifier.fillMaxWidth())

            SectionHeader("Data Link Params")

            OptionPickerField("Differential Format", diffFormat, RadioOptionLists.diffFormats) { diffFormat = it }

            if (initial.datalink == BaseDatalinkType.INTERNAL_RADIO || initial.datalink == BaseDatalinkType.EXTERNAL_RADIO || initial.datalink == BaseDatalinkType.CELL_AND_EXT_RADIO) {
                OptionPickerField("Protocol", protocol, RadioOptionLists.protocols) { protocol = it }
                OptionPickerField("Channel Bandwidth", bandwidth, RadioOptionLists.bandwidths) { bandwidth = it }
                OptionPickerField("Baud", baud, RadioOptionLists.bauds) { baud = it }
                OptionPickerField("Channel", channel, RadioOptionLists.channels) { channel = it }
                OutlinedTextField(freq, { freq = it }, label = { Text("Frequency (MHz)") }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Daya Radio Tinggi (High Power)", Modifier.weight(1f))
                    Switch(highPower, { highPower = it })
                }
            }

            if (initial.datalink == BaseDatalinkType.CELL_NETWORK || initial.datalink == BaseDatalinkType.CELL_AND_EXT_RADIO || initial.datalink == BaseDatalinkType.UAV_BASE) {
                OutlinedTextField(casterHost, { casterHost = it }, label = { Text("Caster / Server IP") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(casterPort, { casterPort = it }, label = { Text("Port") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(casterMp, { casterMp = it }, label = { Text("Mountpoint") }, modifier = Modifier.weight(2f))
                }
                OutlinedTextField(casterPass, { casterPass = it }, label = { Text("Source Password") }, modifier = Modifier.fillMaxWidth())
            }

            OutlinedTextField(elevMask, { elevMask = it }, label = { Text("Elevation Mask (°)") }, modifier = Modifier.fillMaxWidth())

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Mulai di Titik Diketahui (Known Position)", Modifier.weight(1f))
                Switch(useKnown, { useKnown = it })
            }
            if (useKnown) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(lat, { lat = it }, label = { Text("Lat") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(lon, { lon = it }, label = { Text("Lon") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(h, { h = it }, label = { Text("H (m)") }, modifier = Modifier.weight(1f))
                }
                OutlinedButton(
                    onClick = {
                        lat = liveFix.latDeg.toString()
                        lon = liveFix.lonDeg.toString()
                        h = liveFix.ellipHeight.toString()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Ambil Koordinat GNSS Saat Ini") }
            }

            SectionHeader("GNSS Static Recording")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Rekam Data Statik Bersamaan (Start Logging)", Modifier.weight(1f))
                Switch(startLogging, { startLogging = it })
            }
        }
    }
}

@Composable
private fun DatalinkOptionRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(38.dp).clip(CircleShape).background(TerraFixColors.AccentAmber.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = TerraFixColors.AccentAmber, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
}
