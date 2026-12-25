package id.terrafix.rtk.ui.shell

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.terrafix.rtk.core.license.LicenseManager
import id.terrafix.rtk.core.license.LicenseStatus
import id.terrafix.rtk.ui.theme.CoordMonoStyle
import id.terrafix.rtk.ui.theme.TerraFixColors
import kotlinx.coroutines.launch

@Composable
fun PaywallScreen(
    status: LicenseStatus,
    isBlocking: Boolean,
    onUnlocked: (LicenseStatus) -> Unit,
    onBack: (() -> Unit)? = null
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val deviceId = when (status) {
        is LicenseStatus.ProActive -> status.deviceId
        is LicenseStatus.TrialActive -> status.deviceId
        is LicenseStatus.TrialExpired -> status.deviceId
    }
    var checking by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf("") }
    var showManual by remember { mutableStateOf(false) }
    var manualCode by remember { mutableStateOf("") }

    // Auto-check online once when opening paywall
    LaunchedEffect(Unit) {
        if (status !is LicenseStatus.ProActive) {
            LicenseManager.checkOnlineApproval(ctx).onSuccess { newStatus ->
                if (newStatus is LicenseStatus.ProActive) onUnlocked(newStatus)
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!isBlocking && onBack != null) {
                Row(Modifier.fillMaxWidth()) {
                    TextButton(onClick = onBack) { Text("← Kembali") }
                }
            } else {
                Spacer(Modifier.height(10.dp))
            }

            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(
                        if (status is LicenseStatus.ProActive) TerraFixColors.FixGreen.copy(alpha = 0.16f)
                        else TerraFixColors.AccentAmber.copy(alpha = 0.16f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (status is LicenseStatus.ProActive) Icons.Default.Verified else Icons.Default.Lock,
                    contentDescription = null,
                    tint = if (status is LicenseStatus.ProActive) TerraFixColors.FixGreen else TerraFixColors.AccentAmber,
                    modifier = Modifier.size(38.dp)
                )
            }

            Text(
                text = when (status) {
                    is LicenseStatus.ProActive -> "TerraFix RTK Pro Aktif!"
                    is LicenseStatus.TrialActive -> "Masa Uji Coba (${LicenseManager.formatRemaining(status.remainingMs)})"
                    is LicenseStatus.TrialExpired -> "Masa Uji Coba 2 Hari Berakhir"
                },
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Text(
                text = when (status) {
                    is LicenseStatus.ProActive -> "Lisensi permanen aktif untuk perangkat ini. Bebas dipakai offline di lapangan selamanya."
                    else -> "Aktifkan TerraFix RTK Pro seharga Rp 55.000 (sekali bayar, permanen 1 perangkat) via Saweria dengan persetujuan otomatis."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            // Device ID Card
            Card(
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("ID PERANGKAT KAMU", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(deviceId, style = CoordMonoStyle, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    OutlinedButton(
                        onClick = {
                            val cb = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("TerraFix Device ID", deviceId))
                            feedback = "ID Perangkat $deviceId disalin! Tempel di kolom Pesan Saweria."
                        },
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Salin ID Perangkat")
                    }
                }
            }

            if (status !is LicenseStatus.ProActive) {
                // 3-step Auto-Approve instructions
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Cara Aktivasi Otomatis (Auto-Approve):", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("1. Tekan 'Salin ID Perangkat' di atas ($deviceId).", style = MaterialTheme.typography.bodySmall)
                        Text("2. Tekan 'Bayar Rp 55.000 via Saweria' lalu TEMPEL ID Perangkat di kolom Pesan Saweria (nominal minimal Rp 55.000).", style = MaterialTheme.typography.bodySmall)
                        Text("3. Setelah bayar sukses, kembali ke sini dan tekan 'Cek Aktivasi Otomatis' — aplikasi langsung terbuka permanen!", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Button(
                    onClick = {
                        val cb = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("TerraFix Device ID", deviceId))
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(LicenseManager.SAWERIA_URL)))
                        feedback = "ID $deviceId sudah otomatis disalin! Tempel di kolom Pesan Saweria saat bayar Rp 55.000."
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TerraFixColors.AccentAmber),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Bayar Rp 55.000 via Saweria", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }

                Button(
                    enabled = !checking,
                    onClick = {
                        scope.launch {
                            checking = true
                            feedback = "Memeriksa pembayaran Saweria untuk $deviceId..."
                            val res = LicenseManager.checkOnlineApproval(ctx)
                            checking = false
                            res.onSuccess { newStatus ->
                                if (newStatus is LicenseStatus.ProActive) {
                                    feedback = "Pembayaran terverifikasi! TerraFix RTK Pro aktif permanen."
                                    onUnlocked(newStatus)
                                } else {
                                    feedback = "Pembayaran belum terbaca untuk $deviceId. Pastikan nominal >= Rp 55.000 dan ID Perangkat tertulis di kolom Pesan Saweria."
                                }
                            }.onFailure {
                                feedback = "Gagal cek server: ${it.message}"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (checking) "Memeriksa..." else "Cek Aktivasi Otomatis", fontWeight = FontWeight.Bold)
                }

                TextButton(onClick = { showManual = !showManual }) {
                    Text(if (showManual) "Sembunyikan Kode Manual" else "Punya Kode Aktivasi Manual?")
                }

                if (showManual) {
                    OutlinedTextField(
                        value = manualCode,
                        onValueChange = { manualCode = it },
                        label = { Text("Kode Aktivasi (XXXX-XXXX-XXXX)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            if (LicenseManager.activateWithManualCode(ctx, manualCode)) {
                                feedback = "Aktivasi manual berhasil!"
                                onUnlocked(LicenseManager.loadStatus(ctx))
                            } else {
                                feedback = "Kode aktivasi tidak valid untuk perangkat $deviceId."
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Aktifkan dengan Kode")
                    }
                }
            }

            if (feedback.isNotEmpty()) {
                Text(
                    text = feedback,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
