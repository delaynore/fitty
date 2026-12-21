package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Test

class MuscleMapLoadTest {

    @Test
    fun `empty participation maps all 14 zones to NEUTRAL`() {
        val map = calculateMuscleMapLoad(emptyList())

        assertEquals(14, map.size)
        MuscleMapZone.entries.forEach { zone ->
            assertEquals(MuscleLoadLevel.NEUTRAL, map[zone])
        }
    }

    @Test
    fun `direct sets thresholds map to LOW, MODERATE, and HIGH`() {
        val sets = buildList {
            // 1 set -> LOW
            add(MuscleSetRecord(ExerciseType.REPS, MuscleMarkup(primary = setOf(MuscleId.BICEPS))))
            // 3 sets -> LOW
            repeat(3) {
                add(MuscleSetRecord(ExerciseType.REPS, MuscleMarkup(primary = setOf(MuscleId.TRICEPS))))
            }
            // 4 sets -> MODERATE
            repeat(4) {
                add(MuscleSetRecord(ExerciseType.REPS, MuscleMarkup(primary = setOf(MuscleId.CHEST))))
            }
            // 7 sets -> MODERATE
            repeat(7) {
                add(MuscleSetRecord(ExerciseType.REPS, MuscleMarkup(primary = setOf(MuscleId.QUADRICEPS))))
            }
            // 8 sets -> HIGH
            repeat(8) {
                add(MuscleSetRecord(ExerciseType.REPS, MuscleMarkup(primary = setOf(MuscleId.BACK))))
            }
        }

        val map = calculateMuscleMapLoad(sets)

        assertEquals(MuscleLoadLevel.LOW, map[MuscleMapZone.BICEPS])
        assertEquals(MuscleLoadLevel.LOW, map[MuscleMapZone.TRICEPS])
        assertEquals(MuscleLoadLevel.MODERATE, map[MuscleMapZone.CHEST])
        assertEquals(MuscleLoadLevel.MODERATE, map[MuscleMapZone.QUADRICEPS])
        assertEquals(MuscleLoadLevel.HIGH, map[MuscleMapZone.BACK])
        assertEquals(MuscleLoadLevel.NEUTRAL, map[MuscleMapZone.CALVES])
    }

    @Test
    fun `assisting only without direct sets maps to ASSISTING_ONLY`() {
        val sets = listOf(
            MuscleSetRecord(
                exerciseType = ExerciseType.REPS,
                markup = MuscleMarkup(
                    primary = setOf(MuscleId.CHEST),
                    assisting = setOf(MuscleId.TRICEPS, MuscleId.DELTOID_ANTERIOR),
                ),
            ),
        )

        val map = calculateMuscleMapLoad(sets)

        assertEquals(MuscleLoadLevel.LOW, map[MuscleMapZone.CHEST])
        assertEquals(MuscleLoadLevel.ASSISTING_ONLY, map[MuscleMapZone.TRICEPS])
        assertEquals(MuscleLoadLevel.ASSISTING_ONLY, map[MuscleMapZone.SHOULDERS])
    }

    @Test
    fun `sub-muscles map cleanly without leaking into BACK or dropping arm and hip muscles`() {
        val sets = listOf(
            MuscleSetRecord(
                exerciseType = ExerciseType.REPS,
                markup = MuscleMarkup(
                    primary = setOf(
                        MuscleId.ERECTOR_SPINAE,
                        MuscleId.TRAPEZIUS_UPPER,
                        MuscleId.ILIOPSOAS,
                        MuscleId.BRACHIALIS,
                    ),
                    assisting = setOf(
                        MuscleId.LOWER_BACK,
                        MuscleId.BRACHIORADIALIS,
                    ),
                ),
            ),
        )

        val map = calculateMuscleMapLoad(sets)

        assertEquals(MuscleLoadLevel.LOW, map[MuscleMapZone.LOWER_BACK])
        assertEquals(MuscleLoadLevel.LOW, map[MuscleMapZone.UPPER_TRAPS])
        assertEquals(MuscleLoadLevel.LOW, map[MuscleMapZone.HIP_FLEXORS])
        assertEquals(MuscleLoadLevel.LOW, map[MuscleMapZone.BICEPS])
        assertEquals(MuscleLoadLevel.ASSISTING_ONLY, map[MuscleMapZone.FOREARMS])
        assertEquals(MuscleLoadLevel.NEUTRAL, map[MuscleMapZone.BACK])
    }

    @Test
    fun `LOWER_BACK and TRAPEZIUS_UPPER do not double-count into BACK`() {
        val sets = listOf(
            MuscleSetRecord(
                exerciseType = ExerciseType.REPS,
                markup = MuscleMarkup(
                    primary = setOf(MuscleId.LOWER_BACK),
                    assisting = setOf(MuscleId.TRAPEZIUS_UPPER),
                ),
            ),
        )

        val map = calculateMuscleMapLoad(sets)

        assertEquals(MuscleLoadLevel.LOW, map[MuscleMapZone.LOWER_BACK])
        assertEquals(MuscleLoadLevel.ASSISTING_ONLY, map[MuscleMapZone.UPPER_TRAPS])
        assertEquals(MuscleLoadLevel.NEUTRAL, map[MuscleMapZone.BACK])
    }

    @Test
    fun `each of the 14 muscle map zones has a preferred facing`() {
        val frontZones = setOf(
            MuscleMapZone.ABS,
            MuscleMapZone.BICEPS,
            MuscleMapZone.CHEST,
            MuscleMapZone.FOREARMS,
            MuscleMapZone.HIP_FLEXORS,
            MuscleMapZone.QUADRICEPS,
            MuscleMapZone.SHOULDERS,
        )
        val backZones = setOf(
            MuscleMapZone.BACK,
            MuscleMapZone.CALVES,
            MuscleMapZone.GLUTES,
            MuscleMapZone.HAMSTRINGS,
            MuscleMapZone.LOWER_BACK,
            MuscleMapZone.TRICEPS,
            MuscleMapZone.UPPER_TRAPS,
        )

        assertEquals(14, frontZones.size + backZones.size)
        frontZones.forEach { zone ->
            assertEquals(MuscleMapFacing.FRONT, zone.preferredFacing)
        }
        backZones.forEach { zone ->
            assertEquals(MuscleMapFacing.BACK, zone.preferredFacing)
        }
    }
}
