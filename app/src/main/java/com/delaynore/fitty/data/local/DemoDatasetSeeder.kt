package com.delaynore.fitty.data.local

import androidx.room.withTransaction
import com.delaynore.fitty.data.exercises.CUSTOM_EXERCISE_ID_PREFIX
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.data.exercises.toEntity
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseOverridableProperties
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.Movement
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleMarkup
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.TrainingWeekDayStatus
import com.delaynore.fitty.domain.TrainingWeekPass
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

internal object DemoDatasetSeeder {
    suspend fun seed(
        database: FittyDatabase,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ) = runStorageOperation {
        database.withTransaction {
            val programs = database.programs()
            val trainingWeeks = database.trainingWeeks()
            val workouts = database.workouts()
            val customExercises = database.customExercises()

            // 1. Custom exercise in catalog
            val demoCustomId = "${CUSTOM_EXERCISE_ID_PREFIX}demo-face-pull"
            customExercises.insert(
                Exercise.Custom(
                    id = demoCustomId,
                    name = "Тяга резины к лицу (демо)",
                    type = ExerciseType.REPS,
                    primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BAND),
                    primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PULL),
                    properties = ExerciseOverridableProperties(
                        muscles = MuscleMarkup(
                            primary = setOf(MuscleId.DELTOID_POSTERIOR, MuscleId.SHOULDERS),
                            assisting = setOf(MuscleId.BACK),
                        ),
                        difficulty = TechniqueDifficulty.BEGINNER,
                        technique = "Тяни резину к уровню лба, разводя локти в стороны и сводя лопатки.",
                    ),
                ).toEntity(),
            )

            // 2. Active alternating-week program (4 days covering all 4 exercise types)
            val upperLowerId = programs.insertProgram(
                TrainingProgramEntity(
                    name = "Верх / Низ 4 дня",
                    alternatingWeeks = true,
                    lightWeekRule = LightWeekRule.EASIER_SETS,
                ),
            )
            programs.selectHomeProgram(HomeProgramEntity(programId = upperLowerId))

            val day1Id = programs.insertDay(TrainingDayEntity(upperLowerId, "Верх тела · Жим и спина", position = 0))
            val day2Id = programs.insertDay(TrainingDayEntity(upperLowerId, "Низ тела · Присед и тяга", position = 1))
            val day3Id = programs.insertDay(TrainingDayEntity(upperLowerId, "Плечи, руки и кор", position = 2))
            val day4Id = programs.insertDay(TrainingDayEntity(upperLowerId, "Кардио и восстановление", position = 3))

            listOf(
                TrainingExerciseEntity(day1Id, "Жим штанги лёжа", 4, 6, position = 0, catalogExerciseId = "barbell-bench-press", type = ExerciseType.WEIGHT_AND_REPS, recommendedRepetitionsMax = 8),
                TrainingExerciseEntity(day1Id, "Тяга штанги в наклоне", 3, 8, position = 1, catalogExerciseId = "barbell-bent-over-row", type = ExerciseType.WEIGHT_AND_REPS, recommendedRepetitionsMax = 10),
                TrainingExerciseEntity(day1Id, "Жим гантелей сидя", 3, 10, position = 2, catalogExerciseId = "dumbbell-shoulder-press", type = ExerciseType.WEIGHT_AND_REPS, recommendedRepetitionsMax = 12),
                TrainingExerciseEntity(day2Id, "Приседания со штангой", 4, 6, position = 0, catalogExerciseId = "barbell-squat", type = ExerciseType.WEIGHT_AND_REPS, recommendedRepetitionsMax = 8),
                TrainingExerciseEntity(day2Id, "Румынская тяга", 3, 8, position = 1, catalogExerciseId = "romanian-deadlift", type = ExerciseType.WEIGHT_AND_REPS, recommendedRepetitionsMax = 10),
                TrainingExerciseEntity(day3Id, "Подтягивания", 3, 8, position = 0, catalogExerciseId = "pull-up", type = ExerciseType.REPS, recommendedRepetitionsMax = 12),
                TrainingExerciseEntity(day3Id, "Тяга резины к лицу (демо)", 3, 15, position = 1, catalogExerciseId = demoCustomId, type = ExerciseType.REPS),
                TrainingExerciseEntity(day3Id, "Планка на предплечьях", 3, null, position = 2, catalogExerciseId = "plank", type = ExerciseType.DURATION, recommendedDurationSeconds = 60),
                TrainingExerciseEntity(day4Id, "Гребной тренажёр", 2, null, position = 0, type = ExerciseType.DISTANCE, recommendedDistanceMeters = 2000.0),
                TrainingExerciseEntity(day4Id, "Боковая планка", 2, null, position = 1, type = ExerciseType.DURATION, recommendedDurationSeconds = 45),
            ).forEach { programs.insertExercise(it) }

            // Active training week pass: day 1 completed, day 2 skipped, days 3 & 4 todo
            trainingWeeks.saveDomainPass(
                programId = upperLowerId,
                pass = TrainingWeekPass(
                    variant = TrainingWeekVariant.HEAVY,
                    proposedVariant = TrainingWeekVariant.HEAVY,
                    dayStatuses = mapOf(
                        day1Id to TrainingWeekDayStatus.COMPLETED,
                        day2Id to TrainingWeekDayStatus.SKIPPED,
                    ),
                    lastResolvedDayId = day2Id,
                ),
            )

            // 3. Second regular program
            val bodyweightId = programs.insertProgram(
                TrainingProgramEntity(
                    name = "Свой вес на улице",
                    alternatingWeeks = false,
                ),
            )
            val bwDay1Id = programs.insertDay(TrainingDayEntity(bodyweightId, "Турник, брусья и кор", position = 0))
            listOf(
                TrainingExerciseEntity(bwDay1Id, "Подтягивания", 4, 10, position = 0, catalogExerciseId = "pull-up", type = ExerciseType.REPS),
                TrainingExerciseEntity(bwDay1Id, "Отжимания на брусьях", 3, 12, position = 1, catalogExerciseId = "dips", type = ExerciseType.REPS),
                TrainingExerciseEntity(bwDay1Id, "Планка на предплечьях", 3, null, position = 2, catalogExerciseId = "plank", type = ExerciseType.DURATION, recommendedDurationSeconds = 60),
            ).forEach { programs.insertExercise(it) }

            fun millis(date: LocalDate, hour: Int, minute: Int, second: Int = 0): Long =
                ZonedDateTime.of(date.year, date.monthValue, date.dayOfMonth, hour, minute, second, 0, zoneId)
                    .toInstant()
                    .toEpochMilli()

            suspend fun insertCompleted(
                programName: String,
                dayName: String,
                startedAt: Long,
                finishedAt: Long,
                weekVariant: WeekVariant = WeekVariant.REGULAR,
                isLightened: Boolean = false,
                programId: Long? = upperLowerId,
                dayId: Long? = day1Id,
                exercises: List<DemoExercise>,
            ) {
                val sessionId = workouts.insertSession(
                    WorkoutSessionEntity(
                        programName = programName,
                        dayName = dayName,
                        startedAtMillis = startedAt,
                        finishedAtMillis = finishedAt,
                        programId = programId,
                        trainingDayId = dayId,
                        weekVariant = weekVariant,
                        isLightened = isLightened,
                    ),
                )
                workouts.insertExercises(
                    exercises.mapIndexed { pos, ex ->
                        WorkoutExerciseEntity(
                            sessionId = sessionId,
                            position = pos,
                            name = ex.name,
                            type = ex.type,
                            hasEverLoggedSet = true,
                        )
                    },
                )
                val stored = workouts.workoutSnapshot(sessionId) ?: return
                stored.exercises.sortedBy { it.exercise.position }.forEachIndexed { idx, storedEx ->
                    val demoEx = exercises[idx]
                    demoEx.sets.forEachIndexed { setIdx, set ->
                        workouts.insertSet(
                            LoggedSetEntity(
                                exerciseId = storedEx.exercise.id,
                                position = setIdx + 1,
                                weightKg = set.weightKg,
                                repetitions = set.reps,
                                durationSeconds = set.durationSeconds,
                                distanceMeters = set.distanceMeters,
                            ),
                        )
                    }
                }
            }

            // ===== CURRENT MONTH (anchored to today) =====
            // Today: 2 workouts -> heavy + lightened regular (badge "2", amber + lavender dot, today outline + lime)
            val todayEveningEnd = millis(today, 19, 20)
            insertCompleted(
                programName = "Верх / Низ 4 дня",
                dayName = "Верх тела · Жим и спина",
                startedAt = todayEveningEnd - 58 * 60_000L,
                finishedAt = todayEveningEnd,
                weekVariant = WeekVariant.HEAVY,
                isLightened = false,
                exercises = listOf(
                    DemoExercise.weighted("Жим штанги лёжа", listOf(80.0 to 6, 80.0 to 6, 80.0 to 5, 75.0 to 7)),
                    DemoExercise.weighted("Тяга штанги в наклоне", listOf(70.0 to 8, 70.0 to 8, 70.0 to 8)),
                    DemoExercise.weighted("Жим гантелей сидя", listOf(22.5 to 10, 22.5 to 10, 22.5 to 9)),
                ),
            )
            val todayMorningEnd = millis(today, 8, 15)
            insertCompleted(
                programName = "Свой вес на улице",
                dayName = "Кор и мобильность · Утро",
                startedAt = todayMorningEnd - 26 * 60_000L,
                finishedAt = todayMorningEnd,
                weekVariant = WeekVariant.REGULAR,
                isLightened = true,
                programId = bodyweightId,
                dayId = bwDay1Id,
                exercises = listOf(
                    DemoExercise.duration("Планка на предплечьях", listOf(60, 60, 50)),
                    DemoExercise.reps("Подтягивания", listOf(8, 8, 7)),
                ),
            )

            // Spread additional edge-case sessions earlier in the current month (or previous month if today is day 1)
            val currentMonth = YearMonth.from(today)
            fun earlierDay(offset: Int): LocalDate {
                val candidate = today.minusDays(offset.toLong())
                return if (YearMonth.from(candidate) == currentMonth) candidate else currentMonth.atDay(1)
            }

            // Heavy + Lightened
            if (today.dayOfMonth >= 3) {
                val d = earlierDay(2)
                val end = millis(d, 12, 10)
                insertCompleted(
                    programName = "Верх / Низ 4 дня",
                    dayName = "Низ тела · Присед и тяга",
                    startedAt = end - 60 * 60_000L,
                    finishedAt = end,
                    weekVariant = WeekVariant.HEAVY,
                    isLightened = true,
                    dayId = day2Id,
                    exercises = listOf(
                        DemoExercise.weighted("Приседания со штангой", listOf(85.0 to 6, 85.0 to 6, 85.0 to 6)),
                        DemoExercise.weighted("Румынская тяга", listOf(75.0 to 8, 75.0 to 8, 75.0 to 8)),
                    ),
                )
            }

            // Midnight crossing (23:30 -> 00:45)
            if (today.dayOfMonth >= 5) {
                val d = earlierDay(4)
                val start = millis(d.minusDays(1), 23, 30)
                val end = millis(d, 0, 45)
                insertCompleted(
                    programName = "Верх / Низ 4 дня",
                    dayName = "Фуллбоди · Поздняя сессия (23:30 → 00:45)",
                    startedAt = start,
                    finishedAt = end,
                    weekVariant = WeekVariant.REGULAR,
                    exercises = listOf(
                        DemoExercise.weighted("Жим гантелей на наклонной", listOf(26.0 to 10, 26.0 to 10, 26.0 to 9)),
                        DemoExercise.weighted("Тяга верхнего блока", listOf(55.0 to 10, 55.0 to 10, 55.0 to 10)),
                    ),
                )
            }

            // Light + Lightened
            if (today.dayOfMonth >= 7) {
                val d = earlierDay(6)
                val end = millis(d, 19, 47)
                insertCompleted(
                    programName = "Верх / Низ 4 дня",
                    dayName = "Плечи и руки · Лёгкая",
                    startedAt = end - 42 * 60_000L,
                    finishedAt = end,
                    weekVariant = WeekVariant.LIGHT,
                    isLightened = true,
                    dayId = day3Id,
                    exercises = listOf(
                        DemoExercise.weighted("Махи гантелями в стороны", listOf(10.0 to 15, 10.0 to 15, 10.0 to 14)),
                        DemoExercise.weighted("Подъём штанги на бицепс", listOf(30.0 to 12, 30.0 to 12, 30.0 to 11)),
                    ),
                )
            }

            // Standalone lightened (lavender)
            if (today.dayOfMonth >= 9) {
                val d = earlierDay(8)
                val end = millis(d, 16, 52)
                insertCompleted(
                    programName = "Свой вес на улице",
                    dayName = "Спина и кор · По самочувствию",
                    startedAt = end - 37 * 60_000L,
                    finishedAt = end,
                    weekVariant = WeekVariant.REGULAR,
                    isLightened = true,
                    programId = bodyweightId,
                    dayId = bwDay1Id,
                    exercises = listOf(
                        DemoExercise.weighted("Тяга горизонтального блока", listOf(50.0 to 12, 50.0 to 12, 50.0 to 12)),
                        DemoExercise.duration("Боковая планка", listOf(45, 45)),
                    ),
                )
            }

            // Planned light (sky blue) with distance
            if (today.dayOfMonth >= 11) {
                val d = earlierDay(10)
                val end = millis(d, 8, 48)
                insertCompleted(
                    programName = "Верх / Низ 4 дня",
                    dayName = "Кардио и техника · Лёгкая",
                    startedAt = end - 28 * 60_000L,
                    finishedAt = end,
                    weekVariant = WeekVariant.LIGHT,
                    dayId = day4Id,
                    exercises = listOf(
                        DemoExercise.distance("Гребной тренажёр", listOf(2000.0, 1500.0)),
                    ),
                )
            }

            // Forgotten timer (> 8 hours -> duration omitted on card & excluded from monthly sum)
            if (today.dayOfMonth >= 13) {
                val d = currentMonth.atDay(1)
                val start = millis(d, 9, 0)
                val end = millis(d, 18, 15)
                insertCompleted(
                    programName = "Верх / Низ 4 дня",
                    dayName = "Верх тела · Забытый таймер (> 8 ч)",
                    startedAt = start,
                    finishedAt = end,
                    weekVariant = WeekVariant.REGULAR,
                    exercises = listOf(
                        DemoExercise.weighted("Жим гантелей лёжа", listOf(28.0 to 10, 28.0 to 10, 28.0 to 10)),
                    ),
                )
            }

            // ===== 1 MONTH AGO (full span: 1st, mid, last day + < 1 min session) =====
            val prevMonth = currentMonth.minusMonths(1)
            val prevLast = prevMonth.atEndOfMonth()
            insertCompleted(
                programName = "Верх / Низ 4 дня",
                dayName = "Ноги и спина · Финал месяца",
                startedAt = millis(prevLast, 18, 40),
                finishedAt = millis(prevLast, 19, 45),
                weekVariant = WeekVariant.HEAVY,
                dayId = day2Id,
                exercises = listOf(
                    DemoExercise.weighted("Становая тяга", listOf(110.0 to 5, 110.0 to 5, 110.0 to 5)),
                    DemoExercise.weighted("Жим ногами", listOf(150.0 to 10, 150.0 to 10, 150.0 to 10)),
                ),
            )
            val prevMid = prevMonth.atDay(18)
            insertCompleted(
                programName = "Свой вес на улице",
                dayName = "Кор и разминка (< 1 мин)",
                startedAt = millis(prevMid, 9, 10, 0),
                finishedAt = millis(prevMid, 9, 10, 42),
                weekVariant = WeekVariant.REGULAR,
                isLightened = true,
                programId = bodyweightId,
                dayId = bwDay1Id,
                exercises = listOf(
                    DemoExercise.duration("Планка на предплечьях", listOf(42)),
                ),
            )
            val prevLight = prevMonth.atDay(10)
            insertCompleted(
                programName = "Верх / Низ 4 дня",
                dayName = "Верх тела · Лёгкая неделя",
                startedAt = millis(prevLight, 18, 50),
                finishedAt = millis(prevLight, 19, 36),
                weekVariant = WeekVariant.LIGHT,
                exercises = listOf(
                    DemoExercise.weighted("Жим гантелей лёжа", listOf(24.0 to 12, 24.0 to 12, 24.0 to 12)),
                ),
            )
            val prevFirst = prevMonth.atDay(1)
            insertCompleted(
                programName = "Верх / Низ 4 дня",
                dayName = "Старт месяца · База",
                startedAt = millis(prevFirst, 17, 20),
                finishedAt = millis(prevFirst, 18, 10),
                weekVariant = WeekVariant.REGULAR,
                exercises = listOf(
                    DemoExercise.weighted("Жим штанги лёжа", listOf(72.5 to 8, 72.5 to 8, 72.5 to 8)),
                ),
            )

            // ===== 2 MONTHS AGO: EMPTY MONTH IN RANGE =====

            // ===== 3 MONTHS AGO: NO WEIGHTED SETS (tonnage hidden) =====
            val noWeightMonth = currentMonth.minusMonths(3)
            insertCompleted(
                programName = "Свой вес на улице",
                dayName = "Турник, брусья и кор",
                startedAt = millis(noWeightMonth.atDay(22), 17, 10),
                finishedAt = millis(noWeightMonth.atDay(22), 17, 48),
                weekVariant = WeekVariant.REGULAR,
                programId = bodyweightId,
                dayId = bwDay1Id,
                exercises = listOf(
                    DemoExercise.reps("Подтягивания", listOf(10, 10, 9, 8)),
                    DemoExercise.reps("Отжимания на брусьях", listOf(14, 14, 12)),
                    DemoExercise.duration("Планка на предплечьях", listOf(75, 65)),
                ),
            )
            insertCompleted(
                programName = "Свой вес на улице",
                dayName = "Пробежка 5 км и растяжка",
                startedAt = millis(noWeightMonth.atDay(12), 8, 15),
                finishedAt = millis(noWeightMonth.atDay(12), 8, 51),
                weekVariant = WeekVariant.LIGHT,
                programId = bodyweightId,
                dayId = bwDay1Id,
                exercises = listOf(
                    DemoExercise.distance("Бег на улице", listOf(5000.0)),
                    DemoExercise.duration("Растяжка ног", listOf(180)),
                ),
            )

            // ===== 4 MONTHS AGO: SUB-1000 KG (840 кг) & EARLIEST BOUNDARY =====
            val earliestMonth = currentMonth.minusMonths(4)
            insertCompleted(
                programName = "Верх / Низ 4 дня",
                dayName = "Вводная силовая · Старт",
                startedAt = millis(earliestMonth.atDay(15), 18, 30),
                finishedAt = millis(earliestMonth.atDay(15), 19, 12),
                weekVariant = WeekVariant.REGULAR,
                exercises = listOf(
                    DemoExercise.weighted("Жим гантелей лёжа", listOf(14.0 to 10, 14.0 to 10, 14.0 to 10)),
                    DemoExercise.weighted("Тяга гантели к поясу", listOf(14.0 to 10, 14.0 to 10, 14.0 to 10)),
                ),
            )
        }
    }

    private data class DemoSet(
        val weightKg: Double? = null,
        val reps: Int? = null,
        val durationSeconds: Int? = null,
        val distanceMeters: Double? = null,
    )

    private data class DemoExercise(
        val name: String,
        val type: ExerciseType,
        val sets: List<DemoSet>,
    ) {
        companion object {
            fun weighted(name: String, sets: List<Pair<Double, Int>>) = DemoExercise(
                name = name,
                type = ExerciseType.WEIGHT_AND_REPS,
                sets = sets.map { (w, r) -> DemoSet(weightKg = w, reps = r) },
            )

            fun reps(name: String, sets: List<Int>) = DemoExercise(
                name = name,
                type = ExerciseType.REPS,
                sets = sets.map { DemoSet(reps = it) },
            )

            fun duration(name: String, sets: List<Int>) = DemoExercise(
                name = name,
                type = ExerciseType.DURATION,
                sets = sets.map { DemoSet(durationSeconds = it) },
            )

            fun distance(name: String, sets: List<Double>) = DemoExercise(
                name = name,
                type = ExerciseType.DISTANCE,
                sets = sets.map { DemoSet(distanceMeters = it) },
            )
        }
    }
}
