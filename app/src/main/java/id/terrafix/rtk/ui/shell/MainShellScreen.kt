package id.terrafix.rtk.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.terrafix.rtk.AppContainer
import id.terrafix.rtk.BuildConfig
import id.terrafix.rtk.core.gnss.FixQuality
import id.terrafix.rtk.core.gnss.GnssFixState
import id.terrafix.rtk.core.license.LicenseManager
import id.terrafix.rtk.core.license.LicenseStatus
import id.terrafix.rtk.core.update.AppUpdater
import id.terrafix.rtk.core.update.ReleaseInfo
import id.terrafix.rtk.core.update.UpdateCheckOutcome
import id.terrafix.rtk.ui.config.*
import id.terrafix.rtk.ui.project.*
import id.terrafix.rtk.ui.survey.*
import id.terrafix.rtk.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private data class MenuTile(
    val title: String,
    val subtitle: String,
    val tag: String,
    val icon: ImageVector,
    val accent: Color,
    val badge: String? = null,
    val onClick: () -> Unit
)

@Composable
fun MainShellScreen(container: AppContainer) {
    val settings by container.activeSettings.collectAsState()
    val activeProject by container.activeProject.collectAsState()
    val activeCrs by container.activeCrs.collectAsState()
    val strings = Strings.of(settings.language)
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val ctx = LocalContext.current
    var licenseStatus by remember { mutableStateOf(LicenseManager.loadStatus(ctx)) }

    // Sync license on launch AND every time app returns to foreground (ON_RESUME)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    LicenseManager.checkOnlineApproval(ctx).onSuccess { updated ->
                        licenseStatus = updated
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Hard lock after 2-day trial expires until Saweria Rp 55.000 auto-approve or code activation
    if (licenseStatus is LicenseStatus.TrialExpired) {
        PaywallScreen(
            status = licenseStatus,
            isBlocking = true,
            onUnlocked = { licenseStatus = it }
        )
        return
    }

    var backStack by remember { mutableStateOf<List<Screen>>(listOf(Screen.Home(MainTab.PROJECT))) }
    var isForwardNav by remember { mutableStateOf(true) }
    val current = backStack.last()

    fun push(s: Screen) {
        isForwardNav = true
        backStack = backStack + s
    }
    fun pop() {
        if (backStack.size > 1) {
            isForwardNav = false
            backStack = backStack.dropLast(1)
        }
    }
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

    // Automatic startup update check popup (informs user whether a newer GitHub release is available)
    var startupUpdateRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var startupUpToDateBanner by remember { mutableStateOf<String?>(null) }
    var startupDownloading by remember { mutableStateOf(false) }
    var startupDownloadProgress by remember { mutableStateOf(0) }
    var startupDownloadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val repo = settings.githubRepo.ifBlank { "hydra91/terrafix-rtk" }
        AppUpdater.checkLatestRelease(repo).onSuccess { rel ->
            when (val outcome = AppUpdater.evaluateUpdate(rel, BuildConfig.VERSION_NAME)) {
                is UpdateCheckOutcome.UpdateAvailable -> startupUpdateRelease = outcome.release
                is UpdateCheckOutcome.UpToDate -> {
                    startupUpToDateBanner = "TerraFix v${BuildConfig.VERSION_NAME} sudah versi terbaru (${outcome.latestTag})"
                    delay(4000L)
                    startupUpToDateBanner = null
                }
            }
        }
    }

    startupUpdateRelease?.let { rel ->
        AlertDialog(
            onDismissRequest = { if (!startupDownloading) startupUpdateRelease = null },
            icon = { Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = TerraFixColors.PrimaryTeal) },
            title = { Text("Pembaruan Tersedia (${rel.tagName})", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Versi terpasang: v${BuildConfig.VERSION_NAME} → Terbaru: ${rel.tagName}",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodySmall
                    )
                    HorizontalDivider()
                    Text(
                        rel.releaseNotes.ifBlank { "• Perbaikan stabilitas, performa peta, dan fitur terbaru." },
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (startupDownloading) {
                        LinearProgressIndicator(
                            progress = { startupDownloadProgress / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Mengunduh pembaruan... $startupDownloadProgress%", fontSize = 12.sp)
                    }
                    startupDownloadError?.let { err ->
                        Text(err, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !startupDownloading,
                    onClick = {
                        scope.launch {
                            startupDownloading = true
                            startupDownloadProgress = 0
                            startupDownloadError = null
                            AppUpdater.downloadApk(ctx, rel.apkDownloadUrl) { p -> startupDownloadProgress = p }
                                .onSuccess { file ->
                                    startupDownloading = false
                                    startupUpdateRelease = null
                                    AppUpdater.launchInstallIntent(ctx, file)
                                }
                                .onFailure { err ->
                                    startupDownloading = false
                                    startupDownloadError = "Gagal unduh: ${err.message}"
                                }
                        }
                    }
                ) { Text(if (startupDownloading) "Mengunduh..." else "Unduh & Update") }
            },
            dismissButton = {
                TextButton(enabled = !startupDownloading, onClick = { startupUpdateRelease = null }) {
                    Text("Nanti Saja")
                }
            }
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            DrawerContent(
                settings = settings,
                activeProjectName = activeProject?.name ?: "Proyek_Default",
                licenseStatus = licenseStatus,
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
        AnimatedContent(
            targetState = current,
            contentKey = { if (it is Screen.Home) "HOME" else it },
            transitionSpec = {
                val enterSlide = if (isForwardNav) { w: Int -> w / 3 } else { w: Int -> -w / 5 }
                val exitSlide = if (isForwardNav) { w: Int -> -w / 5 } else { w: Int -> w / 3 }
                (slideInHorizontally(tween(220, easing = FastOutSlowInEasing), enterSlide) + fadeIn(tween(180))) togetherWith
                    (slideOutHorizontally(tween(220, easing = FastOutSlowInEasing), exitSlide) + fadeOut(tween(150)))
            },
            label = "screenTransition"
        ) { screen ->
            when (screen) {
                is Screen.Home -> {
                    val visuals = LocalTerraFixVisuals.current
                    val tabs = MainTab.entries
                    val pagerState = rememberPagerState(initialPage = screen.tab.ordinal, pageCount = { tabs.size })
                    LaunchedEffect(pagerState.currentPage) {
                        val pagedTab = tabs[pagerState.currentPage]
                        if (screen.tab != pagedTab) switchTab(pagedTab)
                    }
                    Box(Modifier.fillMaxSize()) {
                        ThemedBackground(Modifier.fillMaxSize())
                        Scaffold(
                            containerColor = Color.Transparent,
                            topBar = {
                                LiveRtkBarHost(
                                    container = container,
                                    strings = strings,
                                    onMenuClick = { scope.launch { drawerState.open() } },
                                    onConnectClick = { push(Screen.ConnectInstrument) }
                                )
                            },
                            floatingActionButton = {
                                if (settings.showFloatButton) {
                                    FloatingActionButton(
                                        onClick = { push(Screen.RawTerminal) },
                                        containerColor = visuals.accentPrimary,
                                        contentColor = Color.White,
                                        shape = if (visuals.isGlass) CircleShape else RoundedCornerShape(16.dp),
                                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp, pressedElevation = 2.dp),
                                        modifier = Modifier.size(50.dp)
                                    ) {
                                        Icon(Icons.Default.Terminal, contentDescription = "Raw Terminal")
                                    }
                                }
                            },
                            bottomBar = {
                                ThemedBottomDock(
                                    activeTab = tabs[pagerState.currentPage],
                                    strings = strings,
                                    onSelectTab = { targetTab ->
                                        scope.launch { pagerState.animateScrollToPage(targetTab.ordinal) }
                                    }
                                )
                            }
                        ) { pad ->
                            val drawerOverscrollConnection = remember(pagerState, drawerState) {
                                object : NestedScrollConnection {
                                    override fun onPostScroll(
                                        consumed: Offset,
                                        available: Offset,
                                        source: NestedScrollSource
                                    ): Offset {
                                        if (pagerState.currentPage == 0 && available.x > 24f && !drawerState.isOpen) {
                                            scope.launch { drawerState.open() }
                                            return Offset(available.x, 0f)
                                        }
                                        return Offset.Zero
                                    }
                                }
                            }
                            Box(Modifier.padding(pad).fillMaxSize()) {
                                HorizontalPager(
                                    state = pagerState,
                                    beyondViewportPageCount = 1,
                                    key = { tabs[it].name },
                                    modifier = Modifier.fillMaxSize().nestedScroll(drawerOverscrollConnection)
                                ) { pageIdx ->
                                    val activeTab = tabs[pageIdx]
                                    val tiles = remember(activeTab, strings) { buildTabTiles(activeTab, strings, ::push) }
                                    val tabTitle = when (activeTab) {
                                        MainTab.PROJECT -> strings.tabProject
                                        MainTab.SURVEY -> strings.tabSurvey
                                        MainTab.CONFIG -> strings.tabConfig
                                        MainTab.TOOLS -> strings.tabTools
                                    }
                                    ThemedTabContent(
                                        tiles = tiles,
                                        tabTitle = tabTitle,
                                        projectName = activeProject?.name ?: "Proyek_Default",
                                        crsName = activeCrs.name,
                                        container = container,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                startupUpToDateBanner?.let { banner ->
                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = Color(0xEE0F172A),
                                        border = BorderStroke(1.dp, TerraFixColors.FixGreen.copy(alpha = 0.7f)),
                                        shadowElevation = 6.dp,
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = 10.dp, start = 16.dp, end = 16.dp)
                                            .clickable { startupUpToDateBanner = null }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = TerraFixColors.FixGreen, modifier = Modifier.size(16.dp))
                                            Text(banner, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // Project routes
                Screen.Projects -> ProjectsScreen(container, ::pop)
                Screen.CoordinateSystem -> CoordinateSystemScreen(container, ::pop)
                Screen.SinglePointLoc -> SinglePointLocScreen(container, ::pop)
                Screen.Points -> PointsScreen(
                    container = container,
                    onBack = ::pop,
                    onStakeout = { ptId -> push(Screen.PointStakeout(initialPointId = ptId)) },
                    onStakeoutCoord = { coord, label ->
                        push(
                            Screen.PointStakeout(
                                initialTargetN = coord.north,
                                initialTargetE = coord.east,
                                initialTargetZ = coord.elev,
                                initialTargetLabel = label
                            )
                        )
                    }
                )
                Screen.LinesArcs -> LinesArcsScreen(container, onBack = ::pop, onStakeout = { id -> push(Screen.LineArcStakeout(id)) })
                Screen.Images -> ImagesScreen(container, ::pop)
                Screen.Codes -> CodesScreen(container, ::pop)
                Screen.Layers -> LayersScreen(container, ::pop)
                is Screen.ImportExport -> ImportExportScreen(container, screen.isExport, ::pop, onOpenMap = { push(Screen.MapSurvey) })
                // Survey routes
                Screen.MapSurvey -> MapSurveyScreen(container, ::pop)
                Screen.PointSurvey -> PointSurveyScreen(container, ::pop)
                Screen.AreaSurvey -> AreaSurveyScreen(container, ::pop)
                is Screen.PointStakeout -> PointStakeoutScreen(
                    container = container,
                    initialPointId = screen.initialPointId,
                    initialCoord = if (screen.initialTargetN != null && screen.initialTargetE != null) {
                        id.terrafix.rtk.core.geodesy.GridCoord(
                            screen.initialTargetN,
                            screen.initialTargetE,
                            screen.initialTargetZ ?: 0.0
                        )
                    } else null,
                    initialLabel = screen.initialTargetLabel,
                    onBack = ::pop
                )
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
                Screen.LicensePaywall -> PaywallScreen(
                    status = licenseStatus,
                    isBlocking = false,
                    onUnlocked = { licenseStatus = it },
                    onBack = ::pop
                )
                is Screen.Phase2Preview -> Phase2PreviewScreen(screen.title, screen.description, ::pop)
            }
        }
    }
}

@Composable
private fun LiveRtkBarHost(
    container: AppContainer,
    strings: AppStrings,
    onMenuClick: () -> Unit,
    onConnectClick: () -> Unit
) {
    val fix by container.gnss.fixState.collectAsState()
    val ntrip by container.gnss.ntripStatus.collectAsState()
    LiveRtkBar(
        fix = fix,
        ntrip = ntrip,
        strings = strings,
        onMenuClick = onMenuClick,
        onConnectClick = onConnectClick
    )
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
                    border = BorderStroke(if (isLiquid) 1.5.dp else 1.2.dp, Color.White.copy(alpha = 0.92f)),
                    shadowElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items.forEach { (tab, label, icon) ->
                            val selected = activeTab == tab
                            val pillColor by animateColorAsState(
                                targetValue = if (selected) visuals.navSelectedBg else Color.Transparent,
                                animationSpec = tween(180),
                                label = "dockPillBg"
                            )
                            val fgColor by animateColorAsState(
                                targetValue = if (selected) visuals.navSelectedFg else visuals.navUnselectedFg,
                                animationSpec = tween(180),
                                label = "dockPillFg"
                            )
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
private fun RaisedTactileCard(
    radiusDp: Int,
    bevelColor: Color,
    borderColor: Color,
    backgroundColor: Color? = null,
    backgroundBrush: Brush? = null,
    elevationDp: Int = 0,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        label = "pressScale"
    )
    val pressOffsetY by animateFloatAsState(
        targetValue = if (pressed) 2.5f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "pressOffset"
    )
    val shape = RoundedCornerShape(radiusDp.dp)

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = pressOffsetY
            }
            .clip(shape)
            .background(bevelColor)
            .padding(bottom = if (pressed) 1.dp else 3.5.dp)
    ) {
        Surface(
            shape = shape,
            color = backgroundColor ?: Color.Transparent,
            border = BorderStroke(1.3.dp, borderColor),
            shadowElevation = if (pressed) 0.dp else elevationDp.dp,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (backgroundBrush != null) Modifier.clip(shape).background(backgroundBrush) else Modifier)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
        ) {
            Box(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
private fun ThemedTabContent(
    tiles: List<MenuTile>,
    tabTitle: String,
    projectName: String,
    crsName: String,
    container: AppContainer,
    modifier: Modifier = Modifier
) {
    val visuals = LocalTerraFixVisuals.current
    val glassGradient = Brush.verticalGradient(
        listOf(Color(0xE0FFFFFF), Color(0xA8FFFFFF))
    )
    val liquidGradient = Brush.verticalGradient(
        listOf(Color(0xD9FFFFFF), Color(0x8FFFFFFF))
    )
    when (visuals.layoutStyle) {
        // 1. KACA KRISTAL: Asymmetric Glass Bento (Hero wide card + 2-col rich glass Bento tiles)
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
                        RaisedTactileCard(
                            radiusDp = 24,
                            bevelColor = Color(0x2E0F2942),
                            borderColor = Color.White.copy(alpha = 0.95f),
                            backgroundBrush = glassGradient,
                            onClick = hero.onClick,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                hero.icon,
                                contentDescription = null,
                                tint = visuals.accentPrimary.copy(alpha = 0.08f),
                                modifier = Modifier.size(84.dp).align(Alignment.BottomEnd).offset(x = 12.dp, y = 14.dp)
                            )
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
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(tabTitle.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = visuals.accentPrimary)
                                        Surface(
                                            shape = RoundedCornerShape(99.dp),
                                            color = visuals.accentSecondary.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                crsName.take(18),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF047857),
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    Text(hero.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                    Text("$projectName • ${hero.subtitle}", fontSize = 11.sp, color = Color(0xFF475569), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = visuals.accentPrimary)
                            }
                        }
                    }
                    itemsIndexed(tiles.drop(1)) { _, tile ->
                        RaisedTactileCard(
                            radiusDp = 20,
                            bevelColor = Color(0x280F2942),
                            borderColor = Color.White.copy(alpha = 0.92f),
                            backgroundBrush = glassGradient,
                            onClick = tile.onClick,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(Modifier.fillMaxWidth().defaultMinSize(minHeight = 108.dp)) {
                                Icon(
                                    tile.icon,
                                    contentDescription = null,
                                    tint = tile.accent.copy(alpha = 0.07f),
                                    modifier = Modifier.size(62.dp).align(Alignment.BottomEnd).offset(x = 10.dp, y = 10.dp)
                                )
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(tile.accent.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(tile.icon, contentDescription = null, tint = tile.accent, modifier = Modifier.size(21.dp))
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(99.dp),
                                            color = tile.accent.copy(alpha = 0.12f)
                                        ) {
                                            Text(
                                                tile.tag,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = tile.accent,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        tile.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        tile.subtitle,
                                        fontSize = 11.sp,
                                        color = Color(0xFF475569),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. SURVEI KLASIK: Precision 2x2 Grid with sharp contrast & subtitle
        ThemeLayoutStyle.PRECISION_GRID_2X2 -> {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = modifier
            ) {
                itemsIndexed(tiles) { _, tile ->
                    RaisedTactileCard(
                        radiusDp = 14,
                        bevelColor = Color(0xFFCBD5E1),
                        borderColor = visuals.cardBorder,
                        backgroundColor = visuals.cardBg,
                        elevationDp = 3,
                        onClick = tile.onClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp).defaultMinSize(minHeight = 76.dp),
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
                            Column(Modifier.weight(1f)) {
                                Text(
                                    tile.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    tile.subtitle,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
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
                    val liveFix by container.gnss.fixState.collectAsState()
                    CockpitRadarCard(fix = liveFix, projectName = projectName)
                }
                itemsIndexed(tiles) { idx, tile ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = visuals.cardBg,
                        border = BorderStroke(1.dp, visuals.cardBorder),
                        modifier = Modifier.fillMaxWidth().clickable(onClick = tile.onClick)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(30.dp)
                                    .clip(CircleShape)
                                    .background(if (idx % 2 == 0) visuals.accentPrimary else visuals.accentSecondary)
                            )
                            Spacer(Modifier.width(12.dp))
                            Icon(tile.icon, contentDescription = null, tint = visuals.accentPrimary, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    tile.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFF1F5F9)
                                )
                                Text(
                                    tile.subtitle,
                                    fontSize = 11.sp,
                                    color = Color(0xFF94A3B8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFF162235)
                            ) {
                                Text(
                                    tile.tag,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF38BDF8),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(Modifier.width(6.dp))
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
                                    Text(hero.subtitle, fontSize = 11.sp, color = Color(0xFFD8E6DF), maxLines = 1)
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
                        text = "$tabTitle • $projectName".uppercase(),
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
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(badgeBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(tile.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(tile.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color.Black)
                                        Text(tile.subtitle, fontSize = 11.sp, color = Color(0xFF8E8E93), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color(0xFFC7C7CC))
                                }
                                if (idx < tiles.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 58.dp),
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
                    RaisedTactileCard(
                        radiusDp = 24,
                        bevelColor = Color(0xFF0A0A0C),
                        borderColor = Color(0xFF3A3A3C),
                        backgroundColor = Color(0xFF1C1C1E),
                        elevationDp = 4,
                        onClick = tile.onClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(Modifier.fillMaxWidth().defaultMinSize(minHeight = 104.dp)) {
                            Icon(
                                tile.icon,
                                contentDescription = null,
                                tint = circleColor.copy(alpha = 0.08f),
                                modifier = Modifier.size(58.dp).align(Alignment.BottomEnd).offset(x = 8.dp, y = 8.dp)
                            )
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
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
                                            .background(circleColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(tile.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
                                    }
                                    Text(tile.tag, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF8E8E93))
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    tile.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    tile.subtitle,
                                    fontSize = 11.sp,
                                    color = Color(0xFFAEAEB2),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 7. iOS LIQUID GLASS: Top live status widget + Luminous translucent glass widgets (zero gray shadow bleed!)
        ThemeLayoutStyle.IOS_LIQUID_GLASS -> {
            val glassAccents = listOf(Color(0xFF007AFF), Color(0xFF14B8A6), Color(0xFFFF3B30), Color(0xFF5856D6))
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = modifier
            ) {
                item(span = { GridItemSpan(2) }) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.95f)),
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(liquidGradient)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("TERRAFIX • ${tabTitle.uppercase()}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF007AFF))
                                Text(projectName, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0B1324), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(crsName, fontSize = 11.sp, color = Color(0xFF334155), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                val liveFix by container.gnss.fixState.collectAsState()
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = if (liveFix.fixQuality == FixQuality.FIXED) Color(0x2216A34A) else Color(0x22007AFF)
                                ) {
                                    Text(
                                        text = if (liveFix.connected) "SAT ${liveFix.satUsed}/${liveFix.satInView}" else "STANDBY",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (liveFix.fixQuality == FixQuality.FIXED) Color(0xFF15803D) else Color(0xFF007AFF),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = if (liveFix.connected) String.format(Locale.US, "H:%.3fm", liveFix.hrms.coerceAtMost(99.9)) else "Siap Ukur",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF475569)
                                )
                            }
                        }
                    }
                }
                itemsIndexed(tiles) { idx, tile ->
                    val dotColor = glassAccents[idx % glassAccents.size]
                    RaisedTactileCard(
                        radiusDp = 26,
                        bevelColor = Color(0x28003B73),
                        borderColor = Color.White.copy(alpha = 0.96f),
                        backgroundBrush = liquidGradient,
                        onClick = tile.onClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(Modifier.fillMaxWidth().defaultMinSize(minHeight = 110.dp)) {
                            Icon(
                                tile.icon,
                                contentDescription = null,
                                tint = dotColor.copy(alpha = 0.08f),
                                modifier = Modifier.size(64.dp).align(Alignment.BottomEnd).offset(x = 10.dp, y = 10.dp)
                            )
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(15.dp),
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
                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = dotColor.copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            tile.tag,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = dotColor,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    tile.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0B1324),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    tile.subtitle,
                                    fontSize = 11.sp,
                                    color = Color(0xFF475569),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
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
            MenuTile(s.mProjects, "Kelola & ganti job survei", "JOB", Icons.Default.FolderOpen, teal) { push(Screen.Projects) },
            MenuTile(s.mCoordSystem, "TM-3° DGN95 / UTM / Geoid", "CRS", Icons.Default.Public, teal) { push(Screen.CoordinateSystem) },
            MenuTile(s.mSinglePointLoc, "Shift cepat 1 titik BM", "BM", Icons.Default.PinDrop, amber) { push(Screen.SinglePointLoc) },
            MenuTile(s.mPoints, "Daftar, cari & stake titik", "DATA", Icons.Default.ScatterPlot, teal) { push(Screen.Points) },
            MenuTile(s.mLinesArcs, "Polyline, busur & segmen", "LINE", Icons.Default.Timeline, teal) { push(Screen.LinesArcs) },
            MenuTile(s.mSurfaces, "Model kontur TIN 3D", "3D", Icons.Default.Terrain, teal) { push(Screen.SurfacesScreen(isStakeout = false)) },
            MenuTile(s.mRoads, "Desain alinyemen & STA", "ROAD", Icons.Default.AddRoad, teal) { push(Screen.RoadsScreen("DESIGN")) },
            MenuTile(s.mImages, "Galeri foto titik lapangan", "FOTO", Icons.Default.PhotoCamera, teal) { push(Screen.Images) },
            MenuTile(s.mCodes, "Kode fitur & atribut", "KODE", Icons.AutoMirrored.Filled.Label, teal) { push(Screen.Codes) },
            MenuTile(s.mLayers, "Atur layer peta & CAD", "LAYER", Icons.Default.Layers, teal) { push(Screen.Layers) },
            MenuTile(s.mImport, "Impor CSV / DXF / KML", "IN", Icons.Default.FileDownload, amber) { push(Screen.ImportExport(isExport = false)) },
            MenuTile(s.mExport, "Ekspor CSV / DXF / GeoJSON", "OUT", Icons.Default.FileUpload, amber) { push(Screen.ImportExport(isExport = true)) },
            MenuTile(s.mMore, "Backup ZIP & berbagi tim", "ZIP", Icons.Default.AddCircleOutline, TerraFixColors.OfflineGray) { push(Screen.BackupRestore) }
        )
        MainTab.SURVEY -> listOf(
            MenuTile(s.mMapSurvey, "Peta satelit + ukur langsung", "MAP", Icons.Default.Map, teal) { push(Screen.MapSurvey) },
            MenuTile(s.mPointSurvey, "Rekam detail titik RTK", "PT", Icons.Default.AddLocationAlt, teal) { push(Screen.PointSurvey) },
            MenuTile(s.mVisualSurvey, "Foto + koordinat titik", "CAM", Icons.Default.CameraAlt, teal) { push(Screen.VisualSurvey) },
            MenuTile(s.mControlSurvey, "Rata-rata epoch kontrol BM", "BM", Icons.Default.ChangeHistory, teal) { push(Screen.ControlVerifiedSurvey(isVerified = false)) },
            MenuTile(s.mVerifiedSurvey, "Ukur ulang cek toleransi", "QC", Icons.Default.Verified, teal) { push(Screen.ControlVerifiedSurvey(isVerified = true)) },
            MenuTile(s.mPointStakeout, "Pematokan titik target", "STAKE", Icons.Default.Flag, amber) { push(Screen.PointStakeout()) },
            MenuTile(s.mPoints, "Daftar & cek koordinat titik", "LIST", Icons.Default.ScatterPlot, teal) { push(Screen.Points) },
            MenuTile(s.mLineArcStakeout, "Pematokan garis & busur", "LINE", Icons.Default.LinearScale, amber) { push(Screen.LineArcStakeout()) },
            MenuTile(s.mSurfaceStakeout, "Cut / Fill permukaan TIN", "CUT", Icons.Default.Landscape, amber) { push(Screen.SurfacesScreen(isStakeout = true)) },
            MenuTile(s.mAreaSurvey, "Ukur luas & keliling bidang", "LUAS", Icons.Default.CropSquare, teal) { push(Screen.AreaSurvey) },
            MenuTile(s.mCadView, "Tampilan CAD DXF overlay", "CAD", Icons.Default.Architecture, teal) { push(Screen.CadView) },
            MenuTile(s.mRoadStakeout, "Stakeout STA & offset jalan", "ROAD", Icons.Default.EditRoad, amber) { push(Screen.RoadsScreen("STAKE")) },
            MenuTile(s.mSiteCalibration, "Kalibrasi 4-param & miring", "CAL", Icons.Default.Transform, amber) { push(Screen.SiteCalibration) },
            MenuTile(s.mBaseShift, "Koreksi geser posisi Base", "BASE", Icons.Default.CellTower, amber) { push(Screen.BaseCorsShift(isCors = false)) },
            MenuTile(s.mCorsShift, "Offset datum jaringan CORS", "CORS", Icons.Default.SwapHoriz, amber) { push(Screen.BaseCorsShift(isCors = true)) },
            MenuTile(s.mSideslopeStakeout, "Pematokan lereng / talud", "SLOPE", Icons.Default.SignalCellularAlt, amber) { push(Screen.RoadsScreen("SIDE")) },
            MenuTile(s.mFoundationStakeout, "Grid as kolom & pondasi", "GRID", Icons.Default.GridOn, amber) { push(Screen.FoundationStakeout) },
            MenuTile(s.mMore, "Buka peta survei cepat", "MAP", Icons.Default.AddCircleOutline, TerraFixColors.OfflineGray) { push(Screen.MapSurvey) }
        )
        MainTab.CONFIG -> listOf(
            MenuTile(s.mConnect, "Bluetooth, TCP & Simulator", "BT", Icons.Default.BluetoothConnected, teal) { push(Screen.ConnectInstrument) },
            MenuTile(s.mOneClickFixed, "1-klik BT + CORS otomatis", "FAST", Icons.Default.FlashOn, TerraFixColors.FixGreen) { push(Screen.OneClickFixed) },
            MenuTile(s.mGnssRover, "Mode NTRIP CORS & Radio UHF", "ROVER", Icons.Default.Sensors, teal) { push(Screen.GnssRover) },
            MenuTile(s.mGnssBase, "Setup pemancar Base UHF", "BASE", Icons.Default.CellTower, amber) { push(Screen.GnssBase) },
            MenuTile(s.mGnssStatic, "Rekam data statik RINEX", "STAT", Icons.Default.FiberManualRecord, TerraFixColors.SingleRed) { push(Screen.GnssStatic) },
            MenuTile(s.mInstrumentInfo, "Skyplot satelit & status alat", "SAT", Icons.Default.SatelliteAlt, teal) { push(Screen.InstrumentInfo) },
            MenuTile(s.mDriversWebUi, "Antena & WebUI 192.168.1.1", "WEB", Icons.Default.Language, amber) { push(Screen.DriversCatalogWebUi) },
            MenuTile(s.mRawTerminal, "Monitor NMEA / RTCM3 / #SIC", "RAW", Icons.Default.Terminal, TerraFixColors.SlateNavy) { push(Screen.RawTerminal) },
            MenuTile(s.mAdvanced, "Mock GPS & parameter lanjutan", "ADV", Icons.Default.SettingsApplications, teal) { push(Screen.AdvancedConfig) },
            MenuTile(s.mMore, "Pengaturan suara RTK & TTS", "TTS", Icons.Default.AddCircleOutline, TerraFixColors.OfflineGray) { push(Screen.AudioPrompt) }
        )
        MainTab.TOOLS -> listOf(
            MenuTile(s.mInverse, "Jarak, azimut & beda tinggi", "COGO", Icons.Default.Straighten, teal) { push(Screen.InverseTool) },
            MenuTile(s.mArea, "Hitung luas poligon shoelace", "AREA", Icons.Default.SquareFoot, teal) { push(Screen.AreaTool) },
            MenuTile(s.mTransformation, "Konversi WGS84 ↔ TM-3°/UTM", "XFRM", Icons.AutoMirrored.Filled.CompareArrows, teal) { push(Screen.TransformationTool) },
            MenuTile(s.mAngleConversion, "DMS ↔ Desimal ↔ Radian", "DMS", Icons.Default.CompassCalibration, teal) { push(Screen.AngleConversionTool) },
            MenuTile(s.mMapAdjustment, "Translasi & rotasi koordinat", "ADJ", Icons.Default.OpenWith, teal) { push(Screen.VolParamAdjTool("ADJ")) },
            MenuTile(s.mVolumes, "Volume galian & timbunan", "VOL", Icons.Default.ViewInAr, teal) { push(Screen.VolParamAdjTool("VOL")) },
            MenuTile(s.mPlotDeed, "Poligon sertifikat Bowditch", "DEED", Icons.Default.EditLocationAlt, teal) { push(Screen.PlotDeedTool) },
            MenuTile(s.mAreaSubdivision, "Pecah bidang sesuai luas", "SUB", Icons.Default.GridView, amber) { push(Screen.AreaSubdivisionTool) },
            MenuTile(s.mParamCalc, "Hitung 4/7 parameter datum", "7P", Icons.Default.Functions, teal) { push(Screen.VolParamAdjTool("PARAM")) },
            MenuTile(s.mPointToLine, "Jarak tegak lurus ke garis", "P2L", Icons.Default.Height, teal) { push(Screen.PointLineOffsetTool(isOffset = false)) },
            MenuTile(s.mOffsetDist, "Titik baru dari STA + offset", "OFF", Icons.Default.TurnRight, teal) { push(Screen.PointLineOffsetTool(isOffset = true)) },
            MenuTile(s.mDeflection, "Sudut belok dari 3 titik", "DEFL", Icons.AutoMirrored.Filled.CallSplit, teal) { push(Screen.DeflRotBisectTool("DEFL")) },
            MenuTile(s.mRotation, "Putar titik pada poros", "ROT", Icons.AutoMirrored.Filled.RotateRight, teal) { push(Screen.DeflRotBisectTool("ROT")) },
            MenuTile(s.mIntersection, "4 metode perpotongan garis", "INT", Icons.Default.Add, amber) { push(Screen.IntersectionTool) },
            MenuTile(s.mBisectAngle, "Garis bagi sudut tengah", "BIS", Icons.AutoMirrored.Filled.CallMerge, teal) { push(Screen.DeflRotBisectTool("BISECT")) },
            MenuTile(s.mDivideLine, "Bagi garis jadi N segmen", "DIV", Icons.Default.ContentCut, teal) { push(Screen.DivideOrAverageTool(isAverage = false)) },
            MenuTile(s.mPointAverage, "Rata-rata koordinat titik", "AVG", Icons.Default.Functions, teal) { push(Screen.DivideOrAverageTool(isAverage = true)) }
        )
    }
}
