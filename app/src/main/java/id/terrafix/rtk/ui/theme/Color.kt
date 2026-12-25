package id.terrafix.rtk.ui.theme

import androidx.compose.ui.graphics.Color

enum class AppLanguage { ID, EN }
enum class ThemeStyle { MODERN_GRID, COMPACT_LIST, OUTDOOR_HIGH_CONTRAST }
enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class ThemeLayoutStyle {
    BENTO_GLASS,
    PRECISION_GRID_2X2,
    COCKPIT_ROWS,
    HERO_3COL_TOPO,
    IOS_GROUPED_LIST,
    IOS_CONTROL_CENTER,
    IOS_LIQUID_GLASS
}

enum class HeaderStyle {
    AURORA_GLASS,
    CLASSIC_BAR,
    COCKPIT_RADAR,
    TOPO_BANNER,
    IOS_FROSTED,
    DYNAMIC_ISLAND
}

enum class DockStyle {
    FLOATING_GLASS_PILL,
    CLASSIC_BAR,
    COCKPIT_STRIP,
    IOS_TAB_BAR,
    LIQUID_CAPSULE
}

enum class BackgroundStyle {
    AURORA_GLASS,
    PLAIN,
    OLED_PURE,
    TOPO_CONTOUR,
    LIQUID_MESH
}

enum class ThemePreset(
    val title: String,
    val badge: String,
    val layoutSubtitle: String,
    val description: String,
    val previewColors: List<Long>,
    val isDark: Boolean
) {
    KACA_KRISTAL(
        title = "Kaca Kristal",
        badge = "DEFAULT • KACA",
        layoutSubtitle = "Bento Kaca + Dock Melayang",
        description = "Kaca buram (Glassmorphism) di atas aurora biru-zamrud dengan kartu Bento asimetris",
        previewColors = listOf(0xFF0F2942, 0xFF06B6D4, 0xFFF97316, 0xFFE6F4F8),
        isDark = false
    ),
    SURVEI_KLASIK(
        title = "Survei Klasik",
        badge = "KLASIK",
        layoutSubtitle = "Grid Presisi 2×2",
        description = "Kertas terang Slate Navy & Signal Emerald ber-kontras tinggi dengan grid 2×2 presisi",
        previewColors = listOf(0xFF0F172A, 0xFF10B981, 0xFFEA580C, 0xFFF8FAFC),
        isDark = false
    ),
    TAKTIS_GELAP(
        title = "Taktis Gelap",
        badge = "OLED GELAP",
        layoutSubtitle = "Cockpit Dial + Daftar Baris",
        description = "Mode gelap OLED malam hari dengan dial radar satelit & daftar alat taktis penuh",
        previewColors = listOf(0xFF06B6D4, 0xFF10B981, 0xFFF59E0B, 0xFF070B12),
        isDark = true
    ),
    TOPOGRAFI_HANGAT(
        title = "Topografi Hangat",
        badge = "TOPOGRAFI",
        layoutSubtitle = "Sorotan + 3 Kolom Ramping",
        description = "Buku survei kertas krem berhias garis kontur peta dengan sorotan + 3 kartu vertikal",
        previewColors = listOf(0xFF1B4332, 0xFF2D9C6C, 0xFFC2592B, 0xFFF4EFE4),
        isDark = false
    ),
    IOS_CERAH(
        title = "iOS Cerah",
        badge = "IOS CERAH",
        layoutSubtitle = "iOS Grouped Inset List",
        description = "Tampilan bersih khas iPhone (#F2F2F7, SF Blue) dengan daftar Grouped Inset ala Settings",
        previewColors = listOf(0xFF007AFF, 0xFF34C759, 0xFFFF9500, 0xFFF2F2F7),
        isDark = false
    ),
    IOS_GELAP(
        title = "iOS Gelap",
        badge = "IOS GELAP",
        layoutSubtitle = "iOS Control Center Tiles",
        description = "Mode malam iPhone OLED hitam pekat dengan tile widget ala Control Center iOS",
        previewColors = listOf(0xFF0A84FF, 0xFF30D158, 0xFFFF9F0A, 0xFF000000),
        isDark = true
    ),
    IOS_LIQUID_GLASS(
        title = "iOS Liquid Glass",
        badge = "IOS 26 KACA",
        layoutSubtitle = "iOS Widget Kaca + Kapsul",
        description = "Kaca cair transparan ala iOS terbaru dengan Dynamic Island, widget kaca & dock melayang",
        previewColors = listOf(0xFF007AFF, 0xFF14B8A6, 0xFFFF3B30, 0xFFF0F7FF),
        isDark = false
    )
}

object TerraFixColors {
    val PrimaryTeal = Color(0xFF0F766E)
    val PrimaryTealDark = Color(0xFF14B8A6)
    val SlateNavy = Color(0xFF1E293B)
    val AccentAmber = Color(0xFFD97706)
    val FixGreen = Color(0xFF16A34A)
    val FloatAmber = Color(0xFFF59E0B)
    val SingleRed = Color(0xFFDC2626)
    val DgpsBlue = Color(0xFF2563EB)
    val OfflineGray = Color(0xFF64748B)
    val SurfaceDaylight = Color(0xFFF8FAFC)
    val CardDaylight = Color(0xFFFFFFFF)
    val SurfaceDark = Color(0xFF0F172A)
    val CardDark = Color(0xFF1E293B)
}
