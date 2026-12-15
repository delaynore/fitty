package com.delaynore.fitty.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.programs.RoomProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.RoomWorkoutsRepository
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.TrainingWeekDayStatus
import com.delaynore.fitty.domain.TrainingWeekPass
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TrainingWeekRoomTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var database: FittyDatabase
    private lateinit var programs: RoomProgramsRepository
    private lateinit var workouts: RoomWorkoutsRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, FittyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        programs = RoomProgramsRepository(database)
        workouts = RoomWorkoutsRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun selectVariantSkipRestoreEndEarlyAndUndoPersistCleanlyAndRespectLocks() = runBlocking {
        val program = saveAlternatingProgram("Upper / Lower", dayNames = listOf("Upper", "Lower", "Full"))
        val (d1, d2, d3) = program.days.map { it.id }

        // Initial pass proposes HEAVY and allows switching at 0/N.
        assertEquals(TrainingWeekPass.initial(), programs.observeTrainingWeekPass(program.id).first())
        assertTrue(programs.selectWeekVariant(program.id, TrainingWeekVariant.LIGHT))
        val selectedLight = programs.observeTrainingWeekPass(program.id).first()
        assertEquals(TrainingWeekVariant.LIGHT, selectedLight.variant)
        assertEquals(TrainingWeekVariant.HEAVY, selectedLight.proposedVariant)

        // Skip day 1 -> locked at 1/3, cannot change variant.
        val skip1 = requireNotNull(programs.skipTrainingDay(program.id, d1))
        assertEquals(TrainingWeekDayStatus.SKIPPED, programs.observeTrainingWeekPass(program.id).first().statusOf(d1))
        assertFalse(programs.selectWeekVariant(program.id, TrainingWeekVariant.HEAVY))

        // Restore skipped day -> back to 0/3 unlocked -> can switch variant again.
        assertTrue(programs.restoreSkippedTrainingDay(program.id, d1))
        assertEquals(0, programs.observeTrainingWeekPass(program.id).first().resolvedCount(listOf(d1, d2, d3)))
        assertTrue(programs.selectWeekVariant(program.id, TrainingWeekVariant.HEAVY))

        // End early rejected at 0/3.
        assertNull(programs.endTrainingWeekEarly(program.id))

        // Skip d1, end early -> opens fresh 0/3 proposing LIGHT -> undo restores pre-end pass.
        requireNotNull(programs.skipTrainingDay(program.id, d1))
        val endSnapshot = requireNotNull(programs.endTrainingWeekEarly(program.id))
        val rolled = programs.observeTrainingWeekPass(program.id).first()
        assertEquals(TrainingWeekVariant.LIGHT, rolled.variant)
        assertEquals(TrainingWeekVariant.LIGHT, rolled.proposedVariant)
        assertEquals(0, rolled.resolvedCount(listOf(d1, d2, d3)))

        assertTrue(programs.restoreTrainingWeekPass(program.id, endSnapshot))
        val restored = programs.observeTrainingWeekPass(program.id).first()
        assertEquals(TrainingWeekVariant.HEAVY, restored.variant)
        assertEquals(TrainingWeekDayStatus.SKIPPED, restored.statusOf(d1))

        // Skip remaining days (d2 then d3) -> d3 causes rollover -> undo restores pre-d3 pass.
        requireNotNull(programs.skipTrainingDay(program.id, d2))
        val lastSkipSnapshot = requireNotNull(programs.skipTrainingDay(program.id, d3))
        assertEquals(TrainingWeekVariant.LIGHT, programs.observeTrainingWeekPass(program.id).first().variant)
        assertEquals(0, programs.observeTrainingWeekPass(program.id).first().resolvedCount(listOf(d1, d2, d3)))

        assertTrue(programs.restoreTrainingWeekPass(program.id, lastSkipSnapshot))
        val beforeLastSkip = programs.observeTrainingWeekPass(program.id).first()
        assertEquals(TrainingWeekVariant.HEAVY, beforeLastSkip.variant)
        assertEquals(TrainingWeekDayStatus.SKIPPED, beforeLastSkip.statusOf(d1))
        assertEquals(TrainingWeekDayStatus.SKIPPED, beforeLastSkip.statusOf(d2))
        assertEquals(TrainingWeekDayStatus.TODO, beforeLastSkip.statusOf(d3))

        // Undo skip1 from earlier still works cleanly.
        assertTrue(programs.restoreTrainingWeekPass(program.id, skip1))
        assertEquals(TrainingWeekVariant.LIGHT, programs.observeTrainingWeekPass(program.id).first().variant)
        assertEquals(0, programs.observeTrainingWeekPass(program.id).first().resolvedCount(listOf(d1, d2, d3)))
    }

    @Test
    fun activeWorkoutBlocksWeekMutationsAndCancelLeavesPassUntouched() = runBlocking {
        val program = saveAlternatingProgram("PPL", dayNames = listOf("Push", "Pull"))
        val (pushId, pullId) = program.days.map { it.id }

        val sessionId = requireNotNull(workouts.startWorkout(pushId, weekVariant = TrainingWeekVariant.LIGHT))
        val active = requireNotNull(workouts.inProgressWorkout.first())
        assertEquals(pushId, active.trainingDayId)
        assertEquals(WeekVariant.LIGHT, active.weekVariant)

        // Pass variant was synced to LIGHT at 0/N, but still 0 resolved days.
        assertEquals(TrainingWeekVariant.LIGHT, programs.observeTrainingWeekPass(program.id).first().variant)
        assertEquals(0, programs.observeTrainingWeekPass(program.id).first().resolvedCount(listOf(pushId, pullId)))

        // All week mutations are blocked while workout is active.
        assertFalse(programs.selectWeekVariant(program.id, TrainingWeekVariant.HEAVY))
        assertNull(programs.skipTrainingDay(program.id, pullId))
        assertNull(programs.endTrainingWeekEarly(program.id))

        // Cancelling workout deletes session and leaves pass untouched at 0/N (unlocked again).
        assertTrue(workouts.cancelWorkout(sessionId))
        assertNull(workouts.inProgressWorkout.first())
        assertEquals(0, programs.observeTrainingWeekPass(program.id).first().resolvedCount(listOf(pushId, pullId)))
        assertTrue(programs.selectWeekVariant(program.id, TrainingWeekVariant.HEAVY))
    }

    @Test
    fun finishWorkoutAtomicallyMarksDayCompletedRepeatsAndRollsOverPass() = runBlocking {
        val program = saveAlternatingProgram("Split", dayNames = listOf("Day A", "Day B"))
        val (dayA, dayB) = program.days.map { it.id }

        // Complete Day B out of order.
        val s1 = requireNotNull(workouts.startWorkout(dayB))
        logOneSet(s1)
        assertTrue(workouts.finishWorkout(s1))

        val history1 = workouts.history.first().single()
        assertEquals(dayB, history1.trainingDayId)
        assertEquals(WeekVariant.HEAVY, history1.weekVariant)

        val passAfterB = programs.observeTrainingWeekPass(program.id).first()
        assertEquals(TrainingWeekVariant.HEAVY, passAfterB.variant)
        assertEquals(TrainingWeekDayStatus.TODO, passAfterB.statusOf(dayA))
        assertEquals(TrainingWeekDayStatus.COMPLETED, passAfterB.statusOf(dayB))

        // Starting while locked ignores explicit LIGHT parameter and uses locked HEAVY pass variant.
        val s2 = requireNotNull(workouts.startWorkout(dayB, weekVariant = TrainingWeekVariant.LIGHT))
        assertEquals(WeekVariant.HEAVY, requireNotNull(workouts.inProgressWorkout.first()).weekVariant)
        logOneSet(s2)
        assertTrue(workouts.finishWorkout(s2))

        // Repeating Day B leaves Day A untouched as TODO.
        val passAfterRepeat = programs.observeTrainingWeekPass(program.id).first()
        assertEquals(TrainingWeekDayStatus.TODO, passAfterRepeat.statusOf(dayA))
        assertEquals(TrainingWeekDayStatus.COMPLETED, passAfterRepeat.statusOf(dayB))

        // Completing Day A (last remaining TODO) silently closes pass and opens fresh 0/N proposing LIGHT.
        val s3 = requireNotNull(workouts.startWorkout(dayA))
        logOneSet(s3)
        assertTrue(workouts.finishWorkout(s3))

        val rolled = programs.observeTrainingWeekPass(program.id).first()
        assertEquals(TrainingWeekVariant.LIGHT, rolled.variant)
        assertEquals(TrainingWeekVariant.LIGHT, rolled.proposedVariant)
        assertEquals(0, rolled.resolvedCount(listOf(dayA, dayB)))
    }

    @Test
    fun finishingOlderLightWorkoutAfterPassResetToHeavyDoesNotCreditNewHeavyPass() = runBlocking {
        val program = saveAlternatingProgram("Fullbody", dayNames = listOf("Day A"))
        val dayId = program.days.single().id

        // Start a LIGHT session while alternatingWeeks is enabled.
        val lightSessionId = requireNotNull(workouts.startWorkout(dayId, weekVariant = TrainingWeekVariant.LIGHT))
        assertEquals(WeekVariant.LIGHT, requireNotNull(workouts.inProgressWorkout.first()).weekVariant)
        logOneSet(lightSessionId)

        // Toggle alternatingWeeks off then back on mid-workout -> pass resets to fresh 0/1 HEAVY.
        programs.saveProgram(program.copy(alternatingWeeks = false))
        programs.saveProgram(program.copy(alternatingWeeks = true))
        val resetPass = programs.observeTrainingWeekPass(program.id).first()
        assertEquals(TrainingWeekVariant.HEAVY, resetPass.variant)
        assertEquals(TrainingWeekVariant.HEAVY, resetPass.proposedVariant)
        assertEquals(0, resetPass.resolvedCount(listOf(dayId)))

        // Finish the older LIGHT session -> saved to history as LIGHT, new HEAVY pass remains 0/1 HEAVY.
        assertTrue(workouts.finishWorkout(lightSessionId))

        val completed = workouts.history.first().single()
        assertEquals(lightSessionId, completed.id)
        assertEquals(WeekVariant.LIGHT, completed.weekVariant)

        val passAfterFinish = programs.observeTrainingWeekPass(program.id).first()
        assertEquals(TrainingWeekVariant.HEAVY, passAfterFinish.variant)
        assertEquals(TrainingWeekVariant.HEAVY, passAfterFinish.proposedVariant)
        assertEquals(0, passAfterFinish.resolvedCount(listOf(dayId)))
        assertEquals(TrainingWeekDayStatus.TODO, passAfterFinish.statusOf(dayId))
    }

    @Test
    fun startWorkoutSnapshotsRegularHeavyAndLightTargetsPlusProgressionAndRepRange() = runBlocking {
        val manualExercise = TrainingExercise(
            id = 0,
            name = "Bench press",
            recommendedSets = 4,
            goal = ExerciseGoal.Repetitions(8, 12),
            catalogExerciseId = "bench",
            type = ExerciseType.WEIGHT_AND_REPS,
            progressionEnabled = true,
            lightManualOverride = true,
            lightRecommendedSets = 2,
            lightGoal = ExerciseGoal.Repetitions(10, 12),
        )
        val autoExercise = TrainingExercise(
            id = 0,
            name = "Squat",
            recommendedSets = 4,
            goal = ExerciseGoal.Repetitions(6, 10),
            catalogExerciseId = "squat",
            type = ExerciseType.WEIGHT_AND_REPS,
            progressionEnabled = true,
            lightManualOverride = false,
            lightRecommendedSets = null,
            lightGoal = null,
        )
        val nonProgressionExercise = TrainingExercise(
            id = 0,
            name = "Plank",
            recommendedSets = 3,
            goal = ExerciseGoal.Duration(60),
            catalogExerciseId = "plank",
            type = ExerciseType.DURATION,
            progressionEnabled = false,
            lightManualOverride = false,
            lightRecommendedSets = null,
            lightGoal = null,
        )

        // 1. Non-alternating program -> REGULAR + heavy targets + progressionEnabled + maxReps.
        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Regular",
                days = listOf(TrainingDay(0, "Day 1", listOf(manualExercise, autoExercise, nonProgressionExercise))),
                alternatingWeeks = false,
                lightWeekRule = LightWeekRule.EASIER_SETS,
            ),
        )
        val regularDayId = requireNotNull(programs.homeProgram.first()).days.single().id
        val regularSessionId = requireNotNull(workouts.startWorkout(regularDayId, weekVariant = TrainingWeekVariant.LIGHT))
        val regularSession = requireNotNull(workouts.observeWorkout(regularSessionId).first())
        assertEquals(regularDayId, regularSession.summary.trainingDayId)
        assertEquals(WeekVariant.REGULAR, regularSession.summary.weekVariant)
        assertEquals(listOf(4, 4, 3), regularSession.exercises.map { it.recommendedSets })
        assertEquals(
            listOf(ExerciseGoal.Repetitions(8, 12), ExerciseGoal.Repetitions(6, 10), ExerciseGoal.Duration(60)),
            regularSession.exercises.map { it.goal },
        )
        assertEquals(listOf(true, true, false), regularSession.exercises.map { it.progressionEnabled })
        assertTrue(workouts.cancelWorkout(regularSessionId))

        // 2. Alternating program started as LIGHT -> manual override + auto-calculated fallback + non-progression unchanged.
        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Alternating",
                days = listOf(TrainingDay(0, "Day 1", listOf(manualExercise, autoExercise, nonProgressionExercise))),
                alternatingWeeks = true,
                lightWeekRule = LightWeekRule.EASIER_SETS,
            ),
        )
        val altProgram = programs.allPrograms.first().single { it.name == "Alternating" }
        val altDayId = altProgram.days.single().id
        val lightSessionId = requireNotNull(workouts.startWorkout(altDayId, weekVariant = TrainingWeekVariant.LIGHT))
        val lightSession = requireNotNull(workouts.observeWorkout(lightSessionId).first())
        assertEquals(altDayId, lightSession.summary.trainingDayId)
        assertEquals(WeekVariant.LIGHT, lightSession.summary.weekVariant)
        assertEquals(listOf(2, 4, 3), lightSession.exercises.map { it.recommendedSets })
        assertEquals(
            listOf(
                ExerciseGoal.Repetitions(10, 12), // manual override
                ExerciseGoal.Repetitions(4, 8),   // EASIER_SETS: 6-10 minus 2
                ExerciseGoal.Duration(60),        // progressionEnabled = false keeps main target
            ),
            lightSession.exercises.map { it.goal },
        )
        assertEquals(listOf(true, true, false), lightSession.exercises.map { it.progressionEnabled })
    }

    @Test
    fun saveProgramReconcilesTrainingWeekPassAcrossEdits() = runBlocking {
        val program = saveAlternatingProgram("PPL", dayNames = listOf("Push", "Pull", "Legs"))
        val (push, pull, legs) = program.days

        // Complete Push, skip Pull -> Legs is remaining TODO.
        val s1 = requireNotNull(workouts.startWorkout(push.id))
        logOneSet(s1)
        assertTrue(workouts.finishWorkout(s1))
        requireNotNull(programs.skipTrainingDay(program.id, pull.id))

        // 1. Add a 4th day and reorder -> Push/Pull statuses preserved, new day is TODO.
        val addedDay = TrainingDay(0, "Arms", listOf(TrainingExercise(0, "Curl", 3, ExerciseGoal.Repetitions(12))))
        programs.saveProgram(program.copy(days = listOf(legs, push.copy(name = "Push v2"), addedDay, pull)))
        val reloaded1 = requireNotNull(programs.observeProgram(program.id).first())
        val armsId = reloaded1.days.single { it.name == "Arms" }.id
        val pass1 = programs.observeTrainingWeekPass(program.id).first()
        assertEquals(TrainingWeekVariant.HEAVY, pass1.variant)
        assertEquals(TrainingWeekDayStatus.COMPLETED, pass1.statusOf(push.id))
        assertEquals(TrainingWeekDayStatus.SKIPPED, pass1.statusOf(pull.id))
        assertEquals(TrainingWeekDayStatus.TODO, pass1.statusOf(legs.id))
        assertEquals(TrainingWeekDayStatus.TODO, pass1.statusOf(armsId))

        // 2. Delete both remaining TODO days (Legs and Arms) -> all surviving days resolved -> pass silently closes to LIGHT 0/N.
        programs.saveProgram(reloaded1.copy(days = listOf(reloaded1.days.single { it.id == push.id }, reloaded1.days.single { it.id == pull.id })))
        val pass2 = programs.observeTrainingWeekPass(program.id).first()
        assertEquals(TrainingWeekVariant.LIGHT, pass2.variant)
        assertEquals(TrainingWeekVariant.LIGHT, pass2.proposedVariant)
        assertEquals(0, pass2.resolvedCount(listOf(push.id, pull.id)))

        // 3. Complete Push in LIGHT week, then replace ALL days with brand new ones -> reset to 0/N.
        val s2 = requireNotNull(workouts.startWorkout(push.id))
        logOneSet(s2)
        assertTrue(workouts.finishWorkout(s2))
        assertEquals(TrainingWeekDayStatus.COMPLETED, programs.observeTrainingWeekPass(program.id).first().statusOf(push.id))

        val freshDay = TrainingDay(0, "New Full", listOf(TrainingExercise(0, "Row", 3, ExerciseGoal.Repetitions(10))))
        programs.saveProgram(reloaded1.copy(days = listOf(freshDay)))
        val reloaded3 = requireNotNull(programs.observeProgram(program.id).first())
        val pass3 = programs.observeTrainingWeekPass(program.id).first()
        assertEquals(0, pass3.resolvedCount(reloaded3.days.map { it.id }))
        assertEquals(TrainingWeekVariant.LIGHT, pass3.variant)

        // 4. Turn alternatingWeeks off -> pass resets to initial HEAVY 0/N.
        programs.saveProgram(reloaded3.copy(alternatingWeeks = false))
        assertEquals(TrainingWeekPass.initial(), programs.observeTrainingWeekPass(program.id).first())

        // 5. Re-enable, record a skipped day, then delete program -> cascades pass & pass_days rows cleanly.
        programs.saveProgram(reloaded3.copy(alternatingWeeks = true))
        val reenabled = requireNotNull(programs.observeProgram(program.id).first())
        val onlyDay = reenabled.days.single()
        val extraDay = TrainingDay(0, "Extra", listOf(TrainingExercise(0, "Curl", 3, ExerciseGoal.Repetitions(10))))
        programs.saveProgram(reenabled.copy(days = listOf(onlyDay, extraDay)))
        requireNotNull(programs.skipTrainingDay(program.id, onlyDay.id))
        programs.deleteProgram(program.id)
        assertEquals(0, rowCount("training_week_passes"))
        assertEquals(0, rowCount("training_week_pass_days"))
    }

    @Test
    fun openingLegacyVersionTenDatabasePerformsOneTimeResetAndInitializesTrainingWeeks() = runBlocking {
        val dbName = "jvm-reset-10-13-test.db"
        context.deleteDatabase(dbName)
        try {
            // Build a v10 database directly from 10.json schema statements.
            val helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(object : SupportSQLiteOpenHelper.Callback(10) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            createVersionTenSchema(db)
                            db.execSQL("INSERT INTO training_programs (name, id, alternatingWeeks, lightWeekRule) VALUES ('Strength', 1, 1, 'EASIER_SETS')")
                            db.execSQL("INSERT INTO training_days (programId, name, id, position) VALUES (1, 'Day A', 10, 0)")
                            db.execSQL(
                                "INSERT INTO training_exercises (dayId, name, recommendedSets, recommendedRepetitions, id, position, type, progressionEnabled) " +
                                    "VALUES (10, 'Bench', 3, 8, 100, 0, 'WEIGHT_AND_REPS', 1)",
                            )
                            db.execSQL("INSERT INTO home_program (programId, id) VALUES (1, 0)")
                            db.execSQL(
                                "INSERT INTO workout_sessions (programName, dayName, startedAtMillis, finishedAtMillis, id, programId) " +
                                    "VALUES ('Strength', 'Day A', 1000, 2000, 200, 1)",
                            )
                            db.execSQL(
                                "INSERT INTO workout_sessions (programName, dayName, startedAtMillis, finishedAtMillis, id, programId) " +
                                    "VALUES ('Strength', 'Day A', 3000, NULL, 201, 1)",
                            )
                            db.execSQL(
                                "INSERT INTO workout_exercises (sessionId, position, name, recommendedSets, recommendedRepetitions, type, hasEverLoggedSet, id) " +
                                    "VALUES (200, 0, 'Bench', 3, 8, 'WEIGHT_AND_REPS', 1, 300)",
                            )
                            db.execSQL(
                                "INSERT INTO workout_exercises (sessionId, position, name, recommendedSets, recommendedRepetitions, type, hasEverLoggedSet, id) " +
                                    "VALUES (201, 0, 'Bench', 3, 8, 'WEIGHT_AND_REPS', 0, 301)",
                            )
                            db.execSQL("INSERT INTO logged_sets (exerciseId, position, weightKg, repetitions, id) VALUES (300, 1, 80, 5, 400)")
                        }

                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    })
                    .build(),
            )
            helper.writableDatabase.close()
            helper.close()

            val migrated = FittyDatabase.configureBuilder(
                Room.databaseBuilder(context, FittyDatabase::class.java, dbName)
                    .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                    .allowMainThreadQueries(),
            ).build()
            try {
                val migratedPrograms = RoomProgramsRepository(migrated)
                val migratedWorkouts = RoomWorkoutsRepository(migrated)

                // Per #262, upgrading from pre-13 schema performs a one-time reset of legacy records.
                assertTrue(migratedPrograms.allPrograms.first().isEmpty())
                assertTrue(migratedWorkouts.history.first().isEmpty())
                assertNull(migratedWorkouts.inProgressWorkout.first())

                // Fresh alternating-week tables work seamlessly after the reset.
                migratedPrograms.saveProgram(
                    TrainingProgram(
                        id = 0,
                        name = "Strength",
                        days = listOf(TrainingDay(0, "Day A", listOf(TrainingExercise(0, "Bench", 3, ExerciseGoal.Repetitions(8, 12))))),
                        alternatingWeeks = true,
                    ),
                )
                val saved = migratedPrograms.allPrograms.first().single().toProgram()
                assertEquals(TrainingWeekPass.initial(), migratedPrograms.observeTrainingWeekPass(saved.id).first())
                assertTrue(migratedPrograms.selectWeekVariant(saved.id, TrainingWeekVariant.LIGHT))
                assertEquals(TrainingWeekVariant.LIGHT, migratedPrograms.observeTrainingWeekPass(saved.id).first().variant)
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    private suspend fun saveAlternatingProgram(
        name: String,
        dayNames: List<String>,
        rule: LightWeekRule = LightWeekRule.EASIER_SETS,
    ): TrainingProgram {
        val days = dayNames.map { dayName ->
            TrainingDay(
                id = 0,
                name = dayName,
                exercises = listOf(TrainingExercise(0, "Bench", 3, ExerciseGoal.Repetitions(8, 12))),
            )
        }
        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = name,
                days = days,
                alternatingWeeks = true,
                lightWeekRule = rule,
            ),
        )
        return programs.allPrograms.first().last { it.name == name }.toProgram()
    }

    private suspend fun logOneSet(sessionId: Long) {
        val exercise = requireNotNull(workouts.observeWorkout(sessionId).first()).exercises.first()
        assertTrue(workouts.logSet(sessionId, exercise, LoggedSet(1, SetResult.WeightAndReps(60.0, 8))))
    }

    private fun rowCount(table: String): Int =
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { cursor ->
            check(cursor.moveToFirst())
            cursor.getInt(0)
        }

    private fun createVersionTenSchema(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `training_programs` (`name` TEXT NOT NULL, `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `alternatingWeeks` INTEGER NOT NULL DEFAULT 0, `lightWeekRule` TEXT NOT NULL DEFAULT 'EASIER_SETS')")
        db.execSQL("CREATE TABLE IF NOT EXISTS `training_days` (`programId` INTEGER NOT NULL, `name` TEXT NOT NULL, `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `position` INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(`programId`) REFERENCES `training_programs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_training_days_programId` ON `training_days` (`programId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `training_exercises` (`dayId` INTEGER NOT NULL, `name` TEXT NOT NULL, `recommendedSets` INTEGER, `recommendedRepetitions` INTEGER, `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `position` INTEGER NOT NULL DEFAULT 0, `catalogExerciseId` TEXT, `type` TEXT NOT NULL DEFAULT 'WEIGHT_AND_REPS', `recommendedDurationSeconds` INTEGER, `recommendedDistanceMeters` REAL, `progressionEnabled` INTEGER NOT NULL DEFAULT 1, `recommendedRepetitionsMax` INTEGER, `lightManualOverride` INTEGER NOT NULL DEFAULT 0, `lightRecommendedSets` INTEGER, `lightRecommendedRepetitions` INTEGER, `lightRecommendedRepetitionsMax` INTEGER, `lightRecommendedDurationSeconds` INTEGER, `lightRecommendedDistanceMeters` REAL, FOREIGN KEY(`dayId`) REFERENCES `training_days`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_training_exercises_dayId` ON `training_exercises` (`dayId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `home_program` (`programId` INTEGER NOT NULL, `id` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`programId`) REFERENCES `training_programs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_home_program_programId` ON `home_program` (`programId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `workout_sessions` (`programName` TEXT NOT NULL, `dayName` TEXT NOT NULL, `startedAtMillis` INTEGER NOT NULL, `finishedAtMillis` INTEGER, `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `programId` INTEGER)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `workout_exercises` (`sessionId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `name` TEXT NOT NULL, `recommendedSets` INTEGER, `recommendedRepetitions` INTEGER, `catalogExerciseId` TEXT, `type` TEXT NOT NULL DEFAULT 'WEIGHT_AND_REPS', `recommendedDurationSeconds` INTEGER, `recommendedDistanceMeters` REAL, `hasEverLoggedSet` INTEGER NOT NULL DEFAULT 0, `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `recommendedRepetitionsMax` INTEGER, `originalCatalogExerciseId` TEXT, `originalName` TEXT, `originalType` TEXT, `originalRecommendedSets` INTEGER, `originalRecommendedRepetitions` INTEGER, `originalRecommendedRepetitionsMax` INTEGER, `originalRecommendedDurationSeconds` INTEGER, `originalRecommendedDistanceMeters` REAL, FOREIGN KEY(`sessionId`) REFERENCES `workout_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_workout_exercises_sessionId_position` ON `workout_exercises` (`sessionId`, `position`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `logged_sets` (`exerciseId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `weightKg` REAL, `repetitions` INTEGER, `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `durationSeconds` INTEGER, `distanceMeters` REAL, FOREIGN KEY(`exerciseId`) REFERENCES `workout_exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_logged_sets_exerciseId_position` ON `logged_sets` (`exerciseId`, `position`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `removed_set_positions` (`exerciseId` INTEGER NOT NULL, `position` INTEGER NOT NULL, PRIMARY KEY(`exerciseId`, `position`), FOREIGN KEY(`exerciseId`) REFERENCES `workout_exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE TABLE IF NOT EXISTS `custom_exercises` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `equipment` TEXT NOT NULL, `primaryMuscle` TEXT, `assistingMuscles` TEXT NOT NULL, `difficulty` TEXT, `technique` TEXT, PRIMARY KEY(`id`))")
    }
}
