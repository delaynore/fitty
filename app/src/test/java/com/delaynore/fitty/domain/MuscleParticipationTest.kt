package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MuscleParticipationTest {

    @Test
    fun `detailed label propagates upward to ancestors without leaking downward to children`() {
        val summary = calculateMuscleParticipation(
            listOf(
                MuscleSetRecord(
                    exerciseType = ExerciseType.WEIGHT_AND_REPS,
                    markup = MuscleMarkup(primary = setOf(MuscleId.DELTOID_POSTERIOR)),
                ),
            ),
        )

        assertEquals(MuscleParticipationCounts(primarySets = 1), summary.countForAnatomical(MuscleId.DELTOID_POSTERIOR))
        assertEquals(MuscleParticipationCounts(primarySets = 1), summary.countForAnatomical(MuscleId.DELTOID))
        assertEquals(MuscleParticipationCounts(primarySets = 1), summary.countForAnatomical(MuscleId.SHOULDERS))

        assertEquals(MuscleParticipationCounts(), summary.countForAnatomical(MuscleId.DELTOID_ANTERIOR))
        assertEquals(MuscleParticipationCounts(), summary.countForAnatomical(MuscleId.DELTOID_LATERAL))
        assertEquals(MuscleParticipationCounts(), summary.countForAnatomical(MuscleId.ROTATOR_CUFF))
    }

    @Test
    fun `general label does not propagate downward and records unspecified sets`() {
        val summary = calculateMuscleParticipation(
            listOf(
                MuscleSetRecord(
                    exerciseType = ExerciseType.WEIGHT_AND_REPS,
                    markup = MuscleMarkup(primary = setOf(MuscleId.SHOULDERS)),
                ),
            ),
        )

        assertEquals(
            MuscleParticipationCounts(primarySets = 1, unspecifiedPrimarySets = 1),
            summary.countForAnatomical(MuscleId.SHOULDERS),
        )
        assertEquals(MuscleParticipationCounts(), summary.countForAnatomical(MuscleId.DELTOID))
        assertEquals(MuscleParticipationCounts(), summary.countForAnatomical(MuscleId.DELTOID_ANTERIOR))
    }

    @Test
    fun `primary takes priority over assisting and deduplicates across nested branches`() {
        val summary = calculateMuscleParticipation(
            listOf(
                MuscleSetRecord(
                    exerciseType = ExerciseType.WEIGHT_AND_REPS,
                    markup = MuscleMarkup(
                        primary = setOf(MuscleId.LATISSIMUS_DORSI, MuscleId.RHOMBOIDS),
                        assisting = setOf(MuscleId.LOWER_BACK, MuscleId.BICEPS),
                    ),
                ),
                MuscleSetRecord(
                    exerciseType = ExerciseType.WEIGHT_AND_REPS,
                    markup = MuscleMarkup(
                        primary = setOf(MuscleId.TRICEPS),
                        assisting = setOf(MuscleId.BICEPS),
                    ),
                ),
            ),
        )

        // Back receives 1 primary set (not 2 primary, not 1 primary + 1 assisting)
        assertEquals(MuscleParticipationCounts(primarySets = 1), summary.countForAnatomical(MuscleId.BACK))
        assertEquals(MuscleParticipationCounts(primarySets = 1), summary.countForAnatomical(MuscleId.LATISSIMUS_DORSI))
        assertEquals(MuscleParticipationCounts(primarySets = 1), summary.countForAnatomical(MuscleId.RHOMBOIDS))
        assertEquals(MuscleParticipationCounts(assistingSets = 1), summary.countForAnatomical(MuscleId.LOWER_BACK))

        // Arms receives 1 primary (from triceps) and 1 assisting (from first set's biceps)
        assertEquals(
            MuscleParticipationCounts(primarySets = 1, assistingSets = 1),
            summary.countForAnatomical(MuscleId.ARMS),
        )
        assertEquals(
            MuscleParticipationCounts(primarySets = 1, unspecifiedPrimarySets = 1),
            summary.countForAnatomical(MuscleId.TRICEPS),
        )
        assertEquals(
            MuscleParticipationCounts(assistingSets = 2, unspecifiedAssistingSets = 2),
            summary.countForAnatomical(MuscleId.BICEPS),
        )
    }

    @Test
    fun `unspecified tracks sets with general label and no more specific label of the same role`() {
        val summary = calculateMuscleParticipation(
            listOf(
                // Primary BACK + Primary LATISSIMUS_DORSI -> BACK is specified
                MuscleSetRecord(
                    exerciseType = ExerciseType.WEIGHT_AND_REPS,
                    markup = MuscleMarkup(primary = setOf(MuscleId.BACK, MuscleId.LATISSIMUS_DORSI)),
                ),
                // Primary BACK + Assisting LOWER_BACK -> BACK primary is unspecified, LOWER_BACK gets assisting
                MuscleSetRecord(
                    exerciseType = ExerciseType.WEIGHT_AND_REPS,
                    markup = MuscleMarkup(
                        primary = setOf(MuscleId.BACK),
                        assisting = setOf(MuscleId.LOWER_BACK),
                    ),
                ),
                // Assisting BACK + Assisting LOWER_BACK -> BACK assisting is specified
                MuscleSetRecord(
                    exerciseType = ExerciseType.WEIGHT_AND_REPS,
                    markup = MuscleMarkup(assisting = setOf(MuscleId.BACK, MuscleId.LOWER_BACK)),
                ),
                // Assisting CHEST alone -> CHEST assisting is unspecified
                MuscleSetRecord(
                    exerciseType = ExerciseType.REPS,
                    markup = MuscleMarkup(assisting = setOf(MuscleId.CHEST)),
                ),
            ),
        )

        assertEquals(
            MuscleParticipationCounts(
                primarySets = 2,
                assistingSets = 1,
                unspecifiedPrimarySets = 1,
                unspecifiedAssistingSets = 0,
            ),
            summary.countForAnatomical(MuscleId.BACK),
        )
        assertEquals(
            MuscleParticipationCounts(primarySets = 1),
            summary.countForAnatomical(MuscleId.LATISSIMUS_DORSI),
        )
        assertEquals(
            MuscleParticipationCounts(assistingSets = 2),
            summary.countForAnatomical(MuscleId.LOWER_BACK),
        )
        assertEquals(
            MuscleParticipationCounts(assistingSets = 1, unspecifiedAssistingSets = 1),
            summary.countForAnatomical(MuscleId.CHEST),
        )
    }

    @Test
    fun `functional groups count only explicit links and shared nodes work in both views`() {
        val summary = calculateMuscleParticipation(
            listOf(
                // Rectus femoris does NOT implicitly count as Hip Flexors
                MuscleSetRecord(
                    exerciseType = ExerciseType.WEIGHT_AND_REPS,
                    markup = MuscleMarkup(primary = setOf(MuscleId.RECTUS_FEMORIS)),
                ),
                // Explicit functional-only group does NOT roll up to anatomical thigh and is not unmarked
                MuscleSetRecord(
                    exerciseType = ExerciseType.REPS,
                    markup = MuscleMarkup(primary = setOf(MuscleId.HIP_FLEXORS)),
                ),
                // Shared anatomical + functional group counts in both views
                MuscleSetRecord(
                    exerciseType = ExerciseType.WEIGHT_AND_REPS,
                    markup = MuscleMarkup(assisting = setOf(MuscleId.ROTATOR_CUFF)),
                ),
            ),
        )

        assertEquals(0, summary.unmarkedSets)
        assertEquals(MuscleParticipationCounts(primarySets = 1), summary.countForAnatomical(MuscleId.THIGH))
        assertEquals(MuscleParticipationCounts(primarySets = 1), summary.countForAnatomical(MuscleId.RECTUS_FEMORIS))
        assertEquals(MuscleParticipationCounts(primarySets = 1), summary.countForFunctionalGroup(MuscleId.HIP_FLEXORS))
        assertEquals(MuscleParticipationCounts(assistingSets = 1), summary.countForAnatomical(MuscleId.ROTATOR_CUFF))
        assertEquals(MuscleParticipationCounts(assistingSets = 1), summary.countForAnatomical(MuscleId.SHOULDERS))
        assertEquals(MuscleParticipationCounts(assistingSets = 1), summary.countForFunctionalGroup(MuscleId.ROTATOR_CUFF))
    }

    @Test
    fun `chest accents aggregate separately and follow effective chest role`() {
        val summary = calculateMuscleParticipation(
            listOf(
                MuscleSetRecord(
                    exerciseType = ExerciseType.WEIGHT_AND_REPS,
                    markup = MuscleMarkup(
                        primary = setOf(MuscleId.CHEST),
                        chestAccents = setOf(ChestAccent.LOWER),
                    ),
                ),
                MuscleSetRecord(
                    exerciseType = ExerciseType.WEIGHT_AND_REPS,
                    markup = MuscleMarkup(
                        primary = setOf(MuscleId.DELTOID_ANTERIOR),
                        assisting = setOf(MuscleId.CHEST),
                        chestAccents = setOf(ChestAccent.UPPER),
                    ),
                ),
            ),
        )

        assertEquals(
            MuscleParticipationCounts(
                primarySets = 1,
                assistingSets = 1,
                unspecifiedPrimarySets = 1,
                unspecifiedAssistingSets = 1,
            ),
            summary.countForAnatomical(MuscleId.CHEST),
        )
        assertEquals(MuscleParticipationCounts(primarySets = 1), summary.countForChestAccent(ChestAccent.LOWER))
        assertEquals(MuscleParticipationCounts(assistingSets = 1), summary.countForChestAccent(ChestAccent.UPPER))
        assertEquals(MuscleParticipationCounts(), summary.countForChestAccent(ChestAccent.MIDDLE))
        assertEquals(MuscleParticipationCounts(), summary.countForAnatomical(MuscleId.PECTORALIS_MAJOR_CLAVICULAR))
    }

    @Test
    fun `markup validates role exclusivity and chest requirement for chest accents`() {
        assertThrows(IllegalArgumentException::class.java) {
            MuscleMarkup(
                primary = setOf(MuscleId.CHEST),
                assisting = setOf(MuscleId.CHEST),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            MuscleMarkup(
                primary = setOf(MuscleId.BACK),
                chestAccents = setOf(ChestAccent.UPPER),
            )
        }
    }

    @Test
    fun `unmarked strength sets go to unmarkedSets while Distance sets are excluded from muscle counters`() {
        val summary = calculateMuscleParticipation(
            listOf(
                MuscleSetRecord(
                    exerciseType = ExerciseType.WEIGHT_AND_REPS,
                    markup = MuscleMarkup.EMPTY,
                ),
                MuscleSetRecord(
                    exerciseType = ExerciseType.DURATION,
                    markup = MuscleMarkup.EMPTY,
                ),
                MuscleSetRecord(
                    exerciseType = ExerciseType.DISTANCE,
                    markup = MuscleMarkup.EMPTY,
                ),
                MuscleSetRecord(
                    exerciseType = ExerciseType.DISTANCE,
                    markup = MuscleMarkup(
                        primary = setOf(MuscleId.QUADRICEPS, MuscleId.CHEST),
                        assisting = setOf(MuscleId.CORE),
                        chestAccents = setOf(ChestAccent.MIDDLE),
                    ),
                ),
            ),
        )

        assertEquals(2, summary.totalStrengthSets)
        assertEquals(2, summary.unmarkedSets)
        assertEquals(2, summary.excludedDistanceSets)
        assertEquals(MuscleParticipationCounts(), summary.countForAnatomical(MuscleId.QUADRICEPS))
        assertEquals(MuscleParticipationCounts(), summary.countForAnatomical(MuscleId.CHEST))
        assertEquals(MuscleParticipationCounts(), summary.countForFunctionalGroup(MuscleId.CORE))
        assertEquals(MuscleParticipationCounts(), summary.countForChestAccent(ChestAccent.MIDDLE))
    }

    @Test
    fun `worked week scenario from spec 261 matches expected counts across all views`() {
        val sets = buildList {
            repeat(4) {
                add(
                    MuscleSetRecord(
                        exerciseType = ExerciseType.WEIGHT_AND_REPS,
                        markup = MuscleMarkup(
                            primary = setOf(MuscleId.CHEST),
                            assisting = setOf(MuscleId.TRICEPS, MuscleId.DELTOID_ANTERIOR),
                        ),
                    ),
                )
            }
            repeat(3) {
                add(
                    MuscleSetRecord(
                        exerciseType = ExerciseType.WEIGHT_AND_REPS,
                        markup = MuscleMarkup(
                            primary = setOf(MuscleId.TRICEPS),
                            assisting = setOf(MuscleId.CHEST, MuscleId.DELTOID_ANTERIOR),
                        ),
                    ),
                )
            }
            repeat(3) {
                add(
                    MuscleSetRecord(
                        exerciseType = ExerciseType.WEIGHT_AND_REPS,
                        markup = MuscleMarkup(
                            primary = setOf(MuscleId.CHEST),
                            assisting = setOf(MuscleId.TRICEPS, MuscleId.DELTOID_ANTERIOR),
                            chestAccents = setOf(ChestAccent.LOWER),
                        ),
                    ),
                )
            }
            repeat(4) {
                add(
                    MuscleSetRecord(
                        exerciseType = ExerciseType.WEIGHT_AND_REPS,
                        markup = MuscleMarkup(
                            primary = setOf(MuscleId.LATISSIMUS_DORSI, MuscleId.RHOMBOIDS),
                            assisting = setOf(MuscleId.LOWER_BACK, MuscleId.BICEPS),
                        ),
                    ),
                )
            }
            repeat(3) {
                add(
                    MuscleSetRecord(
                        exerciseType = ExerciseType.WEIGHT_AND_REPS,
                        markup = MuscleMarkup(primary = setOf(MuscleId.RECTUS_FEMORIS)),
                    ),
                )
            }
            repeat(3) {
                add(
                    MuscleSetRecord(
                        exerciseType = ExerciseType.REPS,
                        markup = MuscleMarkup(
                            primary = setOf(MuscleId.CHEST),
                            assisting = setOf(MuscleId.TRICEPS),
                        ),
                    ),
                )
            }
            repeat(3) {
                add(
                    MuscleSetRecord(
                        exerciseType = ExerciseType.DURATION,
                        markup = MuscleMarkup(primary = setOf(MuscleId.ABS, MuscleId.CORE)),
                    ),
                )
            }
            add(
                MuscleSetRecord(
                    exerciseType = ExerciseType.DISTANCE,
                    markup = MuscleMarkup.EMPTY,
                ),
            )
        }

        val summary = calculateMuscleParticipation(sets)

        assertEquals(23, summary.totalStrengthSets)
        assertEquals(0, summary.unmarkedSets)
        assertEquals(1, summary.excludedDistanceSets)

        assertEquals(
            MuscleParticipationCounts(
                primarySets = 10,
                assistingSets = 3,
                unspecifiedPrimarySets = 10,
                unspecifiedAssistingSets = 3,
            ),
            summary.countForAnatomical(MuscleId.CHEST),
        )
        assertEquals(MuscleParticipationCounts(primarySets = 3), summary.countForChestAccent(ChestAccent.LOWER))

        assertEquals(MuscleParticipationCounts(assistingSets = 10), summary.countForAnatomical(MuscleId.SHOULDERS))
        assertEquals(MuscleParticipationCounts(assistingSets = 10), summary.countForAnatomical(MuscleId.DELTOID))
        assertEquals(MuscleParticipationCounts(assistingSets = 10), summary.countForAnatomical(MuscleId.DELTOID_ANTERIOR))

        assertEquals(MuscleParticipationCounts(primarySets = 3, assistingSets = 14), summary.countForAnatomical(MuscleId.ARMS))
        assertEquals(
            MuscleParticipationCounts(
                primarySets = 3,
                assistingSets = 10,
                unspecifiedPrimarySets = 3,
                unspecifiedAssistingSets = 10,
            ),
            summary.countForAnatomical(MuscleId.TRICEPS),
        )
        assertEquals(
            MuscleParticipationCounts(assistingSets = 4, unspecifiedAssistingSets = 4),
            summary.countForAnatomical(MuscleId.BICEPS),
        )

        assertEquals(MuscleParticipationCounts(primarySets = 4), summary.countForAnatomical(MuscleId.BACK))
        assertEquals(MuscleParticipationCounts(primarySets = 4), summary.countForAnatomical(MuscleId.LATISSIMUS_DORSI))
        assertEquals(MuscleParticipationCounts(primarySets = 4), summary.countForAnatomical(MuscleId.RHOMBOIDS))
        assertEquals(MuscleParticipationCounts(assistingSets = 4), summary.countForAnatomical(MuscleId.LOWER_BACK))

        assertEquals(MuscleParticipationCounts(primarySets = 3), summary.countForAnatomical(MuscleId.THIGH))
        assertEquals(MuscleParticipationCounts(primarySets = 3), summary.countForAnatomical(MuscleId.QUADRICEPS))
        assertEquals(MuscleParticipationCounts(primarySets = 3), summary.countForAnatomical(MuscleId.RECTUS_FEMORIS))
        assertEquals(MuscleParticipationCounts(), summary.countForFunctionalGroup(MuscleId.HIP_FLEXORS))

        assertEquals(
            MuscleParticipationCounts(primarySets = 3, unspecifiedPrimarySets = 3),
            summary.countForAnatomical(MuscleId.ABS),
        )
        assertEquals(MuscleParticipationCounts(primarySets = 3), summary.countForFunctionalGroup(MuscleId.CORE))
    }
}
