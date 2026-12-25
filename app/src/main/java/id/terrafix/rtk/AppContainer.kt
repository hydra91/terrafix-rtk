package id.terrafix.rtk

import android.app.Application
import id.terrafix.rtk.core.geodesy.*
import id.terrafix.rtk.core.gnss.*
import id.terrafix.rtk.core.io.DxfDocument
import id.terrafix.rtk.data.local.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File

data class MapFocusRequest(
    val center: GridCoord,
    val spanMeters: Double = 80.0,
    val label: String = "",
    val seq: Long = System.currentTimeMillis()
)

class AppContainer(val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val db: TerraFixDatabase = TerraFixDatabase.build(app)
    val settingsRepo = SettingsRepository(app)
    val projectRepo = ProjectRepository(db)
    val voiceEngine = VoicePromptEngine(app)
    val gnss = GnssController(app, voiceEngine)

    val volumeKeyMeasure = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val activeDxfOverlay = MutableStateFlow<DxfDocument?>(null)
    val mapFocusRequest = MutableStateFlow<MapFocusRequest?>(null)
    val activeGeoidModel = MutableStateFlow<GeoidModel?>(null)
    val activeProject = MutableStateFlow<ProjectEntity?>(null)
    val activeCrs = MutableStateFlow(CrsPresets.tm3Indonesia("48.2"))
    val activeSettings = MutableStateFlow(AppSettings())

    init {
        scope.launch {
            val defaultProjId = projectRepo.ensureSeeded()
            combine(settingsRepo.settings, projectRepo.observeProjects()) { s, projects -> s to projects }
                .collect { (s, projects) ->
                    activeSettings.value = s
                    voiceEngine.mode = runCatching { VoiceMode.valueOf(s.voiceMode) }.getOrDefault(VoiceMode.VOICE)
                    voiceEngine.pack = runCatching { VoicePack.valueOf(s.voicePack) }.getOrDefault(VoicePack.SURVEYOR_SHORT)
                    voiceEngine.debounceMs = s.voiceDebounceMs
                    gnss.warnBaseChanges = s.warnBaseChanges
                    val proj = projects.firstOrNull { it.id == s.activeProjectId }
                        ?: projects.firstOrNull { it.id == defaultProjId }
                        ?: projects.firstOrNull()
                    if (proj != null) {
                        activeProject.value = proj
                        val crs = CrsSerializer.decode(proj.crsSerialized)
                        activeCrs.value = crs
                        loadGeoidIfConfigured(crs.geoidGridPath)
                    }
                }
        }
        // Optional track recorder
        scope.launch {
            var lastLogMs = 0L
            gnss.fixState.collect { fix ->
                val s = activeSettings.value
                val proj = activeProject.value ?: return@collect
                if (s.recordTrack && fix.connected && fix.fixQuality != FixQuality.NONE) {
                    val now = System.currentTimeMillis()
                    if (now - lastLogMs >= 3000L) {
                        lastLogMs = now
                        val grid = computeLiveGrid(fix)
                        projectRepo.saveTrack(
                            TrackLogEntity(
                                projectId = proj.id,
                                latDeg = fix.latDeg,
                                lonDeg = fix.lonDeg,
                                ellipH = fix.ellipHeight,
                                north = grid.north,
                                east = grid.east,
                                elev = grid.elev,
                                fixQuality = fix.fixQuality.name,
                                timestampMs = now
                            )
                        )
                    }
                }
            }
        }
    }

    private fun loadGeoidIfConfigured(path: String?) {
        if (path.isNullOrBlank()) {
            activeGeoidModel.value = null
            return
        }
        val f = File(path)
        if (!f.exists()) return
        runCatching {
            activeGeoidModel.value = if (path.endsWith(".gtx", ignoreCase = true)) {
                GtxGeoidGrid.parse(f.readBytes())
            } else {
                EsriAsciiGeoidGrid.parse(f.readText())
            }
        }
    }

    fun currentAntennaReduction(): AntennaReduction {
        val s = activeSettings.value
        return AntennaReduction(
            poleHeight = s.poleHeightMeters,
            measureType = runCatching { AntennaMeasureType.valueOf(s.measureType) }.getOrDefault(AntennaMeasureType.VERTICAL),
            apcOffset = s.apcOffsetMeters,
            slantRadius = s.slantRadiusMeters,
            receiverReducedHeight = s.receiverReducedHeight
        )
    }

    fun computeLiveGrid(fix: GnssFixState = gnss.fixState.value): GridCoord {
        val proj = activeProject.value
        val corsShift = if (proj != null && gnss.ntripStatus.value.active) {
            EcefCoord(proj.corsShiftX, proj.corsShiftY, proj.corsShiftZ)
        } else EcefCoord(0.0, 0.0, 0.0)
        return GeodesyEngine.wgs84ToGrid(
            raw = GeodeticCoord(fix.latDeg, fix.lonDeg, fix.ellipHeight),
            crs = activeCrs.value,
            antenna = currentAntennaReduction(),
            baseOrCorsShiftEcef = corsShift,
            geoid = activeGeoidModel.value
        )
    }

    fun driverForBrand(brand: String): ReceiverDriver = when (brand) {
        "SOUTH_SIC" -> SouthSicDriver()
        "CHCNAV" -> ChcNavDriver()
        else -> UniversalNmeaDriver()
    }
}
