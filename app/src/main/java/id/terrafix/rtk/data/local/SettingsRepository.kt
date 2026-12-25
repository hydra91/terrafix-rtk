package id.terrafix.rtk.data.local

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import id.terrafix.rtk.ui.theme.AppLanguage
import id.terrafix.rtk.ui.theme.ThemeMode
import id.terrafix.rtk.ui.theme.ThemePreset
import id.terrafix.rtk.ui.theme.ThemeStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "terrafix_settings")

data class AppSettings(
    val operatorName: String = "Surveyor",
    val activeProjectId: Long = 1L,
    val language: AppLanguage = AppLanguage.ID,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val themePreset: ThemePreset = ThemePreset.KACA_KRISTAL,
    val themeStyle: ThemeStyle = ThemeStyle.MODERN_GRID,
    val coordOrder: String = "N,E,Z", // N,E,Z | E,N,Z | LAT,LON,H
    val decimalPrecision: Int = 3,
    val requireFixedOnly: Boolean = true,
    val maxHrms: Double = 0.05,
    val maxVrms: Double = 0.08,
    val maxPdop: Double = 4.0,
    val pointPrefix: String = "PT",
    val nextPointNumber: Int = 1,
    val keepScreenOn: Boolean = true,
    val volumeKeyMeasure: Boolean = true,
    val voiceMode: String = "VOICE", // VOICE | BEEP | OFF
    val voicePack: String = "SURVEYOR_SHORT", // SURVEYOR_SHORT | INDONESIAN | ENGLISH
    val voiceDebounceMs: Long = 2000L,
    val warnBaseChanges: Boolean = true,
    val recordTrack: Boolean = false,
    val showFloatButton: Boolean = true,
    val uploadPositionEnabled: Boolean = false,
    val uploadPositionUrl: String = "",
    val mockLocationEnabled: Boolean = false,
    val poleHeightMeters: Double = 2.0,
    val measureType: String = "VERTICAL",
    val selectedAntennaModel: String = "CHCNAV i50",
    val apcOffsetMeters: Double = 0.0890,
    val slantRadiusMeters: Double = 0.0760,
    val receiverReducedHeight: Boolean = false,
    val lastDeviceAddress: String = "",
    val lastDeviceName: String = "",
    val lastDriverBrand: String = "CHCNAV",
    val lastNtripProfileId: Long = 1L,
    val customXyzUrl: String = "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
    val mbtilesPath: String = "",
    val githubRepo: String = "hydra91/terrafix-rtk",
    val roverProfilesJson: String = "",
    val activeRoverProfileId: String = "rover_ntrip_1",
    val baseProfilesJson: String = "",
    val activeBaseProfileId: String = "base_radio_1"
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val OPERATOR = stringPreferencesKey("operator_name")
        val ACTIVE_PROJECT = longPreferencesKey("active_project_id")
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val THEME_STYLE = stringPreferencesKey("theme_style")
        val COORD_ORDER = stringPreferencesKey("coord_order")
        val DECIMALS = intPreferencesKey("decimals")
        val REQUIRE_FIXED = booleanPreferencesKey("require_fixed")
        val MAX_HRMS = doublePreferencesKey("max_hrms")
        val MAX_VRMS = doublePreferencesKey("max_vrms")
        val MAX_PDOP = doublePreferencesKey("max_pdop")
        val POINT_PREFIX = stringPreferencesKey("point_prefix")
        val NEXT_PT_NUM = intPreferencesKey("next_pt_num")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val VOLUME_KEY = booleanPreferencesKey("volume_key")
        val VOICE_MODE = stringPreferencesKey("voice_mode")
        val VOICE_PACK = stringPreferencesKey("voice_pack")
        val VOICE_DEBOUNCE = longPreferencesKey("voice_debounce")
        val WARN_BASE = booleanPreferencesKey("warn_base")
        val RECORD_TRACK = booleanPreferencesKey("record_track")
        val FLOAT_BTN = booleanPreferencesKey("float_btn")
        val UPLOAD_ON = booleanPreferencesKey("upload_on")
        val UPLOAD_URL = stringPreferencesKey("upload_url")
        val MOCK_LOC = booleanPreferencesKey("mock_loc")
        val POLE_H = doublePreferencesKey("pole_h")
        val MEASURE_TYPE = stringPreferencesKey("measure_type")
        val ANTENNA_MODEL = stringPreferencesKey("antenna_model")
        val APC_OFFSET = doublePreferencesKey("apc_offset")
        val SLANT_RADIUS = doublePreferencesKey("slant_radius")
        val RECV_REDUCED_H = booleanPreferencesKey("recv_reduced_h")
        val LAST_DEV_ADDR = stringPreferencesKey("last_dev_addr")
        val LAST_DEV_NAME = stringPreferencesKey("last_dev_name")
        val LAST_BRAND = stringPreferencesKey("last_brand")
        val LAST_NTRIP_ID = longPreferencesKey("last_ntrip_id")
        val XYZ_URL = stringPreferencesKey("xyz_url")
        val MBTILES_PATH = stringPreferencesKey("mbtiles_path")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val ROVER_PROFILES = stringPreferencesKey("rover_profiles_json")
        val ACTIVE_ROVER_PROF = stringPreferencesKey("active_rover_profile_id")
        val BASE_PROFILES = stringPreferencesKey("base_profiles_json")
        val ACTIVE_BASE_PROF = stringPreferencesKey("active_base_profile_id")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            operatorName = p[Keys.OPERATOR] ?: "Surveyor",
            activeProjectId = p[Keys.ACTIVE_PROJECT] ?: 1L,
            language = runCatching { AppLanguage.valueOf(p[Keys.LANGUAGE] ?: "ID") }.getOrDefault(AppLanguage.ID),
            themeMode = runCatching { ThemeMode.valueOf(p[Keys.THEME_MODE] ?: "LIGHT") }.getOrDefault(ThemeMode.LIGHT),
            themePreset = runCatching { ThemePreset.valueOf(p[Keys.THEME_PRESET] ?: "KACA_KRISTAL") }.getOrDefault(ThemePreset.KACA_KRISTAL),
            themeStyle = runCatching { ThemeStyle.valueOf(p[Keys.THEME_STYLE] ?: "MODERN_GRID") }.getOrDefault(ThemeStyle.MODERN_GRID),
            coordOrder = p[Keys.COORD_ORDER] ?: "N,E,Z",
            decimalPrecision = p[Keys.DECIMALS] ?: 3,
            requireFixedOnly = p[Keys.REQUIRE_FIXED] ?: true,
            maxHrms = p[Keys.MAX_HRMS] ?: 0.05,
            maxVrms = p[Keys.MAX_VRMS] ?: 0.08,
            maxPdop = p[Keys.MAX_PDOP] ?: 4.0,
            pointPrefix = p[Keys.POINT_PREFIX] ?: "PT",
            nextPointNumber = p[Keys.NEXT_PT_NUM] ?: 1,
            keepScreenOn = p[Keys.KEEP_SCREEN_ON] ?: true,
            volumeKeyMeasure = p[Keys.VOLUME_KEY] ?: true,
            voiceMode = p[Keys.VOICE_MODE] ?: "VOICE",
            voicePack = p[Keys.VOICE_PACK] ?: "SURVEYOR_SHORT",
            voiceDebounceMs = p[Keys.VOICE_DEBOUNCE] ?: 2000L,
            warnBaseChanges = p[Keys.WARN_BASE] ?: true,
            recordTrack = p[Keys.RECORD_TRACK] ?: false,
            showFloatButton = p[Keys.FLOAT_BTN] ?: true,
            uploadPositionEnabled = p[Keys.UPLOAD_ON] ?: false,
            uploadPositionUrl = p[Keys.UPLOAD_URL] ?: "",
            mockLocationEnabled = p[Keys.MOCK_LOC] ?: false,
            poleHeightMeters = p[Keys.POLE_H] ?: 2.0,
            measureType = p[Keys.MEASURE_TYPE] ?: "VERTICAL",
            selectedAntennaModel = p[Keys.ANTENNA_MODEL] ?: "CHCNAV i50",
            apcOffsetMeters = p[Keys.APC_OFFSET] ?: 0.0890,
            slantRadiusMeters = p[Keys.SLANT_RADIUS] ?: 0.0760,
            receiverReducedHeight = p[Keys.RECV_REDUCED_H] ?: false,
            lastDeviceAddress = p[Keys.LAST_DEV_ADDR] ?: "",
            lastDeviceName = p[Keys.LAST_DEV_NAME] ?: "",
            lastDriverBrand = p[Keys.LAST_BRAND] ?: "CHCNAV",
            lastNtripProfileId = p[Keys.LAST_NTRIP_ID] ?: 1L,
            customXyzUrl = p[Keys.XYZ_URL] ?: "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
            mbtilesPath = p[Keys.MBTILES_PATH] ?: "",
            githubRepo = p[Keys.GITHUB_REPO] ?: "hydra91/terrafix-rtk",
            roverProfilesJson = p[Keys.ROVER_PROFILES] ?: "",
            activeRoverProfileId = p[Keys.ACTIVE_ROVER_PROF] ?: "rover_ntrip_1",
            baseProfilesJson = p[Keys.BASE_PROFILES] ?: "",
            activeBaseProfileId = p[Keys.ACTIVE_BASE_PROF] ?: "base_radio_1"
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { p ->
            val current = AppSettings(
                operatorName = p[Keys.OPERATOR] ?: "Surveyor",
                activeProjectId = p[Keys.ACTIVE_PROJECT] ?: 1L,
                language = runCatching { AppLanguage.valueOf(p[Keys.LANGUAGE] ?: "ID") }.getOrDefault(AppLanguage.ID),
                themeMode = runCatching { ThemeMode.valueOf(p[Keys.THEME_MODE] ?: "LIGHT") }.getOrDefault(ThemeMode.LIGHT),
                themePreset = runCatching { ThemePreset.valueOf(p[Keys.THEME_PRESET] ?: "KACA_KRISTAL") }.getOrDefault(ThemePreset.KACA_KRISTAL),
                themeStyle = runCatching { ThemeStyle.valueOf(p[Keys.THEME_STYLE] ?: "MODERN_GRID") }.getOrDefault(ThemeStyle.MODERN_GRID),
                coordOrder = p[Keys.COORD_ORDER] ?: "N,E,Z",
                decimalPrecision = p[Keys.DECIMALS] ?: 3,
                requireFixedOnly = p[Keys.REQUIRE_FIXED] ?: true,
                maxHrms = p[Keys.MAX_HRMS] ?: 0.05,
                maxVrms = p[Keys.MAX_VRMS] ?: 0.08,
                maxPdop = p[Keys.MAX_PDOP] ?: 4.0,
                pointPrefix = p[Keys.POINT_PREFIX] ?: "PT",
                nextPointNumber = p[Keys.NEXT_PT_NUM] ?: 1,
                keepScreenOn = p[Keys.KEEP_SCREEN_ON] ?: true,
                volumeKeyMeasure = p[Keys.VOLUME_KEY] ?: true,
                voiceMode = p[Keys.VOICE_MODE] ?: "VOICE",
                voicePack = p[Keys.VOICE_PACK] ?: "SURVEYOR_SHORT",
                voiceDebounceMs = p[Keys.VOICE_DEBOUNCE] ?: 2000L,
                warnBaseChanges = p[Keys.WARN_BASE] ?: true,
                recordTrack = p[Keys.RECORD_TRACK] ?: false,
                showFloatButton = p[Keys.FLOAT_BTN] ?: true,
                uploadPositionEnabled = p[Keys.UPLOAD_ON] ?: false,
                uploadPositionUrl = p[Keys.UPLOAD_URL] ?: "",
                mockLocationEnabled = p[Keys.MOCK_LOC] ?: false,
                poleHeightMeters = p[Keys.POLE_H] ?: 2.0,
                measureType = p[Keys.MEASURE_TYPE] ?: "VERTICAL",
                selectedAntennaModel = p[Keys.ANTENNA_MODEL] ?: "CHCNAV i50",
                apcOffsetMeters = p[Keys.APC_OFFSET] ?: 0.0890,
                slantRadiusMeters = p[Keys.SLANT_RADIUS] ?: 0.0760,
                receiverReducedHeight = p[Keys.RECV_REDUCED_H] ?: false,
                lastDeviceAddress = p[Keys.LAST_DEV_ADDR] ?: "",
                lastDeviceName = p[Keys.LAST_DEV_NAME] ?: "",
                lastDriverBrand = p[Keys.LAST_BRAND] ?: "CHCNAV",
                lastNtripProfileId = p[Keys.LAST_NTRIP_ID] ?: 1L,
                customXyzUrl = p[Keys.XYZ_URL] ?: "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
                mbtilesPath = p[Keys.MBTILES_PATH] ?: "",
                githubRepo = p[Keys.GITHUB_REPO] ?: "hydra91/terrafix-rtk",
                roverProfilesJson = p[Keys.ROVER_PROFILES] ?: "",
                activeRoverProfileId = p[Keys.ACTIVE_ROVER_PROF] ?: "rover_ntrip_1",
                baseProfilesJson = p[Keys.BASE_PROFILES] ?: "",
                activeBaseProfileId = p[Keys.ACTIVE_BASE_PROF] ?: "base_radio_1"
            )
            val n = transform(current)
            p[Keys.OPERATOR] = n.operatorName
            p[Keys.ACTIVE_PROJECT] = n.activeProjectId
            p[Keys.LANGUAGE] = n.language.name
            p[Keys.THEME_MODE] = n.themeMode.name
            p[Keys.THEME_PRESET] = n.themePreset.name
            p[Keys.THEME_STYLE] = n.themeStyle.name
            p[Keys.COORD_ORDER] = n.coordOrder
            p[Keys.DECIMALS] = n.decimalPrecision
            p[Keys.REQUIRE_FIXED] = n.requireFixedOnly
            p[Keys.MAX_HRMS] = n.maxHrms
            p[Keys.MAX_VRMS] = n.maxVrms
            p[Keys.MAX_PDOP] = n.maxPdop
            p[Keys.POINT_PREFIX] = n.pointPrefix
            p[Keys.NEXT_PT_NUM] = n.nextPointNumber
            p[Keys.KEEP_SCREEN_ON] = n.keepScreenOn
            p[Keys.VOLUME_KEY] = n.volumeKeyMeasure
            p[Keys.VOICE_MODE] = n.voiceMode
            p[Keys.VOICE_PACK] = n.voicePack
            p[Keys.VOICE_DEBOUNCE] = n.voiceDebounceMs
            p[Keys.WARN_BASE] = n.warnBaseChanges
            p[Keys.RECORD_TRACK] = n.recordTrack
            p[Keys.FLOAT_BTN] = n.showFloatButton
            p[Keys.UPLOAD_ON] = n.uploadPositionEnabled
            p[Keys.UPLOAD_URL] = n.uploadPositionUrl
            p[Keys.MOCK_LOC] = n.mockLocationEnabled
            p[Keys.POLE_H] = n.poleHeightMeters
            p[Keys.MEASURE_TYPE] = n.measureType
            p[Keys.ANTENNA_MODEL] = n.selectedAntennaModel
            p[Keys.APC_OFFSET] = n.apcOffsetMeters
            p[Keys.SLANT_RADIUS] = n.slantRadiusMeters
            p[Keys.RECV_REDUCED_H] = n.receiverReducedHeight
            p[Keys.LAST_DEV_ADDR] = n.lastDeviceAddress
            p[Keys.LAST_DEV_NAME] = n.lastDeviceName
            p[Keys.LAST_BRAND] = n.lastDriverBrand
            p[Keys.LAST_NTRIP_ID] = n.lastNtripProfileId
            p[Keys.XYZ_URL] = n.customXyzUrl
            p[Keys.MBTILES_PATH] = n.mbtilesPath
            p[Keys.GITHUB_REPO] = n.githubRepo
            p[Keys.ROVER_PROFILES] = n.roverProfilesJson
            p[Keys.ACTIVE_ROVER_PROF] = n.activeRoverProfileId
            p[Keys.BASE_PROFILES] = n.baseProfilesJson
            p[Keys.ACTIVE_BASE_PROF] = n.activeBaseProfileId
        }
    }
}
