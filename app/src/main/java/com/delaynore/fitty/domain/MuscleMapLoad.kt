package com.delaynore.fitty.domain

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

internal fun calculateMuscleMapLoad(
    summary: MuscleParticipationSummary,
): Map<MuscleMapZone, MuscleLoadLevel> = MuscleMapZone.entries.associateWith { zone ->
    val counts = when (zone) {
        MuscleMapZone.ABS -> summary.countForAnatomical(MuscleId.ABS)
        MuscleMapZone.BACK -> summary.countForAnatomical(MuscleId.BACK)
        MuscleMapZone.BICEPS -> summary.countForAnatomical(MuscleId.BICEPS)
        MuscleMapZone.CALVES -> summary.countForAnatomical(MuscleId.CALVES)
        MuscleMapZone.CHEST -> summary.countForAnatomical(MuscleId.CHEST)
        MuscleMapZone.FOREARMS -> summary.countForAnatomical(MuscleId.FOREARMS)
        MuscleMapZone.GLUTES -> summary.countForAnatomical(MuscleId.GLUTES)
        MuscleMapZone.HAMSTRINGS -> summary.countForAnatomical(MuscleId.HAMSTRINGS)
        MuscleMapZone.HIP_FLEXORS -> summary.countForFunctionalGroup(MuscleId.HIP_FLEXORS)
        MuscleMapZone.LOWER_BACK -> summary.countForAnatomical(MuscleId.LOWER_BACK)
        MuscleMapZone.QUADRICEPS -> summary.countForAnatomical(MuscleId.QUADRICEPS)
        MuscleMapZone.SHOULDERS -> summary.countForAnatomical(MuscleId.SHOULDERS)
        MuscleMapZone.TRICEPS -> summary.countForAnatomical(MuscleId.TRICEPS)
        MuscleMapZone.UPPER_TRAPS -> summary.countForAnatomical(MuscleId.TRAPEZIUS_UPPER)
    }
    classifyMuscleLoadLevel(counts)
}

internal fun classifyMuscleLoadLevel(counts: MuscleParticipationCounts): MuscleLoadLevel = when {
    counts.primarySets >= 8 -> MuscleLoadLevel.HIGH
    counts.primarySets >= 4 -> MuscleLoadLevel.MODERATE
    counts.primarySets >= 1 -> MuscleLoadLevel.LOW
    counts.assistingSets > 0 -> MuscleLoadLevel.ASSISTING_ONLY
    else -> MuscleLoadLevel.NEUTRAL
}
