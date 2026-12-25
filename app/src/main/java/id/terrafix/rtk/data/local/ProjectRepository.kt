package id.terrafix.rtk.data.local

import id.terrafix.rtk.core.geodesy.*
import kotlinx.coroutines.flow.Flow

object CrsSerializer {
    fun encode(c: CoordinateSystemConfig): String = buildString {
        appendLine("id=${c.id}")
        appendLine("name=${c.name}")
        appendLine("ell=${c.ellipsoid.name}")
        appendLine("proj=${c.projectionType.name}")
        appendLine("cm=${c.centralMeridianDeg}")
        appendLine("k0=${c.scaleFactor}")
        appendLine("fe=${c.falseEasting}")
        appendLine("fn=${c.falseNorthing}")
        appendLine("h=${c.helmert.dx},${c.helmert.dy},${c.helmert.dz},${c.helmert.rxArcSec},${c.helmert.ryArcSec},${c.helmert.rzArcSec},${c.helmert.scalePpm}")
        c.horizontalCal?.let {
            appendLine("hcal=${it.originN},${it.originE},${it.shiftN},${it.shiftE},${it.rotationRad},${it.scale},${it.isSinglePoint}")
        }
        c.verticalCal?.let {
            appendLine("vcal=${it.originN},${it.originE},${it.shiftH},${it.slopeN},${it.slopeE}")
        }
        appendLine("geoidN=${c.constantGeoidN}")
        c.geoidGridPath?.let { appendLine("geoidPath=$it") }
    }

    fun decode(raw: String): CoordinateSystemConfig {
        val m = raw.lines().mapNotNull {
            val idx = it.indexOf('=')
            if (idx > 0) it.substring(0, idx) to it.substring(idx + 1) else null
        }.toMap()
        if (m.isEmpty()) return CrsPresets.tm3Indonesia("48.2")
        val hParts = m["h"]?.split(",")?.mapNotNull { it.toDoubleOrNull() } ?: emptyList()
        val helmert = if (hParts.size == 7) HelmertParams(hParts[0], hParts[1], hParts[2], hParts[3], hParts[4], hParts[5], hParts[6]) else HelmertParams()
        val hc = m["hcal"]?.split(",")?.let { p ->
            if (p.size >= 7) HorizontalCal(p[0].toDouble(), p[1].toDouble(), p[2].toDouble(), p[3].toDouble(), p[4].toDouble(), p[5].toDouble(), p[6].toBoolean()) else null
        }
        val vc = m["vcal"]?.split(",")?.let { p ->
            if (p.size >= 5) VerticalCal(p[0].toDouble(), p[1].toDouble(), p[2].toDouble(), p[3].toDouble(), p[4].toDouble()) else null
        }
        return CoordinateSystemConfig(
            id = m["id"] ?: "TM3_48.2",
            name = m["name"] ?: "DGN95 / Indonesia TM-3° Zone 48.2",
            ellipsoid = Ellipsoid.byName(m["ell"] ?: "WGS 84"),
            projectionType = runCatching { ProjectionType.valueOf(m["proj"] ?: "TM3_INDONESIA") }.getOrDefault(ProjectionType.TM3_INDONESIA),
            centralMeridianDeg = m["cm"]?.toDoubleOrNull() ?: 106.5,
            scaleFactor = m["k0"]?.toDoubleOrNull() ?: 0.9999,
            falseEasting = m["fe"]?.toDoubleOrNull() ?: 200_000.0,
            falseNorthing = m["fn"]?.toDoubleOrNull() ?: 1_500_000.0,
            helmert = helmert,
            horizontalCal = hc,
            verticalCal = vc,
            constantGeoidN = m["geoidN"]?.toDoubleOrNull() ?: 0.0,
            geoidGridPath = m["geoidPath"]
        )
    }
}

class ProjectRepository(private val db: TerraFixDatabase) {

    fun observeProjects(): Flow<List<ProjectEntity>> = db.projectDao().observeAll()
    fun observePoints(projectId: Long): Flow<List<SurveyPointEntity>> = db.surveyPointDao().observeByProject(projectId)
    fun observeLines(projectId: Long): Flow<List<LineArcEntity>> = db.lineArcDao().observeByProject(projectId)
    fun observeCodes(): Flow<List<FeatureCodeEntity>> = db.featureCodeDao().observeAll()
    fun observeLayers(projectId: Long): Flow<List<LayerEntity>> = db.layerDao().observeByProject(projectId)
    fun observeImages(projectId: Long): Flow<List<PointImageEntity>> = db.pointImageDao().observeByProject(projectId)
    fun observeTrack(projectId: Long): Flow<List<TrackLogEntity>> = db.trackLogDao().observeByProject(projectId)
    fun observeNtripProfiles(): Flow<List<NtripProfileEntity>> = db.configCatalogDao().observeNtripProfiles()
    fun observeReceiverProfiles(): Flow<List<ReceiverProfileEntity>> = db.configCatalogDao().observeReceiverProfiles()
    fun observeAntennaCatalog(): Flow<List<AntennaCatalogEntity>> = db.configCatalogDao().observeAntennaCatalog()

    suspend fun ensureSeeded(): Long {
        if (db.featureCodeDao().getAllOnce().isEmpty()) {
            db.featureCodeDao().insertAll(SeedData.defaultFeatureCodes())
        }
        if (db.configCatalogDao().getAntennasOnce().isEmpty()) {
            db.configCatalogDao().insertAllAntennas(SeedData.defaultAntennaCatalog())
        }
        if (db.configCatalogDao().getNtripOnce().isEmpty()) {
            SeedData.defaultNtripProfiles().forEach { db.configCatalogDao().insertNtrip(it) }
        }
        if (db.configCatalogDao().getReceiversOnce().isEmpty()) {
            SeedData.defaultReceiverProfiles().forEach { db.configCatalogDao().insertReceiver(it) }
        }
        val existing = db.projectDao().getAllOnce()
        if (existing.isEmpty()) {
            return createProject("Proyek_Default", "Surveyor", CrsPresets.tm3Indonesia("48.2"))
        }
        return existing.first().id
    }

    suspend fun createProject(name: String, operator: String, crs: CoordinateSystemConfig): Long {
        val id = db.projectDao().insert(
            ProjectEntity(name = name, operatorName = operator, crsSerialized = CrsSerializer.encode(crs))
        )
        db.layerDao().insert(LayerEntity(projectId = id, name = "Default", colorHex = "#0F766E"))
        return id
    }

    suspend fun getProject(id: Long): ProjectEntity? = db.projectDao().getById(id)

    suspend fun updateProjectCrsAndRecompute(projectId: Long, newCrs: CoordinateSystemConfig, geoid: GeoidModel? = null) {
        val project = db.projectDao().getById(projectId) ?: return
        db.projectDao().update(project.copy(crsSerialized = CrsSerializer.encode(newCrs)))
        recomputeProjectPoints(projectId, newCrs, geoid)
    }

    suspend fun updateCorsShiftAndRecompute(projectId: Long, shift: EcefCoord, geoid: GeoidModel? = null) {
        val project = db.projectDao().getById(projectId) ?: return
        db.projectDao().update(project.copy(corsShiftX = shift.x, corsShiftY = shift.y, corsShiftZ = shift.z))
        recomputeProjectPoints(projectId, CrsSerializer.decode(project.crsSerialized), geoid)
    }

    suspend fun upsertBaseShiftAndRecompute(session: BaseSessionEntity, geoid: GeoidModel? = null) {
        db.baseSessionDao().upsert(session)
        val project = db.projectDao().getById(session.projectId) ?: return
        recomputeProjectPoints(session.projectId, CrsSerializer.decode(project.crsSerialized), geoid)
    }

    suspend fun recomputeProjectPoints(projectId: Long, crs: CoordinateSystemConfig, geoid: GeoidModel? = null): List<SurveyPointEntity> {
        val project = db.projectDao().getById(projectId) ?: return emptyList()
        val points = db.surveyPointDao().getByProjectOnce(projectId)
        val baseShifts = db.baseSessionDao().getByProjectOnce(projectId).associate {
            it.sessionId to EcefCoord(it.shiftX, it.shiftY, it.shiftZ)
        }
        val corsShift = EcefCoord(project.corsShiftX, project.corsShiftY, project.corsShiftZ)
        val recomputed = recomputePointList(points, crs, baseShifts, corsShift, geoid)
        db.surveyPointDao().updateAll(recomputed)
        return recomputed
    }

    suspend fun savePoint(point: SurveyPointEntity): Long = db.surveyPointDao().insert(point)
    suspend fun savePoints(points: List<SurveyPointEntity>) = db.surveyPointDao().insertAll(points)
    suspend fun deletePoint(point: SurveyPointEntity) = db.surveyPointDao().delete(point)
    suspend fun saveLine(line: LineArcEntity): Long = db.lineArcDao().insert(line)
    suspend fun saveLines(lines: List<LineArcEntity>) = db.lineArcDao().insertAll(lines)
    suspend fun deleteLine(line: LineArcEntity) = db.lineArcDao().delete(line)
    suspend fun saveCode(code: FeatureCodeEntity): Long = db.featureCodeDao().insert(code)
    suspend fun deleteCode(code: FeatureCodeEntity) = db.featureCodeDao().delete(code)
    suspend fun saveLayer(layer: LayerEntity): Long = db.layerDao().insert(layer)
    suspend fun updateLayer(layer: LayerEntity) = db.layerDao().update(layer)
    suspend fun saveImage(img: PointImageEntity): Long = db.pointImageDao().insert(img)
    suspend fun saveTrack(log: TrackLogEntity): Long = db.trackLogDao().insert(log)
    suspend fun saveNtrip(profile: NtripProfileEntity): Long = db.configCatalogDao().insertNtrip(profile)
    suspend fun deleteNtrip(profile: NtripProfileEntity) = db.configCatalogDao().deleteNtrip(profile)
    suspend fun saveReceiver(profile: ReceiverProfileEntity): Long = db.configCatalogDao().insertReceiver(profile)
    suspend fun saveAntenna(antenna: AntennaCatalogEntity): Long = db.configCatalogDao().insertAntenna(antenna)
    suspend fun deleteProject(project: ProjectEntity) = db.projectDao().delete(project)

    companion object {
        fun recomputePointList(
            points: List<SurveyPointEntity>,
            crs: CoordinateSystemConfig,
            baseShifts: Map<String, EcefCoord>,
            corsShift: EcefCoord,
            geoid: GeoidModel? = null
        ): List<SurveyPointEntity> = points.map { pt ->
            if (!pt.isMeasuredGnss) {
                pt // Keyed-in Control / Design / Stakeout grid points remain immutable
            } else {
                val shift = when (pt.diffSource) {
                    "BASE" -> baseShifts[pt.baseSessionId] ?: baseShifts["GLOBAL"] ?: EcefCoord(0.0, 0.0, 0.0)
                    "CORS" -> corsShift
                    else -> EcefCoord(0.0, 0.0, 0.0)
                }
                val ant = AntennaReduction(
                    poleHeight = pt.poleHeight,
                    measureType = runCatching { AntennaMeasureType.valueOf(pt.measureType) }.getOrDefault(AntennaMeasureType.VERTICAL),
                    apcOffset = pt.apcOffset,
                    slantRadius = pt.slantRadius,
                    receiverReducedHeight = pt.receiverReducedHeight
                )
                val grid = GeodesyEngine.wgs84ToGrid(
                    raw = GeodeticCoord(pt.rawLat, pt.rawLon, pt.rawEllipH),
                    crs = crs,
                    antenna = ant,
                    baseOrCorsShiftEcef = shift,
                    geoid = geoid
                )
                pt.copy(north = grid.north, east = grid.east, elev = grid.elev)
            }
        }
    }
}
