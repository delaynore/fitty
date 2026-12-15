package com.delaynore.fitty.domain

internal enum class MovementFamily(val label: String) {
    PRESS("Жимы"),
    PULL("Тяги"),
    SQUAT("Приседания"),
    HIP_MOVEMENT("Движения тазом"),
    ISOLATION("Изолированные движения"),
    TRUNK("Движения корпуса"),
    CARRY("Переносы"),
    STATIC("Статика"),
    CYCLICAL("Циклические движения"),
    EXPLOSIVE_OLYMPIC("Взрывные и тяжелоатлетические движения"),
    COMPLEX("Комплексные движения"),
}

internal enum class IsolationJoint(val label: String) {
    SHOULDER("Плечо"),
    SCAPULA("Лопатка"),
    ELBOW("Локоть"),
    WRIST("Запястье"),
    FOREARM("Предплечье"),
    HIP("Тазобедренный сустав"),
    KNEE("Колено"),
    ANKLE("Голеностоп"),
}

internal enum class Movement(
    val family: MovementFamily,
    val label: String,
    val isolationJoint: IsolationJoint? = null,
) {
    // Жимы
    HORIZONTAL_PRESS(MovementFamily.PRESS, "Горизонтальный жим"),
    INCLINE_PRESS(MovementFamily.PRESS, "Наклонный жим"),
    VERTICAL_PRESS(MovementFamily.PRESS, "Вертикальный жим"),

    // Тяги
    HORIZONTAL_PULL(MovementFamily.PULL, "Горизонтальная тяга"),
    VERTICAL_PULL(MovementFamily.PULL, "Вертикальная тяга"),

    // Приседания
    SQUAT(MovementFamily.SQUAT, "Приседание"),
    LUNGE(MovementFamily.SQUAT, "Выпад"),
    STEP_UP(MovementFamily.SQUAT, "Зашагивание"),
    LEG_PRESS(MovementFamily.SQUAT, "Жим ногами"),

    // Движения тазом
    HIP_HINGE(MovementFamily.HIP_MOVEMENT, "Тазовый шарнир"),
    GLUTE_BRIDGE(MovementFamily.HIP_MOVEMENT, "Ягодичный мост"),

    // Изолированные движения: плечо
    SHOULDER_FLEXION(MovementFamily.ISOLATION, "Сгибание плеча", IsolationJoint.SHOULDER),
    SHOULDER_EXTENSION(MovementFamily.ISOLATION, "Разгибание плеча", IsolationJoint.SHOULDER),
    SHOULDER_ABDUCTION(MovementFamily.ISOLATION, "Отведение плеча", IsolationJoint.SHOULDER),
    SHOULDER_ADDUCTION(MovementFamily.ISOLATION, "Приведение плеча", IsolationJoint.SHOULDER),
    SHOULDER_HORIZONTAL_ADDUCTION(
        MovementFamily.ISOLATION,
        "Горизонтальное приведение плеча",
        IsolationJoint.SHOULDER,
    ),
    SHOULDER_HORIZONTAL_ABDUCTION(
        MovementFamily.ISOLATION,
        "Горизонтальное отведение плеча",
        IsolationJoint.SHOULDER,
    ),
    SHOULDER_INTERNAL_ROTATION(
        MovementFamily.ISOLATION,
        "Внутренняя ротация плеча",
        IsolationJoint.SHOULDER,
    ),
    SHOULDER_EXTERNAL_ROTATION(
        MovementFamily.ISOLATION,
        "Наружная ротация плеча",
        IsolationJoint.SHOULDER,
    ),

    // Изолированные движения: лопатка
    SCAPULAR_ELEVATION(MovementFamily.ISOLATION, "Подъём лопатки", IsolationJoint.SCAPULA),
    SCAPULAR_DEPRESSION(MovementFamily.ISOLATION, "Опускание лопатки", IsolationJoint.SCAPULA),
    SCAPULAR_RETRACTION(MovementFamily.ISOLATION, "Сведение лопаток", IsolationJoint.SCAPULA),
    SCAPULAR_PROTRACTION(MovementFamily.ISOLATION, "Разведение лопаток", IsolationJoint.SCAPULA),

    // Изолированные движения: локоть
    ELBOW_FLEXION(MovementFamily.ISOLATION, "Сгибание локтя", IsolationJoint.ELBOW),
    ELBOW_EXTENSION(MovementFamily.ISOLATION, "Разгибание локтя", IsolationJoint.ELBOW),

    // Изолированные движения: запястье
    WRIST_FLEXION(MovementFamily.ISOLATION, "Сгибание запястья", IsolationJoint.WRIST),
    WRIST_EXTENSION(MovementFamily.ISOLATION, "Разгибание запястья", IsolationJoint.WRIST),

    // Изолированные движения: предплечье
    FOREARM_PRONATION(MovementFamily.ISOLATION, "Пронация предплечья", IsolationJoint.FOREARM),
    FOREARM_SUPINATION(MovementFamily.ISOLATION, "Супинация предплечья", IsolationJoint.FOREARM),

    // Изолированные движения: тазобедренный сустав
    HIP_FLEXION(MovementFamily.ISOLATION, "Сгибание тазобедренного сустава", IsolationJoint.HIP),
    HIP_EXTENSION(MovementFamily.ISOLATION, "Разгибание тазобедренного сустава", IsolationJoint.HIP),
    HIP_ABDUCTION(MovementFamily.ISOLATION, "Отведение тазобедренного сустава", IsolationJoint.HIP),
    HIP_ADDUCTION(MovementFamily.ISOLATION, "Приведение тазобедренного сустава", IsolationJoint.HIP),
    HIP_INTERNAL_ROTATION(
        MovementFamily.ISOLATION,
        "Внутренняя ротация тазобедренного сустава",
        IsolationJoint.HIP,
    ),
    HIP_EXTERNAL_ROTATION(
        MovementFamily.ISOLATION,
        "Наружная ротация тазобедренного сустава",
        IsolationJoint.HIP,
    ),

    // Изолированные движения: колено
    KNEE_FLEXION(MovementFamily.ISOLATION, "Сгибание колена", IsolationJoint.KNEE),
    KNEE_EXTENSION(MovementFamily.ISOLATION, "Разгибание колена", IsolationJoint.KNEE),

    // Изолированные движения: голеностоп
    ANKLE_PLANTAR_FLEXION(
        MovementFamily.ISOLATION,
        "Подошвенное сгибание голеностопа",
        IsolationJoint.ANKLE,
    ),
    ANKLE_DORSIFLEXION(
        MovementFamily.ISOLATION,
        "Тыльное сгибание голеностопа",
        IsolationJoint.ANKLE,
    ),

    // Движения корпуса
    TRUNK_FLEXION(MovementFamily.TRUNK, "Сгибание корпуса"),
    TRUNK_EXTENSION(MovementFamily.TRUNK, "Разгибание корпуса"),
    TRUNK_LATERAL_FLEXION(MovementFamily.TRUNK, "Боковое сгибание корпуса"),
    TRUNK_ROTATION(MovementFamily.TRUNK, "Вращение корпуса"),
    ANTI_EXTENSION(MovementFamily.TRUNK, "Сопротивление разгибанию"),
    ANTI_LATERAL_FLEXION(MovementFamily.TRUNK, "Сопротивление боковому сгибанию"),
    ANTI_ROTATION(MovementFamily.TRUNK, "Сопротивление вращению"),

    // Переносы
    HAND_CARRY(MovementFamily.CARRY, "Перенос веса в руках"),
    SHOULDER_CARRY(MovementFamily.CARRY, "Перенос веса на плечах"),
    OVERHEAD_CARRY(MovementFamily.CARRY, "Перенос веса над головой"),

    // Статика
    HANG(MovementFamily.STATIC, "Вис"),
    WEIGHT_HOLD(MovementFamily.STATIC, "Удержание веса"),
    BODY_POSITION_HOLD(MovementFamily.STATIC, "Удержание положения тела"),

    // Циклические движения
    WALKING(MovementFamily.CYCLICAL, "Ходьба"),
    RUNNING(MovementFamily.CYCLICAL, "Бег"),
    CYCLING(MovementFamily.CYCLICAL, "Езда на велосипеде"),
    ROWING(MovementFamily.CYCLICAL, "Гребля"),
    SWIMMING(MovementFamily.CYCLICAL, "Плавание"),
    STAIR_CLIMBING(MovementFamily.CYCLICAL, "Подъём по лестнице"),
    ELLIPTICAL(MovementFamily.CYCLICAL, "Движение на эллиптическом тренажёре"),
    JUMP_ROPE(MovementFamily.CYCLICAL, "Прыжки со скакалкой"),

    // Взрывные и тяжелоатлетические движения
    JUMP(MovementFamily.EXPLOSIVE_OLYMPIC, "Прыжок"),
    THROW(MovementFamily.EXPLOSIVE_OLYMPIC, "Бросок"),
    KETTLEBELL_SWING(MovementFamily.EXPLOSIVE_OLYMPIC, "Мах гирей"),
    CLEAN(MovementFamily.EXPLOSIVE_OLYMPIC, "Взятие на грудь"),
    SNATCH(MovementFamily.EXPLOSIVE_OLYMPIC, "Рывок"),
    JERK(MovementFamily.EXPLOSIVE_OLYMPIC, "Толчок"),

    // Комплексные движения
    BURPEE(MovementFamily.COMPLEX, "Берпи"),
    ;

    init {
        if (family == MovementFamily.ISOLATION) {
            require(isolationJoint != null) { "Isolated movement $name must specify an isolationJoint" }
        } else {
            require(isolationJoint == null) { "Non-isolated movement $name must not specify an isolationJoint" }
        }
    }
}

internal object MovementCatalog {
    private val byFamily: Map<MovementFamily, List<Movement>> =
        Movement.entries.groupBy { it.family }

    fun movementsFor(family: MovementFamily): List<Movement> =
        byFamily[family].orEmpty()
}
