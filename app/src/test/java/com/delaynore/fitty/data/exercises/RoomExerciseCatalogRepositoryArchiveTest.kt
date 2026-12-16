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
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseVariant
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.WeightRecordingMethod
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomExerciseCatalogRepositoryArchiveTest {
    private fun withDatabase(block: suspend (FittyDatabase) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, FittyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking {
                withTimeout(10_000) {
                    block(db)
                }
            }
        } finally {
            db.close()
        }
    }

    private fun builtInTemplate(): Exercise.BuiltIn = Exercise.BuiltIn(
        id = "bench-press",
        name = "Жим лёжа",
        type = ExerciseType.REPS,
        primaryEquipment = PrimaryEquipment.EquipmentFree,
        weightRecordingMethod = null,
        namedVariants = listOf(
            ExerciseVariant.Named.BuiltIn(
                id = "bench-press:pause",
                name = "С паузой",
            ),
        ),
    )

    @Test
    fun customExerciseWithoutHistoryDeletesWhileWithHistoryArchives() = withDatabase { db ->
        val catalog = RoomExerciseCatalogRepository(db, listOf(builtInTemplate()))
        val programs = RoomProgramsRepository(db)
        val workouts = RoomWorkoutsRepository(db)

        val deletable = catalog.createCustomExercise(
            CreateCustomExerciseDraft(name = "Без истории", type = ExerciseType.REPS),
        )
        assertEquals(DeleteCustomExerciseResult.Deleted, catalog.deleteCustom(deletable.id))
        assertTrue(catalog.exercises.first().none { it.id == deletable.id })

        val withHistory = catalog.createCustomExercise(
            CreateCustomExerciseDraft(name = "С историей", type = ExerciseType.REPS),
        )
        programs.saveProgram(
            TrainingProgram(
                id = 0L,
                name = "Сила",
                days = listOf(
                    TrainingDay(
                        id = 0L,
                        name = "День 1",
                        exercises = listOf(
                            TrainingExercise(
                                id = 0L,
                                name = withHistory.name,
                                recommendedSets = 3,
                                goal = null,
                                catalogExerciseId = withHistory.id,
                                catalogVariantId = withHistory.baseVariant.id,
                                type = ExerciseType.REPS,
                            ),
                        ),
                    ),
                ),
            ),
        )
        val savedProgram = requireNotNull(programs.homeProgram.first())
        val sessionId = requireNotNull(workouts.startWorkout(savedProgram.days.single().id))
        val session = requireNotNull(workouts.observeWorkout(sessionId).first())
        assertTrue(
            workouts.logSet(
                sessionId,
                session.exercises.single(),
                LoggedSet(1, SetResult.Reps(10)),
            ),
        )
        assertTrue(workouts.finishWorkout(sessionId))
        programs.deleteProgram(savedProgram.id)

        assertEquals(DeleteCustomExerciseResult.BlockedByHistory, catalog.deleteCustom(withHistory.id))
        assertEquals(ArchiveExerciseResult.Archived, catalog.archiveExercise(withHistory.id))
        assertTrue(catalog.exercises.first().none { it.id == withHistory.id })
        assertTrue(catalog.archivedExercises.first().any { it.id == withHistory.id && it.isArchived })
    }

    @Test
    fun programUsageBlocksDeleteAndArchiveWhileActiveWorkoutDoesNot() = withDatabase { db ->
        val catalog = RoomExerciseCatalogRepository(db, listOf(builtInTemplate()))
        val programs = RoomProgramsRepository(db)
        val workouts = RoomWorkoutsRepository(db)

        val custom = catalog.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Присед",
                type = ExerciseType.REPS,
                namedVariants = listOf(CreateCustomVariantDraft(name = "С паузой")),
            ),
        )
        val variant = custom.namedVariants.single()

        programs.saveProgram(
            TrainingProgram(
                id = 0L,
                name = "Ноги",
                days = listOf(
                    TrainingDay(
                        id = 0L,
                        name = "День А",
                        exercises = listOf(
                            TrainingExercise(
                                id = 0L,
                                name = custom.name,
                                recommendedSets = 3,
                                goal = null,
                                catalogExerciseId = custom.id,
                                catalogVariantId = variant.id,
                                type = ExerciseType.REPS,
                            ),
                        ),
                    ),
                ),
            ),
        )
        val savedProgram = requireNotNull(programs.homeProgram.first())

        val blockedDelete = catalog.deleteCustom(custom.id)
        assertTrue(blockedDelete is DeleteCustomExerciseResult.BlockedByPrograms)
        assertEquals("Ноги", (blockedDelete as DeleteCustomExerciseResult.BlockedByPrograms).usages.single().programName)

        val blockedArchive = catalog.archiveExercise(custom.id)
        assertTrue(blockedArchive is ArchiveExerciseResult.BlockedByPrograms)

        val blockedVariantArchive = catalog.archiveVariant(custom.id, variant.id)
        assertTrue(blockedVariantArchive is ArchiveVariantResult.BlockedByPrograms)

        requireNotNull(workouts.startWorkout(savedProgram.days.single().id))
        programs.deleteProgram(savedProgram.id)

        assertTrue(catalog.usage(custom.id).usedInActiveWorkout)
        assertEquals(DeleteCustomExerciseResult.Deleted, catalog.deleteCustom(custom.id))
    }

    @Test
    fun restoringExerciseKeepsIndividuallyArchivedVariantArchivedAndRestoresActiveVariant() = withDatabase { db ->
        val catalog = RoomExerciseCatalogRepository(db, listOf(builtInTemplate()))

        val custom = catalog.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Тяга",
                type = ExerciseType.REPS,
                namedVariants = listOf(
                    CreateCustomVariantDraft(name = "V1"),
                    CreateCustomVariantDraft(name = "V2"),
                ),
            ),
        )
        val v1 = custom.namedVariants[0]
        val v2 = custom.namedVariants[1]

        assertTrue(catalog.archiveVariant(custom.id, v1.id) is ArchiveVariantResult.Archived)
        assertEquals(ArchiveExerciseResult.Archived, catalog.archiveExercise(custom.id))
        assertTrue(catalog.exercises.first().none { it.id == custom.id })

        assertEquals(RestoreExerciseResult.Restored, catalog.restoreExercise(custom.id))

        val activeAfterRestore = catalog.exercises.first().single { it.id == custom.id }
        assertEquals(listOf(v2.id), activeAfterRestore.namedVariants.map { it.id })

        val fullAfterRestore = requireNotNull(catalog.findExercise(custom.id))
        assertFalse(fullAfterRestore.isArchived)
        assertTrue(requireNotNull(fullAfterRestore.findVariant(v1.id)).isArchived)
        assertFalse(requireNotNull(fullAfterRestore.findVariant(v2.id)).isArchived)
    }

    @Test
    fun restoringArchivedExerciseOrVariantWithDuplicateNameSucceedsWithoutRenameOrMerge() = withDatabase { db ->
        val catalog = RoomExerciseCatalogRepository(db, listOf(builtInTemplate()))

        val first = catalog.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Отжимания",
                type = ExerciseType.REPS,
                namedVariants = listOf(CreateCustomVariantDraft(name = "Узкие")),
            ),
        )
        val firstVariant = first.namedVariants.single()

        assertTrue(catalog.archiveVariant(first.id, firstVariant.id) is ArchiveVariantResult.Archived)
        val secondVariantResult = catalog.createCustomVariant(
            first.id,
            CreateCustomVariantDraft(name = "Узкие"),
        )
        assertTrue(secondVariantResult is SaveCustomVariantResult.Saved)

        val restoredVariantResult = catalog.restoreVariant(first.id, firstVariant.id)
        assertTrue(restoredVariantResult is RestoreVariantResult.Restored)

        val activeFirst = catalog.exercises.first().single { it.id == first.id }
        assertEquals(listOf("Узкие", "Узкие"), activeFirst.namedVariants.map { it.name })

        assertEquals(ArchiveExerciseResult.Archived, catalog.archiveExercise(first.id))
        val second = catalog.createCustomExercise(
            CreateCustomExerciseDraft(name = "Отжимания", type = ExerciseType.REPS),
        )
        assertEquals(RestoreExerciseResult.Restored, catalog.restoreExercise(first.id))

        val activeByName = catalog.exercises.first().filter { it.name == "Отжимания" }
        assertEquals(setOf(first.id, second.id), activeByName.map { it.id }.toSet())
    }
}
