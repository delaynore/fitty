package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

class MuscleMapRatingTest {
    private val zoneId = ZoneId.of("UTC")
    private val monday = LocalDate.of(2026, 3, 16)

    @Test
    fun `engaged groups sorted by primary desc then assisting desc and zero-set groups omitted`() {
        val sessionMon = workoutSession(
            id = 1L,
            date = monday,
            exercises = listOf(
                strengthExercise(
                    id = "bench",
                    name = "Жим лёжа",
                    primary = setOf(MuscleId.CHEST),
                    assisting = setOf(MuscleId.TRICEPS, MuscleId.SHOULDERS),
                    sets = 4,
                ),
                strengthExercise(
                    id = "ohp",
                    name = "Жим стоя",
                    primary = setOf(MuscleId.SHOULDERS),
                    assisting = setOf(MuscleId.TRICEPS),
                    sets = 3,
                ),
            ),
        )
        val sessionWed = workoutSession(
            id = 2L,
            date = monday.plusDays(2),
            exercises = listOf(
                strengthExercise(
                    id = "fly",
                    name = "Разводка",
                    primary = setOf(MuscleId.CHEST),
                    assisting = emptySet(),
                    sets = 2,
                ),
            ),
        )

        val rating = calculateMuscleMapRating(
            completedWorkouts = listOf(sessionMon, sessionWed),
            weekStart = monday,
            today = monday.plusDays(6),
            zoneId = zoneId,
        )

        assertEquals(
            listOf(MuscleMapZone.CHEST, MuscleMapZone.SHOULDERS, MuscleMapZone.TRICEPS),
            rating.entries.map { it.zone },
        )

        val chest = rating.entries[0]
        assertEquals(6, chest.primarySets)
        assertEquals(0, chest.assistingSets)
        assertEquals(listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), chest.weekdays)
        assertEquals(2, chest.exercises.size)
        assertEquals("bench", chest.exercises[0].exerciseId)
        assertEquals(MuscleExerciseRole.PRIMARY, chest.exercises[0].role)

        val triceps = rating.entries[2]
        assertEquals(0, triceps.primarySets)
        assertEquals(7, triceps.assistingSets)
        assertEquals(MuscleLoadLevel.ASSISTING_ONLY, triceps.loadLevel)
        assertFalse(rating.hasUnmarkedStrengthExercises)
        assertFalse(rating.hasDistanceExercises)
    }

    @Test
    fun `filter updates visible groups and sorting`() {
        val session = workoutSession(
            id = 1L,
            date = monday,
            exercises = listOf(
                strengthExercise(
                    id = "bench",
                    name = "Жим лёжа",
                    primary = setOf(MuscleId.CHEST),
                    assisting = setOf(MuscleId.TRICEPS),
                    sets = 4,
                ),
                strengthExercise(
                    id = "pushdown",
                    name = "Разгибания на блоке",
                    primary = setOf(MuscleId.TRICEPS),
                    assisting = emptySet(),
                    sets = 2,
                ),
            ),
        )

        val rating = calculateMuscleMapRating(
            completedWorkouts = listOf(session),
            weekStart = monday,
            today = monday.plusDays(6),
            zoneId = zoneId,
        )

        val primaryOnly = filterMuscleMapRating(rating, MuscleMapRatingFilter.PRIMARY)
        assertEquals(listOf(MuscleMapZone.CHEST, MuscleMapZone.TRICEPS), primaryOnly.map { it.zone })

        val assistingOnly = filterMuscleMapRating(rating, MuscleMapRatingFilter.ASSISTING)
        assertEquals(listOf(MuscleMapZone.TRICEPS), assistingOnly.map { it.zone })
        assertEquals(1, assistingOnly[0].exercises.size)
        assertEquals(MuscleExerciseRole.ASSISTING, assistingOnly[0].exercises[0].role)
    }

    @Test
    fun `flags unmarked strength exercises and distance exercises when present`() {
        val session = workoutSession(
            id = 1L,
            date = monday,
            exercises = listOf(
                strengthExercise(
                    id = "unknown",
                    name = "Упражнение без мышц",
                    primary = emptySet(),
                    assisting = emptySet(),
                    sets = 2,
                ),
                WorkoutExercise(
                    id = 99L,
                    catalogExerciseId = "run",
                    name = "Бег",
                    type = ExerciseType.DISTANCE,
                    sets = listOf(
                        LoggedSet(
                            position = 1,
                            result = SetResult.Distance(meters = 1000.0),
                        ),
                    ),
                ),
            ),
        )

        val rating = calculateMuscleMapRating(
            completedWorkouts = listOf(session),
            weekStart = monday,
            today = monday.plusDays(6),
            zoneId = zoneId,
        )

        assertTrue(rating.entries.isEmpty())
        assertTrue(rating.hasUnmarkedStrengthExercises)
        assertTrue(rating.hasDistanceExercises)
    }

    @Test
    fun `maps sub-muscles to dedicated zones without double-counting into BACK`() {
        val session = workoutSession(
            id = 1L,
            date = monday,
            exercises = listOf(
                strengthExercise(
                    id = "back-ext",
                    name = "Гиперэкстензия",
                    primary = setOf(MuscleId.ERECTOR_SPINAE),
                    assisting = setOf(MuscleId.LOWER_BACK),
                    sets = 3,
                ),
                strengthExercise(
                    id = "shrugs",
                    name = "Шраги",
                    primary = setOf(MuscleId.TRAPEZIUS_UPPER),
                    assisting = emptySet(),
                    sets = 2,
                ),
                strengthExercise(
                    id = "hammer",
                    name = "Молотки",
                    primary = setOf(MuscleId.BRACHIALIS),
                    assisting = setOf(MuscleId.BRACHIORADIALIS),
                    sets = 4,
                ),
                strengthExercise(
                    id = "leg-raise",
                    name = "Подъём ног",
                    primary = setOf(MuscleId.ILIOPSOAS),
                    assisting = emptySet(),
                    sets = 2,
                ),
            ),
        )

        val rating = calculateMuscleMapRating(
            completedWorkouts = listOf(session),
            weekStart = monday,
            today = monday.plusDays(6),
            zoneId = zoneId,
        )
        val byZone = rating.entries.associateBy { it.zone }

        assertFalse(MuscleMapZone.BACK in byZone)
        assertEquals(3, byZone.getValue(MuscleMapZone.LOWER_BACK).primarySets)
        assertEquals(0, byZone.getValue(MuscleMapZone.LOWER_BACK).assistingSets)
        assertEquals(2, byZone.getValue(MuscleMapZone.UPPER_TRAPS).primarySets)
        assertEquals(4, byZone.getValue(MuscleMapZone.BICEPS).primarySets)
        assertEquals(4, byZone.getValue(MuscleMapZone.FOREARMS).assistingSets)
        assertEquals(2, byZone.getValue(MuscleMapZone.HIP_FLEXORS).primarySets)
    }

    private fun workoutSession(
        id: Long,
        date: LocalDate,
        exercises: List<WorkoutExercise>,
    ): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            dayName = "День",
            programName = "Программа",
            finishedAtMillis = date.atTime(12, 0).atZone(zoneId).toInstant().toEpochMilli(),
        ),
        exercises = exercises,
    )

    private fun strengthExercise(
        id: String,
        name: String,
        primary: Set<MuscleId>,
        assisting: Set<MuscleId>,
        sets: Int,
    ): WorkoutExercise = WorkoutExercise(
        id = id.hashCode().toLong(),
        catalogExerciseId = id,
        name = name,
        type = ExerciseType.WEIGHT_AND_REPS,
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = name,
            type = ExerciseType.WEIGHT_AND_REPS,
            muscles = MuscleMarkup(primary = primary, assisting = assisting),
        ),
        sets = (1..sets).map { index ->
            LoggedSet(
                position = index,
                result = SetResult.WeightAndReps(weightKg = 50.0, repetitions = 10),
            )
        },
    )
}
