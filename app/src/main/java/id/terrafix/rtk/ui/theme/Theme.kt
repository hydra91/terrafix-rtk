package id.terrafix.rtk.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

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
    surfaceVariant = Color(0xFFCBD5E1),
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
    highContrast: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colors = when {
        highContrast -> HighContrastColors
        isDark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = colors,
        typography = TerraFixTypography,
        content = content
    )
}
