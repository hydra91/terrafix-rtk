package id.terrafix.rtk.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProjectEntity::class,
        SurveyPointEntity::class,
        LineArcEntity::class,
        FeatureCodeEntity::class,
        LayerEntity::class,
        PointImageEntity::class,
        TrackLogEntity::class,
        BaseSessionEntity::class,
        NtripProfileEntity::class,
        ReceiverProfileEntity::class,
        AntennaCatalogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class TerraFixDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun surveyPointDao(): SurveyPointDao
    abstract fun lineArcDao(): LineArcDao
    abstract fun featureCodeDao(): FeatureCodeDao
    abstract fun layerDao(): LayerDao
    abstract fun pointImageDao(): PointImageDao
    abstract fun trackLogDao(): TrackLogDao
    abstract fun baseSessionDao(): BaseSessionDao
    abstract fun configCatalogDao(): ConfigCatalogDao

    companion object {
        fun build(context: Context): TerraFixDatabase =
            Room.databaseBuilder(context.applicationContext, TerraFixDatabase::class.java, "terrafix_rtk.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
