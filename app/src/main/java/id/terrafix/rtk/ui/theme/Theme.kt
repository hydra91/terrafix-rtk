package id.terrafix.rtk.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class TerraFixVisuals(
    val preset: ThemePreset = ThemePreset.KACA_KRISTAL,
    val layoutStyle: ThemeLayoutStyle = ThemeLayoutStyle.BENTO_GLASS,
    val headerStyle: HeaderStyle = HeaderStyle.AURORA_GLASS,
    val dockStyle: DockStyle = DockStyle.FLOATING_GLASS_PILL,
    val bgStyle: BackgroundStyle = BackgroundStyle.AURORA_GLASS,
    val headerBg: Color = Color(0xD90F2942),
    val headerFg: Color = Color.White,
    val navBarBg: Color = Color(0xE8FFFFFF),
    val navSelectedBg: Color = Color(0xFF0284C7),
    val navSelectedFg: Color = Color.White,
    val navUnselectedFg: Color = Color(0xFF475569),
    val cardBg: Color = Color(0xCCFFFFFF),
    val cardBorder: Color = Color(0xB3FFFFFF),
    val cardRadiusDp: Int = 20,
    val accentPrimary: Color = Color(0xFF0284C7),
    val accentSecondary: Color = Color(0xFF10B981),
    val isDark: Boolean = false,
    val isGlass: Boolean = true
)

val LocalTerraFixVisuals = staticCompositionLocalOf { TerraFixVisuals() }

private val KacaKristalColors = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    secondary = Color(0xFF0F2942),
    onSecondary = Color.White,
    tertiary = Color(0xFFF97316),
    background = Color(0xFFE6F4F9),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xD9FFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFBAE6FD),
    onSurfaceVariant = Color(0xFF334155),
    error = TerraFixColors.SingleRed
)

private val SurveiKlasikColors = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color.White,
    secondary = Color(0xFF0F172A),
    onSecondary = Color.White,
    tertiary = Color(0xFFEA580C),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF334155),
    error = TerraFixColors.SingleRed
)

private val TaktisGelapColors = darkColorScheme(
    primary = Color(0xFF06B6D4),
    onPrimary = Color(0xFF04141C),
    secondary = Color(0xFF0B1320),
    onSecondary = Color(0xFFE2E8F0),
    tertiary = Color(0xFFF59E0B),
    background = Color(0xFF05080F),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF0F1726),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFF94A3B8),
    error = Color(0xFFF87171)
)

private val TopografiHangatColors = lightColorScheme(
    primary = Color(0xFF1B4332),
    onPrimary = Color.White,
    secondary = Color(0xFF2D4739),
    onSecondary = Color(0xFFF8F4EB),
    tertiary = Color(0xFFC2592B),
    background = Color(0xFFF4EFE4),
    onBackground = Color(0xFF1E2A22),
    surface = Color(0xFFFDFBF6),
    onSurface = Color(0xFF1E2A22),
    surfaceVariant = Color(0xFFDDD5C4),
    onSurfaceVariant = Color(0xFF4B584E),
    error = Color(0xFFB91C1C)
)

private val IosCerahColors = lightColorScheme(
    primary = Color(0xFF007AFF),
    onPrimary = Color.White,
    secondary = Color(0xFF1C1C1E),
    onSecondary = Color.White,
    tertiary = Color(0xFFFF9500),
    background = Color(0xFFF2F2F7),
    onBackground = Color(0xFF000000),
    surface = Color.White,
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFE5E5EA),
    onSurfaceVariant = Color(0xFF636366),
    error = Color(0xFFFF3B30)
)

private val IosGelapColors = darkColorScheme(
    primary = Color(0xFF0A84FF),
    onPrimary = Color.White,
    secondary = Color(0xFF1C1C1E),
    onSecondary = Color.White,
    tertiary = Color(0xFFFF9F0A),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF1C1C1E),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFFAEAEB2),
    error = Color(0xFFFF453A)
)

private val IosLiquidGlassColors = lightColorScheme(
    primary = Color(0xFF007AFF),
    onPrimary = Color.White,
    secondary = Color(0xFF0F172A),
    onSecondary = Color.White,
    tertiary = Color(0xFF14B8A6),
    background = Color(0xFFEBF4FF),
    onBackground = Color(0xFF0B1324),
    surface = Color(0xB8FFFFFF),
    onSurface = Color(0xFF0B1324),
    surfaceVariant = Color(0xFFCFE4FF),
    onSurfaceVariant = Color(0xFF334155),
    error = Color(0xFFFF3B30)
)

private val HighContrastColors = lightColorScheme(
    primary = Color(0xFF064E3B),
    onPrimary = Color.White,
    secondary = Color.Black,
    onSecondary = Color.White,
    tertiary = Color(0xFFB45309),
    background = Color.White,
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Color.Black,
    surfaceVariant = Color(0xFF94A3B8),
    onSurfaceVariant = Color.Black,
    error = Color(0xFFB91C1C)
)

@Composable
fun TerraFixTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    themePreset: ThemePreset = ThemePreset.KACA_KRISTAL,
    highContrast: Boolean = false,
    content: @Composable () -> Unit
) {
    val (colors, visuals) = when {
        highContrast -> HighContrastColors to TerraFixVisuals(
            preset = ThemePreset.SURVEI_KLASIK,
            layoutStyle = ThemeLayoutStyle.PRECISION_GRID_2X2,
            headerStyle = HeaderStyle.CLASSIC_BAR,
            dockStyle = DockStyle.CLASSIC_BAR,
            bgStyle = BackgroundStyle.PLAIN,
            headerBg = Color.Black,
            headerFg = Color.White,
            navBarBg = Color.Black,
            navSelectedBg = Color(0xFF064E3B),
            navSelectedFg = Color.White,
            navUnselectedFg = Color(0xFFCBD5E1),
            cardBg = Color.White,
            cardBorder = Color.Black,
            cardRadiusDp = 12,
            accentPrimary = Color(0xFF064E3B),
            accentSecondary = Color(0xFFB45309),
            isDark = false,
            isGlass = false
        )
        themePreset == ThemePreset.KACA_KRISTAL -> KacaKristalColors to TerraFixVisuals(
            preset = ThemePreset.KACA_KRISTAL,
            layoutStyle = ThemeLayoutStyle.BENTO_GLASS,
            headerStyle = HeaderStyle.AURORA_GLASS,
            dockStyle = DockStyle.FLOATING_GLASS_PILL,
            bgStyle = BackgroundStyle.AURORA_GLASS,
            headerBg = Color(0xD90F2942),
            headerFg = Color.White,
            navBarBg = Color(0xE8FFFFFF),
            navSelectedBg = Color(0xFF0284C7),
            navSelectedFg = Color.White,
            navUnselectedFg = Color(0xFF475569),
            cardBg = Color(0xC9FFFFFF),
            cardBorder = Color(0xCCFFFFFF),
            cardRadiusDp = 22,
            accentPrimary = Color(0xFF0284C7),
            accentSecondary = Color(0xFF10B981),
            isDark = false,
            isGlass = true
        )
        themePreset == ThemePreset.SURVEI_KLASIK -> SurveiKlasikColors to TerraFixVisuals(
            preset = ThemePreset.SURVEI_KLASIK,
            layoutStyle = ThemeLayoutStyle.PRECISION_GRID_2X2,
            headerStyle = HeaderStyle.CLASSIC_BAR,
            dockStyle = DockStyle.CLASSIC_BAR,
            bgStyle = BackgroundStyle.PLAIN,
            headerBg = Color(0xFF0F172A),
            headerFg = Color.White,
            navBarBg = Color(0xFF0F172A),
            navSelectedBg = Color(0xFF0F766E),
            navSelectedFg = Color.White,
            navUnselectedFg = Color(0xFF94A3B8),
            cardBg = Color.White,
            cardBorder = Color(0xFFCBD5E1),
            cardRadiusDp = 14,
            accentPrimary = Color(0xFF0F766E),
            accentSecondary = Color(0xFFEA580C),
            isDark = false,
            isGlass = false
        )
        themePreset == ThemePreset.TAKTIS_GELAP -> TaktisGelapColors to TerraFixVisuals(
            preset = ThemePreset.TAKTIS_GELAP,
            layoutStyle = ThemeLayoutStyle.COCKPIT_ROWS,
            headerStyle = HeaderStyle.COCKPIT_RADAR,
            dockStyle = DockStyle.COCKPIT_STRIP,
            bgStyle = BackgroundStyle.OLED_PURE,
            headerBg = Color(0xFF090F1A),
            headerFg = Color(0xFFE2E8F0),
            navBarBg = Color(0xFF090F1A),
            navSelectedBg = Color(0xFF06B6D4),
            navSelectedFg = Color(0xFF06B6D4),
            navUnselectedFg = Color(0xFF64748B),
            cardBg = Color(0xFF0F1726),
            cardBorder = Color(0xFF1E3A5F),
            cardRadiusDp = 14,
            accentPrimary = Color(0xFF06B6D4),
            accentSecondary = Color(0xFF10B981),
            isDark = true,
            isGlass = false
        )
        themePreset == ThemePreset.TOPOGRAFI_HANGAT -> TopografiHangatColors to TerraFixVisuals(
            preset = ThemePreset.TOPOGRAFI_HANGAT,
            layoutStyle = ThemeLayoutStyle.HERO_3COL_TOPO,
            headerStyle = HeaderStyle.TOPO_BANNER,
            dockStyle = DockStyle.CLASSIC_BAR,
            bgStyle = BackgroundStyle.TOPO_CONTOUR,
            headerBg = Color(0xFF1B4332),
            headerFg = Color(0xFFFDFBF6),
            navBarBg = Color(0xFF1B4332),
            navSelectedBg = Color(0xFF2D9C6C),
            navSelectedFg = Color.White,
            navUnselectedFg = Color(0xFFA3B8AD),
            cardBg = Color(0xF5FDFBF6),
            cardBorder = Color(0xFFD5CCB8),
            cardRadiusDp = 16,
            accentPrimary = Color(0xFF1B4332),
            accentSecondary = Color(0xFFC2592B),
            isDark = false,
            isGlass = false
        )
        themePreset == ThemePreset.IOS_CERAH -> IosCerahColors to TerraFixVisuals(
            preset = ThemePreset.IOS_CERAH,
            layoutStyle = ThemeLayoutStyle.IOS_GROUPED_LIST,
            headerStyle = HeaderStyle.IOS_FROSTED,
            dockStyle = DockStyle.IOS_TAB_BAR,
            bgStyle = BackgroundStyle.PLAIN,
            headerBg = Color(0xF2F9F9FB),
            headerFg = Color(0xFF000000),
            navBarBg = Color(0xF5F9F9FB),
            navSelectedBg = Color(0x1A007AFF),
            navSelectedFg = Color(0xFF007AFF),
            navUnselectedFg = Color(0xFF8E8E93),
            cardBg = Color.White,
            cardBorder = Color(0xFFE5E5EA),
            cardRadiusDp = 16,
            accentPrimary = Color(0xFF007AFF),
            accentSecondary = Color(0xFF34C759),
            isDark = false,
            isGlass = false
        )
        themePreset == ThemePreset.IOS_GELAP -> IosGelapColors to TerraFixVisuals(
            preset = ThemePreset.IOS_GELAP,
            layoutStyle = ThemeLayoutStyle.IOS_CONTROL_CENTER,
            headerStyle = HeaderStyle.IOS_FROSTED,
            dockStyle = DockStyle.IOS_TAB_BAR,
            bgStyle = BackgroundStyle.OLED_PURE,
            headerBg = Color(0xF2121214),
            headerFg = Color.White,
            navBarBg = Color(0xF5121214),
            navSelectedBg = Color(0x260A84FF),
            navSelectedFg = Color(0xFF0A84FF),
            navUnselectedFg = Color(0xFF8E8E93),
            cardBg = Color(0xFF1C1C1E),
            cardBorder = Color(0xFF2C2C2E),
            cardRadiusDp = 24,
            accentPrimary = Color(0xFF0A84FF),
            accentSecondary = Color(0xFF30D158),
            isDark = true,
            isGlass = false
        )
        else -> IosLiquidGlassColors to TerraFixVisuals(
            preset = ThemePreset.IOS_LIQUID_GLASS,
            layoutStyle = ThemeLayoutStyle.IOS_LIQUID_GLASS,
            headerStyle = HeaderStyle.DYNAMIC_ISLAND,
            dockStyle = DockStyle.LIQUID_CAPSULE,
            bgStyle = BackgroundStyle.LIQUID_MESH,
            headerBg = Color(0xEB0B1120),
            headerFg = Color.White,
            navBarBg = Color(0xCCFFFFFF),
            navSelectedBg = Color(0xFF007AFF),
            navSelectedFg = Color.White,
            navUnselectedFg = Color(0xFF334155),
            cardBg = Color(0xA8FFFFFF),
            cardBorder = Color(0xE6FFFFFF),
            cardRadiusDp = 26,
            accentPrimary = Color(0xFF007AFF),
            accentSecondary = Color(0xFF14B8A6),
            isDark = false,
            isGlass = true
        )
    }

    val shapes = Shapes(
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(22.dp),
        extraLarge = RoundedCornerShape(28.dp)
    )

    CompositionLocalProvider(LocalTerraFixVisuals provides visuals) {
        MaterialTheme(
            colorScheme = colors,
            typography = TerraFixTypography,
            shapes = shapes,
            content = content
        )
    }
}
