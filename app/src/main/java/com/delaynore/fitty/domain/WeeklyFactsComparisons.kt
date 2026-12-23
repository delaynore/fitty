package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.SetResult
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

internal const val FUN_COMPARISON_REPEAT_PREFIX = "FUN_COMPARISON:"
private const val FUN_COMPARISON_CATEGORY_DEDUP_KEY = "category:fun_comparison"
private const val PREFERRED_MAX_SCALE = 10.0
private const val TARGET_SWEET_SPOT_SCALE = 3.0
private const val COMPARISON_EPSILON = 1e-6

internal enum class FunComparisonMetric(
    val dedupKey: String,
    val dynamicsMetric: DynamicsWorkoutMetric,
    val priorityWeight: Double,
) {
    EXTERNAL_TONNAGE(
        dedupKey = "metric:external_tonnage",
        dynamicsMetric = DynamicsWorkoutMetric.EXTERNAL_TONNAGE,
        priorityWeight = 300.0,
    ),
    DISTANCE(
        dedupKey = "metric:distance",
        dynamicsMetric = DynamicsWorkoutMetric.DISTANCE,
        priorityWeight = 200.0,
    ),
    TOTAL_DURATION(
        dedupKey = "metric:total_duration",
        dynamicsMetric = DynamicsWorkoutMetric.TOTAL_DURATION,
        priorityWeight = 100.0,
    ),
}

internal data class FunComparisonEquivalent(
    val id: String,
    val metric: FunComparisonMetric,
    val unitValue: Double,
    val maxScale: Double = PREFERRED_MAX_SCALE,
    val unitDescription: String,
    val genitiveLabel: String,
    val singularAccusative: String,
    val fewAccusative: String,
    val manyGenitive: String,
    val decimalGenitive: String,
    val titleSingular: String,
    val titleFew: String,
    val titleMany: String,
    val titleDecimal: String,
) {
    fun formatAccusative(roundedTenths: Int): String {
        val number = formatComparisonNumber(roundedTenths)
        val word = if (roundedTenths % 10 != 0) {
            decimalGenitive
        } else {
            pluralRussian(roundedTenths / 10, singularAccusative, fewAccusative, manyGenitive)
        }
        return "$number $word"
    }

    fun formatTitleCount(roundedTenths: Int): String {
        val number = formatComparisonNumber(roundedTenths)
        val word = if (roundedTenths % 10 != 0) {
            titleDecimal
        } else {
            pluralRussian(roundedTenths / 10, titleSingular, titleFew, titleMany)
        }
        return "≈ $number $word"
    }
}

internal val FUN_COMPARISON_EQUIVALENTS: List<FunComparisonEquivalent> = listOf(
    // External tonnage (kg)
    FunComparisonEquivalent(
        id = "car",
        metric = FunComparisonMetric.EXTERNAL_TONNAGE,
        unitValue = 1_500.0,
        unitDescription = "1 500 кг",
        genitiveLabel = "легкового автомобиля",
        singularAccusative = "легковой автомобиль",
        fewAccusative = "легковых автомобиля",
        manyGenitive = "легковых автомобилей",
        decimalGenitive = "легкового автомобиля",
        titleSingular = "легковой автомобиль",
        titleFew = "легковых автомобиля",
        titleMany = "легковых автомобилей",
        titleDecimal = "легкового автомобиля",
    ),
    FunComparisonEquivalent(
        id = "elephant",
        metric = FunComparisonMetric.EXTERNAL_TONNAGE,
        unitValue = 5_000.0,
        unitDescription = "5 000 кг",
        genitiveLabel = "слона",
        singularAccusative = "слона",
        fewAccusative = "слона",
        manyGenitive = "слонов",
        decimalGenitive = "слона",
        titleSingular = "слон",
        titleFew = "слона",
        titleMany = "слонов",
        titleDecimal = "слона",
    ),
    FunComparisonEquivalent(
        id = "city_bus",
        metric = FunComparisonMetric.EXTERNAL_TONNAGE,
        unitValue = 12_000.0,
        unitDescription = "12 000 кг",
        genitiveLabel = "городского автобуса",
        singularAccusative = "городской автобус",
        fewAccusative = "городских автобуса",
        manyGenitive = "городских автобусов",
        decimalGenitive = "городского автобуса",
        titleSingular = "городской автобус",
        titleFew = "городских автобуса",
        titleMany = "городских автобусов",
        titleDecimal = "городского автобуса",
    ),
    FunComparisonEquivalent(
        id = "passenger_plane",
        metric = FunComparisonMetric.EXTERNAL_TONNAGE,
        unitValue = 70_000.0,
        unitDescription = "70 000 кг",
        genitiveLabel = "пассажирского самолёта",
        singularAccusative = "пассажирский самолёт",
        fewAccusative = "пассажирских самолёта",
        manyGenitive = "пассажирских самолётов",
        decimalGenitive = "пассажирского самолёта",
        titleSingular = "пассажирский самолёт",
        titleFew = "пассажирских самолёта",
        titleMany = "пассажирских самолётов",
        titleDecimal = "пассажирского самолёта",
    ),

    // Distance (meters)
    FunComparisonEquivalent(
        id = "football_field",
        metric = FunComparisonMetric.DISTANCE,
        unitValue = 100.0,
        unitDescription = "100 м",
        genitiveLabel = "футбольного поля",
        singularAccusative = "футбольное поле",
        fewAccusative = "футбольных поля",
        manyGenitive = "футбольных полей",
        decimalGenitive = "футбольного поля",
        titleSingular = "футбольное поле",
        titleFew = "футбольных поля",
        titleMany = "футбольных полей",
        titleDecimal = "футбольного поля",
    ),
    FunComparisonEquivalent(
        id = "stadium_lap",
        metric = FunComparisonMetric.DISTANCE,
        unitValue = 400.0,
        maxScale = 100.0,
        unitDescription = "400 м",
        genitiveLabel = "круга стадиона",
        singularAccusative = "круг стадиона",
        fewAccusative = "круга стадиона",
        manyGenitive = "кругов стадиона",
        decimalGenitive = "круга стадиона",
        titleSingular = "круг стадиона",
        titleFew = "круга стадиона",
        titleMany = "кругов стадиона",
        titleDecimal = "круга стадиона",
    ),
    FunComparisonEquivalent(
        id = "marathon",
        metric = FunComparisonMetric.DISTANCE,
        unitValue = 42_195.0,
        unitDescription = "42,2 км",
        genitiveLabel = "марафона",
        singularAccusative = "марафон",
        fewAccusative = "марафона",
        manyGenitive = "марафонов",
        decimalGenitive = "марафона",
        titleSingular = "марафон",
        titleFew = "марафона",
        titleMany = "марафонов",
        titleDecimal = "марафона",
    ),
    FunComparisonEquivalent(
        id = "intercity_distance",
        metric = FunComparisonMetric.DISTANCE,
        unitValue = 100_000.0,
        unitDescription = "100 км",
        genitiveLabel = "расстояния между городами",
        singularAccusative = "расстояние между городами",
        fewAccusative = "расстояния между городами",
        manyGenitive = "расстояний между городами",
        decimalGenitive = "расстояния между городами",
        titleSingular = "расстояние между городами",
        titleFew = "расстояния между городами",
        titleMany = "расстояний между городами",
        titleDecimal = "расстояния между городами",
    ),

    // Total workout duration (minutes)
    FunComparisonEquivalent(
        id = "tv_episode",
        metric = FunComparisonMetric.TOTAL_DURATION,
        unitValue = 45.0,
        unitDescription = "45 мин",
        genitiveLabel = "серии сериала",
        singularAccusative = "серия сериала",
        fewAccusative = "серии сериала",
        manyGenitive = "серий сериала",
        decimalGenitive = "серии сериала",
        titleSingular = "серия сериала",
        titleFew = "серии сериала",
        titleMany = "серий сериала",
        titleDecimal = "серии сериала",
    ),
    FunComparisonEquivalent(
        id = "football_match",
        metric = FunComparisonMetric.TOTAL_DURATION,
        unitValue = 90.0,
        unitDescription = "90 мин",
        genitiveLabel = "футбольного матча",
        singularAccusative = "футбольный матч",
        fewAccusative = "футбольных матча",
        manyGenitive = "футбольных матчей",
        decimalGenitive = "футбольного матча",
        titleSingular = "футбольный матч",
        titleFew = "футбольных матча",
        titleMany = "футбольных матчей",
        titleDecimal = "футбольного матча",
    ),
    FunComparisonEquivalent(
        id = "feature_film",
        metric = FunComparisonMetric.TOTAL_DURATION,
        unitValue = 120.0,
        unitDescription = "2 ч",
        genitiveLabel = "полнометражного фильма",
        singularAccusative = "полнометражный фильм",
        fewAccusative = "полнометражных фильма",
        manyGenitive = "полнометражных фильмов",
        decimalGenitive = "полнометражного фильма",
        titleSingular = "полнометражный фильм",
        titleFew = "полнометражных фильма",
        titleMany = "полнометражных фильмов",
        titleDecimal = "полнометражного фильма",
    ),
)

internal fun buildFunComparisonCandidates(
    weekSessions: List<IndexedWeekSession>,
    isIncompleteCurrentWeek: Boolean,
    cooldownEquivalentIds: Set<String>,
): List<WeeklyFact> {
    if (weekSessions.isEmpty()) return emptyList()

    var externalTonnageKg = 0.0
    var distanceMeters = 0.0
    var totalDurationMillis = 0L

    for (indexed in weekSessions) {
        val startedAt = indexed.session.summary.startedAtMillis
        if (startedAt != null && indexed.finishedAtMillis > startedAt) {
            totalDurationMillis += indexed.finishedAtMillis - startedAt
        }

        for (exercise in indexed.session.exercises) {
            val validSets = exercise.sets.filter { it.result.isValid() }
            if (validSets.isEmpty()) continue
            val weightMethod = exercise.effectiveWeightRecordingMethod()
            val isPerSideSet = exercise.snapshot?.isPerSideSet == true && isPerSideSetAllowed(exercise.type)

            for (set in validSets) {
                val volume = calculateSetVolume(
                    result = set.result,
                    weightRecordingMethod = weightMethod,
                    isPerSideSet = isPerSideSet,
                )
                when (set.result) {
                    is SetResult.WeightAndReps -> externalTonnageKg += volume.externalTonnageKg
                    is SetResult.Distance -> distanceMeters += volume.distanceMeters
                    is SetResult.Reps, is SetResult.Duration -> Unit
                }
            }
        }
    }

    val totalDurationMinutes = totalDurationMillis.toDouble() / 60_000.0
    val periodPrefix = if (isIncompleteCurrentWeek) "Пока на этой неделе" else "За неделю"

    val metricValues = listOf(
        FunComparisonMetric.EXTERNAL_TONNAGE to externalTonnageKg,
        FunComparisonMetric.DISTANCE to distanceMeters,
        FunComparisonMetric.TOTAL_DURATION to totalDurationMinutes,
    )

    return metricValues.mapNotNull { (metric, rawValue) ->
        if (rawValue <= COMPARISON_EPSILON) return@mapNotNull null
        val selected = selectBestEquivalent(
            metric = metric,
            value = rawValue,
            cooldownEquivalentIds = cooldownEquivalentIds,
        ) ?: return@mapNotNull null

        val ratio = rawValue / selected.unitValue
        val roundedTenths = (ratio * 10.0).roundToInt().coerceAtLeast(10)
        val title = selected.formatTitleCount(roundedTenths)
        val accusativePhrase = selected.formatAccusative(roundedTenths)

        val (body, detailsLine) = when (metric) {
            FunComparisonMetric.EXTERNAL_TONNAGE -> {
                val actualFormatted = formatGroupedInt(rawValue)
                "$periodPrefix ты поднял примерно как $accusativePhrase." to
                    "Тоннаж за неделю — $actualFormatted кг. Для сравнения используем условную массу ${selected.genitiveLabel} ${selected.unitDescription}."
            }
            FunComparisonMetric.DISTANCE -> {
                val actualFormatted = formatWeeklyDistance(rawValue)
                "$periodPrefix ты преодолел примерно $accusativePhrase." to
                    "Дистанция за неделю — $actualFormatted. Для сравнения используем условную длину ${selected.genitiveLabel} ${selected.unitDescription}."
            }
            FunComparisonMetric.TOTAL_DURATION -> {
                val actualFormatted = formatTotalWorkoutDuration(totalDurationMillis)
                "$periodPrefix твои тренировки заняли примерно как $accusativePhrase." to
                    "Суммарная длительность тренировок за неделю — $actualFormatted. Для сравнения используем условную длительность ${selected.genitiveLabel} ${selected.unitDescription}."
            }
        }

        val scaleScore = scaleFitScore(ratio)
        WeeklyFact(
            id = "fun_comparison:${metric.name.lowercase(Locale.ROOT)}:${selected.id}",
            kind = WeeklyFactKind.FUN_COMPARISON,
            category = WeeklyFactCategory.FUN_COMPARISON,
            title = title,
            body = body,
            details = WeeklyFactDetails(
                summary = "Расчёт наглядного сравнения",
                lines = listOf(
                    detailsLine,
                    "Результат: $title.",
                    "Правило: выбирается понятный масштаб (обычно 1–10 объектов); один и тот же объект не повторяется 4 недели подряд.",
                ),
            ),
            dedupKeys = setOf(metric.dedupKey, FUN_COMPARISON_CATEGORY_DEDUP_KEY),
            repeatKey = "$FUN_COMPARISON_REPEAT_PREFIX${selected.id}",
            sortScore = metric.priorityWeight + scaleScore,
            action = WeeklyFactAction.OpenDynamicsWorkoutMetric(
                metric = metric.dynamicsMetric,
                period = DynamicsPeriod.WEEKS_8,
            ),
        )
    }
}

private fun selectBestEquivalent(
    metric: FunComparisonMetric,
    value: Double,
    cooldownEquivalentIds: Set<String>,
): FunComparisonEquivalent? {
    val eligible = FUN_COMPARISON_EQUIVALENTS
        .filter { it.metric == metric && it.id !in cooldownEquivalentIds }
        .mapNotNull { eq ->
            val ratio = value / eq.unitValue
            if (ratio + COMPARISON_EPSILON < 1.0 || ratio - COMPARISON_EPSILON > eq.maxScale) {
                null
            } else {
                eq to ratio
            }
        }

    if (eligible.isEmpty()) return null

    // Prefer 1..10 range over extended natural-unit range (> 10), then closest to sweet spot (~3).
    return eligible
        .minWith(
            compareBy<Pair<FunComparisonEquivalent, Double>> { (_, ratio) ->
                if (ratio <= PREFERRED_MAX_SCALE + COMPARISON_EPSILON) 0 else 1
            }
                .thenBy { (_, ratio) -> abs(ln(ratio / TARGET_SWEET_SPOT_SCALE)) }
                .thenBy { (eq, _) -> eq.id },
        )
        .first
}

private fun scaleFitScore(ratio: Double): Double {
    val inPreferred = ratio <= PREFERRED_MAX_SCALE + COMPARISON_EPSILON
    val distance = abs(ln(ratio.coerceAtLeast(1.0) / TARGET_SWEET_SPOT_SCALE))
    return (if (inPreferred) 50.0 else 10.0) - distance
}

private fun formatComparisonNumber(roundedTenths: Int): String {
    val whole = roundedTenths / 10
    val frac = roundedTenths % 10
    return if (frac == 0) {
        whole.toString()
    } else {
        "$whole,$frac"
    }
}

private fun formatGroupedInt(value: Double): String {
    val rounded = value.roundToInt()
    val raw = rounded.toString()
    val sb = StringBuilder()
    for (i in raw.indices) {
        if (i > 0 && (raw.length - i) % 3 == 0) {
            sb.append(' ')
        }
        sb.append(raw[i])
    }
    return sb.toString()
}

private fun pluralRussian(count: Int, one: String, few: String, many: String): String {
    val mod100 = count % 100
    val mod10 = count % 10
    return when {
        mod100 in 11..14 -> many
        mod10 == 1 -> one
        mod10 in 2..4 -> few
        else -> many
    }
}
