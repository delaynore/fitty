package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.Equipment

internal fun toggleEquipmentSelection(
    current: Set<Equipment>,
    toggled: Equipment,
): Set<Equipment> = when {
    toggled in current -> current - toggled
    toggled == Equipment.NONE -> setOf(Equipment.NONE)
    else -> current - Equipment.NONE + toggled
}

internal fun normalizeEquipmentSelection(selected: Set<Equipment>): Set<Equipment> =
    if (Equipment.NONE in selected && selected.size > 1) {
        selected - Equipment.NONE
    } else {
        selected
    }
