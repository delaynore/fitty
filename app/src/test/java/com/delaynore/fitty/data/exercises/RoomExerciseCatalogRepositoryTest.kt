package com.delaynore.fitty.data.exercises

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.programs.RoomProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.RoomWorkoutsRepository
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.domain.catalogExerciseComparator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomExerciseCatalogRepositoryTest {
    @Test
    fun customExerciseIsMergedIntoTheCanonicalCatalogOrder() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "catalog-order-test.db"
        context.deleteDatabase(databaseName)
        try {
            runBlocking {
                withTimeout(10_000) {
                    withDatabase(context, databaseName) { database ->
                        val catalog = RoomExerciseCatalogRepository(database)
                        val custom = catalog.create("мертвый жук", ExerciseType.REPS)
                        val exercises = catalog.allExercises.first()
                        val builtInIndex = exercises.indexOfFirst { it.id == "dead-bug" }

                        assertEquals(exercises.sortedWith(catalogExerciseComparator), exercises)
                        assertEquals(builtInIndex + 1, exercises.indexOf(custom))
                    }
                }
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun editedCustomExerciseReopensInTheCatalogAndCanBeUsedInAnotherDay() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "catalog-persistence-test.db"
        context.deleteDatabase(databaseName)
        try {
            runBlocking {
                withTimeout(10_000) {
                    val created = withDatabase(context, databaseName) { database ->
                        val catalog = RoomExerciseCatalogRepository(database)
                        val exercise = catalog.create("Боковое удержание", ExerciseType.DURATION)
                        val shortCard = catalog.allExercises.first().single { it.name == "Боковое удержание" }
                        assertNull(shortCard.difficulty)
                        assertNull(shortCard.technique)
                        RoomProgramsRepository(database).saveProgram(TrainingProgram(
                            id = 0,
                            name = "Силовая",
                            days = listOf(TrainingDay(0, "День А", listOf(trainingExercise(shortCard)))),
                        ))
                        catalog.saveDetails(exercise.copy(
                            difficulty = TechniqueDifficulty.INTERMEDIATE,
                            technique = "Удерживай корпус на одной линии.",
                        ))
                        exercise
                    }
                    withDatabase(context, databaseName) { database ->
                        val reopened = RoomExerciseCatalogRepository(database)
                            .allExercises.first().single { it.name == "Боковое удержание" }
                        assertEquals(created.id, reopened.id)
                        assertEquals(ExerciseType.DURATION, reopened.type)
                        assertEquals(TechniqueDifficulty.INTERMEDIATE, reopened.difficulty)
                        assertEquals("Удерживай корпус на одной линии.", reopened.technique)

                        val programs = RoomProgramsRepository(database)
                        val program = requireNotNull(programs.homeProgram.first())
                        val secondDay = TrainingDay(0, "День Б", listOf(trainingExercise(reopened)))
                        programs.saveProgram(program.copy(days = program.days + secondDay))
                        val saved = requireNotNull(programs.observeProgram(program.id).first())
                        assertEquals(listOf("День А", "День Б"), saved.days.map { it.name })
                        assertEquals(listOf(created.id, created.id), saved.days.map { it.exercises.single().catalogExerciseId })

                        val workouts = RoomWorkoutsRepository(database)
                        val workoutId = requireNotNull(workouts.startWorkout(saved.days.last().id))
                        val workout = requireNotNull(workouts.observeWorkout(workoutId).first())
                        assertEquals("День Б", workout.summary.dayName)
                        assertEquals(ExerciseType.DURATION, workout.exercises.single().type)
                        assertEquals(created.id, workout.exercises.single().catalogExerciseId)
                    }
                }
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun usageReportsProgramDaysActiveWorkoutAndHistory() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "catalog-usage-test.db"
        context.deleteDatabase(databaseName)
        try {
            runBlocking {
                withTimeout(10_000) {
                    withDatabase(context, databaseName) { database ->
                        val catalog = RoomExerciseCatalogRepository(database)
                        val programs = RoomProgramsRepository(database)
                        val workouts = RoomWorkoutsRepository(database)

                        val custom = catalog.create("Тяга Т-грифа", ExerciseType.WEIGHT_AND_REPS)
                        val initialUsage = catalog.usage(custom.id)
                        assertTrue(initialUsage.programDays.isEmpty())
                        assertFalse(initialUsage.usedInActiveWorkout)
                        assertFalse(initialUsage.usedInHistory)
                        assertFalse(initialUsage.isTypeLocked)

                        programs.saveProgram(
                            TrainingProgram(
                                id = 0,
                                name = "Силовая",
                                days = listOf(
                                    TrainingDay(
                                        id = 0,
                                        name = "День А",
                                        exercises = listOf(trainingExercise(custom), trainingExercise(custom)),
                                    ),
                                    TrainingDay(
                                        id = 0,
                                        name = "День Б",
                                        exercises = listOf(trainingExercise(custom)),
                                    ),
                                ),
                            ),
                        )
                        programs.saveProgram(
                            TrainingProgram(
                                id = 0,
                                name = "Фулбоди",
                                days = listOf(
                                    TrainingDay(
                                        id = 0,
                                        name = "День 1",
                                        exercises = listOf(trainingExercise(custom)),
                                    ),
                                ),
                            ),
                        )

                        val programUsage = catalog.usage(custom.id)
                        assertEquals(
                            listOf("Силовая" to "День А", "Силовая" to "День Б", "Фулбоди" to "День 1"),
                            programUsage.programDays.map { it.programName to it.dayName },
                        )
                        assertFalse(programUsage.usedInActiveWorkout)
                        assertFalse(programUsage.usedInHistory)
                        assertTrue(programUsage.isTypeLocked)

                        val savedPrograms = programs.allPrograms.first().map { it.toProgram() }
                        val program1 = savedPrograms.single { it.name == "Силовая" }
                        val program2 = savedPrograms.single { it.name == "Фулбоди" }
                        val workout1Id = requireNotNull(workouts.startWorkout(program1.days.first().id))
                        val activeUsage = catalog.usage(custom.id)
                        assertTrue(activeUsage.usedInActiveWorkout)
                        assertFalse(activeUsage.usedInHistory)

                        val workout1 = requireNotNull(workouts.observeWorkout(workout1Id).first())
                        assertTrue(
                            workouts.logSet(
                                workout1Id,
                                workout1.exercises.first(),
                                LoggedSet(1, SetResult.WeightAndReps(60.0, 8)),
                            ),
                        )
                        assertTrue(workouts.finishWorkout(workout1Id))

                        val historyUsage = catalog.usage(custom.id)
                        assertFalse(historyUsage.usedInActiveWorkout)
                        assertTrue(historyUsage.usedInHistory)

                        requireNotNull(workouts.startWorkout(program2.days.single().id))
                        val bothUsage = catalog.usage(custom.id)
                        assertTrue(bothUsage.usedInActiveWorkout)
                        assertTrue(bothUsage.usedInHistory)
                    }
                }
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun deleteCustomBlocksWhileInProgramsAndDeletesUnusedPreservingWorkouts() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "catalog-delete-test.db"
        context.deleteDatabase(databaseName)
        try {
            runBlocking {
                withTimeout(10_000) {
                    withDatabase(context, databaseName) { database ->
                        val catalog = RoomExerciseCatalogRepository(database)
                        val programs = RoomProgramsRepository(database)
                        val workouts = RoomWorkoutsRepository(database)

                        val custom = catalog.create("Своя тяга", ExerciseType.WEIGHT_AND_REPS)
                        programs.saveProgram(
                            TrainingProgram(
                                id = 0,
                                name = "База",
                                days = listOf(
                                    TrainingDay(0, "Спина", listOf(trainingExercise(custom))),
                                ),
                            ),
                        )
                        val savedProgram = requireNotNull(programs.homeProgram.first())
                        val dayId = savedProgram.days.single().id

                        val historyWorkoutId = requireNotNull(workouts.startWorkout(dayId))
                        val historyWorkout = requireNotNull(workouts.observeWorkout(historyWorkoutId).first())
                        assertTrue(
                            workouts.logSet(
                                historyWorkoutId,
                                historyWorkout.exercises.single(),
                                LoggedSet(1, SetResult.WeightAndReps(50.0, 10)),
                            ),
                        )
                        assertTrue(workouts.finishWorkout(historyWorkoutId))

                        val activeWorkoutId = requireNotNull(workouts.startWorkout(dayId))

                        val blocked = catalog.deleteCustom(custom.id)
                        assertTrue(blocked is DeleteCustomExerciseResult.BlockedByPrograms)
                        assertEquals(
                            listOf("База" to "Спина"),
                            (blocked as DeleteCustomExerciseResult.BlockedByPrograms).usages.map {
                                it.programName to it.dayName
                            },
                        )
                        assertTrue(catalog.allExercises.first().any { it.id == custom.id })

                        val replacement = BuiltInExercises.all.first()
                        programs.saveProgram(
                            savedProgram.copy(
                                days = listOf(
                                    savedProgram.days.single().copy(
                                        exercises = listOf(trainingExercise(replacement)),
                                    ),
                                ),
                            ),
                        )

                        val deleted = catalog.deleteCustom(custom.id)
                        assertEquals(DeleteCustomExerciseResult.Deleted, deleted)
                        assertFalse(catalog.allExercises.first().any { it.id == custom.id })

                        val storedHistory = requireNotNull(workouts.observeWorkout(historyWorkoutId).first())
                        assertEquals("Своя тяга", storedHistory.exercises.single().name)
                        assertEquals(custom.id, storedHistory.exercises.single().catalogExerciseId)
                        assertEquals(1, storedHistory.exercises.single().sets.size)

                        val storedActive = requireNotNull(workouts.observeWorkout(activeWorkoutId).first())
                        assertEquals("Своя тяга", storedActive.exercises.single().name)
                        assertEquals(custom.id, storedActive.exercises.single().catalogExerciseId)
                    }
                }
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    private inline fun <T> withDatabase(context: Context, name: String, test: (FittyDatabase) -> T): T {
        val database = Room.databaseBuilder(context, FittyDatabase::class.java, name).build()
        try {
            return test(database)
        } finally {
            database.close()
        }
    }

    private fun trainingExercise(exercise: CatalogExercise) = TrainingExercise(
        id = 0,
        name = exercise.name,
        recommendedSets = null,
        goal = null,
        catalogExerciseId = exercise.id,
        type = exercise.type,
    )
}
