package com.delaynore.fitty.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TrainingProgramEntity::class,
        TrainingDayEntity::class,
        TrainingExerciseEntity::class,
        HomeProgramEntity::class,
        WorkoutSessionEntity::class,
        WorkoutExerciseEntity::class,
        LoggedSetEntity::class,
        RemovedSetPositionEntity::class,
        CustomExerciseEntity::class,
        CustomExerciseVariantEntity::class,
        BuiltInExerciseOverrideEntity::class,
        BuiltInVariantOverrideEntity::class,
        TrainingWeekPassEntity::class,
        TrainingWeekPassDayEntity::class,
        VariantCalculatorBaseEntity::class,
        BodyMetricEntity::class,
        BodyMeasurementEntryEntity::class,
        BodyMeasurementEntity::class,
        BodyMetricPresetEntity::class,
        BodyMetricPresetItemEntity::class,
    ],
    version = FittyDatabase.VERSION,
)
internal abstract class FittyDatabase : RoomDatabase() {
    abstract fun programs(): ProgramDao
    abstract fun workouts(): WorkoutDao
    abstract fun customExercises(): CustomExerciseDao
    abstract fun trainingWeeks(): TrainingWeekDao
    abstract fun bodyMeasurements(): BodyMeasurementsDao

    companion object {
        const val VERSION = 1

        private val BUILT_IN_METRICS_CALLBACK = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                BodyMeasurementsDao.seedBuiltInMetrics(db)
            }

            override fun onOpen(db: SupportSQLiteDatabase) {
                BodyMeasurementsDao.seedBuiltInMetrics(db)
            }
        }

        fun configureBuilder(builder: Builder<FittyDatabase>): Builder<FittyDatabase> =
            builder
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                .addCallback(BUILT_IN_METRICS_CALLBACK)
    }
}
