package id.terrafix.rtk.ui.theme

import androidx.compose.ui.graphics.Color

enum class AppLanguage { ID, EN }
enum class ThemeStyle { MODERN_GRID, COMPACT_LIST, OUTDOOR_HIGH_CONTRAST }
enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class ThemePreset(val title: String, val subtitle: String, val previewColors: List<Long>) {
    FIELD_PRECISION(
        "Field Precision (Teal)",
        "Siang hari bersih • kontras tinggi standar geodesi",
        listOf(0xFF0F766E, 0xFF1E293B, 0xFFF8FAFC)
    ),
    FROSTED_GLASS(
        "Frosted Glass (Kaca Terang)",
        "Efek kaca bening modern • tetap tajam di bawah matahari",
        listOf(0xFF0284C7, 0xFF0F172A, 0xFFE0F2FE)
    ),
    OBSIDIAN_GLASS(
        "Obsidian Glass (Kaca Gelap)",
        "Kaca gelap futuristik • aksen cyan, hemat AMOLED",
        listOf(0xFF06B6D4, 0xFF090E1A, 0xFF132035)
    ),
    TACTICAL_SOLAR(
        "Tactical Solar (Anti-Silau)",
        "Latar hangat anti-silau terik matahari • olive & tembaga",
        listOf(0xFF2F5233, 0xFF1C241E, 0xFFF4F1EA)
    ),
    AERO_CARBON(
        "Aero Carbon (Masa Depan)",
        "Grafit karbon matte + aksen mint titanium",
        listOf(0xFF2DD4BF, 0xFF141820, 0xFF1F2735)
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
