package id.terrafix.rtk.ui.shell

enum class MainTab { PROJECT, SURVEY, CONFIG, TOOLS }

sealed interface Screen {
    data class Home(val tab: MainTab = MainTab.PROJECT) : Screen
    // Project
    data object Projects : Screen
    data object CoordinateSystem : Screen
    data object SinglePointLoc : Screen
    data object Points : Screen
    data object LinesArcs : Screen
    data object Images : Screen
    data object Codes : Screen
    data object Layers : Screen
    data class ImportExport(val isExport: Boolean) : Screen
    // Survey
    data object MapSurvey : Screen
    data object PointSurvey : Screen
    data object AreaSurvey : Screen
    data class PointStakeout(
        val initialPointId: Long? = null,
        val initialTargetN: Double? = null,
        val initialTargetE: Double? = null,
        val initialTargetZ: Double? = null,
        val initialTargetLabel: String? = null
    ) : Screen
    data class LineArcStakeout(val initialLineId: Long? = null) : Screen
    data object SiteCalibration : Screen
    data class BaseCorsShift(val isCors: Boolean) : Screen
    // Config
    data object ConnectInstrument : Screen
    data object OneClickFixed : Screen
    data object GnssRover : Screen
    data object GnssBase : Screen
    data object GnssStatic : Screen
    data object InstrumentInfo : Screen
    data object DriversCatalogWebUi : Screen
    data object RawTerminal : Screen
    data object AdvancedConfig : Screen
    // Tools (Full 17 COGO suite)
    data object InverseTool : Screen
    data object AreaTool : Screen
    data object TransformationTool : Screen
    data object AngleConversionTool : Screen
    data object AreaSubdivisionTool : Screen
    data object PlotDeedTool : Screen
    data object IntersectionTool : Screen
    data class PointLineOffsetTool(val isOffset: Boolean) : Screen
    data class DeflRotBisectTool(val mode: String) : Screen
    data class DivideOrAverageTool(val isAverage: Boolean) : Screen
    data class VolParamAdjTool(val mode: String) : Screen
    // Advanced Project & Survey
    data object CadView : Screen
    data class ControlVerifiedSurvey(val isVerified: Boolean) : Screen
    data object VisualSurvey : Screen
    data class SurfacesScreen(val isStakeout: Boolean) : Screen
    data class RoadsScreen(val mode: String) : Screen
    data object FoundationStakeout : Screen
    // Drawer Settings
    data object SoftwareSettings : Screen
    data object BackupRestore : Screen
    data object InterfaceStyle : Screen
    data object AudioPrompt : Screen
    data object LocalizationPacks : Screen
    data object FieldGuide : Screen
    data object DiagnosticsLog : Screen
    data object AppUpdate : Screen
    data object LicensePaywall : Screen
    // Phase 2 roadmap preview
    data class Phase2Preview(val title: String, val description: String) : Screen
}
