package id.terrafix.rtk.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val operatorName: String = "Surveyor",
    val crsSerialized: String,
    val corsShiftX: Double = 0.0,
    val corsShiftY: Double = 0.0,
    val corsShiftZ: Double = 0.0,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "survey_points")
data class SurveyPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val projectId: Long,
    val name: String,
    val pointType: String = "SURVEY", // SURVEY, CONTROL, STAKE, INPUT, BASE
    val isMeasuredGnss: Boolean = true,
    val rawLat: Double = 0.0,
    val rawLon: Double = 0.0,
    val rawEllipH: Double = 0.0,
    val north: Double = 0.0,
    val east: Double = 0.0,
    val elev: Double = 0.0,
    val poleHeight: Double = 2.0,
    val measureType: String = "VERTICAL",
    val apcOffset: Double = 0.0,
    val slantRadius: Double = 0.0,
    val receiverReducedHeight: Boolean = false,
    val fixQuality: String = "FIXED",
    val hrms: Double = 0.0,
    val vrms: Double = 0.0,
    val pdop: Double = 0.0,
    val satCount: Int = 0,
    val diffAge: Double = 0.0,
    val diffSource: String = "CORS", // CORS, BASE, NONE
    val baseSessionId: String = "",
    val code: String = "",
    val layerName: String = "Default",
    val notes: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "lines_arcs")
data class LineArcEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val projectId: Long,
    val name: String,
    val isArc: Boolean = false,
    val isClosedPolygon: Boolean = false,
    val verticesSerialized: String, // "N,E,Z;N,E,Z;..."
    val layerName: String = "Default",
    val colorHex: String = "#0F766E"
)

@Entity(tableName = "feature_codes")
data class FeatureCodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val code: String,
    val description: String,
    val colorHex: String = "#0F766E",
    val layerName: String = "Default",
    val autoLinework: Boolean = false
)

@Entity(tableName = "layers")
data class LayerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val projectId: Long,
    val name: String,
    val colorHex: String = "#0F766E",
    val visible: Boolean = true,
    val locked: Boolean = false
)

@Entity(tableName = "point_images")
data class PointImageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val projectId: Long,
    val pointId: Long,
    val pointName: String,
    val filePath: String,
    val note: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "track_logs")
data class TrackLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val projectId: Long,
    val latDeg: Double,
    val lonDeg: Double,
    val ellipH: Double,
    val north: Double,
    val east: Double,
    val elev: Double,
    val fixQuality: String,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "base_sessions")
data class BaseSessionEntity(
    @PrimaryKey val sessionId: String,
    val projectId: Long,
    val baseStationId: String,
    val shiftX: Double = 0.0,
    val shiftY: Double = 0.0,
    val shiftZ: Double = 0.0,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "ntrip_profiles")
data class NtripProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val host: String,
    val port: Int = 2101,
    val mountpoint: String = "",
    val username: String = "",
    val password: String = "",
    val ntripV2: Boolean = false,
    val ggaIntervalSec: Int = 5
)

@Entity(tableName = "receiver_profiles")
data class ReceiverProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val brandType: String, // UNIVERSAL, SOUTH_SIC, CHCNAV, CUSTOM
    val webUiUrl: String = "",
    val wakeNmeaCmd: String = "",
    val roverUhfTemplate: String = "",
    val baseUhfTemplate: String = "",
    val staticStartTemplate: String = "",
    val staticStopTemplate: String = ""
)

@Entity(tableName = "antenna_catalog")
data class AntennaCatalogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val brand: String,
    val model: String,
    val apcOffsetMeters: Double,
    val slantRadiusMeters: Double
)
