package com.delaynore.fitty.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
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
        const val VERSION = 2

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE custom_exercises ADD COLUMN bodyWeightParticipation TEXT NOT NULL DEFAULT 'UNSPECIFIED'",
                )
                db.execSQL(
                    "ALTER TABLE custom_exercise_variants ADD COLUMN bodyWeightParticipationState TEXT NOT NULL DEFAULT 'INHERITED'",
                )
                db.execSQL(
                    "ALTER TABLE custom_exercise_variants ADD COLUMN bodyWeightParticipation TEXT",
                )
                db.execSQL(
                    "ALTER TABLE built_in_exercise_overrides ADD COLUMN bodyWeightParticipationState TEXT NOT NULL DEFAULT 'NONE'",
                )
                db.execSQL(
                    "ALTER TABLE built_in_exercise_overrides ADD COLUMN bodyWeightParticipation TEXT",
                )
                db.execSQL(
                    "ALTER TABLE built_in_variant_overrides ADD COLUMN bodyWeightParticipationState TEXT NOT NULL DEFAULT 'NONE'",
                )
                db.execSQL(
                    "ALTER TABLE built_in_variant_overrides ADD COLUMN bodyWeightParticipation TEXT",
                )
                db.execSQL(
                    "ALTER TABLE workout_exercises ADD COLUMN snapshot_bodyWeightParticipation TEXT DEFAULT 'UNSPECIFIED'",
                )
                db.execSQL(
                    "ALTER TABLE workout_exercises ADD COLUMN originalSnapshot_bodyWeightParticipation TEXT DEFAULT 'UNSPECIFIED'",
                )
                // Room treats a nullable embedded snapshot as absent only when every column is null.
                for (prefix in listOf("snapshot_", "originalSnapshot_")) {
                    db.execSQL(
                        "UPDATE workout_exercises SET ${prefix}bodyWeightParticipation = NULL " +
                            "WHERE ${prefix}exerciseName IS NULL",
                    )
                }
            }
        }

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
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                .addCallback(BUILT_IN_METRICS_CALLBACK)
    }
}
