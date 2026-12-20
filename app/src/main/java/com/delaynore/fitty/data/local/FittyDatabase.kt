package com.delaynore.fitty.data.local

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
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
    ],
    version = FittyDatabase.VERSION,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6, spec = PreserveLegacySetTypes::class),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8, spec = PreserveWorkoutReplacementLocks::class),
        AutoMigration(from = 8, to = 9, spec = SetDefaultProgressionByExerciseType::class),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11),
        AutoMigration(from = 11, to = 12),
    ],
)
internal abstract class FittyDatabase : RoomDatabase() {
    abstract fun programs(): ProgramDao
    abstract fun workouts(): WorkoutDao
    abstract fun customExercises(): CustomExerciseDao
    abstract fun trainingWeeks(): TrainingWeekDao

    companion object {
        const val VERSION = 16

        // One-time reset from pre-exercise-model versions per decision #262; versions 13+ must migrate explicitly.
        private val PRE_MODEL_RESET_VERSIONS = intArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12)

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE training_exercises ADD COLUMN catalogVariantId TEXT")
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN catalogVariantId TEXT")
                db.execSQL("ALTER TABLE workout_exercises ADD COLUMN originalCatalogVariantId TEXT")
                db.execSQL(
                    """
                    UPDATE training_exercises
                    SET catalogVariantId = COALESCE(
                        (SELECT baseVariantId FROM custom_exercises WHERE custom_exercises.id = training_exercises.catalogExerciseId),
                        catalogExerciseId || ':base'
                    )
                    WHERE catalogExerciseId IS NOT NULL
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    UPDATE workout_exercises
                    SET catalogVariantId = COALESCE(
                        (SELECT baseVariantId FROM custom_exercises WHERE custom_exercises.id = workout_exercises.catalogExerciseId),
                        catalogExerciseId || ':base'
                    )
                    WHERE catalogExerciseId IS NOT NULL
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    UPDATE workout_exercises
                    SET originalCatalogVariantId = COALESCE(
                        (SELECT baseVariantId FROM custom_exercises WHERE custom_exercises.id = workout_exercises.originalCatalogExerciseId),
                        originalCatalogExerciseId || ':base'
                    )
                    WHERE originalCatalogExerciseId IS NOT NULL
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE custom_exercises ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE custom_exercise_variants ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE built_in_exercise_overrides ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE built_in_variant_overrides ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val snapshotPrefixes = listOf("snapshot_", "originalSnapshot_")
                for (prefix in snapshotPrefixes) {
                    db.execSQL("ALTER TABLE workout_exercises ADD COLUMN ${prefix}exerciseName TEXT")
                    db.execSQL("ALTER TABLE workout_exercises ADD COLUMN ${prefix}variantName TEXT")
                    db.execSQL("ALTER TABLE workout_exercises ADD COLUMN ${prefix}primaryEquipment TEXT")
                    db.execSQL("ALTER TABLE workout_exercises ADD COLUMN ${prefix}additionalEquipment TEXT")
                    db.execSQL("ALTER TABLE workout_exercises ADD COLUMN ${prefix}weightRecordingMethod TEXT")
                    db.execSQL("ALTER TABLE workout_exercises ADD COLUMN ${prefix}primaryMovement TEXT")
                    db.execSQL("ALTER TABLE workout_exercises ADD COLUMN ${prefix}additionalMovements TEXT")
                    db.execSQL("ALTER TABLE workout_exercises ADD COLUMN ${prefix}primaryMuscles TEXT")
                    db.execSQL("ALTER TABLE workout_exercises ADD COLUMN ${prefix}assistingMuscles TEXT")
                    db.execSQL("ALTER TABLE workout_exercises ADD COLUMN ${prefix}chestAccents TEXT")
                    db.execSQL("ALTER TABLE workout_exercises ADD COLUMN ${prefix}difficulty TEXT")
                    db.execSQL("ALTER TABLE workout_exercises ADD COLUMN ${prefix}technique TEXT")
                    db.execSQL("ALTER TABLE workout_exercises ADD COLUMN ${prefix}isPerSideSet INTEGER")
                    db.execSQL("ALTER TABLE workout_exercises ADD COLUMN ${prefix}machineStartingResistanceMode TEXT")
                }
                db.execSQL("ALTER TABLE logged_sets ADD COLUMN calculatorBaseKg REAL")
                db.execSQL("ALTER TABLE logged_sets ADD COLUMN calculatorPerSideKg REAL")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `variant_calculator_bases` (
                        `catalogVariantId` TEXT NOT NULL,
                        `baseKg` REAL NOT NULL,
                        PRIMARY KEY(`catalogVariantId`)
                    )
                    """.trimIndent(),
                )
            }
        }

        fun configureBuilder(builder: Builder<FittyDatabase>): Builder<FittyDatabase> =
            builder
                .fallbackToDestructiveMigrationFrom(dropAllTables = true, *PRE_MODEL_RESET_VERSIONS)
                .addMigrations(MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16)
    }
}

internal class PreserveLegacySetTypes : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        // Version 5 offered only weight and repetitions, even for other catalog types.
        db.execSQL(
            """
            UPDATE workout_exercises SET type = 'WEIGHT_AND_REPS'
            WHERE type != 'WEIGHT_AND_REPS'
              AND EXISTS(SELECT 1 FROM logged_sets WHERE exerciseId = workout_exercises.id)
            """.trimIndent(),
        )
    }
}

internal class PreserveWorkoutReplacementLocks : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            UPDATE workout_exercises SET hasEverLoggedSet = 1
            WHERE EXISTS(SELECT 1 FROM logged_sets WHERE exerciseId = workout_exercises.id)
            """.trimIndent(),
        )
    }
}

internal class SetDefaultProgressionByExerciseType : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            UPDATE training_exercises SET progressionEnabled = 0
            WHERE type IN ('DURATION', 'DISTANCE')
            """.trimIndent(),
        )
    }
}
