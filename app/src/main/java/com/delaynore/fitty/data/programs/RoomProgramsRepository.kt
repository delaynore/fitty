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
import com.delaynore.fitty.data.local.saveDomainPass
import com.delaynore.fitty.data.local.toDomain
import com.delaynore.fitty.domain.TrainingWeekDayStatus
import com.delaynore.fitty.domain.TrainingWeekPass
import com.delaynore.fitty.domain.TrainingWeekPassSnapshot
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.restoreTrainingWeekPass as restorePassFromSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomProgramsRepository(private val database: FittyDatabase) : ProgramsRepository {
    private val dao = database.programs()
    private val trainingWeeks = database.trainingWeeks()
    private val workouts = database.workouts()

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

    override fun observeTrainingWeekPass(programId: Long): Flow<TrainingWeekPass> =
        trainingWeeks.observePass(programId).map { it.toDomain() }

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
            val priorPass = if (stored != null) trainingWeeks.pass(stored.program.id)?.toDomain() else null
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

            val finalDayIds = mutableListOf<Long>()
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
                finalDayIds += dayId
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
            if (program.alternatingWeeks) {
                if (stored != null && priorPass != null) {
                    val reconciled = priorPass.reconcileWithProgram(finalDayIds, alternatingWeeks = true)
                    trainingWeeks.saveDomainPass(id, reconciled)
                }
            } else if (stored != null) {
                trainingWeeks.deletePass(id)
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

    override suspend fun selectWeekVariant(programId: Long, variant: TrainingWeekVariant): Boolean =
        runStorageOperation { database.withTransaction {
            if (workouts.inProgressWorkoutId() != null) return@withTransaction false
            val stored = dao.trainingProgram(programId) ?: return@withTransaction false
            if (!stored.program.alternatingWeeks) return@withTransaction false
            val dayIds = stored.days.orderedDays().map { it.day.id }
            val current = trainingWeeks.pass(programId)
                .toDomain()
                .reconcileWithProgram(dayIds, alternatingWeeks = true)
            if (current.isLocked(dayIds, hasActiveWorkout = false)) return@withTransaction false
            trainingWeeks.saveDomainPass(programId, current.selectVariant(variant, dayIds, hasActiveWorkout = false))
            true
        } }

    override suspend fun skipTrainingDay(programId: Long, dayId: Long): TrainingWeekPassSnapshot? =
        runStorageOperation { database.withTransaction {
            if (workouts.inProgressWorkoutId() != null) return@withTransaction null
            val stored = dao.trainingProgram(programId) ?: return@withTransaction null
            if (!stored.program.alternatingWeeks) return@withTransaction null
            val dayIds = stored.days.orderedDays().map { it.day.id }
            val current = trainingWeeks.pass(programId)
                .toDomain()
                .reconcileWithProgram(dayIds, alternatingWeeks = true)
            val transition = current.skipDay(dayId, dayIds, hasActiveWorkout = false)
                ?: return@withTransaction null
            trainingWeeks.saveDomainPass(programId, transition.pass)
            transition.undoSnapshot
        } }

    override suspend fun restoreSkippedTrainingDay(programId: Long, dayId: Long): Boolean =
        runStorageOperation { database.withTransaction {
            if (workouts.inProgressWorkoutId() != null) return@withTransaction false
            val stored = dao.trainingProgram(programId) ?: return@withTransaction false
            if (!stored.program.alternatingWeeks) return@withTransaction false
            val dayIds = stored.days.orderedDays().map { it.day.id }
            val current = trainingWeeks.pass(programId)
                .toDomain()
                .reconcileWithProgram(dayIds, alternatingWeeks = true)
            if (current.statusOf(dayId) != TrainingWeekDayStatus.SKIPPED) return@withTransaction false
            trainingWeeks.saveDomainPass(programId, current.restoreSkippedDay(dayId, dayIds, hasActiveWorkout = false))
            true
        } }

    override suspend fun endTrainingWeekEarly(programId: Long): TrainingWeekPassSnapshot? =
        runStorageOperation { database.withTransaction {
            if (workouts.inProgressWorkoutId() != null) return@withTransaction null
            val stored = dao.trainingProgram(programId) ?: return@withTransaction null
            if (!stored.program.alternatingWeeks) return@withTransaction null
            val dayIds = stored.days.orderedDays().map { it.day.id }
            val current = trainingWeeks.pass(programId)
                .toDomain()
                .reconcileWithProgram(dayIds, alternatingWeeks = true)
            val transition = current.endEarly(dayIds, hasActiveWorkout = false)
                ?: return@withTransaction null
            trainingWeeks.saveDomainPass(programId, transition.pass)
            transition.undoSnapshot
        } }

    override suspend fun restoreTrainingWeekPass(
        programId: Long,
        snapshot: TrainingWeekPassSnapshot,
    ): Boolean = runStorageOperation { database.withTransaction {
        if (workouts.inProgressWorkoutId() != null) return@withTransaction false
        val stored = dao.trainingProgram(programId) ?: return@withTransaction false
        if (!stored.program.alternatingWeeks) return@withTransaction false
        val dayIds = stored.days.orderedDays().map { it.day.id }
        trainingWeeks.saveDomainPass(programId, restorePassFromSnapshot(snapshot, dayIds))
        true
    } }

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
