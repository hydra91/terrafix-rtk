package id.terrafix.rtk.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.terrafix.rtk.core.gnss.FixQuality
import id.terrafix.rtk.core.gnss.GnssFixState
import id.terrafix.rtk.core.gnss.NtripStatus
import id.terrafix.rtk.ui.theme.AppStrings
import id.terrafix.rtk.ui.theme.TerraFixColors
import java.util.Locale

@Composable
fun LiveRtkBar(
    fix: GnssFixState,
    ntrip: NtripStatus,
    strings: AppStrings,
    onMenuClick: () -> Unit,
    onConnectClick: () -> Unit
) {
    val badgeColor = when {
        !fix.connected -> TerraFixColors.OfflineGray
        fix.fixQuality == FixQuality.FIXED -> TerraFixColors.FixGreen
        fix.fixQuality == FixQuality.FLOAT -> TerraFixColors.FloatAmber
        fix.fixQuality == FixQuality.DGPS -> TerraFixColors.DgpsBlue
        else -> TerraFixColors.SingleRed
    }
    val badgeText = if (!fix.connected) "OFFLINE" else fix.fixQuality.name

    val visuals = id.terrafix.rtk.ui.theme.LocalTerraFixVisuals.current
    Surface(color = visuals.headerBg, contentColor = Color.White) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onMenuClick) {
                Icon(Icons.Default.Menu, contentDescription = "Menu", tint = Color.White)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onConnectClick)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(badgeColor)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(badgeText, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (fix.connected) fix.transportLabel else strings.tapToConnect,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
                if (fix.connected) {
                    val link = when {
                        ntrip.active -> "CORS ${ntrip.mountpoint}"
                        fix.diffAgeSec >= 0 -> String.format(Locale.US, "RTK %.1fs", fix.diffAgeSec)
                        else -> "GNSS"
                    }
                    Text(
                        text = String.format(
                            Locale.US,
                            "H:%.3fm  V:%.3fm  Sat:%d/%d  %s",
                            fix.hrms.coerceAtMost(99.9),
                            fix.vrms.coerceAtMost(99.9),
                            fix.satUsed,
                            fix.satInView,
                            link
                        ),
                        fontSize = 11.sp,
                        color = Color(0xFFCBD5E1)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(badgeColor.copy(alpha = 0.25f))
                    .clickable(onClick = onConnectClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.SatelliteAlt, contentDescription = null, tint = badgeColor, modifier = Modifier.size(18.dp))
            }
        }
    }
}
