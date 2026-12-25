package id.terrafix.rtk.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.terrafix.rtk.core.license.LicenseManager
import id.terrafix.rtk.core.license.LicenseStatus
import id.terrafix.rtk.data.local.AppSettings
import id.terrafix.rtk.ui.theme.AppStrings
import id.terrafix.rtk.ui.theme.LocalTerraFixVisuals
import id.terrafix.rtk.ui.theme.TerraFixColors

@Composable
fun DrawerContent(
    settings: AppSettings,
    activeProjectName: String,
    licenseStatus: LicenseStatus,
    strings: AppStrings,
    onNavigate: (Screen) -> Unit,
    onToggleWarnBase: (Boolean) -> Unit,
    onToggleUploadPos: (Boolean) -> Unit,
    onToggleRecordTrack: (Boolean) -> Unit,
    onToggleFloatBtn: (Boolean) -> Unit
) {
    val visuals = LocalTerraFixVisuals.current
    ModalDrawerSheet(modifier = Modifier.width(300.dp)) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            // Operator Header (follows active theme)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(visuals.headerBg)
                    .statusBarsPadding()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(visuals.accentPrimary.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = visuals.headerFg, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(settings.operatorName, color = visuals.headerFg, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        text = activeProjectName,
                        color = visuals.headerFg.copy(alpha = 0.78f),
                        fontSize = 12.sp,
                        modifier = Modifier.clickable { onNavigate(Screen.Projects) }
                    )
                }
            }

            val licSub = when (licenseStatus) {
                is LicenseStatus.ProActive -> "Pro Aktif Permanen (${licenseStatus.deviceId})"
                is LicenseStatus.TrialActive -> "Uji Coba • Sisa ${LicenseManager.formatRemaining(licenseStatus.remainingMs)}"
                is LicenseStatus.TrialExpired -> "Masa Uji Coba Habis — Aktivasi Rp 55.000"
            }
            DrawerItem(Icons.Default.Verified, "Lisensi TerraFix Pro", licSub) { onNavigate(Screen.LicensePaywall) }
            HorizontalDivider()
            DrawerItem(Icons.Default.Tune, strings.dSoftwareSettings) { onNavigate(Screen.SoftwareSettings) }
            DrawerItem(Icons.Default.Archive, strings.dBackupRestore) { onNavigate(Screen.BackupRestore) }
            DrawerItem(Icons.Default.Palette, strings.dInterfaceStyle, settings.themePreset.title) { onNavigate(Screen.InterfaceStyle) }
            HorizontalDivider()
            DrawerItem(Icons.Default.RecordVoiceOver, strings.dAudioPrompt, "${settings.voiceMode} • ${settings.voicePack}") { onNavigate(Screen.AudioPrompt) }
            DrawerSwitch(Icons.Default.NotificationsActive, strings.dWarnBaseChanges, settings.warnBaseChanges, onToggleWarnBase)
            HorizontalDivider()
            DrawerItem(Icons.Default.CloudSync, strings.dLocalSync) { onNavigate(Screen.BackupRestore) }
            DrawerItem(Icons.Default.Groups, strings.dTeamShare) { onNavigate(Screen.BackupRestore) }
            DrawerSwitch(Icons.Default.Upload, strings.dUploadPosition, settings.uploadPositionEnabled, onToggleUploadPos)
            DrawerItem(Icons.Default.Public, strings.dLocalizationPacks) { onNavigate(Screen.LocalizationPacks) }
            HorizontalDivider()
            DrawerSwitch(Icons.Default.Timeline, strings.dRecordTrack, settings.recordTrack, onToggleRecordTrack)
            DrawerItem(Icons.AutoMirrored.Filled.MenuBook, strings.dFieldGuide) { onNavigate(Screen.FieldGuide) }
            DrawerSwitch(Icons.Default.SmartButton, strings.dFloatButton, settings.showFloatButton, onToggleFloatBtn)
            DrawerItem(Icons.Default.SystemUpdate, "Cek Update Aplikasi (GitHub)", "v${id.terrafix.rtk.BuildConfig.VERSION_NAME}") { onNavigate(Screen.AppUpdate) }
            DrawerItem(Icons.Default.BugReport, strings.dDiagnosticsLog) { onNavigate(Screen.DiagnosticsLog) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun DrawerItem(icon: ImageVector, title: String, subtitle: String? = null, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DrawerSwitch(icon: ImageVector, title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
