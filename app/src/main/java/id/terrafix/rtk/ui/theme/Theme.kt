package id.terrafix.rtk.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class TerraFixVisuals(
    val headerBg: Color = TerraFixColors.SlateNavy,
    val navBarBg: Color = TerraFixColors.SlateNavy,
    val cardBorder: Color = Color(0xFFE2E8F0),
    val cardBg: Color = Color.White,
    val isGlass: Boolean = false
)

val LocalTerraFixVisuals = staticCompositionLocalOf { TerraFixVisuals() }

private val LightColors = lightColorScheme(
    primary = TerraFixColors.PrimaryTeal,
    onPrimary = Color.White,
    secondary = TerraFixColors.SlateNavy,
    onSecondary = Color.White,
    tertiary = TerraFixColors.AccentAmber,
    background = TerraFixColors.SurfaceDaylight,
    onBackground = TerraFixColors.SlateNavy,
    surface = TerraFixColors.CardDaylight,
    onSurface = TerraFixColors.SlateNavy,
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF334155),
    error = TerraFixColors.SingleRed
)

private val FrostedGlassColors = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    secondary = Color(0xFF0F172A),
    onSecondary = Color.White,
    tertiary = Color(0xFF0EA5E9),
    background = Color(0xFFEBF5FF),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xE6FFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFBAE6FD),
    onSurfaceVariant = Color(0xFF1E3A5F),
    error = TerraFixColors.SingleRed
)

private val ObsidianGlassColors = darkColorScheme(
    primary = Color(0xFF06B6D4),
    onPrimary = Color(0xFF02131A),
    secondary = Color(0xFF111C2E),
    onSecondary = Color(0xFFE2E8F0),
    tertiary = Color(0xFF38BDF8),
    background = Color(0xFF090E1A),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xCC132035),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1E3A5F),
    onSurfaceVariant = Color(0xFF94A3B8),
    error = Color(0xFFF87171)
)

private val TacticalSolarColors = lightColorScheme(
    primary = Color(0xFF2F5233),
    onPrimary = Color.White,
    secondary = Color(0xFF1C241E),
    onSecondary = Color(0xFFF4F1EA),
    tertiary = Color(0xFFB45309),
    background = Color(0xFFF4F1EA),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFFCFBF8),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFD6D0C4),
    onSurfaceVariant = Color(0xFF374151),
    error = Color(0xFFB91C1C)
)

private val AeroCarbonColors = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF042F2E),
    secondary = Color(0xFF1A202C),
    onSecondary = Color(0xFFE2E8F0),
    tertiary = Color(0xFFF59E0B),
    background = Color(0xFF141820),
    onBackground = Color(0xFFE2E8F0),
    surface = Color(0xFF1F2735),
    onSurface = Color(0xFFE2E8F0),
    surfaceVariant = Color(0xFF334155),
    onSurfaceVariant = Color(0xFF94A3B8),
    error = Color(0xFFF87171)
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

private val DarkColors = darkColorScheme(
    primary = TerraFixColors.PrimaryTealDark,
    onPrimary = Color(0xFF042F2E),
    secondary = Color(0xFF94A3B8),
    tertiary = TerraFixColors.FloatAmber,
    background = TerraFixColors.SurfaceDark,
    onBackground = Color(0xFFF1F5F9),
    surface = TerraFixColors.CardDark,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF334155),
    onSurfaceVariant = Color(0xFFCBD5E1),
    error = Color(0xFFF87171)
)

@Composable
fun TerraFixTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    themePreset: ThemePreset = ThemePreset.FIELD_PRECISION,
    highContrast: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val (colors, visuals) = when {
        highContrast -> HighContrastColors to TerraFixVisuals(
            headerBg = Color.Black, navBarBg = Color.Black, cardBorder = Color.Black, cardBg = Color.White
        )
        themePreset == ThemePreset.FROSTED_GLASS -> FrostedGlassColors to TerraFixVisuals(
            headerBg = Color(0xFF0C4A6E), navBarBg = Color(0xFF0C4A6E),
            cardBorder = Color(0xFF7DD3FC), cardBg = Color(0xE8FFFFFF), isGlass = true
        )
        themePreset == ThemePreset.OBSIDIAN_GLASS -> ObsidianGlassColors to TerraFixVisuals(
            headerBg = Color(0xFF0B1324), navBarBg = Color(0xFF0B1324),
            cardBorder = Color(0x6638BDF8), cardBg = Color(0xCC132035), isGlass = true
        )
        themePreset == ThemePreset.TACTICAL_SOLAR -> TacticalSolarColors to TerraFixVisuals(
            headerBg = Color(0xFF1C241E), navBarBg = Color(0xFF1C241E),
            cardBorder = Color(0xFFC7BFB0), cardBg = Color(0xFFFCFBF8)
        )
        themePreset == ThemePreset.AERO_CARBON -> AeroCarbonColors to TerraFixVisuals(
            headerBg = Color(0xFF0F131A), navBarBg = Color(0xFF0F131A),
            cardBorder = Color(0xFF334155), cardBg = Color(0xFF1F2735)
        )
        isDark -> DarkColors to TerraFixVisuals(
            headerBg = Color(0xFF0F172A), navBarBg = Color(0xFF0F172A),
            cardBorder = Color(0xFF334155), cardBg = TerraFixColors.CardDark
        )
        else -> LightColors to TerraFixVisuals()
    }
    CompositionLocalProvider(LocalTerraFixVisuals provides visuals) {
        MaterialTheme(
            colorScheme = colors,
            typography = TerraFixTypography,
            content = content
        )
    }
}
