package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType

internal data class MuscleMarkup(
    val primary: Set<MuscleId> = emptySet(),
    val assisting: Set<MuscleId> = emptySet(),
    val chestAccents: Set<ChestAccent> = emptySet(),
) {
    init {
        val overlap = primary intersect assisting
        require(overlap.isEmpty()) {
            "A muscle cannot be both primary and assisting in the same markup: $overlap"
        }
        if (chestAccents.isNotEmpty()) {
            val hasChestNode = (primary + assisting).any(MuscleCatalog::isInChestSubtree)
            require(hasChestNode) {
                "Chest accents require at least one chest anatomical muscle link"
            }
        }
    }

    val isEmpty: Boolean
        get() = primary.isEmpty() && assisting.isEmpty()

    companion object {
        val EMPTY = MuscleMarkup()
    }
}

internal data class MuscleSetRecord(
    val exerciseType: ExerciseType,
    val markup: MuscleMarkup,
)

internal data class MuscleParticipationCounts(
    val primarySets: Int = 0,
    val assistingSets: Int = 0,
    val unspecifiedPrimarySets: Int = 0,
    val unspecifiedAssistingSets: Int = 0,
) {
    val totalSets: Int
        get() = primarySets + assistingSets
}

internal data class MuscleParticipationSummary(
    val totalStrengthSets: Int,
    val unmarkedSets: Int,
    val excludedDistanceSets: Int,
    val anatomical: Map<MuscleId, MuscleParticipationCounts>,
    val functionalGroups: Map<MuscleId, MuscleParticipationCounts>,
    val chestAccents: Map<ChestAccent, MuscleParticipationCounts>,
) {
    fun countForAnatomical(id: MuscleId): MuscleParticipationCounts =
        anatomical[id] ?: MuscleParticipationCounts()

    fun countForFunctionalGroup(id: MuscleId): MuscleParticipationCounts =
        functionalGroups[id] ?: MuscleParticipationCounts()

    fun countForChestAccent(accent: ChestAccent): MuscleParticipationCounts =
        chestAccents[accent] ?: MuscleParticipationCounts()
}

private class MutableCounts(
    var primarySets: Int = 0,
    var assistingSets: Int = 0,
    var unspecifiedPrimarySets: Int = 0,
    var unspecifiedAssistingSets: Int = 0,
) {
    fun toImmutable(): MuscleParticipationCounts = MuscleParticipationCounts(
        primarySets = primarySets,
        assistingSets = assistingSets,
        unspecifiedPrimarySets = unspecifiedPrimarySets,
        unspecifiedAssistingSets = unspecifiedAssistingSets,
    )
}

internal fun calculateMuscleParticipation(
    sets: Iterable<MuscleSetRecord>,
): MuscleParticipationSummary {
    var totalStrengthSets = 0
    var unmarkedSets = 0
    var excludedDistanceSets = 0

    val anatomicalCounts = linkedMapOf<MuscleId, MutableCounts>()
    val functionalCounts = linkedMapOf<MuscleId, MutableCounts>()
    val accentCounts = linkedMapOf<ChestAccent, MutableCounts>()

    for (set in sets) {
        if (set.exerciseType == ExerciseType.DISTANCE) {
            excludedDistanceSets++
            continue
        }

        totalStrengthSets++
        val markup = set.markup
        if (markup.isEmpty) {
            unmarkedSets++
            continue
        }

        val primary = expandAnatomicalMuscles(markup.primary)
        val assisting = expandAnatomicalMuscles(markup.assisting)

        for (id in markup.primary) {
            if (MuscleCatalog.node(id).isFunctionalGroup) {
                functionalCounts.getOrPut(id) { MutableCounts() }.primarySets++
            }
        }
        for (id in markup.assisting) {
            if (MuscleCatalog.node(id).isFunctionalGroup && id !in markup.primary) {
                functionalCounts.getOrPut(id) { MutableCounts() }.assistingSets++
            }
        }

        for (id in primary.anatomical) {
            val counts = anatomicalCounts.getOrPut(id) { MutableCounts() }
            counts.primarySets++
            if (isUnspecifiedComposite(id, primary.strictAncestors)) {
                counts.unspecifiedPrimarySets++
            }
        }

        for (id in assisting.anatomical) {
            if (id in primary.anatomical) continue
            val counts = anatomicalCounts.getOrPut(id) { MutableCounts() }
            counts.assistingSets++
            if (isUnspecifiedComposite(id, assisting.strictAncestors)) {
                counts.unspecifiedAssistingSets++
            }
        }

        if (markup.chestAccents.isNotEmpty()) {
            when {
                MuscleId.CHEST in primary.anatomical -> {
                    for (accent in markup.chestAccents) {
                        accentCounts.getOrPut(accent) { MutableCounts() }.primarySets++
                    }
                }
                MuscleId.CHEST in assisting.anatomical -> {
                    for (accent in markup.chestAccents) {
                        accentCounts.getOrPut(accent) { MutableCounts() }.assistingSets++
                    }
                }
            }
        }
    }

    return MuscleParticipationSummary(
        totalStrengthSets = totalStrengthSets,
        unmarkedSets = unmarkedSets,
        excludedDistanceSets = excludedDistanceSets,
        anatomical = anatomicalCounts.mapValues { it.value.toImmutable() },
        functionalGroups = functionalCounts.mapValues { it.value.toImmutable() },
        chestAccents = accentCounts.mapValues { it.value.toImmutable() },
    )
}

private data class AnatomicalExpansion(
    val anatomical: Set<MuscleId>,
    val strictAncestors: Set<MuscleId>,
)

private fun expandAnatomicalMuscles(ids: Set<MuscleId>): AnatomicalExpansion {
    val anatomical = linkedSetOf<MuscleId>()
    val strictAncestors = linkedSetOf<MuscleId>()
    for (id in ids) {
        if (MuscleCatalog.node(id).isAnatomical) {
            anatomical.add(id)
            for (ancestor in MuscleCatalog.ancestorsOf(id)) {
                anatomical.add(ancestor.id)
                strictAncestors.add(ancestor.id)
            }
        }
    }
    return AnatomicalExpansion(anatomical, strictAncestors)
}

private fun isUnspecifiedComposite(id: MuscleId, strictAncestors: Set<MuscleId>): Boolean =
    MuscleCatalog.childrenOf(id).isNotEmpty() && id !in strictAncestors
