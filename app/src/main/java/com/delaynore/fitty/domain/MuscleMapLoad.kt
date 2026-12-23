package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType

internal enum class MuscleMapFacing {
    FRONT,
    BACK,
}

internal enum class MuscleMapZone(
    val gltfNodeName: String,
    val preferredFacing: MuscleMapFacing,
) {
    ABS("ABS", MuscleMapFacing.FRONT),
    BACK("BACK", MuscleMapFacing.BACK),
    BICEPS("BICEPS", MuscleMapFacing.FRONT),
    CALVES("CALVES", MuscleMapFacing.BACK),
    CHEST("CHEST", MuscleMapFacing.FRONT),
    FOREARMS("FOREARMS", MuscleMapFacing.FRONT),
    GLUTES("GLUTES", MuscleMapFacing.BACK),
    HAMSTRINGS("HAMSTRINGS", MuscleMapFacing.BACK),
    HIP_FLEXORS("HIP_FLEXORS", MuscleMapFacing.FRONT),
    LOWER_BACK("LOWER_BACK", MuscleMapFacing.BACK),
    QUADRICEPS("QUADRICEPS", MuscleMapFacing.FRONT),
    SHOULDERS("SHOULDERS", MuscleMapFacing.FRONT),
    TRICEPS("TRICEPS", MuscleMapFacing.BACK),
    UPPER_TRAPS("UPPER_TRAPS", MuscleMapFacing.BACK),
}

internal enum class MuscleLoadLevel {
    NEUTRAL,
    LOW,
    MODERATE,
    HIGH,
    ASSISTING_ONLY,
}

internal data class MuscleMapZoneParticipation(
    val primaryZones: Set<MuscleMapZone>,
    val assistingZones: Set<MuscleMapZone>,
)

internal fun MuscleMapZone.toMuscleId(): MuscleId = when (this) {
    MuscleMapZone.ABS -> MuscleId.ABS
    MuscleMapZone.BACK -> MuscleId.BACK
    MuscleMapZone.BICEPS -> MuscleId.BICEPS
    MuscleMapZone.CALVES -> MuscleId.CALVES
    MuscleMapZone.CHEST -> MuscleId.CHEST
    MuscleMapZone.FOREARMS -> MuscleId.FOREARMS
    MuscleMapZone.GLUTES -> MuscleId.GLUTES
    MuscleMapZone.HAMSTRINGS -> MuscleId.HAMSTRINGS
    MuscleMapZone.HIP_FLEXORS -> MuscleId.HIP_FLEXORS
    MuscleMapZone.LOWER_BACK -> MuscleId.LOWER_BACK
    MuscleMapZone.QUADRICEPS -> MuscleId.QUADRICEPS
    MuscleMapZone.SHOULDERS -> MuscleId.SHOULDERS
    MuscleMapZone.TRICEPS -> MuscleId.TRICEPS
    MuscleMapZone.UPPER_TRAPS -> MuscleId.TRAPEZIUS_UPPER
}

internal fun MuscleMapZone.russianLabel(): String = when (this) {
    MuscleMapZone.ABS -> "Пресс"
    MuscleMapZone.BACK -> "Спина"
    MuscleMapZone.BICEPS -> "Бицепсы"
    MuscleMapZone.CALVES -> "Икры"
    MuscleMapZone.CHEST -> "Грудь"
    MuscleMapZone.FOREARMS -> "Предплечья"
    MuscleMapZone.GLUTES -> "Ягодицы"
    MuscleMapZone.HAMSTRINGS -> "Задняя поверхность бедра"
    MuscleMapZone.HIP_FLEXORS -> "Сгибатели бедра"
    MuscleMapZone.LOWER_BACK -> "Поясница"
    MuscleMapZone.QUADRICEPS -> "Квадрицепсы"
    MuscleMapZone.SHOULDERS -> "Плечи"
    MuscleMapZone.TRICEPS -> "Трицепсы"
    MuscleMapZone.UPPER_TRAPS -> "Верх трапеции"
}

internal fun MuscleId.toMuscleMapZone(): MuscleMapZone? = when (this) {
    MuscleId.CHEST,
    MuscleId.PECTORALIS_MAJOR,
    MuscleId.PECTORALIS_MAJOR_CLAVICULAR,
    MuscleId.PECTORALIS_MAJOR_STERNOCOSTAL,
    MuscleId.PECTORALIS_MINOR,
    -> MuscleMapZone.CHEST

    MuscleId.SHOULDERS,
    MuscleId.DELTOID,
    MuscleId.DELTOID_ANTERIOR,
    MuscleId.DELTOID_LATERAL,
    MuscleId.DELTOID_POSTERIOR,
    MuscleId.ROTATOR_CUFF,
    -> MuscleMapZone.SHOULDERS

    MuscleId.TRAPEZIUS_UPPER -> MuscleMapZone.UPPER_TRAPS

    MuscleId.LOWER_BACK,
    MuscleId.ERECTOR_SPINAE,
    -> MuscleMapZone.LOWER_BACK

    MuscleId.BACK,
    MuscleId.LATISSIMUS_DORSI,
    MuscleId.TRAPEZIUS,
    MuscleId.TRAPEZIUS_MIDDLE,
    MuscleId.TRAPEZIUS_LOWER,
    MuscleId.RHOMBOIDS,
    MuscleId.TERES_MAJOR,
    -> MuscleMapZone.BACK

    MuscleId.BICEPS,
    MuscleId.BICEPS_LONG_HEAD,
    MuscleId.BICEPS_SHORT_HEAD,
    MuscleId.BRACHIALIS,
    -> MuscleMapZone.BICEPS

    MuscleId.TRICEPS,
    MuscleId.TRICEPS_LONG_HEAD,
    MuscleId.TRICEPS_LATERAL_HEAD,
    MuscleId.TRICEPS_MEDIAL_HEAD,
    -> MuscleMapZone.TRICEPS

    MuscleId.FOREARMS,
    MuscleId.WRIST_FLEXORS,
    MuscleId.WRIST_EXTENSORS,
    MuscleId.BRACHIORADIALIS,
    -> MuscleMapZone.FOREARMS

    MuscleId.ABS,
    MuscleId.RECTUS_ABDOMINIS,
    MuscleId.OBLIQUES,
    MuscleId.EXTERNAL_OBLIQUES,
    MuscleId.INTERNAL_OBLIQUES,
    MuscleId.TRANSVERSUS_ABDOMINIS,
    -> MuscleMapZone.ABS

    MuscleId.GLUTES,
    MuscleId.GLUTEUS_MAXIMUS,
    MuscleId.GLUTEUS_MEDIUS,
    MuscleId.GLUTEUS_MINIMUS,
    -> MuscleMapZone.GLUTES

    MuscleId.QUADRICEPS,
    MuscleId.RECTUS_FEMORIS,
    MuscleId.VASTUS_LATERALIS,
    MuscleId.VASTUS_MEDIALIS,
    MuscleId.VASTUS_INTERMEDIUS,
    -> MuscleMapZone.QUADRICEPS

    MuscleId.HAMSTRINGS,
    MuscleId.BICEPS_FEMORIS,
    MuscleId.SEMITENDINOSUS,
    MuscleId.SEMIMEMBRANOSUS,
    -> MuscleMapZone.HAMSTRINGS

    MuscleId.HIP_FLEXORS,
    MuscleId.ILIOPSOAS,
    -> MuscleMapZone.HIP_FLEXORS

    MuscleId.CALVES,
    MuscleId.GASTROCNEMIUS,
    MuscleId.SOLEUS,
    -> MuscleMapZone.CALVES

    MuscleId.ARMS,
    MuscleId.THIGH,
    MuscleId.HIP_ADDUCTORS,
    MuscleId.LOWER_LEG,
    MuscleId.TIBIALIS_ANTERIOR,
    MuscleId.NECK,
    MuscleId.NECK_FLEXORS,
    MuscleId.NECK_EXTENSORS,
    MuscleId.NECK_LATERAL_FLEXORS,
    MuscleId.CORE,
    MuscleId.HIP_EXTENSORS,
    MuscleId.HIP_ABDUCTORS,
    MuscleId.ELBOW_FLEXORS,
    MuscleId.ELBOW_EXTENSORS,
    -> null
}

internal fun mapMarkupToMuscleMapZones(markup: MuscleMarkup): MuscleMapZoneParticipation {
    val primaryZones = markup.primary.mapNotNullTo(linkedSetOf(), MuscleId::toMuscleMapZone)
    val assistingZones = markup.assisting.mapNotNullTo(linkedSetOf(), MuscleId::toMuscleMapZone)
    assistingZones.removeAll(primaryZones)
    return MuscleMapZoneParticipation(
        primaryZones = primaryZones,
        assistingZones = assistingZones,
    )
}

internal fun calculateMuscleMapLoad(
    sets: Iterable<MuscleSetRecord>,
): Map<MuscleMapZone, MuscleLoadLevel> {
    val primaryCounts = mutableMapOf<MuscleMapZone, Int>()
    val assistingCounts = mutableMapOf<MuscleMapZone, Int>()
    for (set in sets) {
        if (set.exerciseType == ExerciseType.DISTANCE || set.markup.isEmpty) continue
        val participation = mapMarkupToMuscleMapZones(set.markup)
        for (zone in participation.primaryZones) {
            primaryCounts[zone] = (primaryCounts[zone] ?: 0) + 1
        }
        for (zone in participation.assistingZones) {
            assistingCounts[zone] = (assistingCounts[zone] ?: 0) + 1
        }
    }
    return MuscleMapZone.entries.associateWith { zone ->
        classifyMuscleLoadLevel(
            MuscleParticipationCounts(
                primarySets = primaryCounts[zone] ?: 0,
                assistingSets = assistingCounts[zone] ?: 0,
            ),
        )
    }
}

internal fun MuscleMapRatingSummary.toZoneLoads(): Map<MuscleMapZone, MuscleLoadLevel> {
    val byZone = entries.associateBy(MuscleMapRatingEntry::zone)
    return MuscleMapZone.entries.associateWith { zone ->
        byZone[zone]?.loadLevel ?: MuscleLoadLevel.NEUTRAL
    }
}

internal fun classifyMuscleLoadLevel(counts: MuscleParticipationCounts): MuscleLoadLevel = when {
    counts.primarySets >= 8 -> MuscleLoadLevel.HIGH
    counts.primarySets >= 4 -> MuscleLoadLevel.MODERATE
    counts.primarySets >= 1 -> MuscleLoadLevel.LOW
    counts.assistingSets > 0 -> MuscleLoadLevel.ASSISTING_ONLY
    else -> MuscleLoadLevel.NEUTRAL
}
