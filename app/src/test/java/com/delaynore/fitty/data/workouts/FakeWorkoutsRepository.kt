package com.delaynore.fitty.data.workouts

import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.programs.FakeProgramsRepository
import com.delaynore.fitty.domain.BodyWeightParticipation
import com.delaynore.fitty.domain.MachineStartingResistanceMode
import com.delaynore.fitty.domain.ProgressionPrompt
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.VariantReferenceHint
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.calculateHistoryWorkoutTonnage
import com.delaynore.fitty.domain.isEligibleWorkoutReplacementFor
import com.delaynore.fitty.domain.resolveEffectiveLightTarget
import com.delaynore.fitty.domain.resolveExercisesWithNormalHistory
import com.delaynore.fitty.domain.resolveFirstSetSuggestions
import com.delaynore.fitty.domain.resolveProgressionPrompts
import com.delaynore.fitty.domain.resolveVariantReferenceHints
import com.delaynore.fitty.domain.selectComparableNormalSessions
import com.delaynore.fitty.domain.toWeekVariant
import com.delaynore.fitty.domain.transferWorkoutGoal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal class FakeWorkoutsRepository(
    private val trainingDays: Map<Long, WorkoutSession> = emptyMap(),
    private val programs: FakeProgramsRepository? = null,
) : WorkoutsRepository {
    private val sessions = MutableStateFlow(emptyMap<Long, WorkoutSession>())
    private var nextSetId = 1L
    private var nextExerciseId = 1L
    private var pendingSetDeletion: PreviousWorkout? = null
    private val calculatorBases = mutableMapOf<String, Double>()

    private fun activeSession() = sessions.value.values.firstOrNull { it.summary.finishedAtMillis == null }

    internal fun hasActiveWorkoutNow(): Boolean = activeSession() != null

    override val inProgressWorkout = sessions.map { saved ->
        saved.values.firstOrNull { it.summary.finishedAtMillis == null }?.let {
            InProgressWorkout(
                id = it.summary.id,
                dayName = it.summary.dayName,
                setCount = it.exercises.sumOf { exercise -> exercise.sets.size },
                programId = it.summary.programId,
                programName = it.summary.programName,
                trainingDayId = it.summary.trainingDayId,
                weekVariant = it.summary.weekVariant,
                isLightened = it.summary.isLightened,
                activeLighteningMode = it.summary.activeLighteningMode,
            )
        }
    }
    override val completedWorkouts = sessions.map { saved ->
        saved.values
            .filter { it.summary.finishedAtMillis != null }
            .sortedWith(compareByDescending<WorkoutSession> { it.summary.finishedAtMillis }.thenByDescending { it.summary.id })
    }
    override val history = completedWorkouts.map { completed ->
        completed.map { session ->
            session.summary.copy(
                tonnageKg = session.summary.tonnageKg ?: calculateHistoryWorkoutTonnage(session.exercises),
            )
        }
    }
    override val completedHistoryChanges = sessions
        .map { saved ->
            saved.values
                .filter { it.summary.finishedAtMillis != null }
                .sortedBy { it.summary.id }
        }
        .distinctUntilChanged()
        .map { }
    override fun observeWorkout(id: Long) = sessions.map { it[id] }
    override suspend fun hasInProgressWorkout() = activeSession() != null

    override suspend fun firstSetSuggestions(sessionId: Long): Map<Long, SetResult> {
        val current = sessions.value[sessionId] ?: return emptyMap()
        return resolveFirstSetSuggestions(current, completedNormalSessions())
    }

    override suspend fun variantReferenceHints(sessionId: Long): Map<Long, VariantReferenceHint> {
        val current = sessions.value[sessionId] ?: return emptyMap()
        return resolveVariantReferenceHints(current, completedNormalSessions())
    }

    override suspend fun exercisesWithNormalHistory(sessionId: Long): Set<Long> {
        val current = sessions.value[sessionId] ?: return emptySet()
        return resolveExercisesWithNormalHistory(current, completedNormalSessions())
    }

    override suspend fun recentComparableNormalWorkouts(sessionId: Long, limit: Int): List<WorkoutSession> {
        if (limit <= 0) return emptyList()
        val current = sessions.value[sessionId] ?: return emptyList()
        return selectComparableNormalSessions(current, completedNormalSessions(), limit = limit)
    }

    override suspend fun progressionPrompts(sessionId: Long): Map<Long, ProgressionPrompt> {
        val current = sessions.value[sessionId] ?: return emptyMap()
        return resolveProgressionPrompts(current, completedNormalSessions())
    }

    private fun completedNormalSessions(): List<WorkoutSession> = sessions.value.values
        .filter { it.summary.finishedAtMillis != null && !it.summary.isLightened }
        .sortedWith(compareByDescending<WorkoutSession> { it.summary.finishedAtMillis }.thenByDescending { it.summary.id })

    override suspend fun startWorkout(
        dayId: Long,
        weekVariant: TrainingWeekVariant?,
        activeLighteningMode: SessionLighteningMode?,
    ): Long? {
        activeSession()?.let { return it.summary.id }
        val template = trainingDays[dayId]
        val id = (sessions.value.keys.maxOrNull() ?: 0L) + 1
        if (template != null) {
            val resolvedVariant = weekVariant?.toWeekVariant() ?: template.summary.weekVariant
            sessions.value += id to template.copy(
                summary = template.summary.copy(
                    id = id,
                    finishedAtMillis = null,
                    trainingDayId = template.summary.trainingDayId ?: dayId,
                    weekVariant = resolvedVariant,
                    isLightened = false,
                    activeLighteningMode = activeLighteningMode,
                    startedAtMillis = template.summary.startedAtMillis ?: 0L,
                ),
            )
            return id
        }
        val (program, day) = programs?.programForDay(dayId) ?: return null
        if (day.exercises.isEmpty()) return null
        val sessionWeekVariant = if (program.alternatingWeeks) {
            val effectivePass = if (weekVariant != null) {
                programs.syncVariantAtPassStart(program.id, weekVariant)
            } else {
                programs.currentPassSnapshot(program.id)
            }
            effectivePass.variant.toWeekVariant()
        } else {
            WeekVariant.REGULAR
        }
        val exercises = day.exercises.map { exercise ->
            val (sets, goal) = if (sessionWeekVariant == WeekVariant.LIGHT) {
                val target = resolveEffectiveLightTarget(
                    type = exercise.type,
                    heavySets = exercise.recommendedSets,
                    heavyGoal = exercise.goal,
                    lightWeekRule = program.lightWeekRule,
                    progressionEnabled = exercise.progressionEnabled,
                    lightManualOverride = exercise.lightManualOverride,
                    lightSets = exercise.lightRecommendedSets,
                    lightGoal = exercise.lightGoal,
                )
                target.sets to target.goal
            } else {
                exercise.recommendedSets to exercise.goal
            }
            WorkoutExercise(
                id = nextExerciseId++,
                name = exercise.name,
                sets = emptyList(),
                recommendedSets = sets,
                goal = goal,
                catalogExerciseId = exercise.catalogExerciseId,
                catalogVariantId = exercise.catalogVariantId,
                type = exercise.type,
                progressionEnabled = exercise.progressionEnabled,
            )
        }
        sessions.value += id to WorkoutSession(
            summary = WorkoutSummary(
                id = id,
                programName = program.name,
                dayName = day.name,
                finishedAtMillis = null,
                programId = program.id,
                trainingDayId = day.id,
                weekVariant = sessionWeekVariant,
                isLightened = false,
                activeLighteningMode = activeLighteningMode,
                startedAtMillis = 0L,
            ),
            exercises = exercises,
        )
        return id
    }

    override suspend fun setSessionLighteningMode(
        sessionId: Long,
        mode: SessionLighteningMode?,
    ): Boolean {
        val session = sessions.value[sessionId]?.takeIf { it.summary.finishedAtMillis == null } ?: return false
        sessions.value += sessionId to session.copy(
            summary = session.summary.copy(activeLighteningMode = mode),
        )
        return true
    }

    private fun editExercise(sessionId: Long, exerciseId: Long, edit: (WorkoutExercise) -> WorkoutExercise): Boolean {
        val session = sessions.value[sessionId] ?: return false
        if (session.exercises.none { it.id == exerciseId }) return false
        sessions.value += sessionId to session.copy(exercises = session.exercises.map { if (it.id == exerciseId) edit(it) else it })
        return true
    }

    override suspend fun replaceExercise(sessionId: Long, exerciseId: Long, replacement: CatalogExercise): Boolean {
        val session = sessions.value[sessionId]?.takeIf { it.summary.finishedAtMillis == null } ?: return false
        val current = session.exercises.find { it.id == exerciseId } ?: return false
        if (current.sets.isNotEmpty() ||
            !replacement.isEligibleWorkoutReplacementFor(
                currentType = current.type,
                currentCatalogExerciseId = current.catalogExerciseId,
                currentCatalogVariantId = current.catalogVariantId,
            )
        ) {
            return false
        }
        return editExercise(sessionId, exerciseId) { exercise ->
            val original = exercise.originalExercise ?: OriginalWorkoutExercise(
                catalogExerciseId = exercise.catalogExerciseId,
                catalogVariantId = exercise.catalogVariantId,
                name = exercise.name,
                type = exercise.type,
                recommendedSets = exercise.recommendedSets,
                goal = exercise.goal,
            )
            exercise.copy(
                name = replacement.name,
                catalogExerciseId = replacement.id,
                catalogVariantId = replacement.effectiveVariantId,
                type = replacement.type,
                goal = transferWorkoutGoal(exercise.goal, exercise.type, replacement.type),
                removedPositions = emptySet(),
                originalExercise = original,
            )
        }
    }

    override suspend fun revertWorkoutExercise(sessionId: Long, exerciseId: Long): Boolean {
        val session = sessions.value[sessionId]?.takeIf { it.summary.finishedAtMillis == null } ?: return false
        val current = session.exercises.find { it.id == exerciseId } ?: return false
        val original = current.originalExercise ?: return false
        if (current.sets.isNotEmpty()) return false
        return editExercise(sessionId, exerciseId) { exercise ->
            exercise.copy(
                name = original.name,
                catalogExerciseId = original.catalogExerciseId,
                catalogVariantId = original.catalogVariantId,
                type = original.type,
                recommendedSets = original.recommendedSets,
                goal = original.goal,
                removedPositions = emptySet(),
                originalExercise = null,
            )
        }
    }

    override suspend fun logSet(sessionId: Long, expectedExercise: WorkoutExercise, set: LoggedSet): Boolean {
        if (set.position <= 0 || !set.result.isValid()) return false
        val session = sessions.value[sessionId]?.takeIf { it.summary.finishedAtMillis == null } ?: return false
        val exercise = session.exercises.find { it.id == expectedExercise.id } ?: return false
        if (exercise.type != set.result.type ||
            exercise.catalogExerciseId != expectedExercise.catalogExerciseId ||
            set.position in exercise.removedPositions ||
            exercise.sets.any { it.position == set.position }
        ) {
            return false
        }
        val shouldMarkLightened = session.summary.activeLighteningMode != null && !session.summary.isLightened
        sessions.value += sessionId to session.copy(
            summary = if (shouldMarkLightened) session.summary.copy(isLightened = true) else session.summary,
            exercises = session.exercises.map {
                if (it.id == expectedExercise.id) {
                    it.copy(sets = it.sets + set.copy(id = nextSetId++), hasEverLoggedSet = true)
                } else {
                    it
                }
            },
        )
        return true
    }

    override suspend fun updateInProgressSet(sessionId: Long, exerciseId: Long, set: LoggedSet) =
        editExercise(sessionId, exerciseId) { exercise ->
            exercise.copy(sets = exercise.sets.map { if (it.position == set.position) set.copy(id = it.id) else it })
        }

    override suspend fun clearInProgressSet(
        sessionId: Long,
        expectedExercise: WorkoutExercise,
        position: Int,
    ): Boolean {
        if (position <= 0) return false
        val session = sessions.value[sessionId]?.takeIf { it.summary.finishedAtMillis == null } ?: return false
        val exercise = session.exercises.find { it.id == expectedExercise.id } ?: return false
        if (exercise.catalogExerciseId != expectedExercise.catalogExerciseId ||
            exercise.type != expectedExercise.type ||
            exercise.sets.none { it.position == position }
        ) {
            return false
        }
        return editExercise(sessionId, exercise.id) {
            it.copy(sets = it.sets.filterNot { row -> row.position == position })
        }
    }

    override suspend fun removeSetPosition(sessionId: Long, expectedExercise: WorkoutExercise, position: Int, isRecorded: Boolean): RemovedWorkoutSet? {
        val exercise = sessions.value[sessionId]?.exercises?.find { it.id == expectedExercise.id } ?: return null
        val set = exercise.sets.find { it.position == position }
        editExercise(sessionId, exercise.id) {
            it.copy(sets = it.sets.filterNot { row -> row.position == position }, removedPositions = it.removedPositions + position)
        }
        return RemovedWorkoutSet(set)
    }

    override suspend fun restoreSetPosition(sessionId: Long, exerciseId: Long, position: Int, set: LoggedSet?) =
        editExercise(sessionId, exerciseId) {
            it.copy(
                removedPositions = it.removedPositions - position,
                sets = (it.sets + listOfNotNull(set)).sortedBy(LoggedSet::position),
            )
        }

    override suspend fun finishWorkout(sessionId: Long): Boolean {
        val session = sessions.value[sessionId] ?: return false
        if (session.summary.finishedAtMillis != null) return false
        val withSets = session.exercises.filter { it.sets.isNotEmpty() }
        if (withSets.isEmpty()) return false
        sessions.value += sessionId to session.copy(
            summary = session.summary.copy(finishedAtMillis = nextSetId++),
            exercises = withSets,
        )
        val programId = session.summary.programId
        val dayId = session.summary.trainingDayId
        if (programId != null && dayId != null && session.summary.weekVariant != WeekVariant.REGULAR) {
            programs?.completeDayInPass(programId, dayId, session.summary.weekVariant)
        }
        return true
    }

    override suspend fun cancelWorkout(sessionId: Long): Boolean {
        if (activeSession()?.summary?.id != sessionId) return false
        sessions.value -= sessionId
        return true
    }

    override suspend fun updateCompletedSet(
        sessionId: Long,
        setId: Long,
        result: SetResult,
        calculatorBaseKg: Double?,
        calculatorPerSideKg: Double?,
    ): Boolean {
        pendingSetDeletion = null
        val session = completedSession(sessionId) ?: return false
        val exercise = session.exercises.find { it.sets.any { set -> set.id == setId } } ?: return false
        if (exercise.type != result.type || !result.isValid()) return false
        return editExercise(sessionId, exercise.id) {
            it.copy(
                sets = it.sets.map { set ->
                    if (set.id == setId) {
                        set.copy(
                            result = result,
                            calculatorBaseKg = calculatorBaseKg,
                            calculatorPerSideKg = calculatorPerSideKg,
                        )
                    } else {
                        set
                    }
                },
            )
        }
    }

    override suspend fun deleteCompletedSetWithUndo(sessionId: Long, setId: Long): CompletedSetDeletion? {
        pendingSetDeletion = null
        val session = completedSession(sessionId) ?: return null
        if (session.exercises.sumOf { it.sets.size } <= 1) return null
        val exercise = session.exercises.find { it.sets.any { set -> set.id == setId } } ?: return null
        val remaining = exercise.sets.filterNot { it.id == setId }
        sessions.value += sessionId to session.copy(exercises = session.exercises.mapNotNull {
            when {
                it.id != exercise.id -> it
                remaining.isEmpty() -> null
                else -> it.copy(sets = remaining)
            }
        })
        return PreviousWorkout(session).also { pendingSetDeletion = it }
    }

    override suspend fun restoreCompletedSet(deletion: CompletedSetDeletion): Boolean {
        val pending = pendingSetDeletion ?: return false
        if (pending !== deletion) return false
        pendingSetDeletion = null
        val sessionId = pending.workout.summary.id
        if (completedSession(sessionId) == null) return false
        sessions.value += sessionId to pending.workout
        return true
    }

    override suspend fun deleteCompletedWorkout(sessionId: Long): Boolean {
        pendingSetDeletion = null
        if (completedSession(sessionId) == null) return false
        sessions.value -= sessionId
        return true
    }

    override suspend fun completedWorkoutsForVariant(
        catalogExerciseId: String,
        catalogVariantId: String,
        includeLegacyBaseWithoutVariantId: Boolean,
        newParticipation: BodyWeightParticipation?,
    ): List<WorkoutSummary> = sessions.value.values
        .filter { session ->
            session.summary.finishedAtMillis != null &&
                session.exercises.any { exercise ->
                    exercise.matchesVariant(catalogExerciseId, catalogVariantId, includeLegacyBaseWithoutVariantId) &&
                        (newParticipation == null || exercise.snapshotParticipation() != newParticipation)
                }
        }
        .sortedWith(compareByDescending<WorkoutSession> { it.summary.finishedAtMillis }.thenByDescending { it.summary.id })
        .map { it.summary }

    override suspend fun refreshHistoryMarkupForVariant(
        catalogExerciseId: String,
        catalogVariantId: String,
        includeLegacyBaseWithoutVariantId: Boolean,
        markup: VariantMarkupUpdate,
        sessionIds: Set<Long>?,
    ): Int {
        if (sessionIds != null && sessionIds.isEmpty()) return 0
        var updatedCount = 0
        val updated = sessions.value.mapValues { (id, session) ->
            if (session.summary.finishedAtMillis == null) return@mapValues session
            if (sessionIds != null && id !in sessionIds) return@mapValues session
            var matched = false
            val newExercises = session.exercises.map { exercise ->
                if (!exercise.matchesVariant(catalogExerciseId, catalogVariantId, includeLegacyBaseWithoutVariantId)) {
                    exercise
                } else {
                    matched = true
                    val baseSnapshot = exercise.snapshot ?: WorkoutExerciseSnapshot(
                        exerciseName = exercise.name,
                        type = exercise.type,
                    )
                    exercise.copy(
                        snapshot = baseSnapshot.copy(
                            primaryMovement = markup.primaryMovement,
                            additionalMovements = markup.additionalMovements,
                            muscles = markup.muscles,
                        ),
                    )
                }
            }
            if (matched) {
                updatedCount++
                session.copy(exercises = newExercises)
            } else {
                session
            }
        }
        sessions.value = updated
        return updatedCount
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
        val updated = sessions.value.mapValues { (id, session) ->
            if (session.summary.finishedAtMillis == null) return@mapValues session
            if (sessionIds != null && id !in sessionIds) return@mapValues session
            var matched = false
            val newExercises = session.exercises.map { exercise ->
                if (!exercise.matchesVariant(catalogExerciseId, catalogVariantId, includeLegacyBaseWithoutVariantId) ||
                    exercise.snapshotParticipation() == bodyWeightParticipation
                ) {
                    exercise
                } else {
                    matched = true
                    val baseSnapshot = exercise.snapshot ?: WorkoutExerciseSnapshot(
                        exerciseName = exercise.name,
                        type = exercise.type,
                    )
                    exercise.copy(
                        snapshot = baseSnapshot.copy(
                            bodyWeightParticipation = bodyWeightParticipation,
                        ),
                    )
                }
            }
            if (matched) {
                updatedCount++
                session.copy(exercises = newExercises)
            } else {
                session
            }
        }
        sessions.value = updated
        return updatedCount
    }

    private fun WorkoutExercise.snapshotParticipation(): BodyWeightParticipation =
        snapshot?.bodyWeightParticipation ?: BodyWeightParticipation.UNSPECIFIED

    private fun WorkoutExercise.matchesVariant(
        catalogExerciseId: String,
        catalogVariantId: String,
        includeLegacyBaseWithoutVariantId: Boolean,
    ): Boolean = this.catalogVariantId == catalogVariantId ||
        (includeLegacyBaseWithoutVariantId && this.catalogExerciseId == catalogExerciseId && this.catalogVariantId == null)

    override suspend fun variantCalculatorBaseKg(catalogVariantId: String): Double? =
        calculatorBases[catalogVariantId]

    override suspend fun saveVariantCalculatorBaseKg(catalogVariantId: String, baseKg: Double) {
        calculatorBases[catalogVariantId] = baseKg
    }

    override suspend fun updateExerciseStartingResistanceMode(
        sessionId: Long,
        exerciseId: Long,
        mode: MachineStartingResistanceMode,
    ): Boolean {
        if (activeSession()?.summary?.id != sessionId) return false
        return editExercise(sessionId, exerciseId) { exercise ->
            val snapshot = exercise.snapshot ?: return@editExercise exercise
            exercise.copy(snapshot = snapshot.copy(machineStartingResistanceMode = mode))
        }
    }

    override suspend fun updateCompletedExerciseSnapshot(
        sessionId: Long,
        exerciseId: Long,
        edit: CompletedExerciseSnapshotEdit,
    ): Boolean {
        val session = completedSession(sessionId) ?: return false
        val existing = session.exercises.find { it.id == exerciseId } ?: return false
        val base = existing.snapshot ?: WorkoutExerciseSnapshot(exerciseName = existing.name, type = existing.type)
        val trimmedName = edit.exerciseName.trim().ifEmpty { existing.name }
        return editExercise(sessionId, exerciseId) { exercise ->
            exercise.copy(
                name = trimmedName,
                snapshot = base.copy(
                    exerciseName = trimmedName,
                    variantName = edit.variantName?.trim()?.ifEmpty { null },
                    technique = edit.technique?.trim()?.ifEmpty { null },
                    primaryEquipment = edit.primaryEquipment,
                    additionalEquipment = edit.additionalEquipment,
                    weightRecordingMethod = edit.weightRecordingMethod,
                    machineStartingResistanceMode = edit.machineStartingResistanceMode,
                    bodyWeightParticipation = edit.bodyWeightParticipation,
                ),
            )
        }
    }

    override suspend fun changeCompletedExerciseVariant(
        sessionId: Long,
        exerciseId: Long,
        replacement: CatalogExercise,
        updatedSets: Map<Long, SetResult>,
    ): Boolean {
        val session = completedSession(sessionId) ?: return false
        val existing = session.exercises.find { it.id == exerciseId } ?: return false
        if (existing.type != replacement.type && existing.sets.any { updatedSets[it.id]?.type != replacement.type }) {
            return false
        }
        return editExercise(sessionId, exerciseId) { exercise ->
            val base = exercise.snapshot ?: WorkoutExerciseSnapshot(exerciseName = replacement.name, type = replacement.type)
            exercise.copy(
                name = replacement.name,
                type = replacement.type,
                catalogExerciseId = replacement.id,
                catalogVariantId = replacement.effectiveVariantId,
                snapshot = base.copy(
                    exerciseName = replacement.name,
                    variantName = replacement.variantName,
                    type = replacement.type,
                ),
                sets = exercise.sets.map { set ->
                    val newResult = updatedSets[set.id] ?: set.result
                    set.copy(result = newResult)
                },
            )
        }
    }

    override suspend fun completedPlatesOnlyEntriesForVariant(
        catalogExerciseId: String?,
        catalogVariantId: String?,
    ): List<CompletedPlatesOnlyEntry> = sessions.value.values
        .filter { it.summary.finishedAtMillis != null }
        .flatMap { session ->
            session.exercises
                .filter { ex ->
                    ex.snapshot?.machineStartingResistanceMode == MachineStartingResistanceMode.PLATES_ONLY &&
                        ex.catalogExerciseId == catalogExerciseId &&
                        ex.catalogVariantId == catalogVariantId
                }
                .map { ex ->
                    CompletedPlatesOnlyEntry(
                        exerciseId = ex.id,
                        sessionId = session.summary.id,
                        programName = session.summary.programName,
                        dayName = session.summary.dayName,
                        exerciseName = ex.name,
                        finishedAtMillis = session.summary.finishedAtMillis ?: 0L,
                        setCount = ex.sets.size,
                    )
                }
        }

    override suspend fun convertPlatesOnlyExercisesToFullWeight(
        exerciseIds: Set<Long>,
        startingResistanceKg: Double,
    ): Int {
        if (exerciseIds.isEmpty() || !startingResistanceKg.isFinite() || startingResistanceKg <= 0.0) return 0
        var count = 0
        sessions.value = sessions.value.mapValues { (_, session) ->
            if (session.summary.finishedAtMillis == null) return@mapValues session
            var changed = false
            val newExercises = session.exercises.map { ex ->
                if (ex.id !in exerciseIds) return@map ex
                val snap = ex.snapshot ?: return@map ex
                if (snap.machineStartingResistanceMode != MachineStartingResistanceMode.PLATES_ONLY) return@map ex
                changed = true
                count++
                ex.copy(
                    snapshot = snap.copy(machineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT),
                    sets = ex.sets.map { set ->
                        com.delaynore.fitty.domain.convertPlatesOnlySetToFullWeight(set, startingResistanceKg)
                    },
                )
            }
            if (changed) session.copy(exercises = newExercises) else session
        }
        return count
    }

    private fun completedSession(sessionId: Long) = sessions.value[sessionId]?.takeIf { it.summary.finishedAtMillis != null }

    private class PreviousWorkout(val workout: WorkoutSession) : CompletedSetDeletion
}
