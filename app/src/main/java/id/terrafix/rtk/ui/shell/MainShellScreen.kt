package id.terrafix.rtk.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.terrafix.rtk.AppContainer
import id.terrafix.rtk.core.gnss.FixQuality
import id.terrafix.rtk.core.gnss.GnssFixState
import id.terrafix.rtk.ui.config.*
import id.terrafix.rtk.ui.project.*
import id.terrafix.rtk.ui.survey.*
import id.terrafix.rtk.ui.theme.*
import kotlinx.coroutines.launch
import java.util.Locale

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
                val visuals = LocalTerraFixVisuals.current
                Box(Modifier.fillMaxSize()) {
                    ThemedBackground(Modifier.fillMaxSize())
                    Scaffold(
                        containerColor = Color.Transparent,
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
                                    containerColor = visuals.accentPrimary,
                                    contentColor = Color.White,
                                    shape = if (visuals.isGlass) CircleShape else RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.Terminal, contentDescription = "Raw Terminal")
                                }
                            }
                        },
                        bottomBar = {
                            ThemedBottomDock(
                                activeTab = screen.tab,
                                strings = strings,
                                onSelectTab = ::switchTab
                            )
                        }
                    ) { pad ->
                        val tiles = remember(screen.tab, strings) { buildTabTiles(screen.tab, strings, ::push) }
                        val tabTitle = when (screen.tab) {
                            MainTab.PROJECT -> strings.tabProject
                            MainTab.SURVEY -> strings.tabSurvey
                            MainTab.CONFIG -> strings.tabConfig
                            MainTab.TOOLS -> strings.tabTools
                        }
                        ThemedTabContent(
                            tiles = tiles,
                            tabTitle = tabTitle,
                            projectName = activeProject?.name ?: "Proyek_Default",
                            fix = fix,
                            modifier = Modifier.padding(pad).fillMaxSize()
                        )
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
private fun ThemedBottomDock(
    activeTab: MainTab,
    strings: AppStrings,
    onSelectTab: (MainTab) -> Unit
) {
    val visuals = LocalTerraFixVisuals.current
    val items = listOf(
        Triple(MainTab.PROJECT, strings.tabProject, Icons.Default.Folder),
        Triple(MainTab.SURVEY, strings.tabSurvey, Icons.Default.MyLocation),
        Triple(MainTab.CONFIG, strings.tabConfig, Icons.Default.Settings),
        Triple(MainTab.TOOLS, strings.tabTools, Icons.Default.Build)
    )

    when (visuals.dockStyle) {
        DockStyle.FLOATING_GLASS_PILL, DockStyle.LIQUID_CAPSULE -> {
            val isLiquid = visuals.dockStyle == DockStyle.LIQUID_CAPSULE
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(if (isLiquid) 32.dp else 26.dp),
                    color = visuals.navBarBg,
                    border = BorderStroke(if (isLiquid) 1.5.dp else 1.2.dp, Color.White.copy(alpha = 0.85f)),
                    shadowElevation = if (isLiquid) 10.dp else 6.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items.forEach { (tab, label, icon) ->
                            val selected = activeTab == tab
                            val pillColor = if (selected) visuals.navSelectedBg else Color.Transparent
                            val fgColor = if (selected) visuals.navSelectedFg else visuals.navUnselectedFg
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(pillColor)
                                    .clickable { onSelectTab(tab) }
                                    .padding(horizontal = if (selected) 14.dp else 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(icon, contentDescription = label, tint = fgColor, modifier = Modifier.size(20.dp))
                                if (selected || !isLiquid) {
                                    Text(
                                        label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = fgColor,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        DockStyle.COCKPIT_STRIP -> {
            Surface(color = visuals.navBarBg) {
                Column(Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = Color(0xFF1E3A5F), thickness = 1.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        items.forEach { (tab, label, icon) ->
                            val selected = activeTab == tab
                            val fg = if (selected) visuals.navSelectedFg else visuals.navUnselectedFg
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSelectTab(tab) }
                                    .padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(28.dp)
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) visuals.accentPrimary else Color.Transparent)
                                )
                                Spacer(Modifier.height(4.dp))
                                Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(21.dp))
                                Text(label, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, color = fg)
                            }
                        }
                    }
                }
            }
        }

        DockStyle.IOS_TAB_BAR -> {
            Surface(color = visuals.navBarBg) {
                Column(Modifier.navigationBarsPadding()) {
                    HorizontalDivider(
                        color = if (visuals.isDark) Color(0xFF2C2C2E) else Color(0xFFD1D1D6),
                        thickness = 0.5.dp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        items.forEach { (tab, label, icon) ->
                            val selected = activeTab == tab
                            val fg = if (selected) visuals.navSelectedFg else visuals.navUnselectedFg
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSelectTab(tab) }
                                    .padding(vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.height(2.dp))
                                Text(label, fontSize = 10.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = fg)
                            }
                        }
                    }
                }
            }
        }

        DockStyle.CLASSIC_BAR -> {
            NavigationBar(containerColor = visuals.navBarBg) {
                items.forEach { (tab, label, icon) ->
                    val selected = activeTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { onSelectTab(tab) },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = visuals.navSelectedFg,
                            selectedTextColor = TerraFixColors.FloatAmber,
                            indicatorColor = visuals.navSelectedBg,
                            unselectedIconColor = visuals.navUnselectedFg,
                            unselectedTextColor = visuals.navUnselectedFg
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemedTabContent(
    tiles: List<MenuTile>,
    tabTitle: String,
    projectName: String,
    fix: GnssFixState,
    modifier: Modifier = Modifier
) {
    val visuals = LocalTerraFixVisuals.current
    when (visuals.layoutStyle) {
        // 1. KACA KRISTAL: Asymmetric Glass Bento (Hero wide card + 2-col glass Bento tiles)
        ThemeLayoutStyle.BENTO_GLASS -> {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = modifier
            ) {
                if (tiles.isNotEmpty()) {
                    item(span = { GridItemSpan(2) }) {
                        val hero = tiles.first()
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = visuals.cardBg,
                            border = BorderStroke(1.5.dp, visuals.cardBorder),
                            shadowElevation = 4.dp,
                            modifier = Modifier.fillMaxWidth().clickable(onClick = hero.onClick)
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(visuals.accentPrimary.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(hero.icon, contentDescription = null, tint = visuals.accentPrimary, modifier = Modifier.size(28.dp))
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(tabTitle.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = visuals.accentPrimary)
                                    Text(hero.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    Text("Proyek: $projectName", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = visuals.accentPrimary)
                            }
                        }
                    }
                    itemsIndexed(tiles.drop(1)) { _, tile ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = visuals.cardBg,
                            border = BorderStroke(1.3.dp, visuals.cardBorder),
                            shadowElevation = 3.dp,
                            modifier = Modifier.fillMaxWidth().clickable(onClick = tile.onClick)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp).defaultMinSize(minHeight = 92.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(tile.accent.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(tile.icon, contentDescription = null, tint = tile.accent, modifier = Modifier.size(22.dp))
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    tile.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. SURVEI KLASIK: Precision 2x2 Grid with sharp contrast & top accent
        ThemeLayoutStyle.PRECISION_GRID_2X2 -> {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = modifier
            ) {
                itemsIndexed(tiles) { _, tile ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = visuals.cardBg,
                        border = BorderStroke(1.2.dp, visuals.cardBorder),
                        shadowElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth().clickable(onClick = tile.onClick)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp).defaultMinSize(minHeight = 72.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tile.accent.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(tile.icon, contentDescription = null, tint = tile.accent, modifier = Modifier.size(24.dp))
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                tile.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 3. TAKTIS GELAP: Cockpit Radar Dial Card + Full-Width Tactical Rows
        ThemeLayoutStyle.COCKPIT_ROWS -> {
            LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = modifier
            ) {
                item {
                    CockpitRadarCard(fix = fix, projectName = projectName)
                }
                itemsIndexed(tiles) { idx, tile ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = visuals.cardBg,
                        border = BorderStroke(1.dp, visuals.cardBorder),
                        modifier = Modifier.fillMaxWidth().clickable(onClick = tile.onClick)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(28.dp)
                                    .clip(CircleShape)
                                    .background(if (idx % 2 == 0) visuals.accentPrimary else visuals.accentSecondary)
                            )
                            Spacer(Modifier.width(12.dp))
                            Icon(tile.icon, contentDescription = null, tint = visuals.accentPrimary, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                tile.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFF1F5F9),
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color(0xFF64748B))
                        }
                    }
                }
            }
        }

        // 4. TOPOGRAFI HANGAT: Featured Highlight Card + 3 Slim Vertical Columns
        ThemeLayoutStyle.HERO_3COL_TOPO -> {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = modifier
            ) {
                if (tiles.isNotEmpty()) {
                    item(span = { GridItemSpan(3) }) {
                        val hero = tiles.first()
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF1B4332),
                            border = BorderStroke(1.dp, Color(0xFF2D6A4F)),
                            modifier = Modifier.fillMaxWidth().clickable(onClick = hero.onClick)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFC2592B)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(hero.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("SOROTAN • ${tabTitle.uppercase()}", fontSize = 10.sp, color = Color(0xFFA7F3D0), fontWeight = FontWeight.Bold)
                                    Text(hero.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFDFBF6))
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color(0xFFFDFBF6))
                            }
                        }
                    }
                    itemsIndexed(tiles.drop(1)) { _, tile ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = visuals.cardBg,
                            border = BorderStroke(1.dp, visuals.cardBorder),
                            modifier = Modifier.fillMaxWidth().clickable(onClick = tile.onClick)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 14.dp).defaultMinSize(minHeight = 96.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1B4332).copy(alpha = 0.1f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(tile.icon, contentDescription = null, tint = Color(0xFF1B4332), modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    tile.title,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF1E2A22),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. iOS CERAH: iOS Grouped Inset List (Settings style)
        ThemeLayoutStyle.IOS_GROUPED_LIST -> {
            val iosPalette = listOf(Color(0xFF007AFF), Color(0xFF34C759), Color(0xFFFF9500), Color(0xFF5856D6), Color(0xFFFF3B30), Color(0xFF00C7BE))
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = modifier
            ) {
                item {
                    Text(
                        text = tabTitle.uppercase(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF636366),
                        modifier = Modifier.padding(start = 12.dp, bottom = 6.dp)
                    )
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(0.5.dp, Color(0xFFE5E5EA))
                    ) {
                        Column {
                            tiles.forEachIndexed { idx, tile ->
                                val badgeBg = iosPalette[idx % iosPalette.size]
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = tile.onClick)
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(badgeBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(tile.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        tile.title,
                                        fontSize = 15.sp,
                                        color = Color.Black,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color(0xFFC7C7CC))
                                }
                                if (idx < tiles.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 56.dp),
                                        thickness = 0.5.dp,
                                        color = Color(0xFFE5E5EA)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. iOS GELAP: iOS Control Center Widget Tiles on pure OLED black
        ThemeLayoutStyle.IOS_CONTROL_CENTER -> {
            val ccColors = listOf(Color(0xFF0A84FF), Color(0xFF30D158), Color(0xFFFF9F0A), Color(0xFFBF5AF2), Color(0xFFFF453A), Color(0xFF64D2FF))
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = modifier
            ) {
                itemsIndexed(tiles) { idx, tile ->
                    val circleColor = ccColors[idx % ccColors.size]
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color(0xFF1C1C1E),
                        border = BorderStroke(0.8.dp, Color(0xFF2C2C2E)),
                        modifier = Modifier.fillMaxWidth().clickable(onClick = tile.onClick)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp).defaultMinSize(minHeight = 96.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(circleColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(tile.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                tile.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 7. iOS LIQUID GLASS: Luminous translucent glass widgets + specular borders
        ThemeLayoutStyle.IOS_LIQUID_GLASS -> {
            val glassAccents = listOf(Color(0xFF007AFF), Color(0xFF14B8A6), Color(0xFFFF3B30), Color(0xFF5856D6))
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = modifier
            ) {
                itemsIndexed(tiles) { idx, tile ->
                    val dotColor = glassAccents[idx % glassAccents.size]
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = visuals.cardBg,
                        border = BorderStroke(1.6.dp, visuals.cardBorder),
                        shadowElevation = 5.dp,
                        modifier = Modifier.fillMaxWidth().clickable(onClick = tile.onClick)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp).defaultMinSize(minHeight = 100.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(dotColor.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(tile.icon, contentDescription = null, tint = dotColor, modifier = Modifier.size(21.dp))
                                }
                                Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                tile.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0B1324),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CockpitRadarCard(fix: GnssFixState, projectName: String) {
    val statusColor = when {
        !fix.connected -> TerraFixColors.OfflineGray
        fix.fixQuality == FixQuality.FIXED -> Color(0xFF10B981)
        fix.fixQuality == FixQuality.FLOAT -> Color(0xFFF59E0B)
        else -> Color(0xFFEF4444)
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF0B1320),
        border = BorderStroke(1.dp, Color(0xFF06B6D4).copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2f
                    drawCircle(Color(0xFF1E3A5F), radius = r, style = Stroke(2f))
                    drawCircle(Color(0xFF1E3A5F), radius = r * 0.62f, style = Stroke(1.5f))
                    drawLine(Color(0xFF1E3A5F), Offset(r, 0f), Offset(r, size.height), 1f)
                    drawLine(Color(0xFF1E3A5F), Offset(0f, r), Offset(size.width, r), 1f)
                    drawCircle(statusColor, radius = 5f, center = Offset(r, r))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("COCKPIT TELEMETRY • $projectName", fontSize = 10.sp, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                Text(
                    text = if (fix.connected) "${fix.fixQuality.name} • Sat ${fix.satUsed}/${fix.satInView}" else "STANDBY • OFFLINE",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = statusColor
                )
                Text(
                    text = String.format(Locale.US, "HRMS %.3fm | VRMS %.3fm | PDOP %.1f", fix.hrms.coerceAtMost(99.9), fix.vrms.coerceAtMost(99.9), fix.pdop),
                    fontSize = 11.sp,
                    color = Color(0xFF94A3B8)
                )
            }
        }
    }
}

private fun buildTabTiles(tab: MainTab, s: AppStrings, push: (Screen) -> Unit): List<MenuTile> {
    val teal = TerraFixColors.PrimaryTeal
    val amber = TerraFixColors.AccentAmber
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
