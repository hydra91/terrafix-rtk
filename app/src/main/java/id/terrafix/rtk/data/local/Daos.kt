package id.terrafix.rtk.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun getById(id: Long): ProjectEntity?

    @Query("SELECT * FROM projects ORDER BY createdAtMs DESC")
    suspend fun getAllOnce(): List<ProjectEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(project: ProjectEntity): Long

    @Update
    suspend fun update(project: ProjectEntity)

    @Delete
    suspend fun delete(project: ProjectEntity)
}

@Dao
interface SurveyPointDao {
    @Query("SELECT * FROM survey_points WHERE projectId = :projectId ORDER BY timestampMs DESC")
    fun observeByProject(projectId: Long): Flow<List<SurveyPointEntity>>

    @Query("SELECT * FROM survey_points WHERE projectId = :projectId")
    suspend fun getByProjectOnce(projectId: Long): List<SurveyPointEntity>

    @Query("SELECT * FROM survey_points")
    suspend fun getAllOnce(): List<SurveyPointEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(point: SurveyPointEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(points: List<SurveyPointEntity>)

    @Update
    suspend fun update(point: SurveyPointEntity)

    @Update
    suspend fun updateAll(points: List<SurveyPointEntity>)

    @Delete
    suspend fun delete(point: SurveyPointEntity)
}

@Dao
interface LineArcDao {
    @Query("SELECT * FROM lines_arcs WHERE projectId = :projectId ORDER BY id DESC")
    fun observeByProject(projectId: Long): Flow<List<LineArcEntity>>

    @Query("SELECT * FROM lines_arcs WHERE projectId = :projectId")
    suspend fun getByProjectOnce(projectId: Long): List<LineArcEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: LineArcEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<LineArcEntity>)

    @Delete
    suspend fun delete(item: LineArcEntity)
}

@Dao
interface FeatureCodeDao {
    @Query("SELECT * FROM feature_codes ORDER BY code ASC")
    fun observeAll(): Flow<List<FeatureCodeEntity>>

    @Query("SELECT * FROM feature_codes")
    suspend fun getAllOnce(): List<FeatureCodeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(code: FeatureCodeEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(codes: List<FeatureCodeEntity>)

    @Delete
    suspend fun delete(code: FeatureCodeEntity)
}

@Dao
interface LayerDao {
    @Query("SELECT * FROM layers WHERE projectId = :projectId ORDER BY name ASC")
    fun observeByProject(projectId: Long): Flow<List<LayerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(layer: LayerEntity): Long

    @Update
    suspend fun update(layer: LayerEntity)

    @Delete
    suspend fun delete(layer: LayerEntity)
}

@Dao
interface PointImageDao {
    @Query("SELECT * FROM point_images WHERE projectId = :projectId ORDER BY timestampMs DESC")
    fun observeByProject(projectId: Long): Flow<List<PointImageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(img: PointImageEntity): Long

    @Delete
    suspend fun delete(img: PointImageEntity)
}

@Dao
interface TrackLogDao {
    @Query("SELECT * FROM track_logs WHERE projectId = :projectId ORDER BY timestampMs ASC")
    fun observeByProject(projectId: Long): Flow<List<TrackLogEntity>>

    @Query("SELECT * FROM track_logs WHERE projectId = :projectId ORDER BY timestampMs ASC")
    suspend fun getByProjectOnce(projectId: Long): List<TrackLogEntity>

    @Insert
    suspend fun insert(log: TrackLogEntity): Long

    @Query("DELETE FROM track_logs WHERE projectId = :projectId")
    suspend fun clearProject(projectId: Long)
}

@Dao
interface BaseSessionDao {
    @Query("SELECT * FROM base_sessions WHERE projectId = :projectId")
    suspend fun getByProjectOnce(projectId: Long): List<BaseSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: BaseSessionEntity)
}

@Dao
interface ConfigCatalogDao {
    @Query("SELECT * FROM ntrip_profiles ORDER BY id ASC")
    fun observeNtripProfiles(): Flow<List<NtripProfileEntity>>

    @Query("SELECT * FROM ntrip_profiles")
    suspend fun getNtripOnce(): List<NtripProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNtrip(profile: NtripProfileEntity): Long

    @Delete
    suspend fun deleteNtrip(profile: NtripProfileEntity)

    @Query("SELECT * FROM receiver_profiles ORDER BY id ASC")
    fun observeReceiverProfiles(): Flow<List<ReceiverProfileEntity>>

    @Query("SELECT * FROM receiver_profiles")
    suspend fun getReceiversOnce(): List<ReceiverProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReceiver(profile: ReceiverProfileEntity): Long

    @Delete
    suspend fun deleteReceiver(profile: ReceiverProfileEntity)

    @Query("SELECT * FROM antenna_catalog ORDER BY brand, model ASC")
    fun observeAntennaCatalog(): Flow<List<AntennaCatalogEntity>>

    @Query("SELECT * FROM antenna_catalog")
    suspend fun getAntennasOnce(): List<AntennaCatalogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAntenna(antenna: AntennaCatalogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllAntennas(antennas: List<AntennaCatalogEntity>)
}
