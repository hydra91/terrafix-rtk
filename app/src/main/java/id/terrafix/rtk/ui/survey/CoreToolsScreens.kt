package id.terrafix.rtk.ui.survey

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.terrafix.rtk.AppContainer
import id.terrafix.rtk.core.cogo.AngleUtils
import id.terrafix.rtk.core.cogo.AreaCalculator
import id.terrafix.rtk.core.cogo.InverseCalculator
import id.terrafix.rtk.core.geodesy.*
import id.terrafix.rtk.ui.shell.SubScreenScaffold
import id.terrafix.rtk.ui.theme.CoordMonoStyle
import java.util.Locale

@Composable
fun InverseScreen(container: AppContainer, onBack: () -> Unit) {
    var n1 by remember { mutableStateOf("1000.0") }; var e1 by remember { mutableStateOf("2000.0") }; var z1 by remember { mutableStateOf("10.0") }
    var n2 by remember { mutableStateOf("1004.0") }; var e2 by remember { mutableStateOf("2003.0") }; var z2 by remember { mutableStateOf("15.0") }

    val res = remember(n1, e1, z1, n2, e2, z2) {
        val a = GridCoord(n1.toDoubleOrNull() ?: 0.0, e1.toDoubleOrNull() ?: 0.0, z1.toDoubleOrNull() ?: 0.0)
        val b = GridCoord(n2.toDoubleOrNull() ?: 0.0, e2.toDoubleOrNull() ?: 0.0, z2.toDoubleOrNull() ?: 0.0)
        InverseCalculator.compute(a, b)
    }

    SubScreenScaffold("Invers (Titik ke Titik)", onBack) {
        Text("Titik 1 (Dari)", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(n1, { n1 = it }, label = { Text("N1") }, modifier = Modifier.weight(1f))
            OutlinedTextField(e1, { e1 = it }, label = { Text("E1") }, modifier = Modifier.weight(1f))
            OutlinedTextField(z1, { z1 = it }, label = { Text("Z1") }, modifier = Modifier.weight(1f))
        }
        Text("Titik 2 (Ke)", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(n2, { n2 = it }, label = { Text("N2") }, modifier = Modifier.weight(1f))
            OutlinedTextField(e2, { e2 = it }, label = { Text("E2") }, modifier = Modifier.weight(1f))
            OutlinedTextField(z2, { z2 = it }, label = { Text("Z2") }, modifier = Modifier.weight(1f))
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Azimuth: ${AngleUtils.formatDms(res.azimuthDeg)} (${AngleUtils.azimuthToQuadrantBearing(res.azimuthDeg)})", fontWeight = FontWeight.Bold)
                Text(String.format(Locale.US, "Jarak Datar (HD): %.4f m", res.horizontalDist), style = CoordMonoStyle)
                Text(String.format(Locale.US, "Jarak Miring (SD): %.4f m", res.slopeDist))
                Text(String.format(Locale.US, "ΔN: %+.4f  ΔE: %+.4f  ΔZ: %+.4f", res.deltaN, res.deltaE, res.deltaZ))
                Text(String.format(Locale.US, "Sudut Vertikal: %.4f° | Kemiringan: %.2f%%", res.verticalAngleDeg, res.gradePercent))
            }
        }
    }
}

@Composable
fun AreaToolScreen(container: AppContainer, onBack: () -> Unit) {
    val proj by container.activeProject.collectAsState()
    val points by remember(proj?.id) { container.projectRepo.observePoints(proj?.id ?: 1L) }.collectAsState(emptyList())
    val selectedIds = remember { mutableStateListOf<Long>() }
    val selectedVerts = selectedIds.mapNotNull { id -> points.firstOrNull { it.id == id }?.let { GridCoord(it.north, it.east, it.elev) } }
    val res = remember(selectedVerts) { AreaCalculator.computePolygon(selectedVerts) }

    SubScreenScaffold("Hitung Luas Poligon", onBack) {
        Text("Ketuk titik-titik berurutan searah keliling bidang (${selectedIds.size} dipilih):")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { selectedIds.clear() }) { Text("Reset Pilihan") }
            OutlinedButton(onClick = { selectedIds.clear(); selectedIds.addAll(points.map { it.id }) }) { Text("Pilih Semua") }
        }
        points.forEach { p ->
            val idx = selectedIds.indexOf(p.id)
            FilterChip(
                selected = idx >= 0,
                onClick = { if (idx >= 0) selectedIds.remove(p.id) else selectedIds.add(p.id) },
                label = { Text("${if (idx >= 0) "#${idx + 1} " else ""}${p.name} (N:${String.format(Locale.US, "%.2f", p.north)} E:${String.format(Locale.US, "%.2f", p.east)})") }
            )
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text(String.format(Locale.US, "Luas: %.3f m²", res.areaSqMeters), style = CoordMonoStyle)
                Text(String.format(Locale.US, "Hektar: %.5f Ha  |  Are: %.3f Are", res.areaHectares, res.areaAres))
                Text(String.format(Locale.US, "Keliling: %.3f m", res.perimeterMeters))
            }
        }
    }
}

@Composable
fun TransformationScreen(container: AppContainer, onBack: () -> Unit) {
    val crs by container.activeCrs.collectAsState()
    var lat by remember { mutableStateOf("-6.200000") }
    var lon by remember { mutableStateOf("106.816667") }
    var h by remember { mutableStateOf("50.0") }

    val grid = remember(lat, lon, h, crs) {
        GeodesyEngine.wgs84ToGrid(
            GeodeticCoord(lat.toDoubleOrNull() ?: 0.0, lon.toDoubleOrNull() ?: 0.0, h.toDoubleOrNull() ?: 0.0),
            crs,
            AntennaReduction(poleHeight = 0.0)
        )
    }
    val ecef = remember(lat, lon, h) {
        DatumTransform.geodeticToEcef(GeodeticCoord(lat.toDoubleOrNull() ?: 0.0, lon.toDoubleOrNull() ?: 0.0, h.toDoubleOrNull() ?: 0.0), Ellipsoid.WGS84)
    }

    SubScreenScaffold("Transformasi Koordinat", onBack) {
        Text("CRS Proyek Aktif: ${crs.name}", fontWeight = FontWeight.Bold)
        OutlinedTextField(lat, { lat = it }, label = { Text("Lintang WGS84 (Deg)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(lon, { lon = it }, label = { Text("Bujur WGS84 (Deg)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(h, { h = it }, label = { Text("Tinggi Ellipsoid (m)") }, modifier = Modifier.fillMaxWidth())
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Grid (${crs.id}):", fontWeight = FontWeight.Bold)
                Text(String.format(Locale.US, "N: %.4f m", grid.north), style = CoordMonoStyle)
                Text(String.format(Locale.US, "E: %.4f m", grid.east), style = CoordMonoStyle)
                Text(String.format(Locale.US, "Z: %.4f m", grid.elev), style = CoordMonoStyle)
                HorizontalDivider()
                Text(String.format(Locale.US, "ECEF X: %.3f  Y: %.3f  Z: %.3f", ecef.x, ecef.y, ecef.z))
            }
        }
    }
}

@Composable
fun AngleConversionScreen(onBack: () -> Unit) {
    var degStr by remember { mutableStateOf("135.5") }
    val deg = degStr.toDoubleOrNull() ?: 0.0

    SubScreenScaffold("Konversi Sudut", onBack) {
        OutlinedTextField(degStr, { degStr = it }, label = { Text("Sudut Derajat Desimal (DD.dddd°)") }, modifier = Modifier.fillMaxWidth())
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("DMS: ${AngleUtils.formatDms(deg)}", style = CoordMonoStyle)
                Text("Kuadran / Bearing: ${AngleUtils.azimuthToQuadrantBearing(deg)}", fontWeight = FontWeight.Bold)
                Text(String.format(Locale.US, "Radian: %.8f rad", AngleUtils.degToRad(deg)))
                Text(String.format(Locale.US, "Gradian (Gon): %.6f gon", AngleUtils.degToGon(deg)))
            }
        }
    }
}

@Composable
fun Phase2PreviewScreen(title: String, description: String, onBack: () -> Unit) {
    SubScreenScaffold(title, onBack) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Dijadwalkan di Fase 2", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                Text(description)
                Text("Seluruh fitur Fase 1 (Koneksi SOUTH/CHCNAV, NTRIP/Base UHF, Hotspot/WebUI, Suara BT/Single/Float/Fix, TM-3°/UTM, Survei/Stakeout, Impor/Ekspor, dan COGO inti) sudah aktif penuh dan siap dites di lapangan.")
            }
        }
    }
}
