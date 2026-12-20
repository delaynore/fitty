package com.delaynore.fitty.domain

import kotlin.math.abs

enum class BodyMetricKind {
    BODY_WEIGHT,
    MUSCLE_MASS,
    HEIGHT,
    BODY_FAT_PERCENT,
    CIRCUMFERENCE,
    CUSTOM,
}

enum class MeasurementSide(val label: String) {
    UNSPECIFIED("Без стороны"),
    LEFT("Левая"),
    RIGHT("Правая"),
}

val PAIRED_SIDES: List<MeasurementSide> = listOf(
    MeasurementSide.LEFT,
    MeasurementSide.RIGHT,
)

data class BodyMetric(
    val id: String,
    val name: String,
    val unit: String,
    val kind: BodyMetricKind,
    val supportsSide: Boolean,
    val isBuiltIn: Boolean,
    val isPinned: Boolean,
    val pinnedOrder: Int?,
    val defaultOrder: Int,
    val isArchived: Boolean = false,
    val createdAtMillis: Long = 0L,
)

data class BodyMeasurement(
    val id: Long,
    val entryId: Long,
    val metricId: String,
    val side: MeasurementSide,
    val value: Double,
)

data class BodyMeasurementEntry(
    val id: Long,
    val recordedAtMinuteMillis: Long,
    val measurements: List<BodyMeasurement>,
)

data class BodyMeasurementInput(
    val metricId: String,
    val side: MeasurementSide = MeasurementSide.UNSPECIFIED,
    val value: Double,
)

data class BodyMetricSummary(
    val metric: BodyMetric,
    val side: MeasurementSide = MeasurementSide.UNSPECIFIED,
    val latest: BodyMeasurement? = null,
    val latestRecordedAtMinuteMillis: Long? = null,
    val previousValue: Double? = null,
) {
    val delta: Double?
        get() = if (latest != null && previousValue != null) latest.value - previousValue else null
}

data class BodyMetricConflict(
    val metricId: String,
    val metricName: String,
    val side: MeasurementSide,
    val existingValue: Double,
    val newValue: Double,
)

data class BodyMetricPreset(
    val id: String,
    val name: String,
    val sortOrder: Int,
    val metricIds: List<String>,
)

sealed interface SaveEntryResult {
    data class Saved(val entryId: Long, val affectedCompletedWorkouts: Int = 0) : SaveEntryResult
    data class Conflict(val conflicts: List<BodyMetricConflict>) : SaveEntryResult
}

object BuiltInBodyMetrics {
    const val BODY_WEIGHT_ID = "body_weight"
    const val MUSCLE_MASS_ID = "muscle_mass"
    const val HEIGHT_ID = "height"
    const val BODY_FAT_PERCENT_ID = "body_fat_percent"
    const val NECK_ID = "neck"
    const val SHOULDERS_ID = "shoulders"
    const val CHEST_ID = "chest"
    const val WAIST_ID = "waist"
    const val ABDOMEN_ID = "abdomen"
    const val HIPS_ID = "hips"
    const val BICEP_ID = "bicep"
    const val FOREARM_ID = "forearm"
    const val WRIST_ID = "wrist"
    const val THIGH_ID = "thigh"
    const val CALF_ID = "calf"

    val ALL: List<BodyMetric> = listOf(
        builtIn(BODY_WEIGHT_ID, "Масса тела", "кг", BodyMetricKind.BODY_WEIGHT, supportsSide = false, isPinned = true, pinnedOrder = 0, defaultOrder = 0),
        builtIn(MUSCLE_MASS_ID, "Мышечная масса", "кг", BodyMetricKind.MUSCLE_MASS, supportsSide = false, isPinned = false, pinnedOrder = null, defaultOrder = 1),
        builtIn(HEIGHT_ID, "Рост", "см", BodyMetricKind.HEIGHT, supportsSide = false, isPinned = false, pinnedOrder = null, defaultOrder = 2),
        builtIn(BODY_FAT_PERCENT_ID, "Процент жира", "%", BodyMetricKind.BODY_FAT_PERCENT, supportsSide = false, isPinned = false, pinnedOrder = null, defaultOrder = 3),
        builtIn(NECK_ID, "Шея", "см", BodyMetricKind.CIRCUMFERENCE, supportsSide = false, isPinned = false, pinnedOrder = null, defaultOrder = 4),
        builtIn(SHOULDERS_ID, "Плечи", "см", BodyMetricKind.CIRCUMFERENCE, supportsSide = false, isPinned = false, pinnedOrder = null, defaultOrder = 5),
        builtIn(CHEST_ID, "Грудь", "см", BodyMetricKind.CIRCUMFERENCE, supportsSide = false, isPinned = false, pinnedOrder = null, defaultOrder = 6),
        builtIn(WAIST_ID, "Талия", "см", BodyMetricKind.CIRCUMFERENCE, supportsSide = false, isPinned = false, pinnedOrder = null, defaultOrder = 7),
        builtIn(ABDOMEN_ID, "Живот", "см", BodyMetricKind.CIRCUMFERENCE, supportsSide = false, isPinned = false, pinnedOrder = null, defaultOrder = 8),
        builtIn(HIPS_ID, "Таз", "см", BodyMetricKind.CIRCUMFERENCE, supportsSide = false, isPinned = false, pinnedOrder = null, defaultOrder = 9),
        builtIn(BICEP_ID, "Бицепс", "см", BodyMetricKind.CIRCUMFERENCE, supportsSide = true, isPinned = false, pinnedOrder = null, defaultOrder = 10),
        builtIn(FOREARM_ID, "Предплечье", "см", BodyMetricKind.CIRCUMFERENCE, supportsSide = true, isPinned = false, pinnedOrder = null, defaultOrder = 11),
        builtIn(WRIST_ID, "Запястье", "см", BodyMetricKind.CIRCUMFERENCE, supportsSide = true, isPinned = false, pinnedOrder = null, defaultOrder = 12),
        builtIn(THIGH_ID, "Бедро", "см", BodyMetricKind.CIRCUMFERENCE, supportsSide = true, isPinned = false, pinnedOrder = null, defaultOrder = 13),
        builtIn(CALF_ID, "Голень", "см", BodyMetricKind.CIRCUMFERENCE, supportsSide = true, isPinned = false, pinnedOrder = null, defaultOrder = 14),
    )

    private val byIdMap = ALL.associateBy { it.id }

    fun byId(id: String): BodyMetric? = byIdMap[id]

    private fun builtIn(
        id: String,
        name: String,
        unit: String,
        kind: BodyMetricKind,
        supportsSide: Boolean,
        isPinned: Boolean,
        pinnedOrder: Int?,
        defaultOrder: Int,
    ) = BodyMetric(
        id = id,
        name = name,
        unit = unit,
        kind = kind,
        supportsSide = supportsSide,
        isBuiltIn = true,
        isPinned = isPinned,
        pinnedOrder = pinnedOrder,
        defaultOrder = defaultOrder,
    )
}

const val MILLIS_PER_MINUTE = 60_000L

fun normalizeToMinuteMillis(timestampMillis: Long): Long =
    timestampMillis - Math.floorMod(timestampMillis, MILLIS_PER_MINUTE)

fun isFutureMinute(recordedAtMinuteMillis: Long, nowMillis: Long): Boolean =
    recordedAtMinuteMillis > normalizeToMinuteMillis(nowMillis)

sealed interface MeasurementParseResult {
    data class Valid(val value: Double) : MeasurementParseResult
    data class Invalid(val message: String) : MeasurementParseResult
}

private val TENTHS_PATTERN = Regex("""^-?\d+(\.\d)?$""")
private val HUNDREDTHS_PATTERN = Regex("""^-?\d+(\.\d{1,2})?$""")

fun parseBodyMeasurementValue(raw: String, metric: BodyMetric): MeasurementParseResult {
    val normalized = raw.trim().replace(',', '.')
    if (normalized.isEmpty()) {
        return MeasurementParseResult.Invalid("Введите значение")
    }
    if (metric.kind == BodyMetricKind.CUSTOM) {
        if (!HUNDREDTHS_PATTERN.matches(normalized)) {
            return MeasurementParseResult.Invalid("Введите число с точностью до 0,01")
        }
        val value = normalized.toDoubleOrNull()
        if (value == null || !value.isFinite()) {
            return MeasurementParseResult.Invalid("Некорректное число")
        }
        return MeasurementParseResult.Valid(value)
    }
    if (!TENTHS_PATTERN.matches(normalized)) {
        return MeasurementParseResult.Invalid("Введите число с точностью до 0,1")
    }
    val value = normalized.toDoubleOrNull()
    if (value == null || !value.isFinite()) {
        return MeasurementParseResult.Invalid("Некорректное число")
    }
    return when (metric.kind) {
        BodyMetricKind.BODY_FAT_PERCENT -> {
            if (value < 0.0 || value > 100.0) {
                MeasurementParseResult.Invalid("Процент жира должен быть от 0 до 100")
            } else {
                MeasurementParseResult.Valid(value)
            }
        }
        else -> {
            if (value <= 0.0) {
                MeasurementParseResult.Invalid("Значение должно быть больше 0")
            } else {
                MeasurementParseResult.Valid(value)
            }
        }
    }
}

data class DeviationWarning(
    val metricId: String,
    val metricName: String,
    val unit: String,
    val previousValue: Double,
    val newValue: Double,
    val percentChange: Double,
    val side: MeasurementSide = MeasurementSide.UNSPECIFIED,
)

private const val DEVIATION_THRESHOLD = 0.20
private const val DEVIATION_EPSILON = 1e-9

fun checkBodyMeasurementDeviation(
    metric: BodyMetric,
    newValue: Double,
    previousValue: Double?,
    side: MeasurementSide = MeasurementSide.UNSPECIFIED,
): DeviationWarning? {
    if (metric.kind == BodyMetricKind.CUSTOM) return null
    if (previousValue == null || previousValue == 0.0) return null
    val ratio = (newValue - previousValue) / abs(previousValue)
    if (abs(ratio) <= DEVIATION_THRESHOLD + DEVIATION_EPSILON) return null
    return DeviationWarning(
        metricId = metric.id,
        metricName = metric.name,
        unit = metric.unit,
        previousValue = previousValue,
        newValue = newValue,
        percentChange = ratio * 100.0,
        side = side,
    )
}

data class TimedBodyMeasurement(
    val measurement: BodyMeasurement,
    val recordedAtMinuteMillis: Long,
)

fun buildBodyMetricSummaries(
    metrics: List<BodyMetric>,
    measurements: List<TimedBodyMeasurement>,
): List<BodyMetricSummary> {
    val grouped = measurements
        .sortedWith(
            compareByDescending<TimedBodyMeasurement> { it.recordedAtMinuteMillis }
                .thenByDescending { it.measurement.id },
        )
        .groupBy { it.measurement.metricId to it.measurement.side }

    return metrics.flatMap { metric ->
        if (!metric.supportsSide) {
            val history = grouped[metric.id to MeasurementSide.UNSPECIFIED].orEmpty()
            listOf(summaryForHistory(metric, MeasurementSide.UNSPECIFIED, history))
        } else {
            val sideSummaries = PAIRED_SIDES.mapNotNull { side ->
                val history = grouped[metric.id to side].orEmpty()
                if (history.isEmpty()) null else summaryForHistory(metric, side, history)
            }
            sideSummaries.ifEmpty {
                listOf(summaryForHistory(metric, MeasurementSide.LEFT, emptyList()))
            }
        }
    }
}

private fun summaryForHistory(
    metric: BodyMetric,
    side: MeasurementSide,
    history: List<TimedBodyMeasurement>,
): BodyMetricSummary {
    val latest = history.firstOrNull()
    val previous = history.getOrNull(1)
    return BodyMetricSummary(
        metric = metric,
        side = side,
        latest = latest?.measurement,
        latestRecordedAtMinuteMillis = latest?.recordedAtMinuteMillis,
        previousValue = previous?.measurement?.value,
    )
}

sealed interface CustomMetricSaveResult {
    data class Success(val metric: BodyMetric) : CustomMetricSaveResult
    data class InvalidName(val message: String) : CustomMetricSaveResult
    data class DuplicateName(val name: String) : CustomMetricSaveResult
    data object NotFound : CustomMetricSaveResult
    data object NotCustomMetric : CustomMetricSaveResult
}

data class ArchivedBodyMetricItem(
    val metric: BodyMetric,
    val measurementCount: Int,
)

fun formatBodyMetricUnitSuffix(metric: BodyMetric): String =
    if (metric.unit.isBlank()) "" else " (${metric.unit})"

fun normalizeBodyMetricName(raw: String): String = raw.trim().lowercase()

fun validateCustomMetricName(
    raw: String,
    existingMetrics: List<BodyMetric>,
    excludeMetricId: String? = null,
): CustomMetricSaveResult? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) {
        return CustomMetricSaveResult.InvalidName("Введите название показателя")
    }
    val normalized = trimmed.lowercase()
    val duplicate = existingMetrics.any { metric ->
        metric.id != excludeMetricId && metric.name.trim().lowercase() == normalized
    }
    return if (duplicate) CustomMetricSaveResult.DuplicateName(trimmed) else null
}
