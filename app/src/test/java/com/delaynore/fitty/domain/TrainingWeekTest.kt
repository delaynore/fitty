package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingWeekTest {
    private val days = listOf(10L, 20L, 30L)

    @Test
    fun initialPassStartsFreshProposingHeavyAndAllowsVariantSwitchUntilLocked() {
        val initial = TrainingWeekPass.initial()

        assertEquals(TrainingWeekVariant.HEAVY, initial.variant)
        assertEquals(TrainingWeekVariant.HEAVY, initial.proposedVariant)
        assertEquals(0, initial.resolvedCount(days))
        assertFalse(initial.isLocked(days, hasActiveWorkout = false))
        assertTrue(initial.isLocked(days, hasActiveWorkout = true))

        val switched = initial.selectVariant(TrainingWeekVariant.LIGHT, days, hasActiveWorkout = false)
        assertEquals(TrainingWeekVariant.LIGHT, switched.variant)
        assertEquals(TrainingWeekVariant.HEAVY, switched.proposedVariant)

        val blockedByActive = initial.selectVariant(TrainingWeekVariant.LIGHT, days, hasActiveWorkout = true)
        assertEquals(TrainingWeekVariant.HEAVY, blockedByActive.variant)

        val afterOneDone = initial.completeDay(10L, days).pass
        assertTrue(afterOneDone.isLocked(days, hasActiveWorkout = false))
        val blockedByProgress = afterOneDone.selectVariant(TrainingWeekVariant.LIGHT, days, hasActiveWorkout = false)
        assertEquals(TrainingWeekVariant.HEAVY, blockedByProgress.variant)
    }

    @Test
    fun completingDaysInAnyOrderRepeatsAndCompletingSkippedAndRollsOverOnLastTodo() {
        var pass = TrainingWeekPass.initial()

        // Complete day 20 out of order.
        val first = pass.completeDay(20L, days)
        assertFalse(first.rolledOver)
        pass = first.pass
        assertEquals(TrainingWeekDayStatus.TODO, pass.statusOf(10L))
        assertEquals(TrainingWeekDayStatus.COMPLETED, pass.statusOf(20L))
        assertEquals(TrainingWeekDayStatus.TODO, pass.statusOf(30L))
        assertEquals(1, pass.resolvedCount(days))

        // Repeating already-completed day leaves other days unchanged.
        val repeat = pass.completeDay(20L, days)
        assertFalse(repeat.rolledOver)
        assertEquals(pass, repeat.pass)

        // Skip day 30, then complete day 30 anyway -> becomes COMPLETED, pass still open because day 10 is TODO.
        val skipped = requireNotNull(pass.skipDay(30L, days))
        assertFalse(skipped.rolledOver)
        assertEquals(TrainingWeekDayStatus.SKIPPED, skipped.pass.statusOf(30L))
        val completedSkipped = skipped.pass.completeDay(30L, days)
        assertFalse(completedSkipped.rolledOver)
        pass = completedSkipped.pass
        assertEquals(TrainingWeekDayStatus.COMPLETED, pass.statusOf(30L))
        assertEquals(TrainingWeekDayStatus.TODO, pass.statusOf(10L))

        // Unknown day ID leaves pass untouched.
        val unknown = pass.completeDay(999L, days)
        assertFalse(unknown.rolledOver)
        assertEquals(pass, unknown.pass)

        // Completing the last remaining TODO day silently closes pass and opens fresh 0/N proposing opposite variant.
        val rolled = pass.completeDay(10L, days)
        assertTrue(rolled.rolledOver)
        assertEquals(TrainingWeekVariant.LIGHT, rolled.pass.variant)
        assertEquals(TrainingWeekVariant.LIGHT, rolled.pass.proposedVariant)
        assertEquals(0, rolled.pass.resolvedCount(days))
        assertNull(rolled.pass.lastResolvedDayId)
        assertEquals(TrainingWeekDayStatus.TODO, rolled.pass.statusOf(10L))
        assertEquals(TrainingWeekDayStatus.TODO, rolled.pass.statusOf(20L))
        assertEquals(TrainingWeekDayStatus.TODO, rolled.pass.statusOf(30L))
    }

    @Test
    fun skippingLastRemainingTodoDayRollsOverAndUndoSnapshotRestoresExactState() {
        var pass = TrainingWeekPass.initial()
            .completeDay(10L, days).pass
            .completeDay(20L, days).pass

        // Cannot skip already completed day, unknown day, or while active workout exists.
        assertNull(pass.skipDay(10L, days))
        assertNull(pass.skipDay(999L, days))
        assertNull(pass.skipDay(30L, days, hasActiveWorkout = true))

        val skippedLast = requireNotNull(pass.skipDay(30L, days))
        assertTrue(skippedLast.rolledOver)
        assertEquals(TrainingWeekVariant.LIGHT, skippedLast.pass.variant)
        assertEquals(TrainingWeekVariant.LIGHT, skippedLast.pass.proposedVariant)
        assertEquals(0, skippedLast.pass.resolvedCount(days))

        // Undo restores exact pre-skip pass.
        val restored = restoreTrainingWeekPass(skippedLast.undoSnapshot, days)
        assertEquals(pass, restored)
        assertEquals(TrainingWeekDayStatus.COMPLETED, restored.statusOf(10L))
        assertEquals(TrainingWeekDayStatus.COMPLETED, restored.statusOf(20L))
        assertEquals(TrainingWeekDayStatus.TODO, restored.statusOf(30L))
    }

    @Test
    fun restoringSkippedDayReturnsItToTodoAndUnlocksPassWhenItWasOnlyResolvedDay() {
        val initial = TrainingWeekPass.initial()
        val skipped = requireNotNull(initial.skipDay(10L, days))
        assertTrue(skipped.pass.isLocked(days, hasActiveWorkout = false))

        // Blocked during active workout.
        assertEquals(skipped.pass, skipped.pass.restoreSkippedDay(10L, days, hasActiveWorkout = true))

        // Restoring non-skipped day is a no-op.
        assertEquals(skipped.pass, skipped.pass.restoreSkippedDay(20L, days))

        val restored = skipped.pass.restoreSkippedDay(10L, days)
        assertEquals(TrainingWeekDayStatus.TODO, restored.statusOf(10L))
        assertEquals(0, restored.resolvedCount(days))
        assertFalse(restored.isLocked(days, hasActiveWorkout = false))
    }

    @Test
    fun endingPassEarlyRequiresAtLeastOneResolvedDayAndProducesUndoSnapshot() {
        val fresh = TrainingWeekPass.initial()
        assertNull(fresh.endEarly(days, hasActiveWorkout = false))

        val midPass = fresh.selectVariant(TrainingWeekVariant.LIGHT, days)
            .completeDay(10L, days).pass
        assertNull(midPass.endEarly(days, hasActiveWorkout = true))

        val ended = requireNotNull(midPass.endEarly(days, hasActiveWorkout = false))
        assertTrue(ended.rolledOver)
        assertEquals(TrainingWeekVariant.HEAVY, ended.pass.variant)
        assertEquals(TrainingWeekVariant.HEAVY, ended.pass.proposedVariant)
        assertEquals(0, ended.pass.resolvedCount(days))

        val undone = restoreTrainingWeekPass(ended.undoSnapshot, days)
        assertEquals(midPass, undone)
        assertEquals(TrainingWeekVariant.LIGHT, undone.variant)
        assertEquals(TrainingWeekVariant.HEAVY, undone.proposedVariant)
        assertEquals(TrainingWeekDayStatus.COMPLETED, undone.statusOf(10L))
    }

    @Test
    fun reconcilingWithProgramEditHandlesAddedRemovedReplacedDaysAndAlternatingToggle() {
        val midPass = TrainingWeekPass.initial()
            .completeDay(10L, days).pass
            .let { requireNotNull(it.skipDay(20L, days)).pass }

        // 1. Adding a day keeps existing statuses and treats new day as TODO.
        val withAdded = midPass.reconcileWithProgram(dayIds = listOf(10L, 20L, 30L, 40L), alternatingWeeks = true)
        assertEquals(TrainingWeekVariant.HEAVY, withAdded.variant)
        assertEquals(TrainingWeekDayStatus.COMPLETED, withAdded.statusOf(10L))
        assertEquals(TrainingWeekDayStatus.SKIPPED, withAdded.statusOf(20L))
        assertEquals(TrainingWeekDayStatus.TODO, withAdded.statusOf(30L))
        assertEquals(TrainingWeekDayStatus.TODO, withAdded.statusOf(40L))

        // 2. Removing the only remaining TODO day (30L) silently closes pass and proposes opposite variant.
        val autoClosed = midPass.reconcileWithProgram(dayIds = listOf(10L, 20L), alternatingWeeks = true)
        assertEquals(TrainingWeekVariant.LIGHT, autoClosed.variant)
        assertEquals(TrainingWeekVariant.LIGHT, autoClosed.proposedVariant)
        assertEquals(0, autoClosed.resolvedCount(listOf(10L, 20L)))

        // 3. Replacing all resolved days (zero surviving resolved days) resets pass to 0/N unlocked.
        val replaced = midPass.reconcileWithProgram(dayIds = listOf(100L, 200L), alternatingWeeks = true)
        assertEquals(0, replaced.resolvedCount(listOf(100L, 200L)))
        assertFalse(replaced.isLocked(listOf(100L, 200L), hasActiveWorkout = false))
        assertNull(replaced.lastResolvedDayId)

        // 4. Editing a fresh 0/N pass preserves selected variant and proposed variant.
        val freshLight = TrainingWeekPass.initial().selectVariant(TrainingWeekVariant.LIGHT, days)
        val freshEdited = freshLight.reconcileWithProgram(dayIds = listOf(10L, 99L), alternatingWeeks = true)
        assertEquals(TrainingWeekVariant.LIGHT, freshEdited.variant)
        assertEquals(TrainingWeekVariant.HEAVY, freshEdited.proposedVariant)

        // 5. Turning alternatingWeeks off resets to initial 0/N HEAVY/HEAVY pass.
        val turnedOff = midPass.reconcileWithProgram(dayIds = days, alternatingWeeks = false)
        assertEquals(TrainingWeekPass.initial(), turnedOff)
    }

    @Test
    fun suggestsNextTodoDayWrappingAroundAndNonAlternatingNextDayAfterLastCompleted() {
        val fresh = TrainingWeekPass.initial()
        assertEquals(10L, suggestNextDayId(days, fresh))

        // Complete day 20 -> next TODO in order is 30.
        val after20 = fresh.completeDay(20L, days).pass
        assertEquals(30L, suggestNextDayId(days, after20))

        // Complete day 30 -> wraps around to day 10.
        val after30 = after20.completeDay(30L, days).pass
        assertEquals(10L, suggestNextDayId(days, after30))

        // Complete day 10 -> rolls over -> suggests first day 10.
        val rolled = after30.completeDay(10L, days).pass
        assertEquals(10L, suggestNextDayId(days, rolled))

        // Non-alternating helper wraps around program order.
        assertEquals(10L, suggestNextDayAfter(days, lastCompletedDayId = null))
        assertEquals(20L, suggestNextDayAfter(days, lastCompletedDayId = 10L))
        assertEquals(30L, suggestNextDayAfter(days, lastCompletedDayId = 20L))
        assertEquals(10L, suggestNextDayAfter(days, lastCompletedDayId = 30L))
        assertEquals(10L, suggestNextDayAfter(days, lastCompletedDayId = 999L))
        assertNull(suggestNextDayAfter(emptyList(), lastCompletedDayId = 10L))
    }

    @Test
    fun resolveEffectiveLightTargetRespectsManualOverrideAndFallsBackToCalculatedTarget() {
        val manual = resolveEffectiveLightTarget(
            type = ExerciseType.WEIGHT_AND_REPS,
            heavySets = 4,
            heavyGoal = ExerciseGoal.Repetitions(8, 12),
            lightWeekRule = LightWeekRule.EASIER_SETS,
            progressionEnabled = true,
            lightManualOverride = true,
            lightSets = 2,
            lightGoal = ExerciseGoal.Repetitions(10),
        )
        assertEquals(ResolvedExerciseTarget(sets = 2, goal = ExerciseGoal.Repetitions(10)), manual)

        val manualCleared = resolveEffectiveLightTarget(
            type = ExerciseType.WEIGHT_AND_REPS,
            heavySets = 4,
            heavyGoal = ExerciseGoal.Repetitions(8, 12),
            lightWeekRule = LightWeekRule.EASIER_SETS,
            progressionEnabled = true,
            lightManualOverride = true,
            lightSets = null,
            lightGoal = null,
        )
        assertEquals(ResolvedExerciseTarget(sets = null, goal = null), manualCleared)

        val fallbackAuto = resolveEffectiveLightTarget(
            type = ExerciseType.WEIGHT_AND_REPS,
            heavySets = 4,
            heavyGoal = ExerciseGoal.Repetitions(8, 12),
            lightWeekRule = LightWeekRule.EASIER_SETS,
            progressionEnabled = true,
            lightManualOverride = false,
            lightSets = null,
            lightGoal = null,
        )
        assertEquals(ResolvedExerciseTarget(sets = 4, goal = ExerciseGoal.Repetitions(6, 10)), fallbackAuto)

        val nonProgression = resolveEffectiveLightTarget(
            type = ExerciseType.WEIGHT_AND_REPS,
            heavySets = 3,
            heavyGoal = ExerciseGoal.Repetitions(12),
            lightWeekRule = LightWeekRule.FEWER_SETS,
            progressionEnabled = false,
            lightManualOverride = false,
            lightSets = null,
            lightGoal = null,
        )
        assertEquals(ResolvedExerciseTarget(sets = 3, goal = ExerciseGoal.Repetitions(12)), nonProgression)
    }

    @Test
    fun weekVariantConversionsAreTotalAndConsistent() {
        assertEquals(WeekVariant.HEAVY, TrainingWeekVariant.HEAVY.toWeekVariant())
        assertEquals(WeekVariant.LIGHT, TrainingWeekVariant.LIGHT.toWeekVariant())
        assertEquals(TrainingWeekVariant.HEAVY, WeekVariant.HEAVY.toTrainingWeekVariant())
        assertEquals(TrainingWeekVariant.LIGHT, WeekVariant.LIGHT.toTrainingWeekVariant())
        assertNull(WeekVariant.REGULAR.toTrainingWeekVariant())
        assertNotNull(TrainingWeekVariant.HEAVY.opposite())
        assertEquals(TrainingWeekVariant.LIGHT, TrainingWeekVariant.HEAVY.opposite())
        assertEquals(TrainingWeekVariant.HEAVY, TrainingWeekVariant.LIGHT.opposite())
    }
}
