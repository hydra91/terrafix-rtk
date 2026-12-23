package id.terrafix.rtk.ui.theme

import androidx.compose.ui.graphics.Color

enum class AppLanguage { ID, EN }
enum class ThemeStyle { MODERN_GRID, COMPACT_LIST, OUTDOOR_HIGH_CONTRAST }
enum class ThemeMode { SYSTEM, LIGHT, DARK }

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
