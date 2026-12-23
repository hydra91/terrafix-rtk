package id.terrafix.rtk

import id.terrafix.rtk.ui.theme.AppLanguage
import id.terrafix.rtk.ui.theme.Strings
import id.terrafix.rtk.ui.theme.TerraFixColors
import org.junit.Assert.assertEquals
import org.junit.Test

class FoundationSmokeTest {
    @Test
    fun defaultLanguageIsIndonesianAndSwitchesToEnglish() {
        assertEquals("Proyek", Strings.of(AppLanguage.ID).tabProject)
        assertEquals("Project", Strings.of(AppLanguage.EN).tabProject)
        assertEquals("Survei", Strings.of(AppLanguage.ID).tabSurvey)
        assertEquals("Konfigurasi", Strings.of(AppLanguage.ID).tabConfig)
        assertEquals("Alat Hitung", Strings.of(AppLanguage.ID).tabTools)
    }

    @Test
    fun brandPaletteMatchesFieldPrecisionSpec() {
        assertEquals(0xFF0F766EUL, TerraFixColors.PrimaryTeal.value shr 32)
        assertEquals(0xFF16A34AUL, TerraFixColors.FixGreen.value shr 32)
    }
}
