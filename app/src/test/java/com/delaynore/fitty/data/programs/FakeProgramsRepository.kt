package com.delaynore.fitty.data.programs

import com.delaynore.fitty.domain.TrainingWeekDayStatus
import com.delaynore.fitty.domain.TrainingWeekPass
import com.delaynore.fitty.domain.TrainingWeekPassSnapshot
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.toWeekVariant
import com.delaynore.fitty.domain.restoreTrainingWeekPass as restorePassFromSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

internal class FakeProgramsRepository(
    private val hasActiveWorkout: () -> Boolean = { false },
) : ProgramsRepository {
    private val programs = MutableStateFlow(emptyMap<Long, TrainingProgram>())
    private val selectedId = MutableStateFlow<Long?>(null)
    private val passes = MutableStateFlow(emptyMap<Long, TrainingWeekPass>())

    override val homeProgram = combine(programs, selectedId) { saved, id -> saved[id] }
    override val allPrograms = combine(programs, selectedId) { saved, id ->
        saved.values.map {
            ProgramSelection(
                id = it.id,
                name = it.name,
                selected = it.id == id,
                days = it.days,
                alternatingWeeks = it.alternatingWeeks,
                lightWeekRule = it.lightWeekRule,
            )
        }
    }

    override fun observeProgram(id: Long) = programs.map { it[id] }

    override fun observeTrainingWeekPass(programId: Long): Flow<TrainingWeekPass> =
        passes.map { it[programId] ?: TrainingWeekPass.initial() }

    override suspend fun selectProgram(id: Long) {
        require(id in programs.value)
        selectedId.value = id
    }

    override suspend fun saveProgram(program: TrainingProgram) {
        val hadNoPrograms = programs.value.isEmpty()
        val id = program.id.takeIf { it > 0 } ?: ((programs.value.keys.maxOrNull() ?: 0L) + 1)
        val savedProgram = program.copy(id = id)
        programs.value += id to savedProgram
        val existingPass = passes.value[id]
        if (savedProgram.alternatingWeeks) {
            if (existingPass != null) {
                passes.value += id to existingPass.reconcileWithProgram(
                    dayIds = savedProgram.days.map { it.id },
                    alternatingWeeks = true,
                )
            }
        } else {
            passes.value -= id
        }
        if (hadNoPrograms) selectedId.value = id
    }

    override suspend fun deleteProgram(id: Long) {
        val wasSelected = selectedId.value == id
        programs.value -= id
        passes.value -= id
        if (wasSelected) {
            selectedId.value = programs.value.keys.minOrNull()
        }
    }

    override suspend fun selectWeekVariant(programId: Long, variant: TrainingWeekVariant): Boolean {
        if (hasActiveWorkout()) return false
        val program = programs.value[programId] ?: return false
        if (!program.alternatingWeeks) return false
        val dayIds = program.days.map { it.id }
        val current = currentPass(programId, dayIds)
        if (current.isLocked(dayIds, hasActiveWorkout = false)) return false
        passes.value += programId to current.selectVariant(variant, dayIds, hasActiveWorkout = false)
        return true
    }

    override suspend fun skipTrainingDay(programId: Long, dayId: Long): TrainingWeekPassSnapshot? {
        if (hasActiveWorkout()) return null
        val program = programs.value[programId] ?: return null
        if (!program.alternatingWeeks) return null
        val dayIds = program.days.map { it.id }
        val current = currentPass(programId, dayIds)
        val transition = current.skipDay(dayId, dayIds, hasActiveWorkout = false) ?: return null
        passes.value += programId to transition.pass
        return transition.undoSnapshot
    }

    override suspend fun restoreSkippedTrainingDay(programId: Long, dayId: Long): Boolean {
        if (hasActiveWorkout()) return false
        val program = programs.value[programId] ?: return false
        if (!program.alternatingWeeks) return false
        val dayIds = program.days.map { it.id }
        val current = currentPass(programId, dayIds)
        if (current.statusOf(dayId) != TrainingWeekDayStatus.SKIPPED) return false
        passes.value += programId to current.restoreSkippedDay(dayId, dayIds, hasActiveWorkout = false)
        return true
    }

    override suspend fun endTrainingWeekEarly(programId: Long): TrainingWeekPassSnapshot? {
        if (hasActiveWorkout()) return null
        val program = programs.value[programId] ?: return null
        if (!program.alternatingWeeks) return null
        val dayIds = program.days.map { it.id }
        val current = currentPass(programId, dayIds)
        val transition = current.endEarly(dayIds, hasActiveWorkout = false) ?: return null
        passes.value += programId to transition.pass
        return transition.undoSnapshot
    }

    override suspend fun restoreTrainingWeekPass(
        programId: Long,
        snapshot: TrainingWeekPassSnapshot,
    ): Boolean {
        if (hasActiveWorkout()) return false
        val program = programs.value[programId] ?: return false
        if (!program.alternatingWeeks) return false
        val dayIds = program.days.map { it.id }
        passes.value += programId to restorePassFromSnapshot(snapshot, dayIds)
        return true
    }

    internal fun programForDay(dayId: Long): Pair<TrainingProgram, TrainingDay>? =
        programs.value.values.firstNotNullOfOrNull { program ->
            program.days.firstOrNull { it.id == dayId }?.let { day -> program to day }
        }

    internal fun currentPassSnapshot(programId: Long): TrainingWeekPass {
        val program = programs.value[programId] ?: return TrainingWeekPass.initial()
        return currentPass(programId, program.days.map { it.id })
    }

    internal fun syncVariantAtPassStart(programId: Long, variant: TrainingWeekVariant): TrainingWeekPass {
        val program = programs.value[programId] ?: return TrainingWeekPass.initial()
        val dayIds = program.days.map { it.id }
        val current = currentPass(programId, dayIds)
        val updated = if (!current.isLocked(dayIds, hasActiveWorkout = false)) {
            current.selectVariant(variant, dayIds, hasActiveWorkout = false).also {
                passes.value += programId to it
            }
        } else {
            current
        }
        return updated
    }

    internal fun completeDayInPass(programId: Long, dayId: Long, sessionWeekVariant: WeekVariant) {
        val program = programs.value[programId] ?: return
        if (!program.alternatingWeeks) return
        val dayIds = program.days.map { it.id }
        val current = currentPass(programId, dayIds)
        if (sessionWeekVariant != current.variant.toWeekVariant()) return
        passes.value += programId to current.completeDay(dayId, dayIds).pass
    }

    private fun currentPass(programId: Long, dayIds: List<Long>): TrainingWeekPass =
        (passes.value[programId] ?: TrainingWeekPass.initial())
            .reconcileWithProgram(dayIds, alternatingWeeks = true)
}
