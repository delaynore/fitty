package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.Equipment
import org.junit.Assert.assertEquals
import org.junit.Test

class EquipmentSelectionTest {

    @Test
    fun `toggling NONE clears concrete equipment and toggling it again clears selection`() {
        val withBarbellAndBench = setOf(Equipment.BARBELL, Equipment.BENCH)
        val noneOnly = toggleEquipmentSelection(withBarbellAndBench, Equipment.NONE)
        assertEquals(setOf(Equipment.NONE), noneOnly)

        val cleared = toggleEquipmentSelection(noneOnly, Equipment.NONE)
        assertEquals(emptySet<Equipment>(), cleared)
    }

    @Test
    fun `toggling concrete equipment removes NONE and supports multi-select`() {
        val afterDumbbell = toggleEquipmentSelection(setOf(Equipment.NONE), Equipment.DUMBBELLS)
        assertEquals(setOf(Equipment.DUMBBELLS), afterDumbbell)

        val afterBench = toggleEquipmentSelection(afterDumbbell, Equipment.BENCH)
        assertEquals(setOf(Equipment.DUMBBELLS, Equipment.BENCH), afterBench)

        val afterUncheck = toggleEquipmentSelection(afterBench, Equipment.DUMBBELLS)
        assertEquals(setOf(Equipment.BENCH), afterUncheck)
    }

    @Test
    fun `normalizeEquipmentSelection strips NONE when combined with concrete equipment`() {
        assertEquals(emptySet<Equipment>(), normalizeEquipmentSelection(emptySet()))
        assertEquals(setOf(Equipment.NONE), normalizeEquipmentSelection(setOf(Equipment.NONE)))
        assertEquals(
            setOf(Equipment.BARBELL, Equipment.BENCH),
            normalizeEquipmentSelection(setOf(Equipment.NONE, Equipment.BARBELL, Equipment.BENCH)),
        )
        assertEquals(
            setOf(Equipment.DUMBBELLS),
            normalizeEquipmentSelection(setOf(Equipment.DUMBBELLS)),
        )
    }
}
