package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.MuscleGroup

internal enum class MuscleId {
    // Chest
    CHEST,
    PECTORALIS_MAJOR,
    PECTORALIS_MAJOR_CLAVICULAR,
    PECTORALIS_MAJOR_STERNOCOSTAL,
    PECTORALIS_MINOR,

    // Shoulders
    SHOULDERS,
    DELTOID,
    DELTOID_ANTERIOR,
    DELTOID_LATERAL,
    DELTOID_POSTERIOR,
    ROTATOR_CUFF,

    // Back
    BACK,
    LATISSIMUS_DORSI,
    TRAPEZIUS,
    TRAPEZIUS_UPPER,
    TRAPEZIUS_MIDDLE,
    TRAPEZIUS_LOWER,
    RHOMBOIDS,
    TERES_MAJOR,
    ERECTOR_SPINAE,
    LOWER_BACK,

    // Arms
    ARMS,
    BICEPS,
    BICEPS_LONG_HEAD,
    BICEPS_SHORT_HEAD,
    TRICEPS,
    TRICEPS_LONG_HEAD,
    TRICEPS_LATERAL_HEAD,
    TRICEPS_MEDIAL_HEAD,
    BRACHIALIS,
    BRACHIORADIALIS,
    FOREARMS,
    WRIST_FLEXORS,
    WRIST_EXTENSORS,

    // Abs
    ABS,
    RECTUS_ABDOMINIS,
    OBLIQUES,
    EXTERNAL_OBLIQUES,
    INTERNAL_OBLIQUES,
    TRANSVERSUS_ABDOMINIS,

    // Glutes
    GLUTES,
    GLUTEUS_MAXIMUS,
    GLUTEUS_MEDIUS,
    GLUTEUS_MINIMUS,

    // Thigh
    THIGH,
    QUADRICEPS,
    RECTUS_FEMORIS,
    VASTUS_LATERALIS,
    VASTUS_MEDIALIS,
    VASTUS_INTERMEDIUS,
    HAMSTRINGS,
    BICEPS_FEMORIS,
    SEMITENDINOSUS,
    SEMIMEMBRANOSUS,
    HIP_ADDUCTORS,
    ILIOPSOAS,

    // Lower leg
    LOWER_LEG,
    CALVES,
    GASTROCNEMIUS,
    SOLEUS,
    TIBIALIS_ANTERIOR,

    // Neck
    NECK,
    NECK_FLEXORS,
    NECK_EXTENSORS,
    NECK_LATERAL_FLEXORS,

    // Functional-only groups
    CORE,
    HIP_FLEXORS,
    HIP_EXTENSORS,
    HIP_ABDUCTORS,
    ELBOW_FLEXORS,
    ELBOW_EXTENSORS,
}

internal enum class MuscleNodeKind {
    REGION,
    SUBREGION,
    GROUP,
    MUSCLE,
    PART,
    FUNCTIONAL_GROUP,
}

internal data class MuscleNode(
    val id: MuscleId,
    val label: String,
    val kind: MuscleNodeKind,
    val parentId: MuscleId? = null,
    val isAnatomical: Boolean = true,
    val isFunctionalGroup: Boolean = false,
    val synonyms: List<String> = emptyList(),
    val relatedNodeIds: Set<MuscleId> = emptySet(),
)

internal enum class ChestAccent(
    val label: String,
    val synonyms: List<String>,
) {
    UPPER(
        label = "Верх груди",
        synonyms = listOf("верхний пучок груди", "верхняя часть груди", "ключичный акцент"),
    ),
    MIDDLE(
        label = "Середина груди",
        synonyms = listOf("средний пучок груди", "средняя часть груди"),
    ),
    LOWER(
        label = "Низ груди",
        synonyms = listOf("нижний пучок груди", "нижняя часть груди"),
    ),
}

internal object MuscleCatalog {

    val allNodes: List<MuscleNode> = listOf(
        // 1. Chest
        MuscleNode(
            id = MuscleId.CHEST,
            label = "Грудь",
            kind = MuscleNodeKind.REGION,
            synonyms = listOf("грудные мышцы", "грудные"),
        ),
        MuscleNode(
            id = MuscleId.PECTORALIS_MAJOR,
            label = "Большая грудная мышца",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.CHEST,
            synonyms = listOf("большая грудная"),
        ),
        MuscleNode(
            id = MuscleId.PECTORALIS_MAJOR_CLAVICULAR,
            label = "Ключичная часть большой грудной",
            kind = MuscleNodeKind.PART,
            parentId = MuscleId.PECTORALIS_MAJOR,
            synonyms = listOf("верх груди", "ключичная часть", "ключичный пучок"),
        ),
        MuscleNode(
            id = MuscleId.PECTORALIS_MAJOR_STERNOCOSTAL,
            label = "Грудино-рёберная часть большой грудной",
            kind = MuscleNodeKind.PART,
            parentId = MuscleId.PECTORALIS_MAJOR,
            synonyms = listOf("грудино-рёберная часть", "грудинная часть"),
        ),
        MuscleNode(
            id = MuscleId.PECTORALIS_MINOR,
            label = "Малая грудная мышца",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.CHEST,
            synonyms = listOf("малая грудная"),
        ),

        // 2. Shoulders
        MuscleNode(
            id = MuscleId.SHOULDERS,
            label = "Плечи",
            kind = MuscleNodeKind.REGION,
            synonyms = listOf("плечевой пояс"),
        ),
        MuscleNode(
            id = MuscleId.DELTOID,
            label = "Дельтовидная мышца",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.SHOULDERS,
            synonyms = listOf("дельты", "дельтовидные"),
        ),
        MuscleNode(
            id = MuscleId.DELTOID_ANTERIOR,
            label = "Передняя дельта",
            kind = MuscleNodeKind.PART,
            parentId = MuscleId.DELTOID,
            synonyms = listOf("передний пучок дельтовидной", "передние дельты"),
        ),
        MuscleNode(
            id = MuscleId.DELTOID_LATERAL,
            label = "Средняя дельта",
            kind = MuscleNodeKind.PART,
            parentId = MuscleId.DELTOID,
            synonyms = listOf("средний пучок дельтовидной", "боковая дельта", "латеральная дельта"),
        ),
        MuscleNode(
            id = MuscleId.DELTOID_POSTERIOR,
            label = "Задняя дельта",
            kind = MuscleNodeKind.PART,
            parentId = MuscleId.DELTOID,
            synonyms = listOf("задний пучок дельтовидной", "задние дельты"),
        ),
        MuscleNode(
            id = MuscleId.ROTATOR_CUFF,
            label = "Вращательная манжета плеча",
            kind = MuscleNodeKind.GROUP,
            parentId = MuscleId.SHOULDERS,
            isAnatomical = true,
            isFunctionalGroup = true,
            synonyms = listOf("вращательная манжета", "ротаторная манжета", "манжета плеча"),
        ),

        // 3. Back
        MuscleNode(
            id = MuscleId.BACK,
            label = "Спина",
            kind = MuscleNodeKind.REGION,
        ),
        MuscleNode(
            id = MuscleId.LATISSIMUS_DORSI,
            label = "Широчайшие мышцы спины",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.BACK,
            synonyms = listOf("широчайшие", "широчайшая", "крылья"),
        ),
        MuscleNode(
            id = MuscleId.TRAPEZIUS,
            label = "Трапециевидная мышца",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.BACK,
            synonyms = listOf("трапеции", "трапеция"),
        ),
        MuscleNode(
            id = MuscleId.TRAPEZIUS_UPPER,
            label = "Верхняя часть трапециевидной",
            kind = MuscleNodeKind.PART,
            parentId = MuscleId.TRAPEZIUS,
            synonyms = listOf("верх трапеций", "верхняя трапеция"),
        ),
        MuscleNode(
            id = MuscleId.TRAPEZIUS_MIDDLE,
            label = "Средняя часть трапециевидной",
            kind = MuscleNodeKind.PART,
            parentId = MuscleId.TRAPEZIUS,
            synonyms = listOf("середина трапеций", "средняя трапеция"),
        ),
        MuscleNode(
            id = MuscleId.TRAPEZIUS_LOWER,
            label = "Нижняя часть трапециевидной",
            kind = MuscleNodeKind.PART,
            parentId = MuscleId.TRAPEZIUS,
            synonyms = listOf("низ трапеций", "нижняя трапеция"),
        ),
        MuscleNode(
            id = MuscleId.RHOMBOIDS,
            label = "Ромбовидные мышцы",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.BACK,
            synonyms = listOf("ромбовидные"),
        ),
        MuscleNode(
            id = MuscleId.TERES_MAJOR,
            label = "Большая круглая мышца",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.BACK,
            synonyms = listOf("большая круглая"),
        ),
        MuscleNode(
            id = MuscleId.ERECTOR_SPINAE,
            label = "Разгибатели позвоночника",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.BACK,
            synonyms = listOf("разгибатели спины", "выпрямители позвоночника"),
            relatedNodeIds = setOf(MuscleId.LOWER_BACK),
        ),
        MuscleNode(
            id = MuscleId.LOWER_BACK,
            label = "Поясница",
            kind = MuscleNodeKind.SUBREGION,
            parentId = MuscleId.BACK,
            synonyms = listOf("низ спины", "поясничный отдел"),
            relatedNodeIds = setOf(MuscleId.ERECTOR_SPINAE),
        ),

        // 4. Arms
        MuscleNode(
            id = MuscleId.ARMS,
            label = "Руки",
            kind = MuscleNodeKind.REGION,
        ),
        MuscleNode(
            id = MuscleId.BICEPS,
            label = "Бицепс",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.ARMS,
            synonyms = listOf("двуглавая мышца плеча"),
        ),
        MuscleNode(
            id = MuscleId.BICEPS_LONG_HEAD,
            label = "Длинная головка бицепса",
            kind = MuscleNodeKind.PART,
            parentId = MuscleId.BICEPS,
            synonyms = listOf("длинная головка двуглавой мышцы плеча"),
        ),
        MuscleNode(
            id = MuscleId.BICEPS_SHORT_HEAD,
            label = "Короткая головка бицепса",
            kind = MuscleNodeKind.PART,
            parentId = MuscleId.BICEPS,
            synonyms = listOf("короткая головка двуглавой мышцы плеча"),
        ),
        MuscleNode(
            id = MuscleId.TRICEPS,
            label = "Трицепс",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.ARMS,
            synonyms = listOf("трёхглавая мышца плеча"),
        ),
        MuscleNode(
            id = MuscleId.TRICEPS_LONG_HEAD,
            label = "Длинная головка трицепса",
            kind = MuscleNodeKind.PART,
            parentId = MuscleId.TRICEPS,
        ),
        MuscleNode(
            id = MuscleId.TRICEPS_LATERAL_HEAD,
            label = "Латеральная головка трицепса",
            kind = MuscleNodeKind.PART,
            parentId = MuscleId.TRICEPS,
            synonyms = listOf("внешняя головка трицепса"),
        ),
        MuscleNode(
            id = MuscleId.TRICEPS_MEDIAL_HEAD,
            label = "Медиальная головка трицепса",
            kind = MuscleNodeKind.PART,
            parentId = MuscleId.TRICEPS,
            synonyms = listOf("внутренняя головка трицепса"),
        ),
        MuscleNode(
            id = MuscleId.BRACHIALIS,
            label = "Плечевая мышца",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.ARMS,
            synonyms = listOf("брахиалис"),
        ),
        MuscleNode(
            id = MuscleId.BRACHIORADIALIS,
            label = "Плечелучевая мышца",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.ARMS,
            synonyms = listOf("брахиорадиалис"),
        ),
        MuscleNode(
            id = MuscleId.FOREARMS,
            label = "Предплечья",
            kind = MuscleNodeKind.GROUP,
            parentId = MuscleId.ARMS,
        ),
        MuscleNode(
            id = MuscleId.WRIST_FLEXORS,
            label = "Сгибатели кисти",
            kind = MuscleNodeKind.GROUP,
            parentId = MuscleId.FOREARMS,
            synonyms = listOf("сгибатели запястья"),
        ),
        MuscleNode(
            id = MuscleId.WRIST_EXTENSORS,
            label = "Разгибатели кисти",
            kind = MuscleNodeKind.GROUP,
            parentId = MuscleId.FOREARMS,
            synonyms = listOf("разгибатели запястья"),
        ),

        // 5. Abs
        MuscleNode(
            id = MuscleId.ABS,
            label = "Живот",
            kind = MuscleNodeKind.REGION,
            synonyms = listOf("мышцы живота", "пресс"),
        ),
        MuscleNode(
            id = MuscleId.RECTUS_ABDOMINIS,
            label = "Прямая мышца живота",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.ABS,
            synonyms = listOf("пресс"),
        ),
        MuscleNode(
            id = MuscleId.OBLIQUES,
            label = "Косые мышцы живота",
            kind = MuscleNodeKind.GROUP,
            parentId = MuscleId.ABS,
            synonyms = listOf("косые"),
        ),
        MuscleNode(
            id = MuscleId.EXTERNAL_OBLIQUES,
            label = "Наружные косые мышцы живота",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.OBLIQUES,
            synonyms = listOf("наружные косые"),
        ),
        MuscleNode(
            id = MuscleId.INTERNAL_OBLIQUES,
            label = "Внутренние косые мышцы живота",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.OBLIQUES,
            synonyms = listOf("внутренние косые"),
        ),
        MuscleNode(
            id = MuscleId.TRANSVERSUS_ABDOMINIS,
            label = "Поперечная мышца живота",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.ABS,
            synonyms = listOf("поперечная живота"),
        ),

        // 6. Glutes
        MuscleNode(
            id = MuscleId.GLUTES,
            label = "Ягодицы",
            kind = MuscleNodeKind.REGION,
            synonyms = listOf("ягодичные мышцы", "ягодичные"),
        ),
        MuscleNode(
            id = MuscleId.GLUTEUS_MAXIMUS,
            label = "Большая ягодичная мышца",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.GLUTES,
            synonyms = listOf("большая ягодичная"),
        ),
        MuscleNode(
            id = MuscleId.GLUTEUS_MEDIUS,
            label = "Средняя ягодичная мышца",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.GLUTES,
            synonyms = listOf("средняя ягодичная"),
        ),
        MuscleNode(
            id = MuscleId.GLUTEUS_MINIMUS,
            label = "Малая ягодичная мышца",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.GLUTES,
            synonyms = listOf("малая ягодичная"),
        ),

        // 7. Thigh
        MuscleNode(
            id = MuscleId.THIGH,
            label = "Бедро",
            kind = MuscleNodeKind.REGION,
            synonyms = listOf("бёдра", "ноги"),
        ),
        MuscleNode(
            id = MuscleId.QUADRICEPS,
            label = "Квадрицепс",
            kind = MuscleNodeKind.GROUP,
            parentId = MuscleId.THIGH,
            synonyms = listOf("квадрицепсы", "четырёхглавая мышца бедра", "передняя поверхность бедра"),
        ),
        MuscleNode(
            id = MuscleId.RECTUS_FEMORIS,
            label = "Прямая мышца бедра",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.QUADRICEPS,
        ),
        MuscleNode(
            id = MuscleId.VASTUS_LATERALIS,
            label = "Латеральная широкая мышца бедра",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.QUADRICEPS,
            synonyms = listOf("внешняя широкая мышца бедра"),
        ),
        MuscleNode(
            id = MuscleId.VASTUS_MEDIALIS,
            label = "Медиальная широкая мышца бедра",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.QUADRICEPS,
            synonyms = listOf("внутренняя широкая мышца бедра"),
        ),
        MuscleNode(
            id = MuscleId.VASTUS_INTERMEDIUS,
            label = "Промежуточная широкая мышца бедра",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.QUADRICEPS,
        ),
        MuscleNode(
            id = MuscleId.HAMSTRINGS,
            label = "Задняя поверхность бедра",
            kind = MuscleNodeKind.GROUP,
            parentId = MuscleId.THIGH,
            synonyms = listOf("бицепс бедра", "зпб", "хамстринги"),
        ),
        MuscleNode(
            id = MuscleId.BICEPS_FEMORIS,
            label = "Двуглавая мышца бедра",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.HAMSTRINGS,
            synonyms = listOf("бицепс бедра"),
        ),
        MuscleNode(
            id = MuscleId.SEMITENDINOSUS,
            label = "Полусухожильная мышца",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.HAMSTRINGS,
            synonyms = listOf("полусухожильная"),
        ),
        MuscleNode(
            id = MuscleId.SEMIMEMBRANOSUS,
            label = "Полуперепончатая мышца",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.HAMSTRINGS,
            synonyms = listOf("полуперепончатая"),
        ),
        MuscleNode(
            id = MuscleId.HIP_ADDUCTORS,
            label = "Приводящие мышцы бедра",
            kind = MuscleNodeKind.GROUP,
            parentId = MuscleId.THIGH,
            isAnatomical = true,
            isFunctionalGroup = true,
            synonyms = listOf("приводящие", "аддукторы"),
        ),
        MuscleNode(
            id = MuscleId.ILIOPSOAS,
            label = "Подвздошно-поясничная мышца",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.THIGH,
            synonyms = listOf("подвздошно-поясничная"),
        ),

        // 8. Lower leg
        MuscleNode(
            id = MuscleId.LOWER_LEG,
            label = "Голень",
            kind = MuscleNodeKind.REGION,
            synonyms = listOf("голени"),
        ),
        MuscleNode(
            id = MuscleId.CALVES,
            label = "Икры",
            kind = MuscleNodeKind.GROUP,
            parentId = MuscleId.LOWER_LEG,
            synonyms = listOf("икроножные", "трёхглавая мышца голени"),
        ),
        MuscleNode(
            id = MuscleId.GASTROCNEMIUS,
            label = "Икроножная мышца",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.CALVES,
            synonyms = listOf("икроножная"),
        ),
        MuscleNode(
            id = MuscleId.SOLEUS,
            label = "Камбаловидная мышца",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.CALVES,
            synonyms = listOf("камбаловидная"),
        ),
        MuscleNode(
            id = MuscleId.TIBIALIS_ANTERIOR,
            label = "Передняя большеберцовая мышца",
            kind = MuscleNodeKind.MUSCLE,
            parentId = MuscleId.LOWER_LEG,
            synonyms = listOf("передняя большеберцовая", "тибиалис"),
        ),

        // 9. Neck
        MuscleNode(
            id = MuscleId.NECK,
            label = "Шея",
            kind = MuscleNodeKind.REGION,
        ),
        MuscleNode(
            id = MuscleId.NECK_FLEXORS,
            label = "Сгибатели шеи",
            kind = MuscleNodeKind.GROUP,
            parentId = MuscleId.NECK,
            isAnatomical = true,
            isFunctionalGroup = true,
        ),
        MuscleNode(
            id = MuscleId.NECK_EXTENSORS,
            label = "Разгибатели шеи",
            kind = MuscleNodeKind.GROUP,
            parentId = MuscleId.NECK,
            isAnatomical = true,
            isFunctionalGroup = true,
        ),
        MuscleNode(
            id = MuscleId.NECK_LATERAL_FLEXORS,
            label = "Боковые сгибатели шеи",
            kind = MuscleNodeKind.GROUP,
            parentId = MuscleId.NECK,
            isAnatomical = true,
            isFunctionalGroup = true,
        ),

        // Functional-only groups
        MuscleNode(
            id = MuscleId.CORE,
            label = "Кор",
            kind = MuscleNodeKind.FUNCTIONAL_GROUP,
            isAnatomical = false,
            isFunctionalGroup = true,
            synonyms = listOf("мышцы кора"),
        ),
        MuscleNode(
            id = MuscleId.HIP_FLEXORS,
            label = "Сгибатели бедра",
            kind = MuscleNodeKind.FUNCTIONAL_GROUP,
            isAnatomical = false,
            isFunctionalGroup = true,
        ),
        MuscleNode(
            id = MuscleId.HIP_EXTENSORS,
            label = "Разгибатели бедра",
            kind = MuscleNodeKind.FUNCTIONAL_GROUP,
            isAnatomical = false,
            isFunctionalGroup = true,
        ),
        MuscleNode(
            id = MuscleId.HIP_ABDUCTORS,
            label = "Отводящие мышцы бедра",
            kind = MuscleNodeKind.FUNCTIONAL_GROUP,
            isAnatomical = false,
            isFunctionalGroup = true,
            synonyms = listOf("отводящие", "абдукторы"),
        ),
        MuscleNode(
            id = MuscleId.ELBOW_FLEXORS,
            label = "Сгибатели локтя",
            kind = MuscleNodeKind.FUNCTIONAL_GROUP,
            isAnatomical = false,
            isFunctionalGroup = true,
        ),
        MuscleNode(
            id = MuscleId.ELBOW_EXTENSORS,
            label = "Разгибатели локтя",
            kind = MuscleNodeKind.FUNCTIONAL_GROUP,
            isAnatomical = false,
            isFunctionalGroup = true,
        ),
    )

    private val nodesById: Map<MuscleId, MuscleNode> = allNodes.associateBy(MuscleNode::id)

    private val childrenByParentId: Map<MuscleId, List<MuscleNode>> = allNodes
        .filter { it.isAnatomical && it.parentId != null }
        .groupBy { requireNotNull(it.parentId) }

    private val ancestorsById: Map<MuscleId, List<MuscleNode>> = MuscleId.entries.associateWith { id ->
        val result = mutableListOf<MuscleNode>()
        var parentId = nodesById.getValue(id).parentId
        while (parentId != null) {
            val parent = nodesById.getValue(parentId)
            result.add(parent)
            parentId = parent.parentId
        }
        result.toList()
    }

    private val descendantsById: Map<MuscleId, Set<MuscleId>> = MuscleId.entries.associateWith { id ->
        val result = linkedSetOf<MuscleId>()
        val queue = ArrayDeque(childrenByParentId[id].orEmpty())
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (result.add(current.id)) {
                queue.addAll(childrenByParentId[current.id].orEmpty())
            }
        }
        result.toSet()
    }

    private val functionalGroupOrder: List<MuscleId> = listOf(
        MuscleId.CORE,
        MuscleId.HIP_FLEXORS,
        MuscleId.HIP_EXTENSORS,
        MuscleId.HIP_ADDUCTORS,
        MuscleId.HIP_ABDUCTORS,
        MuscleId.ELBOW_FLEXORS,
        MuscleId.ELBOW_EXTENSORS,
        MuscleId.ROTATOR_CUFF,
        MuscleId.NECK_FLEXORS,
        MuscleId.NECK_EXTENSORS,
        MuscleId.NECK_LATERAL_FLEXORS,
    )

    val regions: List<MuscleNode> = allNodes.filter { it.isAnatomical && it.parentId == null }

    val functionalGroups: List<MuscleNode> = functionalGroupOrder.map(::node)

    val chestAccents: List<ChestAccent> = ChestAccent.entries

    private val chestSubtree: Set<MuscleId> = subtreeOf(MuscleId.CHEST)

    fun node(id: MuscleId): MuscleNode = nodesById.getValue(id)

    fun childrenOf(id: MuscleId): List<MuscleNode> = childrenByParentId[id].orEmpty()

    fun ancestorsOf(id: MuscleId): List<MuscleNode> = ancestorsById.getValue(id)

    fun descendantsOf(id: MuscleId): Set<MuscleId> = descendantsById.getValue(id)

    fun subtreeOf(id: MuscleId): Set<MuscleId> = buildSet {
        add(id)
        addAll(descendantsOf(id))
    }

    fun isInChestSubtree(id: MuscleId): Boolean = id in chestSubtree

    fun fromLegacy(legacy: MuscleGroup): MuscleId = when (legacy) {
        MuscleGroup.ABS -> MuscleId.ABS
        MuscleGroup.BACK -> MuscleId.BACK
        MuscleGroup.BICEPS -> MuscleId.BICEPS
        MuscleGroup.CALVES -> MuscleId.CALVES
        MuscleGroup.CHEST -> MuscleId.CHEST
        MuscleGroup.FOREARMS -> MuscleId.FOREARMS
        MuscleGroup.GLUTES -> MuscleId.GLUTES
        MuscleGroup.HAMSTRINGS -> MuscleId.HAMSTRINGS
        MuscleGroup.HIP_FLEXORS -> MuscleId.HIP_FLEXORS
        MuscleGroup.LOWER_BACK -> MuscleId.LOWER_BACK
        MuscleGroup.QUADRICEPS -> MuscleId.QUADRICEPS
        MuscleGroup.SHOULDERS -> MuscleId.SHOULDERS
        MuscleGroup.TRICEPS -> MuscleId.TRICEPS
        MuscleGroup.UPPER_TRAPS -> MuscleId.TRAPEZIUS_UPPER
    }

    fun searchNodes(query: String): List<MuscleNode> {
        if (normalizedQueryWords(query).isEmpty()) return allNodes
        return allNodes.filter { node ->
            matchesNormalizedWordQuery(node.label, query) ||
                node.synonyms.any { synonym -> matchesNormalizedWordQuery(synonym, query) }
        }
    }

    fun searchChestAccents(query: String): List<ChestAccent> {
        if (normalizedQueryWords(query).isEmpty()) return chestAccents
        return chestAccents.filter { accent ->
            matchesNormalizedWordQuery(accent.label, query) ||
                accent.synonyms.any { synonym -> matchesNormalizedWordQuery(synonym, query) }
        }
    }
}
