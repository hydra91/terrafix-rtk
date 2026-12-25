package id.terrafix.rtk.ui.shell

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.terrafix.rtk.core.gnss.FixQuality
import id.terrafix.rtk.core.gnss.GnssFixState
import id.terrafix.rtk.core.gnss.NtripStatus
import id.terrafix.rtk.ui.theme.AppStrings
import id.terrafix.rtk.ui.theme.BackgroundStyle
import id.terrafix.rtk.ui.theme.HeaderStyle
import id.terrafix.rtk.ui.theme.LocalTerraFixVisuals
import id.terrafix.rtk.ui.theme.TerraFixColors
import java.util.Locale

@Composable
fun ThemedBackground(modifier: Modifier = Modifier) {
    val visuals = LocalTerraFixVisuals.current
    when (visuals.bgStyle) {
        BackgroundStyle.AURORA_GLASS -> {
            Canvas(modifier.fillMaxSize()) {
                drawRect(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFFD8F0FB), Color(0xFFE7F7F2), Color(0xFFF1F7FC)),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x5506B6D4), Color.Transparent),
                        center = Offset(size.width * 0.15f, size.height * 0.12f),
                        radius = size.width * 0.7f
                    ),
                    center = Offset(size.width * 0.15f, size.height * 0.12f),
                    radius = size.width * 0.7f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x4410B981), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.48f),
                        radius = size.width * 0.65f
                    ),
                    center = Offset(size.width * 0.88f, size.height * 0.48f),
                    radius = size.width * 0.65f
                )
            }
        }
        BackgroundStyle.TOPO_CONTOUR -> {
            Canvas(modifier.fillMaxSize()) {
                drawRect(Color(0xFFF4EFE4))
                val lineColor = Color(0x226B7B65)
                val centers = listOf(
                    Offset(size.width * 0.85f, size.height * 0.18f),
                    Offset(size.width * 0.12f, size.height * 0.65f),
                    Offset(size.width * 0.78f, size.height * 0.88f)
                )
                centers.forEach { c ->
                    for (i in 1..6) {
                        drawOval(
                            color = lineColor,
                            topLeft = Offset(c.x - i * 68f, c.y - i * 44f),
                            size = androidx.compose.ui.geometry.Size(i * 136f, i * 88f),
                            style = Stroke(width = 1.5f)
                        )
                    }
                }
            }
        }
        BackgroundStyle.LIQUID_MESH -> {
            Canvas(modifier.fillMaxSize()) {
                drawRect(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFFD6EAFF), Color(0xFFE9F4FF), Color(0xFFE0F7F4))
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x50007AFF), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.08f),
                        radius = size.width * 0.75f
                    ),
                    center = Offset(size.width * 0.85f, size.height * 0.08f),
                    radius = size.width * 0.75f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x4014B8A6), Color.Transparent),
                        center = Offset(size.width * 0.1f, size.height * 0.78f),
                        radius = size.width * 0.7f
                    ),
                    center = Offset(size.width * 0.1f, size.height * 0.78f),
                    radius = size.width * 0.7f
                )
            }
        }
        BackgroundStyle.OLED_PURE -> {
            Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        }
        BackgroundStyle.PLAIN -> {
            Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        }
    }
}

@Composable
fun LiveRtkBar(
    fix: GnssFixState,
    ntrip: NtripStatus,
    strings: AppStrings,
    onMenuClick: () -> Unit,
    onConnectClick: () -> Unit
) {
    val visuals = LocalTerraFixVisuals.current
    val badgeColor = when {
        !fix.connected -> TerraFixColors.OfflineGray
        fix.fixQuality == FixQuality.FIXED -> TerraFixColors.FixGreen
        fix.fixQuality == FixQuality.FLOAT -> TerraFixColors.FloatAmber
        fix.fixQuality == FixQuality.DGPS -> TerraFixColors.DgpsBlue
        else -> TerraFixColors.SingleRed
    }
    val badgeText = if (!fix.connected) "OFFLINE" else fix.fixQuality.name
    val telemetryLine = if (fix.connected) {
        val link = when {
            ntrip.active -> "CORS ${ntrip.mountpoint}"
            fix.diffAgeSec >= 0 -> String.format(Locale.US, "RTK %.1fs", fix.diffAgeSec)
            else -> "GNSS"
        }
        String.format(
            Locale.US,
            "H:%.3fm  V:%.3fm  Sat:%d/%d  %s",
            fix.hrms.coerceAtMost(99.9),
            fix.vrms.coerceAtMost(99.9),
            fix.satUsed,
            fix.satInView,
            link
        )
    } else null

    when (visuals.headerStyle) {
        HeaderStyle.DYNAMIC_ISLAND -> {
            // iOS 26 Liquid Glass: floating glass buttons + centered Dynamic Island RTK pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xCCFFFFFF),
                    border = BorderStroke(1.2.dp, Color.White),
                    shadowElevation = 4.dp,
                    modifier = Modifier.size(40.dp),
                    onClick = onMenuClick
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu", tint = Color(0xFF0F172A), modifier = Modifier.size(20.dp))
                    }
                }
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xEB0B1120),
                    border = BorderStroke(1.dp, Color(0x44FFFFFF)),
                    shadowElevation = 6.dp,
                    modifier = Modifier.weight(1f),
                    onClick = onConnectClick
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(badgeColor))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "$badgeText • ${if (fix.connected) fix.transportLabel else strings.tapToConnect}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                            if (telemetryLine != null) {
                                Text(telemetryLine, fontSize = 10.sp, color = Color(0xFFCBD5E1), maxLines = 1)
                            }
                        }
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = Color(0xCCFFFFFF),
                    border = BorderStroke(1.2.dp, Color.White),
                    shadowElevation = 4.dp,
                    modifier = Modifier.size(40.dp),
                    onClick = onConnectClick
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.SatelliteAlt, contentDescription = null, tint = badgeColor, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        HeaderStyle.AURORA_GLASS -> {
            // Kaca Kristal: floating rounded frosted header bar
            Surface(
                shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
                color = visuals.headerBg,
                border = BorderStroke(1.dp, Color(0x44FFFFFF)),
                shadowElevation = 4.dp
            ) {
                StandardHeaderRow(
                    fix = fix,
                    badgeColor = badgeColor,
                    badgeText = badgeText,
                    telemetryLine = telemetryLine,
                    fgColor = Color.White,
                    subColor = Color(0xFFBAE6FD),
                    strings = strings,
                    onMenuClick = onMenuClick,
                    onConnectClick = onConnectClick
                )
            }
        }

        HeaderStyle.COCKPIT_RADAR -> {
            // Taktis Gelap: OLED cockpit header with glowing cyan bottom accent + radar ring
            Surface(color = visuals.headerBg, contentColor = visuals.headerFg) {
                Column {
                    StandardHeaderRow(
                        fix = fix,
                        badgeColor = badgeColor,
                        badgeText = badgeText,
                        telemetryLine = telemetryLine,
                        fgColor = Color(0xFFE2E8F0),
                        subColor = Color(0xFF38BDF8),
                        strings = strings,
                        onMenuClick = onMenuClick,
                        onConnectClick = onConnectClick,
                        radarMode = true
                    )
                    HorizontalDivider(color = Color(0xFF06B6D4).copy(alpha = 0.55f), thickness = 1.5.dp)
                }
            }
        }

        HeaderStyle.IOS_FROSTED -> {
            // iOS Cerah / iOS Gelap: translucent iOS bar with hairline divider
            Surface(color = visuals.headerBg, contentColor = visuals.headerFg) {
                Column {
                    StandardHeaderRow(
                        fix = fix,
                        badgeColor = badgeColor,
                        badgeText = badgeText,
                        telemetryLine = telemetryLine,
                        fgColor = visuals.headerFg,
                        subColor = if (visuals.isDark) Color(0xFFAEAEB2) else Color(0xFF636366),
                        strings = strings,
                        onMenuClick = onMenuClick,
                        onConnectClick = onConnectClick
                    )
                    HorizontalDivider(
                        color = if (visuals.isDark) Color(0xFF2C2C2E) else Color(0xFFD1D1D6),
                        thickness = 0.5.dp
                    )
                }
            }
        }

        HeaderStyle.TOPO_BANNER, HeaderStyle.CLASSIC_BAR -> {
            Surface(color = visuals.headerBg, contentColor = visuals.headerFg) {
                StandardHeaderRow(
                    fix = fix,
                    badgeColor = badgeColor,
                    badgeText = badgeText,
                    telemetryLine = telemetryLine,
                    fgColor = visuals.headerFg,
                    subColor = Color(0xFFCBD5E1),
                    strings = strings,
                    onMenuClick = onMenuClick,
                    onConnectClick = onConnectClick
                )
            }
        }
    }
}

@Composable
private fun StandardHeaderRow(
    fix: GnssFixState,
    badgeColor: Color,
    badgeText: String,
    telemetryLine: String?,
    fgColor: Color,
    subColor: Color,
    strings: AppStrings,
    onMenuClick: () -> Unit,
    onConnectClick: () -> Unit,
    radarMode: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onMenuClick) {
            Icon(Icons.Default.Menu, contentDescription = "Menu", tint = fgColor)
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
                        .clip(RoundedCornerShape(5.dp))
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
                    color = fgColor,
                    maxLines = 1
                )
            }
            if (telemetryLine != null) {
                Text(telemetryLine, fontSize = 11.sp, color = subColor, maxLines = 1)
            }
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(badgeColor.copy(alpha = if (radarMode) 0.18f else 0.22f))
                .clickable(onClick = onConnectClick),
            contentAlignment = Alignment.Center
        ) {
            if (radarMode) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(color = Color(0xFF06B6D4), style = Stroke(1.5f), radius = size.minDimension * 0.45f)
                    drawCircle(color = badgeColor.copy(alpha = 0.5f), style = Stroke(1f), radius = size.minDimension * 0.28f)
                }
            }
            Icon(Icons.Default.SatelliteAlt, contentDescription = null, tint = badgeColor, modifier = Modifier.size(18.dp))
        }
    }
}
