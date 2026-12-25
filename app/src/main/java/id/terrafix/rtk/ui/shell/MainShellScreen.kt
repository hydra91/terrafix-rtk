package id.terrafix.rtk.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.terrafix.rtk.AppContainer
import id.terrafix.rtk.ui.config.*
import id.terrafix.rtk.ui.project.*
import id.terrafix.rtk.ui.survey.*
import id.terrafix.rtk.ui.theme.*
import kotlinx.coroutines.launch

private data class MenuTile(
    val title: String,
    val icon: ImageVector,
    val accent: Color,
    val badge: String? = null,
    val onClick: () -> Unit
)

@Composable
fun MainShellScreen(container: AppContainer) {
    val settings by container.activeSettings.collectAsState()
    val fix by container.gnss.fixState.collectAsState()
    val ntrip by container.gnss.ntripStatus.collectAsState()
    val activeProject by container.activeProject.collectAsState()
    val strings = Strings.of(settings.language)
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    var backStack by remember { mutableStateOf<List<Screen>>(listOf(Screen.Home(MainTab.PROJECT))) }
    val current = backStack.last()

    fun push(s: Screen) { backStack = backStack + s }
    fun pop() { if (backStack.size > 1) backStack = backStack.dropLast(1) }
    fun switchTab(tab: MainTab) { backStack = listOf(Screen.Home(tab)) }

    BackHandler(enabled = backStack.size > 1 || drawerState.isOpen) {
        if (drawerState.isOpen) scope.launch { drawerState.close() } else pop()
    }

    // Listen for Base-change alerts
    var baseAlertMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        container.gnss.baseAlerts.collect { alert -> baseAlertMsg = alert.message }
    }
    baseAlertMsg?.let { msg ->
        AlertDialog(
            onDismissRequest = { baseAlertMsg = null },
            title = { Text("Peringatan Base Berubah!") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { baseAlertMsg = null }) { Text("OK") } }
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            DrawerContent(
                settings = settings,
                activeProjectName = activeProject?.name ?: "Proyek_Default",
                strings = strings,
                onNavigate = { target ->
                    scope.launch { drawerState.close() }
                    push(target)
                },
                onToggleWarnBase = { v -> scope.launch { container.settingsRepo.update { it.copy(warnBaseChanges = v) } } },
                onToggleUploadPos = { v -> scope.launch { container.settingsRepo.update { it.copy(uploadPositionEnabled = v) } } },
                onToggleRecordTrack = { v -> scope.launch { container.settingsRepo.update { it.copy(recordTrack = v) } } },
                onToggleFloatBtn = { v -> scope.launch { container.settingsRepo.update { it.copy(showFloatButton = v) } } }
            )
        }
    ) {
        when (val screen = current) {
            is Screen.Home -> {
                Scaffold(
                    topBar = {
                        LiveRtkBar(
                            fix = fix,
                            ntrip = ntrip,
                            strings = strings,
                            onMenuClick = { scope.launch { drawerState.open() } },
                            onConnectClick = { push(Screen.ConnectInstrument) }
                        )
                    },
                    floatingActionButton = {
                        if (settings.showFloatButton) {
                            SmallFloatingActionButton(
                                onClick = { push(Screen.RawTerminal) },
                                containerColor = TerraFixColors.PrimaryTeal,
                                contentColor = Color.White
                            ) {
                                Icon(Icons.Default.Terminal, contentDescription = "Raw Terminal")
                            }
                        }
                    },
                    bottomBar = {
                        val visuals = LocalTerraFixVisuals.current
                        NavigationBar(containerColor = visuals.navBarBg) {
                            listOf(
                                Triple(MainTab.PROJECT, strings.tabProject, Icons.Default.Folder),
                                Triple(MainTab.SURVEY, strings.tabSurvey, Icons.Default.MyLocation),
                                Triple(MainTab.CONFIG, strings.tabConfig, Icons.Default.Settings),
                                Triple(MainTab.TOOLS, strings.tabTools, Icons.Default.Build)
                            ).forEach { (tab, label, icon) ->
                                val selected = screen.tab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { switchTab(tab) },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color.White,
                                        selectedTextColor = TerraFixColors.FloatAmber,
                                        indicatorColor = TerraFixColors.PrimaryTeal,
                                        unselectedIconColor = Color(0xFF94A3B8),
                                        unselectedTextColor = Color(0xFF94A3B8)
                                    )
                                )
                            }
                        }
                    }
                ) { pad ->
                    val tiles = remember(screen.tab, strings) { buildTabTiles(screen.tab, strings, ::push) }
                    val cols = if (settings.themeStyle == ThemeStyle.COMPACT_LIST) 1 else 3
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(cols),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(pad).fillMaxSize()
                    ) {
                        items(tiles) { tile ->
                            TileCard(tile, compact = cols == 1)
                        }
                    }
                }
            }
            // Project routes
            Screen.Projects -> ProjectsScreen(container, ::pop)
            Screen.CoordinateSystem -> CoordinateSystemScreen(container, ::pop)
            Screen.SinglePointLoc -> SinglePointLocScreen(container, ::pop)
            Screen.Points -> PointsScreen(container, onBack = ::pop, onStakeout = { ptId -> push(Screen.PointStakeout(ptId)) })
            Screen.LinesArcs -> LinesArcsScreen(container, onBack = ::pop, onStakeout = { id -> push(Screen.LineArcStakeout(id)) })
            Screen.Images -> ImagesScreen(container, ::pop)
            Screen.Codes -> CodesScreen(container, ::pop)
            Screen.Layers -> LayersScreen(container, ::pop)
            is Screen.ImportExport -> ImportExportScreen(container, screen.isExport, ::pop)
            // Survey routes
            Screen.MapSurvey -> MapSurveyScreen(container, ::pop)
            Screen.PointSurvey -> PointSurveyScreen(container, ::pop)
            Screen.AreaSurvey -> AreaSurveyScreen(container, ::pop)
            is Screen.PointStakeout -> PointStakeoutScreen(container, screen.initialPointId, ::pop)
            is Screen.LineArcStakeout -> LineArcStakeoutScreen(container, screen.initialLineId, ::pop)
            Screen.SiteCalibration -> SiteCalibrationScreen(container, ::pop)
            is Screen.BaseCorsShift -> BaseCorsShiftScreen(container, screen.isCors, ::pop)
            // Config routes
            Screen.ConnectInstrument -> ConnectInstrumentScreen(container, ::pop)
            Screen.OneClickFixed -> OneClickFixedScreen(container, ::pop)
            Screen.GnssRover -> GnssRoverScreen(container, ::pop)
            Screen.GnssBase -> GnssBaseScreen(container, ::pop)
            Screen.GnssStatic -> GnssStaticScreen(container, ::pop)
            Screen.InstrumentInfo -> InstrumentInfoScreen(container, ::pop)
            Screen.DriversCatalogWebUi -> DriversCatalogWebUiScreen(container, ::pop)
            Screen.RawTerminal -> RawTerminalScreen(container, ::pop)
            Screen.AdvancedConfig -> AdvancedConfigScreen(container, ::pop)
            // Tools routes (all 17 live!)
            Screen.InverseTool -> InverseScreen(container, ::pop)
            Screen.AreaTool -> AreaToolScreen(container, ::pop)
            Screen.TransformationTool -> TransformationScreen(container, ::pop)
            Screen.AngleConversionTool -> AngleConversionScreen(::pop)
            Screen.AreaSubdivisionTool -> AreaSubdivisionScreen(container, ::pop)
            Screen.PlotDeedTool -> PlotDeedScreen(container, ::pop)
            Screen.IntersectionTool -> IntersectionScreen(container, ::pop)
            is Screen.PointLineOffsetTool -> PointToLineAndOffsetScreen(container, screen.isOffset, ::pop)
            is Screen.DeflRotBisectTool -> DeflectionRotationBisectScreen(screen.mode, ::pop)
            is Screen.DivideOrAverageTool -> DivideLineAndAverageScreen(container, screen.isAverage, ::pop)
            is Screen.VolParamAdjTool -> VolumesAndMapAdjScreen(container, screen.mode, ::pop)
            // Advanced Project & Survey routes
            Screen.CadView -> CadViewScreen(container, ::pop)
            is Screen.ControlVerifiedSurvey -> ControlAndVerifiedSurveyScreen(container, screen.isVerified, ::pop)
            Screen.VisualSurvey -> VisualSurveyScreen(container, ::pop)
            is Screen.SurfacesScreen -> SurfacesAndStakeoutScreen(container, screen.isStakeout, ::pop)
            is Screen.RoadsScreen -> RoadsAndSideslopeScreen(container, screen.mode, ::pop)
            Screen.FoundationStakeout -> FoundationStakeoutScreen(container, ::pop)
            // Drawer routes
            Screen.SoftwareSettings -> SoftwareSettingsScreen(container, ::pop)
            Screen.BackupRestore -> BackupRestoreScreen(container, ::pop)
            Screen.InterfaceStyle -> InterfaceStyleScreen(container, ::pop)
            Screen.AudioPrompt -> AudioPromptScreen(container, ::pop)
            Screen.LocalizationPacks -> LocalizationPackagesScreen(container, ::pop)
            Screen.FieldGuide -> FieldGuideScreen(::pop)
            Screen.DiagnosticsLog -> DiagnosticsLogScreen(container, ::pop)
            Screen.AppUpdate -> AppUpdateScreen(container, ::pop)
            is Screen.Phase2Preview -> Phase2PreviewScreen(screen.title, screen.description, ::pop)
        }
    }
}

@Composable
private fun TileCard(tile: MenuTile, compact: Boolean) {
    val visuals = LocalTerraFixVisuals.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = visuals.cardBg,
        border = BorderStroke(if (visuals.isGlass) 1.5.dp else 1.dp, visuals.cardBorder),
        shadowElevation = if (visuals.isGlass) 3.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = tile.onClick)
    ) {
        if (compact) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(tile.icon, contentDescription = null, tint = tile.accent, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(12.dp))
                Text(tile.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                tile.badge?.let { Badge(containerColor = TerraFixColors.AccentAmber) { Text(it, color = Color.White) } }
            }
        } else {
            Box(Modifier.padding(10.dp).defaultMinSize(minHeight = 96.dp)) {
                tile.badge?.let {
                    Badge(
                        containerColor = TerraFixColors.AccentAmber.copy(alpha = 0.85f),
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) { Text(it, fontSize = 9.sp, color = Color.White) }
                }
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(tile.icon, contentDescription = null, tint = tile.accent, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = tile.title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                }
            }
        }
    }
}

private fun buildTabTiles(tab: MainTab, s: AppStrings, push: (Screen) -> Unit): List<MenuTile> {
    val teal = TerraFixColors.PrimaryTeal
    val amber = TerraFixColors.AccentAmber
    val blue = TerraFixColors.DgpsBlue
    val p2 = s.phase2Badge
    return when (tab) {
        MainTab.PROJECT -> listOf(
            MenuTile(s.mProjects, Icons.Default.FolderOpen, teal) { push(Screen.Projects) },
            MenuTile(s.mCoordSystem, Icons.Default.Public, teal) { push(Screen.CoordinateSystem) },
            MenuTile(s.mSinglePointLoc, Icons.Default.PinDrop, amber) { push(Screen.SinglePointLoc) },
            MenuTile(s.mPoints, Icons.Default.ScatterPlot, teal) { push(Screen.Points) },
            MenuTile(s.mLinesArcs, Icons.Default.Timeline, teal) { push(Screen.LinesArcs) },
            MenuTile(s.mSurfaces, Icons.Default.Terrain, teal) { push(Screen.SurfacesScreen(isStakeout = false)) },
            MenuTile(s.mRoads, Icons.Default.AddRoad, teal) { push(Screen.RoadsScreen("DESIGN")) },
            MenuTile(s.mImages, Icons.Default.PhotoCamera, teal) { push(Screen.Images) },
            MenuTile(s.mCodes, Icons.Default.Label, teal) { push(Screen.Codes) },
            MenuTile(s.mLayers, Icons.Default.Layers, teal) { push(Screen.Layers) },
            MenuTile(s.mImport, Icons.Default.FileDownload, amber) { push(Screen.ImportExport(isExport = false)) },
            MenuTile(s.mExport, Icons.Default.FileUpload, amber) { push(Screen.ImportExport(isExport = true)) },
            MenuTile(s.mMore, Icons.Default.AddCircleOutline, TerraFixColors.OfflineGray) { push(Screen.BackupRestore) }
        )
        MainTab.SURVEY -> listOf(
            MenuTile(s.mMapSurvey, Icons.Default.Map, teal) { push(Screen.MapSurvey) },
            MenuTile(s.mPointSurvey, Icons.Default.AddLocationAlt, teal) { push(Screen.PointSurvey) },
            MenuTile(s.mVisualSurvey, Icons.Default.CameraAlt, teal) { push(Screen.VisualSurvey) },
            MenuTile(s.mControlSurvey, Icons.Default.ChangeHistory, teal) { push(Screen.ControlVerifiedSurvey(isVerified = false)) },
            MenuTile(s.mVerifiedSurvey, Icons.Default.Verified, teal) { push(Screen.ControlVerifiedSurvey(isVerified = true)) },
            MenuTile(s.mPointStakeout, Icons.Default.Flag, amber) { push(Screen.PointStakeout()) },
            MenuTile(s.mLineArcStakeout, Icons.Default.LinearScale, amber) { push(Screen.LineArcStakeout()) },
            MenuTile(s.mSurfaceStakeout, Icons.Default.Landscape, amber) { push(Screen.SurfacesScreen(isStakeout = true)) },
            MenuTile(s.mAreaSurvey, Icons.Default.CropSquare, teal) { push(Screen.AreaSurvey) },
            MenuTile(s.mCadView, Icons.Default.Architecture, teal) { push(Screen.CadView) },
            MenuTile(s.mRoadStakeout, Icons.Default.EditRoad, amber) { push(Screen.RoadsScreen("STAKE")) },
            MenuTile(s.mSiteCalibration, Icons.Default.Transform, amber) { push(Screen.SiteCalibration) },
            MenuTile(s.mBaseShift, Icons.Default.CellTower, amber) { push(Screen.BaseCorsShift(isCors = false)) },
            MenuTile(s.mCorsShift, Icons.Default.SwapHoriz, amber) { push(Screen.BaseCorsShift(isCors = true)) },
            MenuTile(s.mSideslopeStakeout, Icons.Default.SignalCellularAlt, amber) { push(Screen.RoadsScreen("SIDE")) },
            MenuTile(s.mFoundationStakeout, Icons.Default.GridOn, amber) { push(Screen.FoundationStakeout) },
            MenuTile(s.mMore, Icons.Default.AddCircleOutline, TerraFixColors.OfflineGray) { push(Screen.MapSurvey) }
        )
        MainTab.CONFIG -> listOf(
            MenuTile(s.mConnect, Icons.Default.BluetoothConnected, teal) { push(Screen.ConnectInstrument) },
            MenuTile(s.mOneClickFixed, Icons.Default.FlashOn, TerraFixColors.FixGreen) { push(Screen.OneClickFixed) },
            MenuTile(s.mGnssRover, Icons.Default.Sensors, teal) { push(Screen.GnssRover) },
            MenuTile(s.mGnssBase, Icons.Default.CellTower, amber) { push(Screen.GnssBase) },
            MenuTile(s.mGnssStatic, Icons.Default.FiberManualRecord, TerraFixColors.SingleRed) { push(Screen.GnssStatic) },
            MenuTile(s.mInstrumentInfo, Icons.Default.SatelliteAlt, teal) { push(Screen.InstrumentInfo) },
            MenuTile(s.mDriversWebUi, Icons.Default.Language, amber) { push(Screen.DriversCatalogWebUi) },
            MenuTile(s.mRawTerminal, Icons.Default.Terminal, TerraFixColors.SlateNavy) { push(Screen.RawTerminal) },
            MenuTile(s.mAdvanced, Icons.Default.SettingsApplications, teal) { push(Screen.AdvancedConfig) },
            MenuTile(s.mMore, Icons.Default.AddCircleOutline, TerraFixColors.OfflineGray) { push(Screen.AudioPrompt) }
        )
        MainTab.TOOLS -> listOf(
            MenuTile(s.mInverse, Icons.Default.Straighten, teal) { push(Screen.InverseTool) },
            MenuTile(s.mArea, Icons.Default.SquareFoot, teal) { push(Screen.AreaTool) },
            MenuTile(s.mTransformation, Icons.Default.CompareArrows, teal) { push(Screen.TransformationTool) },
            MenuTile(s.mAngleConversion, Icons.Default.CompassCalibration, teal) { push(Screen.AngleConversionTool) },
            MenuTile(s.mMapAdjustment, Icons.Default.OpenWith, teal) { push(Screen.VolParamAdjTool("ADJ")) },
            MenuTile(s.mVolumes, Icons.Default.ViewInAr, teal) { push(Screen.VolParamAdjTool("VOL")) },
            MenuTile(s.mPlotDeed, Icons.Default.EditLocationAlt, teal) { push(Screen.PlotDeedTool) },
            MenuTile(s.mAreaSubdivision, Icons.Default.GridView, amber) { push(Screen.AreaSubdivisionTool) },
            MenuTile(s.mParamCalc, Icons.Default.Functions, teal) { push(Screen.VolParamAdjTool("PARAM")) },
            MenuTile(s.mPointToLine, Icons.Default.Height, teal) { push(Screen.PointLineOffsetTool(isOffset = false)) },
            MenuTile(s.mOffsetDist, Icons.Default.TurnRight, teal) { push(Screen.PointLineOffsetTool(isOffset = true)) },
            MenuTile(s.mDeflection, Icons.Default.CallSplit, teal) { push(Screen.DeflRotBisectTool("DEFL")) },
            MenuTile(s.mRotation, Icons.Default.RotateRight, teal) { push(Screen.DeflRotBisectTool("ROT")) },
            MenuTile(s.mIntersection, Icons.Default.Add, amber) { push(Screen.IntersectionTool) },
            MenuTile(s.mBisectAngle, Icons.Default.CallMerge, teal) { push(Screen.DeflRotBisectTool("BISECT")) },
            MenuTile(s.mDivideLine, Icons.Default.ContentCut, teal) { push(Screen.DivideOrAverageTool(isAverage = false)) },
            MenuTile(s.mPointAverage, Icons.Default.Functions, teal) { push(Screen.DivideOrAverageTool(isAverage = true)) }
        )
    }
}
