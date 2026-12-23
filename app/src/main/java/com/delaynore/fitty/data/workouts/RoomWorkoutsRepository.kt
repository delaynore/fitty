package com.delaynore.fitty.data.workouts

import androidx.room.withTransaction
import com.delaynore.fitty.data.exercises.BuiltInExercises
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.decodeAdditionalEquipmentSet
import com.delaynore.fitty.data.exercises.decodeMovementSelection
import com.delaynore.fitty.data.exercises.decodeMovementSet
import com.delaynore.fitty.data.exercises.decodeMuscleMarkup
import com.delaynore.fitty.data.exercises.decodePrimaryEquipment
import com.delaynore.fitty.data.exercises.encode
import com.delaynore.fitty.data.exercises.encodeEnumSet
import com.delaynore.fitty.data.exercises.encodeEquipmentSet
import com.delaynore.fitty.data.exercises.encodeMovementSet
import com.delaynore.fitty.data.exercises.restoreGoal
import com.delaynore.fitty.data.exercises.toDomain
import com.delaynore.fitty.data.exercises.toDomainCustomExercise
import com.delaynore.fitty.data.local.BuiltInExerciseOverrideEntity
import com.delaynore.fitty.data.local.BuiltInVariantOverrideEntity
import com.delaynore.fitty.data.local.CustomExerciseVariantEntity
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.local.LoggedSetEntity
import com.delaynore.fitty.data.local.RemovedSetPositionEntity
import com.delaynore.fitty.data.local.StoredWorkout
import com.delaynore.fitty.data.local.StoredWorkoutExercise
import com.delaynore.fitty.data.local.StoredWorkoutExerciseSnapshot
import com.delaynore.fitty.data.local.VariantCalculatorBaseEntity
import com.delaynore.fitty.data.local.WorkoutExerciseEntity
import com.delaynore.fitty.data.local.WorkoutSessionEntity
import com.delaynore.fitty.data.local.goal
import com.delaynore.fitty.data.local.lightGoal
import com.delaynore.fitty.data.local.orderedDays
import com.delaynore.fitty.data.local.orderedExercises
import com.delaynore.fitty.data.local.runStorageOperation
import com.delaynore.fitty.data.local.saveDomainPass
import com.delaynore.fitty.data.local.toDomain
import com.delaynore.fitty.domain.EffectiveExerciseVariant
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseVariant
import com.delaynore.fitty.domain.BodyWeightParticipation
import com.delaynore.fitty.domain.MachineStartingResistanceMode
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.ProgressionPrompt
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.VariantReferenceHint
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.calculateWorkoutExternalTonnageKg
import com.delaynore.fitty.domain.convertPlatesOnlySetToFullWeight
import com.delaynore.fitty.domain.isEligibleWorkoutReplacementFor
import com.delaynore.fitty.domain.isWeightRecordingMethodValid
import com.delaynore.fitty.domain.resolveEffectiveLightTarget
import com.delaynore.fitty.domain.resolveExercisesWithNormalHistory
import com.delaynore.fitty.domain.resolveFirstSetSuggestions
import com.delaynore.fitty.domain.resolveProgressionPrompts
import com.delaynore.fitty.domain.resolveVariantReferenceHints
import com.delaynore.fitty.domain.selectComparableNormalSessions
import com.delaynore.fitty.domain.toWeekVariant
import com.delaynore.fitty.domain.transferWorkoutGoal
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class RoomWorkoutsRepository(
    private val database: FittyDatabase,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : WorkoutsRepository {
    private val workouts = database.workouts()
    private val programs = database.programs()
    private val customExercises = database.customExercises()
    private val trainingWeeks = database.trainingWeeks()
    private val builtInById = BuiltInExercises.exercises.associateBy(Exercise.BuiltIn::id)
    private val completedHistoryEdits = Mutex()
    private var pendingSetDeletion: StoredCompletedSetDeletion? = null

    override val inProgressWorkout = workouts.observeInProgressWorkout().map { workout ->
        workout?.let {
            InProgressWorkout(
                id = it.id,
                dayName = it.dayName,
                setCount = it.setCount,
                programId = it.programId,
                programName = it.programName,
                trainingDayId = it.trainingDayId,
                weekVariant = it.weekVariant,
                isLightened = it.isLightened,
                activeLighteningMode = it.activeLighteningMode,
            )
        }
    }

    override val completedWorkouts = workouts.observeCompletedWorkouts().map { completed ->
        completed.map { it.toWorkoutSession() }
    }

    override val history = completedWorkouts.map { completed ->
        completed.map { session ->
            session.summary.copy(tonnageKg = calculateWorkoutExternalTonnageKg(session.exercises))
        }
    }

    override val completedHistoryChanges = workouts.observeCompletedNormalWorkouts()
        .catch { failure -> runStorageOperation { throw failure } }
        .distinctUntilChanged()
        .map { }

    override suspend fun hasInProgressWorkout(): Boolean = runStorageOperation { workouts.inProgressWorkoutId() != null }

    override fun observeWorkout(id: Long) = workouts.observeWorkout(id).map { it?.toWorkoutSession() }

    override suspend fun firstSetSuggestions(sessionId: Long): Map<Long, SetResult> = runStorageOperation {
        val current = workouts.workoutSnapshot(sessionId)?.toWorkoutSession() ?: return@runStorageOperation emptyMap()
        val completed = workouts.completedNormalWorkouts().map { it.toWorkoutSession() }
        resolveFirstSetSuggestions(current, completed)
    }

    override suspend fun variantReferenceHints(sessionId: Long): Map<Long, VariantReferenceHint> = runStorageOperation {
        val current = workouts.workoutSnapshot(sessionId)?.toWorkoutSession() ?: return@runStorageOperation emptyMap()
        val completed = workouts.completedNormalWorkouts().map { it.toWorkoutSession() }
        resolveVariantReferenceHints(current, completed)
    }

    override suspend fun exercisesWithNormalHistory(sessionId: Long): Set<Long> = runStorageOperation {
        val current = workouts.workoutSnapshot(sessionId)?.toWorkoutSession() ?: return@runStorageOperation emptySet()
        val completed = workouts.completedNormalWorkouts().map { it.toWorkoutSession() }
        resolveExercisesWithNormalHistory(current, completed)
    }

    override suspend fun recentComparableNormalWorkouts(sessionId: Long, limit: Int): List<WorkoutSession> =
        runStorageOperation {
            if (limit <= 0) return@runStorageOperation emptyList()
            val current = workouts.workoutSnapshot(sessionId)?.toWorkoutSession() ?: return@runStorageOperation emptyList()
            comparableNormalWorkoutsFor(current, limit)
        }

    override suspend fun progressionPrompts(sessionId: Long): Map<Long, ProgressionPrompt> = runStorageOperation {
        val current = workouts.workoutSnapshot(sessionId)?.toWorkoutSession() ?: return@runStorageOperation emptyMap()
        val comparable = comparableNormalWorkoutsFor(current, limit = 2)
        resolveProgressionPrompts(current, comparable)
    }

    private suspend fun comparableNormalWorkoutsFor(current: WorkoutSession, limit: Int): List<WorkoutSession> {
        val trainingDayId = current.summary.trainingDayId
        return if (trainingDayId != null) {
            workouts.recentComparableNormalWorkouts(
                trainingDayId = trainingDayId,
                weekVariant = current.summary.weekVariant,
                excludeSessionId = current.summary.id,
                limit = limit,
                beforeOrAtMillis = current.summary.finishedAtMillis ?: Long.MAX_VALUE,
            ).map { it.toWorkoutSession() }
        } else {
            val completed = workouts.completedNormalWorkouts().map { it.toWorkoutSession() }
            selectComparableNormalSessions(current, completed, limit = limit)
        }
    }

    override suspend fun startWorkout(
        dayId: Long,
        weekVariant: TrainingWeekVariant?,
        activeLighteningMode: SessionLighteningMode?,
    ): Long? =
        runStorageOperation { database.withTransaction {
            val activeWorkoutId = workouts.inProgressWorkoutId()
            if (activeWorkoutId != null) return@withTransaction activeWorkoutId
            val day = programs.trainingDay(dayId) ?: return@withTransaction null
            if (day.exercises.isEmpty()) return@withTransaction null
            val storedProgram = programs.trainingProgram(day.day.programId) ?: return@withTransaction null

            val sessionWeekVariant = if (storedProgram.program.alternatingWeeks) {
                val dayIds = storedProgram.days.orderedDays().map { it.day.id }
                val currentPass = trainingWeeks.pass(storedProgram.program.id)
                    .toDomain()
                    .reconcileWithProgram(dayIds, alternatingWeeks = true)
                val effectivePass = if (weekVariant != null && !currentPass.isLocked(dayIds, hasActiveWorkout = false)) {
                    currentPass.selectVariant(weekVariant, dayIds, hasActiveWorkout = false).also { updated ->
                        trainingWeeks.saveDomainPass(storedProgram.program.id, updated)
                    }
                } else {
                    currentPass
                }
                effectivePass.variant.toWeekVariant()
            } else {
                WeekVariant.REGULAR
            }

            val sessionId = workouts.insertSession(
                WorkoutSessionEntity(
                    programName = storedProgram.program.name,
                    dayName = day.day.name,
                    startedAtMillis = nowMillis(),
                    programId = day.day.programId,
                    trainingDayId = day.day.id,
                    weekVariant = sessionWeekVariant,
                    isLightened = false,
                    activeLighteningMode = activeLighteningMode,
                ),
            )
            workouts.insertExercises(day.orderedExercises().mapIndexed { position, exercise ->
                val (sets, goal) = if (sessionWeekVariant == WeekVariant.LIGHT) {
                    val target = resolveEffectiveLightTarget(
                        type = exercise.type,
                        heavySets = exercise.recommendedSets,
                        heavyGoal = exercise.goal,
                        lightWeekRule = storedProgram.program.lightWeekRule,
                        progressionEnabled = exercise.progressionEnabled,
                        lightManualOverride = exercise.lightManualOverride,
                        lightSets = exercise.lightRecommendedSets,
                        lightGoal = exercise.lightGoal,
                    )
                    target.sets to target.goal
                } else {
                    exercise.recommendedSets to exercise.goal
                }
                val snapshot = resolveSnapshot(
                    catalogExerciseId = exercise.catalogExerciseId,
                    catalogVariantId = exercise.catalogVariantId,
                    fallbackName = exercise.name,
                    fallbackType = exercise.type,
                )
                WorkoutExerciseEntity(
                    sessionId = sessionId,
                    position = position,
                    name = exercise.name,
                    recommendedSets = sets,
                    catalogExerciseId = exercise.catalogExerciseId,
                    catalogVariantId = exercise.catalogVariantId,
                    type = exercise.type,
                    progressionEnabled = exercise.progressionEnabled,
                    snapshot = snapshot,
                ).withGoal(goal)
            })
            sessionId
        } }

    override suspend fun setSessionLighteningMode(
        sessionId: Long,
        mode: SessionLighteningMode?,
    ): Boolean = runStorageOperation {
        workouts.updateActiveLighteningMode(sessionId, mode) == 1
    }

    override suspend fun replaceExercise(
        sessionId: Long,
        exerciseId: Long,
        replacement: CatalogExercise,
    ): Boolean = runStorageOperation { database.withTransaction {
        val exercise = inProgressExercise(sessionId, exerciseId) ?: return@withTransaction false
        if (workouts.hasLoggedSetsForExercise(exerciseId) ||
            !replacement.isEligibleWorkoutReplacementFor(
                currentType = exercise.type,
                currentCatalogExerciseId = exercise.catalogExerciseId,
                currentCatalogVariantId = exercise.catalogVariantId,
            )
        ) return@withTransaction false

        val withOriginal = if (exercise.originalName == null) {
            exercise.copy(
                originalCatalogExerciseId = exercise.catalogExerciseId,
                originalCatalogVariantId = exercise.catalogVariantId,
                originalName = exercise.name,
                originalType = exercise.type,
                originalRecommendedSets = exercise.recommendedSets,
                originalRecommendedRepetitions = exercise.recommendedRepetitions,
                originalRecommendedRepetitionsMax = exercise.recommendedRepetitionsMax,
                originalRecommendedDurationSeconds = exercise.recommendedDurationSeconds,
                originalRecommendedDistanceMeters = exercise.recommendedDistanceMeters,
                originalSnapshot = exercise.snapshot,
            )
        } else {
            exercise
        }
        val goal = transferWorkoutGoal(exercise.goal, exercise.type, replacement.type)
        val replacementVariantId = replacement.variantId ?: "${replacement.id}:base"
        val replacementSnapshot = resolveSnapshotForReplacement(replacement, replacementVariantId)
        val updated = withOriginal.copy(
            name = replacement.name,
            catalogExerciseId = replacement.id,
            catalogVariantId = replacementVariantId,
            type = replacement.type,
            snapshot = replacementSnapshot,
        ).withGoal(goal)
        if (workouts.updateExercise(updated) != 1) return@withTransaction false
        workouts.clearRemovedSetPositions(exerciseId)
        true
    } }

    override suspend fun revertWorkoutExercise(sessionId: Long, exerciseId: Long): Boolean =
        runStorageOperation { database.withTransaction {
            val exercise = inProgressExercise(sessionId, exerciseId) ?: return@withTransaction false
            if (workouts.hasLoggedSetsForExercise(exerciseId)) return@withTransaction false
            val originalName = exercise.originalName ?: return@withTransaction false
            val originalType = exercise.originalType ?: return@withTransaction false

            val restored = exercise.copy(
                catalogExerciseId = exercise.originalCatalogExerciseId,
                catalogVariantId = exercise.originalCatalogVariantId,
                name = originalName,
                type = originalType,
                recommendedSets = exercise.originalRecommendedSets,
                recommendedRepetitions = exercise.originalRecommendedRepetitions,
                recommendedRepetitionsMax = exercise.originalRecommendedRepetitionsMax,
                recommendedDurationSeconds = exercise.originalRecommendedDurationSeconds,
                recommendedDistanceMeters = exercise.originalRecommendedDistanceMeters,
                snapshot = exercise.originalSnapshot,
                originalCatalogExerciseId = null,
                originalCatalogVariantId = null,
                originalName = null,
                originalType = null,
                originalRecommendedSets = null,
                originalRecommendedRepetitions = null,
                originalRecommendedRepetitionsMax = null,
                originalRecommendedDurationSeconds = null,
                originalRecommendedDistanceMeters = null,
                originalSnapshot = null,
            )
            if (workouts.updateExercise(restored) != 1) return@withTransaction false
            workouts.clearRemovedSetPositions(exerciseId)
            true
        } }

    override suspend fun logSet(sessionId: Long, expectedExercise: WorkoutExercise, set: LoggedSet): Boolean {
        if (!set.isValid()) return false
        return runStorageOperation { database.withTransaction {
            val exerciseId = expectedExercise.id
            val exercise = inProgressExercise(sessionId, exerciseId) ?: return@withTransaction false
            if (exercise.type != set.result.type ||
                exercise.catalogExerciseId != expectedExercise.catalogExerciseId ||
                workouts.isRemovedSetPosition(exerciseId, set.position) ||
                workouts.loggedSetAtPosition(exerciseId, set.position) != null
            ) {
                return@withTransaction false
            }
            val session = workouts.session(sessionId) ?: return@withTransaction false
            workouts.insertSet(set.copy(id = 0).toEntity(exerciseId))
            if (!exercise.hasEverLoggedSet) workouts.markSetLogged(exerciseId)
            if (session.activeLighteningMode != null && !session.isLightened) {
                workouts.markSessionLightened(sessionId)
            }
            true
        } }
    }

    override suspend fun updateInProgressSet(sessionId: Long, exerciseId: Long, set: LoggedSet): Boolean {
        if (!set.isValid()) return false
        return runStorageOperation { database.withTransaction {
            if (inProgressExercise(sessionId, exerciseId)?.type != set.result.type) return@withTransaction false
            val stored = workouts.loggedSetAtPosition(exerciseId, set.position) ?: return@withTransaction false
            workouts.updateSet(set.copy(id = stored.id).toEntity(exerciseId)) == 1
        } }
    }

    override suspend fun clearInProgressSet(
        sessionId: Long,
        expectedExercise: WorkoutExercise,
        position: Int,
    ): Boolean = runStorageOperation { database.withTransaction {
        if (position <= 0) return@withTransaction false
        val exerciseId = expectedExercise.id
        val exercise = inProgressExercise(sessionId, exerciseId) ?: return@withTransaction false
        if (exercise.catalogExerciseId != expectedExercise.catalogExerciseId || exercise.type != expectedExercise.type) {
            return@withTransaction false
        }
        val set = workouts.loggedSetAtPosition(exerciseId, position) ?: return@withTransaction false
        workouts.deleteInProgressSet(set.id) == 1
    } }

    override suspend fun removeSetPosition(
        sessionId: Long,
        expectedExercise: WorkoutExercise,
        position: Int,
        isRecorded: Boolean,
    ): RemovedWorkoutSet? = runStorageOperation { database.withTransaction {
        if (position <= 0) return@withTransaction null
        val exerciseId = expectedExercise.id
        val exercise = inProgressExercise(sessionId, exerciseId) ?: return@withTransaction null
        if (exercise.catalogExerciseId != expectedExercise.catalogExerciseId || exercise.type != expectedExercise.type) {
            return@withTransaction null
        }
        val set = workouts.loggedSetAtPosition(exerciseId, position)
        if ((set != null) != isRecorded) return@withTransaction null
        if (workouts.insertRemovedSetPosition(RemovedSetPositionEntity(exerciseId, position)) == -1L) {
            return@withTransaction null
        }
        if (set != null) workouts.deleteInProgressSet(set.id)
        RemovedWorkoutSet(set?.toLoggedSet(exercise.type))
    } }

    override suspend fun restoreSetPosition(sessionId: Long, exerciseId: Long, position: Int, set: LoggedSet?): Boolean =
        runStorageOperation { database.withTransaction {
            val exercise = inProgressExercise(sessionId, exerciseId) ?: return@withTransaction false
            if (set != null && (set.position != position || !set.isValid() || set.result.type != exercise.type)) {
                return@withTransaction false
            }
            if (workouts.restoreSetPosition(exerciseId, position) != 1) return@withTransaction false
            if (set != null) {
                workouts.insertSet(set.toEntity(exerciseId))
                if (!exercise.hasEverLoggedSet) workouts.markSetLogged(exerciseId)
            }
            true
        } }

    override suspend fun finishWorkout(sessionId: Long): Boolean = runStorageOperation { database.withTransaction {
        if (!workouts.hasLoggedSets(sessionId)) return@withTransaction false
        val session = workouts.session(sessionId) ?: return@withTransaction false
        if (session.finishedAtMillis != null) return@withTransaction false
        workouts.deleteExercisesWithoutLoggedSets(sessionId)
        if (workouts.finishWorkout(sessionId, nowMillis()) != 1) return@withTransaction false

        val programId = session.programId
        val dayId = session.trainingDayId
        if (programId != null && dayId != null && session.weekVariant != WeekVariant.REGULAR) {
            val storedProgram = programs.trainingProgram(programId)
            if (storedProgram != null && storedProgram.program.alternatingWeeks) {
                val dayIds = storedProgram.days.orderedDays().map { it.day.id }
                val currentPass = trainingWeeks.pass(programId)
                    .toDomain()
                    .reconcileWithProgram(dayIds, alternatingWeeks = true)
                if (session.weekVariant == currentPass.variant.toWeekVariant()) {
                    val updated = currentPass.completeDay(dayId, dayIds).pass
                    trainingWeeks.saveDomainPass(programId, updated)
                }
            }
        }
        true
    } }

    override suspend fun cancelWorkout(sessionId: Long): Boolean = runStorageOperation { workouts.cancelWorkout(sessionId) == 1 }

    override suspend fun updateCompletedSet(
        sessionId: Long,
        setId: Long,
        result: SetResult,
        calculatorBaseKg: Double?,
        calculatorPerSideKg: Double?,
    ): Boolean {
        if (!result.isValid()) return false
        return changeCompletedHistory { database.withTransaction {
            val stored = workouts.completedSet(sessionId, setId) ?: return@withTransaction false
            if (stored.type != result.type) return@withTransaction false
            val updated = LoggedSet(
                position = stored.set.position,
                result = result,
                id = stored.set.id,
                calculatorBaseKg = calculatorBaseKg,
                calculatorPerSideKg = calculatorPerSideKg,
            )
            workouts.updateSet(updated.toEntity(stored.set.exerciseId)) == 1
        } }
    }

    override suspend fun deleteCompletedSetWithUndo(sessionId: Long, setId: Long): CompletedSetDeletion? =
        changeCompletedHistory {
            database.withTransaction {
                val set = workouts.completedSet(sessionId, setId)?.set ?: return@withTransaction null
                if (workouts.deleteCompletedSet(sessionId, setId) != 1) return@withTransaction null

                val removedExercise = if (workouts.hasLoggedSetsForExercise(set.exerciseId)) {
                    null
                } else {
                    checkNotNull(workouts.workoutExerciseSnapshot(set.exerciseId, sessionId)).also {
                        workouts.deleteExercise(it.exercise)
                    }
                }
                StoredCompletedSetDeletion(sessionId, set, removedExercise)
            }.also { pendingSetDeletion = it }
        }

    override suspend fun restoreCompletedSet(deletion: CompletedSetDeletion): Boolean =
        completedHistoryEdits.withLock {
            val pending = pendingSetDeletion ?: return@withLock false
            if (pending !== deletion) return@withLock false
            pendingSetDeletion = null

            runStorageOperation { database.withTransaction {
                val (sessionId, set, removedExercise) = pending
                if (workouts.session(sessionId)?.finishedAtMillis == null) return@withTransaction false
                if (workouts.loggedSetAtPosition(set.exerciseId, set.position) != null) return@withTransaction false

                if (removedExercise != null) {
                    workouts.insertExercises(listOf(removedExercise.exercise))
                    for (position in removedExercise.removedPositions) {
                        workouts.insertRemovedSetPosition(RemovedSetPositionEntity(set.exerciseId, position))
                    }
                } else if (workouts.workoutExercise(set.exerciseId, sessionId) == null) {
                    return@withTransaction false
                }
                workouts.insertSet(set)
                true
            } }
        }

    override suspend fun deleteCompletedWorkout(sessionId: Long): Boolean =
        changeCompletedHistory { workouts.deleteCompletedWorkout(sessionId) == 1 }

    override suspend fun variantCalculatorBaseKg(catalogVariantId: String): Double? = runStorageOperation {
        workouts.variantCalculatorBaseKg(catalogVariantId)
    }

    override suspend fun saveVariantCalculatorBaseKg(catalogVariantId: String, baseKg: Double) {
        runStorageOperation {
            workouts.upsertVariantCalculatorBase(VariantCalculatorBaseEntity(catalogVariantId, baseKg))
        }
    }

    override suspend fun completedWorkoutsForVariant(
        catalogExerciseId: String,
        catalogVariantId: String,
        includeLegacyBaseWithoutVariantId: Boolean,
        newParticipation: BodyWeightParticipation?,
    ): List<WorkoutSummary> = runStorageOperation {
        val changedSessions = newParticipation?.let {
            workouts.completedExercisesForVariant(catalogExerciseId, catalogVariantId, includeLegacyBaseWithoutVariantId)
                .filter { row -> row.snapshotParticipation() != newParticipation }
                .mapTo(HashSet()) { row -> row.sessionId }
        }
        workouts.completedSessionsForVariant(
            exerciseId = catalogExerciseId,
            variantId = catalogVariantId,
            includeLegacyBase = includeLegacyBaseWithoutVariantId,
        ).filter { changedSessions == null || it.id in changedSessions }.map { it.toSummary() }
    }

    override suspend fun refreshHistoryMarkupForVariant(
        catalogExerciseId: String,
        catalogVariantId: String,
        includeLegacyBaseWithoutVariantId: Boolean,
        markup: VariantMarkupUpdate,
        sessionIds: Set<Long>?,
    ): Int = runStorageOperation {
        if (sessionIds != null && sessionIds.isEmpty()) return@runStorageOperation 0
        database.withTransaction {
            val matchingExercises = workouts.completedExercisesForVariant(
                exerciseId = catalogExerciseId,
                variantId = catalogVariantId,
                includeLegacyBase = includeLegacyBaseWithoutVariantId,
            ).let { rows ->
                if (sessionIds == null) rows else rows.filter { it.sessionId in sessionIds }
            }
            if (matchingExercises.isEmpty()) return@withTransaction 0

            val encodedPrimaryMovement = markup.primaryMovement?.encode()
            val encodedAdditionalMovements = markup.additionalMovements.encodeMovementSet()
            val encodedPrimaryMuscles = markup.muscles.primary.encodeEnumSet()
            val encodedAssistingMuscles = markup.muscles.assisting.encodeEnumSet()
            val encodedChestAccents = markup.muscles.chestAccents.encodeEnumSet()

            val updatedSessionIds = LinkedHashSet<Long>()
            for (exercise in matchingExercises) {
                val baseSnapshot = exercise.snapshot ?: resolveSnapshot(
                    catalogExerciseId = exercise.catalogExerciseId,
                    catalogVariantId = exercise.catalogVariantId,
                    fallbackName = exercise.name,
                    fallbackType = exercise.type,
                )
                val updatedSnapshot = baseSnapshot.copy(
                    primaryMovement = encodedPrimaryMovement,
                    additionalMovements = encodedAdditionalMovements,
                    primaryMuscles = encodedPrimaryMuscles,
                    assistingMuscles = encodedAssistingMuscles,
                    chestAccents = encodedChestAccents,
                )
                workouts.updateExercise(exercise.copy(snapshot = updatedSnapshot))
                updatedSessionIds.add(exercise.sessionId)
            }
            updatedSessionIds.size
        }
    }

    override suspend fun refreshHistoryBodyWeightParticipationForVariant(
        catalogExerciseId: String,
        catalogVariantId: String,
        includeLegacyBaseWithoutVariantId: Boolean,
        bodyWeightParticipation: BodyWeightParticipation,
        sessionIds: Set<Long>?,
    ): Int {
        if (sessionIds != null && sessionIds.isEmpty()) return 0
        var updatedCount = 0
        changeCompletedHistory {
            database.withTransaction {
                val matchingExercises = workouts.completedExercisesForVariant(
                    exerciseId = catalogExerciseId,
                    variantId = catalogVariantId,
                    includeLegacyBase = includeLegacyBaseWithoutVariantId,
                ).let { rows ->
                    if (sessionIds == null) rows else rows.filter { it.sessionId in sessionIds }
                }
                if (matchingExercises.isEmpty()) return@withTransaction false

                val updatedSessionIds = LinkedHashSet<Long>()
                for (exercise in matchingExercises) {
                    if (exercise.snapshotParticipation() == bodyWeightParticipation) continue
                    val baseSnapshot = exercise.snapshot ?: StoredWorkoutExerciseSnapshot(
                        exerciseName = exercise.name,
                        primaryEquipment = PrimaryEquipment.Unspecified.encode(),
                        weightRecordingMethod = if (exercise.type == ExerciseType.WEIGHT_AND_REPS) {
                            WeightRecordingMethod.TOTAL_WEIGHT
                        } else {
                            null
                        },
                    )
                    val updatedSnapshot = baseSnapshot.copy(
                        bodyWeightParticipation = bodyWeightParticipation,
                    )
                    workouts.updateExercise(exercise.copy(snapshot = updatedSnapshot))
                    updatedSessionIds.add(exercise.sessionId)
                }
                updatedCount = updatedSessionIds.size
                updatedCount > 0
            }
        }
        return updatedCount
    }

    private fun WorkoutExerciseEntity.snapshotParticipation(): BodyWeightParticipation =
        snapshot?.bodyWeightParticipation ?: BodyWeightParticipation.UNSPECIFIED

    override suspend fun updateExerciseStartingResistanceMode(
        sessionId: Long,
        exerciseId: Long,
        mode: MachineStartingResistanceMode,
    ): Boolean = runStorageOperation {
        database.withTransaction {
            val exercise = inProgressExercise(sessionId, exerciseId) ?: return@withTransaction false
            val snapshot = exercise.snapshot ?: return@withTransaction false
            if (snapshot.machineStartingResistanceMode == mode) return@withTransaction true
            workouts.updateExercise(
                exercise.copy(snapshot = snapshot.copy(machineStartingResistanceMode = mode)),
            ) == 1
        }
    }

    override suspend fun updateCompletedExerciseSnapshot(
        sessionId: Long,
        exerciseId: Long,
        edit: CompletedExerciseSnapshotEdit,
    ): Boolean {
        val trimmedName = edit.exerciseName.trim()
        if (trimmedName.isEmpty()) return false
        return changeCompletedHistory {
            database.withTransaction {
                val session = workouts.session(sessionId) ?: return@withTransaction false
                if (session.finishedAtMillis == null) return@withTransaction false
                val exercise = workouts.workoutExercise(exerciseId, sessionId) ?: return@withTransaction false
                if (!isWeightRecordingMethodValid(exercise.type, edit.weightRecordingMethod)) {
                    return@withTransaction false
                }
                val trimmedVariantName = edit.variantName?.trim()?.ifEmpty { null }
                val trimmedTechnique = edit.technique?.trim()?.ifEmpty { null }
                val baseSnapshot = exercise.snapshot ?: StoredWorkoutExerciseSnapshot(
                    exerciseName = exercise.name,
                    primaryEquipment = PrimaryEquipment.Unspecified.encode(),
                    weightRecordingMethod = if (exercise.type == ExerciseType.WEIGHT_AND_REPS) {
                        WeightRecordingMethod.TOTAL_WEIGHT
                    } else {
                        null
                    },
                )
                val updatedSnapshot = baseSnapshot.copy(
                    exerciseName = trimmedName,
                    variantName = trimmedVariantName,
                    primaryEquipment = edit.primaryEquipment.encode(),
                    additionalEquipment = edit.additionalEquipment.encodeEquipmentSet(),
                    weightRecordingMethod = edit.weightRecordingMethod,
                    technique = trimmedTechnique,
                    machineStartingResistanceMode = edit.machineStartingResistanceMode,
                    bodyWeightParticipation = edit.bodyWeightParticipation,
                )
                val displayName = if (trimmedVariantName != null) {
                    "$trimmedName ($trimmedVariantName)"
                } else {
                    trimmedName
                }
                workouts.updateExercise(
                    exercise.copy(
                        name = displayName,
                        snapshot = updatedSnapshot,
                    ),
                ) == 1
            }
        }
    }

    override suspend fun changeCompletedExerciseVariant(
        sessionId: Long,
        exerciseId: Long,
        replacement: CatalogExercise,
        updatedSets: Map<Long, SetResult>,
    ): Boolean = changeCompletedHistory {
        database.withTransaction {
            val session = workouts.session(sessionId) ?: return@withTransaction false
            if (session.finishedAtMillis == null) return@withTransaction false
            val stored = workouts.workoutExerciseSnapshot(exerciseId, sessionId) ?: return@withTransaction false
            val exercise = stored.exercise
            val typeChanged = replacement.type != exercise.type
            if (typeChanged) {
                if (stored.sets.any { set ->
                        val next = updatedSets[set.id]
                        next == null || next.type != replacement.type || !next.isValid()
                    }
                ) {
                    return@withTransaction false
                }
            } else {
                if (updatedSets.any { (setId, result) ->
                        stored.sets.none { it.id == setId } ||
                            result.type != replacement.type ||
                            !result.isValid()
                    }
                ) {
                    return@withTransaction false
                }
            }

            val replacementVariantId = replacement.variantId ?: "${replacement.id}:base"
            val replacementSnapshot = resolveSnapshotForReplacement(replacement, replacementVariantId)
            val updatedExercise = exercise.copy(
                name = replacement.name,
                catalogExerciseId = replacement.id,
                catalogVariantId = replacementVariantId,
                type = replacement.type,
                snapshot = replacementSnapshot,
            )
            if (workouts.updateExercise(updatedExercise) != 1) return@withTransaction false

            for (set in stored.sets) {
                val nextResult = updatedSets[set.id] ?: continue
                val updatedLoggedSet = LoggedSet(
                    position = set.position,
                    result = nextResult,
                    id = set.id,
                    calculatorBaseKg = if (typeChanged) null else set.calculatorBaseKg,
                    calculatorPerSideKg = if (typeChanged) null else set.calculatorPerSideKg,
                )
                if (workouts.updateSet(updatedLoggedSet.toEntity(exerciseId)) != 1) {
                    return@withTransaction false
                }
            }
            true
        }
    }

    override suspend fun completedPlatesOnlyEntriesForVariant(
        catalogExerciseId: String?,
        catalogVariantId: String?,
    ): List<CompletedPlatesOnlyEntry> = runStorageOperation {
        val completed = workouts.completedWorkouts()
        buildList {
            for (storedWorkout in completed) {
                val finishedAt = storedWorkout.session.finishedAtMillis ?: continue
                for (storedExercise in storedWorkout.exercises) {
                    val entity = storedExercise.exercise
                    if (entity.type != ExerciseType.WEIGHT_AND_REPS) continue
                    if (entity.snapshot?.machineStartingResistanceMode != MachineStartingResistanceMode.PLATES_ONLY) continue
                    val matchesVariant = when {
                        catalogVariantId != null -> entity.catalogVariantId == catalogVariantId
                        catalogExerciseId != null -> entity.catalogExerciseId == catalogExerciseId
                        else -> false
                    }
                    if (!matchesVariant) continue
                    add(
                        CompletedPlatesOnlyEntry(
                            sessionId = storedWorkout.session.id,
                            exerciseId = entity.id,
                            dayName = storedWorkout.session.dayName,
                            programName = storedWorkout.session.programName,
                            finishedAtMillis = finishedAt,
                            exerciseName = entity.name,
                            setCount = storedExercise.sets.size,
                        ),
                    )
                }
            }
        }
    }

    override suspend fun convertPlatesOnlyExercisesToFullWeight(
        exerciseIds: Set<Long>,
        startingResistanceKg: Double,
    ): Int {
        if (exerciseIds.isEmpty() || !startingResistanceKg.isFinite() || startingResistanceKg <= 0.0) {
            return 0
        }
        return changeCompletedHistory {
            database.withTransaction {
                var convertedCount = 0
                for (exerciseId in exerciseIds) {
                    val stored = workouts.completedWorkoutExerciseSnapshot(exerciseId) ?: continue
                    val entity = stored.exercise
                    val snapshot = entity.snapshot ?: continue
                    if (entity.type != ExerciseType.WEIGHT_AND_REPS) continue
                    if (snapshot.machineStartingResistanceMode != MachineStartingResistanceMode.PLATES_ONLY) continue

                    for (setEntity in stored.sets) {
                        val loggedSet = setEntity.toLoggedSet(entity.type)
                        val convertedSet = convertPlatesOnlySetToFullWeight(loggedSet, startingResistanceKg)
                        workouts.updateSet(convertedSet.toEntity(entity.id))
                    }
                    workouts.updateExercise(
                        entity.copy(
                            snapshot = snapshot.copy(
                                machineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
                            ),
                        ),
                    )
                    convertedCount++
                }
                convertedCount
            }
        }
    }

    private suspend fun <T> changeCompletedHistory(change: suspend () -> T): T = completedHistoryEdits.withLock {
        pendingSetDeletion = null
        runStorageOperation { change() }
    }

    private data class StoredCompletedSetDeletion(
        val sessionId: Long,
        val set: LoggedSetEntity,
        val removedExercise: StoredWorkoutExercise?,
    ) : CompletedSetDeletion

    private suspend fun inProgressExercise(sessionId: Long, exerciseId: Long): WorkoutExerciseEntity? =
        if (workouts.inProgressWorkoutId() == sessionId) workouts.workoutExercise(exerciseId, sessionId) else null

    private fun LoggedSet.isValid() = position > 0 && result.isValid()

    private fun LoggedSet.toEntity(exerciseId: Long): LoggedSetEntity = when (val value = result) {
        is SetResult.WeightAndReps -> LoggedSetEntity(
            exerciseId = exerciseId,
            position = position,
            weightKg = value.weightKg,
            repetitions = value.repetitions,
            id = id,
            calculatorBaseKg = calculatorBaseKg,
            calculatorPerSideKg = calculatorPerSideKg,
        )
        is SetResult.Reps -> LoggedSetEntity(exerciseId, position, repetitions = value.repetitions, id = id)
        is SetResult.Duration -> LoggedSetEntity(exerciseId, position, id = id, durationSeconds = value.seconds)
        is SetResult.Distance -> LoggedSetEntity(exerciseId, position, id = id, distanceMeters = value.meters)
    }

    private fun LoggedSetEntity.toLoggedSet(type: ExerciseType): LoggedSet {
        val result = when (type) {
            ExerciseType.WEIGHT_AND_REPS -> SetResult.WeightAndReps(checkNotNull(weightKg), checkNotNull(repetitions))
            ExerciseType.REPS -> SetResult.Reps(checkNotNull(repetitions))
            ExerciseType.DURATION -> SetResult.Duration(checkNotNull(durationSeconds))
            ExerciseType.DISTANCE -> SetResult.Distance(checkNotNull(distanceMeters))
        }
        return LoggedSet(
            position = position,
            result = result,
            id = id,
            calculatorBaseKg = calculatorBaseKg,
            calculatorPerSideKg = calculatorPerSideKg,
        )
    }

    private val WorkoutExerciseEntity.goal: ExerciseGoal?
        get() = type.restoreGoal(
            repetitions = recommendedRepetitions,
            seconds = recommendedDurationSeconds,
            meters = recommendedDistanceMeters,
            repetitionsMax = recommendedRepetitionsMax,
        )

    private val WorkoutExerciseEntity.originalExercise: OriginalWorkoutExercise?
        get() {
            val savedName = originalName ?: return null
            val savedType = originalType ?: return null
            return OriginalWorkoutExercise(
                catalogExerciseId = originalCatalogExerciseId,
                catalogVariantId = originalCatalogVariantId,
                name = savedName,
                type = savedType,
                recommendedSets = originalRecommendedSets,
                goal = savedType.restoreGoal(
                    repetitions = originalRecommendedRepetitions,
                    seconds = originalRecommendedDurationSeconds,
                    meters = originalRecommendedDistanceMeters,
                    repetitionsMax = originalRecommendedRepetitionsMax,
                ),
                snapshot = originalSnapshot?.toDomain(savedType),
            )
        }

    private fun WorkoutExerciseEntity.withGoal(goal: ExerciseGoal?) = copy(
        recommendedRepetitions = (goal as? ExerciseGoal.Repetitions)?.repetitions,
        recommendedRepetitionsMax = (goal as? ExerciseGoal.Repetitions)?.maxRepetitions,
        recommendedDurationSeconds = (goal as? ExerciseGoal.Duration)?.seconds,
        recommendedDistanceMeters = (goal as? ExerciseGoal.Distance)?.meters,
    )

    private fun StoredWorkout.toWorkoutSession() = WorkoutSession(
        summary = session.toSummary(),
        exercises = exercises.sortedBy { exercise -> exercise.exercise.position }.map { exercise ->
            WorkoutExercise(
                id = exercise.exercise.id,
                name = exercise.exercise.name,
                sets = exercise.sets.sortedBy { set -> set.position }
                    .map { set -> set.toLoggedSet(exercise.exercise.type) },
                recommendedSets = exercise.exercise.recommendedSets,
                goal = exercise.exercise.goal,
                removedPositions = exercise.removedPositions.toSet(),
                catalogExerciseId = exercise.exercise.catalogExerciseId,
                catalogVariantId = exercise.exercise.catalogVariantId,
                type = exercise.exercise.type,
                hasEverLoggedSet = exercise.exercise.hasEverLoggedSet,
                originalExercise = exercise.exercise.originalExercise,
                progressionEnabled = exercise.exercise.progressionEnabled,
                snapshot = exercise.exercise.snapshot?.toDomain(exercise.exercise.type),
            )
        },
    )

    private suspend fun resolveSnapshot(
        catalogExerciseId: String?,
        catalogVariantId: String?,
        fallbackName: String,
        fallbackType: ExerciseType,
    ): StoredWorkoutExerciseSnapshot {
        val resolved = catalogExerciseId?.let { exerciseId ->
            loadCatalogExercise(exerciseId)?.let { catalogExercise ->
                catalogVariantId?.let(catalogExercise::resolveVariant) ?: catalogExercise.resolveBaseVariant()
            }
        }
        return resolved?.toStoredSnapshot() ?: StoredWorkoutExerciseSnapshot(
            exerciseName = fallbackName,
            primaryEquipment = PrimaryEquipment.Unspecified.encode(),
            weightRecordingMethod = if (fallbackType == ExerciseType.WEIGHT_AND_REPS) {
                WeightRecordingMethod.TOTAL_WEIGHT
            } else {
                null
            },
            machineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
        )
    }

    private suspend fun resolveSnapshotForReplacement(
        replacement: CatalogExercise,
        replacementVariantId: String,
    ): StoredWorkoutExerciseSnapshot {
        val resolved = loadCatalogExercise(replacement.id)?.let { catalogExercise ->
            catalogExercise.resolveVariant(replacementVariantId) ?: catalogExercise.resolveBaseVariant()
        } ?: replacement.toDomainCustomExercise().resolveBaseVariant()
        return resolved.toStoredSnapshot()
    }

    private suspend fun loadCatalogExercise(exerciseId: String): Exercise? =
        com.delaynore.fitty.data.exercises.loadCatalogExercise(
            builtInById = builtInById,
            customExercises = customExercises,
            exerciseId = exerciseId,
        )

    private fun StoredWorkoutExerciseSnapshot.toDomain(type: ExerciseType): WorkoutExerciseSnapshot =
        WorkoutExerciseSnapshot(
            exerciseName = exerciseName,
            variantName = variantName,
            type = type,
            primaryEquipment = primaryEquipment.decodePrimaryEquipment(),
            additionalEquipment = additionalEquipment.decodeAdditionalEquipmentSet(),
            weightRecordingMethod = weightRecordingMethod,
            primaryMovement = primaryMovement?.decodeMovementSelection(),
            additionalMovements = additionalMovements.decodeMovementSet(),
            muscles = decodeMuscleMarkup(
                primary = primaryMuscles,
                assisting = assistingMuscles,
                chestAccents = chestAccents,
            ),
            difficulty = difficulty,
            technique = technique,
            isPerSideSet = isPerSideSet,
            machineStartingResistanceMode = machineStartingResistanceMode,
            bodyWeightParticipation = bodyWeightParticipation,
        )

    private fun WorkoutSessionEntity.toSummary(tonnageKg: Double? = null) = WorkoutSummary(
        id = id,
        programName = programName,
        dayName = dayName,
        finishedAtMillis = finishedAtMillis,
        programId = programId,
        trainingDayId = trainingDayId,
        weekVariant = weekVariant,
        isLightened = isLightened,
        activeLighteningMode = activeLighteningMode,
        startedAtMillis = startedAtMillis,
        tonnageKg = tonnageKg,
    )
}

internal fun EffectiveExerciseVariant.toStoredSnapshot(): StoredWorkoutExerciseSnapshot =
    StoredWorkoutExerciseSnapshot(
        exerciseName = exerciseName,
        variantName = variantName,
        primaryEquipment = primaryEquipment.encode(),
        additionalEquipment = additionalEquipment.encodeEquipmentSet(),
        weightRecordingMethod = weightRecordingMethod,
        primaryMovement = movementClassification.primary?.encode(),
        additionalMovements = movementClassification.additional.encodeMovementSet(),
        primaryMuscles = muscles.primary.encodeEnumSet(),
        assistingMuscles = muscles.assisting.encodeEnumSet(),
        chestAccents = muscles.chestAccents.encodeEnumSet(),
        difficulty = difficulty,
        technique = technique,
        isPerSideSet = isPerSideSet,
        machineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
        bodyWeightParticipation = bodyWeightParticipation,
    )
