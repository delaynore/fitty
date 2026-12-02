package com.delaynore.fitty.data.programs

import androidx.room.withTransaction
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.local.HomeProgramEntity
import com.delaynore.fitty.data.local.StoredTrainingDay
import com.delaynore.fitty.data.local.StoredTrainingProgram
import com.delaynore.fitty.data.local.TrainingDayEntity
import com.delaynore.fitty.data.local.TrainingExerciseEntity
import com.delaynore.fitty.data.local.TrainingProgramEntity
import com.delaynore.fitty.data.local.goal
import com.delaynore.fitty.data.local.lightGoal
import com.delaynore.fitty.data.local.orderedDays
import com.delaynore.fitty.data.local.orderedExercises
import com.delaynore.fitty.data.local.runStorageOperation
import kotlinx.coroutines.flow.map

internal class RoomProgramsRepository(private val database: FittyDatabase) : ProgramsRepository {
    private val dao = database.programs()

    override val homeProgram = dao.observeHomeProgram().map { it?.toProgram() }
    override val allPrograms = dao.observePrograms().map { programs ->
        programs.map {
            ProgramSelection(
                id = it.program.id,
                name = it.program.name,
                selected = it.selected,
                days = it.days.toDays(),
                alternatingWeeks = it.program.alternatingWeeks,
                lightWeekRule = it.program.lightWeekRule,
            )
        }
    }

    override fun observeProgram(id: Long) = dao.observeProgram(id).map { it?.toProgram() }

    override suspend fun selectProgram(id: Long) {
        runStorageOperation { dao.selectHomeProgram(HomeProgramEntity(id)) }
    }

    override suspend fun saveProgram(program: TrainingProgram) = runStorageOperation {
        require(program.name.isNotBlank() && program.days.isNotEmpty())
        require(program.days.all { day ->
            day.name.isNotBlank() && day.exercises.isNotEmpty() && day.exercises.all {
                it.name.isNotBlank() &&
                    (it.recommendedSets == null || it.recommendedSets > 0) &&
                    (it.goal == null || it.goal.isValidFor(it.type)) &&
                    (it.lightRecommendedSets == null || it.lightRecommendedSets > 0) &&
                    (it.lightGoal == null || it.lightGoal.isValidFor(it.type))
            }
        })

        database.withTransaction {
            val stored = if (program.id > 0) checkNotNull(dao.trainingProgram(program.id)) else null
            val hadNoPrograms = stored == null && dao.programCount() == 0
            val entity = TrainingProgramEntity(
                name = program.name.trim(),
                id = program.id.coerceAtLeast(0),
                alternatingWeeks = program.alternatingWeeks,
                lightWeekRule = program.lightWeekRule,
            )
            val id = if (stored == null) dao.insertProgram(entity) else {
                dao.updateProgram(entity)
                entity.id
            }

            val priorDays = stored?.days.orEmpty().associateBy { it.day.id }
            dao.deleteDays((priorDays.keys - program.days.map { it.id }.toSet()).toList())

            for ((dayPosition, day) in program.days.withIndex()) {
                val prior = priorDays[day.id]
                val dayEntity = TrainingDayEntity(
                    programId = id,
                    name = day.name.trim(),
                    id = prior?.day?.id ?: 0,
                    position = dayPosition,
                )
                val dayId = if (prior == null) dao.insertDay(dayEntity) else {
                    dao.updateDay(dayEntity)
                    dayEntity.id
                }
                val priorExerciseIds = prior?.exercises.orEmpty().map { it.id }.toSet()
                dao.deleteExercises((priorExerciseIds - day.exercises.map { it.id }.toSet()).toList())
                for ((position, exercise) in day.exercises.withIndex()) {
                    val heavyReps = exercise.goal as? ExerciseGoal.Repetitions
                    val lightReps = exercise.lightGoal as? ExerciseGoal.Repetitions
                    val exerciseEntity = TrainingExerciseEntity(
                        dayId = dayId,
                        name = exercise.name.trim(),
                        recommendedSets = exercise.recommendedSets,
                        recommendedRepetitions = heavyReps?.repetitions,
                        recommendedRepetitionsMax = heavyReps?.maxRepetitions,
                        recommendedDurationSeconds = (exercise.goal as? ExerciseGoal.Duration)?.seconds,
                        recommendedDistanceMeters = (exercise.goal as? ExerciseGoal.Distance)?.meters,
                        catalogExerciseId = exercise.catalogExerciseId,
                        type = exercise.type,
                        id = exercise.id.takeIf { it in priorExerciseIds } ?: 0,
                        position = position,
                        progressionEnabled = exercise.progressionEnabled,
                        lightManualOverride = exercise.lightManualOverride,
                        lightRecommendedSets = exercise.lightRecommendedSets,
                        lightRecommendedRepetitions = lightReps?.repetitions,
                        lightRecommendedRepetitionsMax = lightReps?.maxRepetitions,
                        lightRecommendedDurationSeconds = (exercise.lightGoal as? ExerciseGoal.Duration)?.seconds,
                        lightRecommendedDistanceMeters = (exercise.lightGoal as? ExerciseGoal.Distance)?.meters,
                    )
                    if (exerciseEntity.id == 0L) dao.insertExercise(exerciseEntity)
                    else dao.updateExercise(exerciseEntity)
                }
            }
            if (hadNoPrograms) dao.selectHomeProgram(HomeProgramEntity(id))
        }
    }

    override suspend fun deleteProgram(id: Long) = runStorageOperation {
        database.withTransaction {
            val wasHome = dao.homeProgramId() == id
            dao.deleteProgram(id)
            if (wasHome) {
                dao.firstProgramId()?.let { nextId ->
                    dao.selectHomeProgram(HomeProgramEntity(nextId))
                }
            }
        }
    }

    private fun StoredTrainingProgram.toProgram() = TrainingProgram(
        id = program.id,
        name = program.name,
        days = days.toDays(),
        alternatingWeeks = program.alternatingWeeks,
        lightWeekRule = program.lightWeekRule,
    )

    private fun List<StoredTrainingDay>.toDays() = orderedDays().map { stored ->
        val exercises = stored.orderedExercises().map {
            TrainingExercise(
                id = it.id,
                name = it.name,
                recommendedSets = it.recommendedSets,
                goal = it.goal,
                catalogExerciseId = it.catalogExerciseId,
                type = it.type,
                progressionEnabled = it.progressionEnabled,
                lightManualOverride = it.lightManualOverride,
                lightRecommendedSets = it.lightRecommendedSets,
                lightGoal = it.lightGoal,
            )
        }
        TrainingDay(stored.day.id, stored.day.name, exercises)
    }
}
