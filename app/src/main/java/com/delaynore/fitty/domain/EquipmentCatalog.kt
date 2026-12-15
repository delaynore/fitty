package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType

internal enum class EquipmentGroup(val label: String) {
    FREE_WEIGHTS("Свободные веса"),
    MACHINES("Тренажёры"),
    SUPPORTS("Опоры"),
    ELASTIC_RESISTANCE("Эластическое сопротивление"),
    ACCESSORIES("Аксессуары"),
}

internal enum class EquipmentKind(
    val id: String,
    val label: String,
    val group: EquipmentGroup,
) {
    BARBELL("barbell", "Штанга", EquipmentGroup.FREE_WEIGHTS),
    DUMBBELLS("dumbbells", "Гантели", EquipmentGroup.FREE_WEIGHTS),
    KETTLEBELL("kettlebell", "Гиря", EquipmentGroup.FREE_WEIGHTS),
    PLATES("plates", "Блины", EquipmentGroup.FREE_WEIGHTS),
    MACHINE("machine", "Тренажёр", EquipmentGroup.MACHINES),
    CABLE("cable", "Блочный тренажёр", EquipmentGroup.MACHINES),
    SMITH_MACHINE("smith_machine", "Тренажёр Смита", EquipmentGroup.MACHINES),
    GRAVITRON("gravitron", "Гравитрон", EquipmentGroup.MACHINES),
    BENCH("bench", "Скамья", EquipmentGroup.SUPPORTS),
    RACK("rack", "Стойка", EquipmentGroup.SUPPORTS),
    PULL_UP_BAR("pull_up_bar", "Турник", EquipmentGroup.SUPPORTS),
    DIP_BARS("dip_bars", "Брусья", EquipmentGroup.SUPPORTS),
    BAND("band", "Резинка", EquipmentGroup.ELASTIC_RESISTANCE),
    WEIGHT_BELT("weight_belt", "Пояс для отягощений", EquipmentGroup.ACCESSORIES),
    LIFTING_BELT("lifting_belt", "Атлетический пояс", EquipmentGroup.ACCESSORIES),
    STRAPS("straps", "Лямки", EquipmentGroup.ACCESSORIES),
}

internal sealed interface PrimaryEquipment {
    data class Specific(val equipment: EquipmentKind) : PrimaryEquipment
    data object EquipmentFree : PrimaryEquipment
    data object Unspecified : PrimaryEquipment
}

internal enum class EquipmentRequirement {
    REQUIRED,
    OPTIONAL,
}

internal data class AdditionalEquipment(
    val equipment: EquipmentKind,
    val requirement: EquipmentRequirement,
) {
    val isRequired: Boolean get() = requirement == EquipmentRequirement.REQUIRED
    val isOptional: Boolean get() = requirement == EquipmentRequirement.OPTIONAL
}

internal fun isPrimaryEquipmentAllowed(
    exerciseType: ExerciseType,
    primary: PrimaryEquipment,
): Boolean = when (primary) {
    PrimaryEquipment.EquipmentFree -> exerciseType != ExerciseType.WEIGHT_AND_REPS
    PrimaryEquipment.Unspecified, is PrimaryEquipment.Specific -> true
}

internal fun isEquipmentAvailable(
    primary: PrimaryEquipment,
    additional: Collection<AdditionalEquipment>,
    availableEquipment: Set<EquipmentKind>,
): Boolean = when (primary) {
    PrimaryEquipment.EquipmentFree -> true
    PrimaryEquipment.Unspecified -> false
    is PrimaryEquipment.Specific -> {
        primary.equipment in availableEquipment &&
            additional
                .filter { it.isRequired }
                .all { it.equipment in availableEquipment }
    }
}

internal fun excludePrimaryFromAdditional(
    primary: PrimaryEquipment,
    additional: Set<AdditionalEquipment>,
): Set<AdditionalEquipment> = when (primary) {
    PrimaryEquipment.EquipmentFree -> emptySet()
    PrimaryEquipment.Unspecified -> additional
    is PrimaryEquipment.Specific -> additional.filterTo(LinkedHashSet()) { it.equipment != primary.equipment }
}
