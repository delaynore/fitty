package com.delaynore.fitty.data.local

import androidx.room.withTransaction
import com.delaynore.fitty.data.exercises.BuiltInExercises
import com.delaynore.fitty.data.exercises.CUSTOM_EXERCISE_ID_PREFIX
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.data.exercises.toEntity
import com.delaynore.fitty.data.workouts.toStoredSnapshot
import com.delaynore.fitty.domain.BodyMetricKind
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseOverridableProperties
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.Movement
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleMarkup
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.TrainingWeekDayStatus
import com.delaynore.fitty.domain.TrainingWeekPass
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.calendarWeekStart
import com.delaynore.fitty.domain.normalizeToMinuteMillis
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
            val bodyMeasurements = database.bodyMeasurements()

            // 1. Custom exercises in catalog (REPS + ASSISTANCE gravitron for analytics coverage)
            val demoCustomFacePullId = "${CUSTOM_EXERCISE_ID_PREFIX}demo-face-pull"
            val demoFacePull = Exercise.Custom(
                id = demoCustomFacePullId,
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
            )
            customExercises.insert(demoFacePull.toEntity())

            val demoGravitronId = "${CUSTOM_EXERCISE_ID_PREFIX}demo-gravitron-pull-up"
            val demoGravitron = Exercise.Custom(
                id = demoGravitronId,
                name = "Подтягивания в гравитроне (демо)",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.GRAVITRON),
                weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
                primaryMovement = MovementSelection.Specific(Movement.VERTICAL_PULL),
                properties = ExerciseOverridableProperties(
                    muscles = MuscleMarkup(
                        primary = setOf(MuscleId.LATISSIMUS_DORSI),
                        assisting = setOf(MuscleId.BICEPS, MuscleId.FOREARMS),
                    ),
                    difficulty = TechniqueDifficulty.BEGINNER,
                    technique = "Выбери противовес так, чтобы выполнить подход чисто и без рывков.",
                ),
            )
            customExercises.insert(demoGravitron.toEntity())

            val catalogById: Map<String, Exercise> =
                BuiltInExercises.exercises.associateBy { it.id } +
                    mapOf(
                        demoCustomFacePullId to demoFacePull,
                        demoGravitronId to demoGravitron,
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
                TrainingExerciseEntity(day1Id, "Тяга штанги в наклоне", 3, 8, position = 1, catalogExerciseId = "barbell-row", type = ExerciseType.WEIGHT_AND_REPS, recommendedRepetitionsMax = 10),
                TrainingExerciseEntity(day1Id, "Тяга гантели в наклоне", 3, 10, position = 2, catalogExerciseId = "dumbbell-row", type = ExerciseType.WEIGHT_AND_REPS, recommendedRepetitionsMax = 12),
                TrainingExerciseEntity(day1Id, "Жим гантелей над головой", 3, 10, position = 3, catalogExerciseId = "dumbbell-shoulder-press", type = ExerciseType.WEIGHT_AND_REPS, recommendedRepetitionsMax = 12),
                TrainingExerciseEntity(day2Id, "Приседания со штангой", 4, 6, position = 0, catalogExerciseId = "barbell-squat", type = ExerciseType.WEIGHT_AND_REPS, recommendedRepetitionsMax = 8),
                TrainingExerciseEntity(day2Id, "Румынская тяга со штангой", 3, 8, position = 1, catalogExerciseId = "romanian-deadlift", type = ExerciseType.WEIGHT_AND_REPS, recommendedRepetitionsMax = 10),
                TrainingExerciseEntity(day3Id, "Подтягивания", 3, 8, position = 0, catalogExerciseId = "pull-up", type = ExerciseType.REPS, recommendedRepetitionsMax = 12),
                TrainingExerciseEntity(day3Id, "Тяга резины к лицу (демо)", 3, 15, position = 1, catalogExerciseId = demoCustomFacePullId, type = ExerciseType.REPS),
                TrainingExerciseEntity(day3Id, "Планка на предплечьях", 3, null, position = 2, catalogExerciseId = "plank", type = ExerciseType.DURATION, recommendedDurationSeconds = 60),
                TrainingExerciseEntity(day4Id, "Бег", 2, null, position = 0, catalogExerciseId = "running", type = ExerciseType.DISTANCE, recommendedDistanceMeters = 2000.0),
                TrainingExerciseEntity(day4Id, "Боковая планка", 2, null, position = 1, catalogExerciseId = "side-plank", type = ExerciseType.DURATION, recommendedDurationSeconds = 45),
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
                TrainingExerciseEntity(bwDay1Id, "Отжимания", 3, 15, position = 1, catalogExerciseId = "push-up", type = ExerciseType.REPS),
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
                        val resolved = ex.catalogId?.let { catalogById[it] }?.resolveBaseVariant()
                        WorkoutExerciseEntity(
                            sessionId = sessionId,
                            position = pos,
                            name = ex.name,
                            catalogExerciseId = ex.catalogId,
                            catalogVariantId = resolved?.variantId,
                            type = ex.type,
                            hasEverLoggedSet = true,
                            snapshot = resolved?.toStoredSnapshot(),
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

            // ===== CURRENT WEEK (anchored to today; covers all 4 ExerciseTypes, Per-side set & Assistance) =====
            val currentWeekStart = calendarWeekStart(today)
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
                    DemoExercise.weighted("Жим штанги лёжа", listOf(82.5 to 6, 80.0 to 6, 80.0 to 5, 75.0 to 7), "barbell-bench-press"),
                    DemoExercise.weighted("Тяга штанги в наклоне", listOf(70.0 to 8, 70.0 to 8, 70.0 to 8), "barbell-row"),
                    DemoExercise.weighted("Тяга гантели в наклоне", listOf(28.0 to 10, 28.0 to 10, 28.0 to 10), "dumbbell-row"),
                    DemoExercise.weighted("Подтягивания в гравитроне (демо)", listOf(20.0 to 10, 20.0 to 10), demoGravitronId),
                ),
            )
            val todayMorningEnd = millis(today, 8, 15)
            insertCompleted(
                programName = "Свой вес на улице",
                dayName = "Кор, турник и пробежка · Утро",
                startedAt = todayMorningEnd - 32 * 60_000L,
                finishedAt = todayMorningEnd,
                weekVariant = WeekVariant.REGULAR,
                isLightened = true,
                programId = bodyweightId,
                dayId = bwDay1Id,
                exercises = listOf(
                    DemoExercise.reps("Подтягивания", listOf(9, 8, 8), "pull-up"),
                    DemoExercise.duration("Планка на предплечьях", listOf(60, 60, 50), "plank"),
                    DemoExercise.duration("Боковая планка", listOf(45, 45), "side-plank"),
                    DemoExercise.distance("Бег", listOf(2500.0, 1000.0), "running"),
                ),
            )

            // Earlier in current week (if today is Wed or later): Heavy + Lightened lower body
            if (today.isAfter(currentWeekStart.plusDays(1))) {
                val d = currentWeekStart
                val end = millis(d, 18, 15)
                insertCompleted(
                    programName = "Верх / Низ 4 дня",
                    dayName = "Низ тела · Присед и тяга",
                    startedAt = end - 62 * 60_000L,
                    finishedAt = end,
                    weekVariant = WeekVariant.HEAVY,
                    isLightened = true,
                    dayId = day2Id,
                    exercises = listOf(
                        DemoExercise.weighted("Приседания со штангой", listOf(90.0 to 6, 90.0 to 6, 90.0 to 6), "barbell-squat"),
                        DemoExercise.weighted("Румынская тяга со штангой", listOf(80.0 to 8, 80.0 to 8, 80.0 to 8), "romanian-deadlift"),
                    ),
                )
            }

            // ===== PREVIOUS WEEK (WEIGHT_AND_REPS + REPS only -> Duration & Distance KPIs hidden) =====
            val prevWeekStart = currentWeekStart.minusWeeks(1)
            insertCompleted(
                programName = "Верх / Низ 4 дня",
                dayName = "Верх тела · Жим и спина",
                startedAt = millis(prevWeekStart.plusDays(1), 18, 10),
                finishedAt = millis(prevWeekStart.plusDays(1), 19, 5),
                weekVariant = WeekVariant.HEAVY,
                dayId = day1Id,
                exercises = listOf(
                    DemoExercise.weighted("Жим штанги лёжа", listOf(77.5 to 6, 77.5 to 6, 77.5 to 6, 75.0 to 6), "barbell-bench-press"),
                    DemoExercise.weighted("Тяга штанги в наклоне", listOf(67.5 to 8, 67.5 to 8, 67.5 to 8), "barbell-row"),
                    DemoExercise.weighted("Жим гантелей над головой", listOf(20.0 to 10, 20.0 to 10, 20.0 to 9), "dumbbell-shoulder-press"),
                ),
            )
            // Midnight crossing (23:30 -> 00:45) inside previous week
            val midnightTarget = prevWeekStart.plusDays(3)
            insertCompleted(
                programName = "Верх / Низ 4 дня",
                dayName = "Фуллбоди · Поздняя сессия (23:30 → 00:45)",
                startedAt = millis(midnightTarget.minusDays(1), 23, 30),
                finishedAt = millis(midnightTarget, 0, 45),
                weekVariant = WeekVariant.REGULAR,
                exercises = listOf(
                    DemoExercise.weighted("Жим гантелей лёжа", listOf(26.0 to 10, 26.0 to 10, 26.0 to 9), "dumbbell-bench-press"),
                    DemoExercise.weighted("Тяга верхнего блока", listOf(55.0 to 10, 55.0 to 10, 55.0 to 10), "lat-pulldown"),
                    DemoExercise.reps("Тяга резины к лицу (демо)", listOf(15, 15, 14), demoCustomFacePullId),
                ),
            )
            insertCompleted(
                programName = "Верх / Низ 4 дня",
                dayName = "Плечи и руки · Лёгкая",
                startedAt = millis(prevWeekStart.plusDays(5), 19, 5),
                finishedAt = millis(prevWeekStart.plusDays(5), 19, 47),
                weekVariant = WeekVariant.LIGHT,
                isLightened = true,
                dayId = day3Id,
                exercises = listOf(
                    DemoExercise.weighted("Подъём гантелей в стороны", listOf(10.0 to 15, 10.0 to 15, 10.0 to 14), "dumbbell-lateral-raise"),
                    DemoExercise.weighted("Сгибания рук со штангой", listOf(30.0 to 12, 30.0 to 12, 30.0 to 11), "barbell-curl"),
                ),
            )

            // ===== 2 WEEKS AGO: EMPTY CALENDAR WEEK (for testing empty-week state in Analytics) =====

            // ===== 3 WEEKS AGO: LIGHTENED + DISTANCE + FORGOTTEN TIMER (> 8h) =====
            val threeWeeksAgoStart = currentWeekStart.minusWeeks(3)
            insertCompleted(
                programName = "Свой вес на улице",
                dayName = "Спина и кор · По самочувствию",
                startedAt = millis(threeWeeksAgoStart.plusDays(1), 16, 15),
                finishedAt = millis(threeWeeksAgoStart.plusDays(1), 16, 52),
                weekVariant = WeekVariant.REGULAR,
                isLightened = true,
                programId = bodyweightId,
                dayId = bwDay1Id,
                exercises = listOf(
                    DemoExercise.weighted("Тяга нижнего блока", listOf(50.0 to 12, 50.0 to 12, 50.0 to 12), "cable-row"),
                    DemoExercise.duration("Боковая планка", listOf(45, 45), "side-plank"),
                ),
            )
            insertCompleted(
                programName = "Верх / Низ 4 дня",
                dayName = "Кардио и техника · Лёгкая",
                startedAt = millis(threeWeeksAgoStart.plusDays(3), 8, 20),
                finishedAt = millis(threeWeeksAgoStart.plusDays(3), 8, 48),
                weekVariant = WeekVariant.LIGHT,
                dayId = day4Id,
                exercises = listOf(
                    DemoExercise.distance("Бег", listOf(2000.0, 1500.0), "running"),
                ),
            )
            insertCompleted(
                programName = "Верх / Низ 4 дня",
                dayName = "Верх тела · Забытый таймер (> 8 ч)",
                startedAt = millis(threeWeeksAgoStart.plusDays(5), 9, 0),
                finishedAt = millis(threeWeeksAgoStart.plusDays(5), 18, 15),
                weekVariant = WeekVariant.REGULAR,
                exercises = listOf(
                    DemoExercise.weighted("Жим гантелей лёжа", listOf(28.0 to 10, 28.0 to 10, 28.0 to 10), "dumbbell-bench-press"),
                ),
            )

            // ===== 1 MONTH AGO (full span: 1st, mid, last day + < 1 min session) =====
            val currentMonth = YearMonth.from(today)
            val prevMonth = currentMonth.minusMonths(1)
            val prevLast = prevMonth.atEndOfMonth()
            // Avoid colliding with the intentionally empty week (2 weeks ago)
            val emptyWeekStart = currentWeekStart.minusWeeks(2)
            val emptyWeekEnd = emptyWeekStart.plusDays(6)
            fun avoidEmptyWeek(date: LocalDate): LocalDate =
                if (!date.isBefore(emptyWeekStart) && !date.isAfter(emptyWeekEnd)) {
                    emptyWeekStart.minusDays(1)
                } else {
                    date
                }

            val prevLastSafe = avoidEmptyWeek(prevLast)
            insertCompleted(
                programName = "Верх / Низ 4 дня",
                dayName = "Ноги и спина · Финал месяца",
                startedAt = millis(prevLastSafe, 18, 40),
                finishedAt = millis(prevLastSafe, 19, 45),
                weekVariant = WeekVariant.HEAVY,
                dayId = day2Id,
                exercises = listOf(
                    DemoExercise.weighted("Становая тяга", listOf(110.0 to 5, 110.0 to 5, 110.0 to 5), "deadlift"),
                    DemoExercise.weighted("Жим ногами", listOf(150.0 to 10, 150.0 to 10, 150.0 to 10), "leg-press"),
                ),
            )
            val prevMid = avoidEmptyWeek(prevMonth.atDay(18))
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
                    DemoExercise.duration("Планка на предплечьях", listOf(42), "plank"),
                ),
            )
            val prevLight = avoidEmptyWeek(prevMonth.atDay(10))
            insertCompleted(
                programName = "Верх / Низ 4 дня",
                dayName = "Верх тела · Лёгкая неделя",
                startedAt = millis(prevLight, 18, 50),
                finishedAt = millis(prevLight, 19, 36),
                weekVariant = WeekVariant.LIGHT,
                exercises = listOf(
                    DemoExercise.weighted("Жим гантелей лёжа", listOf(24.0 to 12, 24.0 to 12, 24.0 to 12), "dumbbell-bench-press"),
                ),
            )
            val prevFirst = avoidEmptyWeek(prevMonth.atDay(1))
            insertCompleted(
                programName = "Верх / Низ 4 дня",
                dayName = "Старт месяца · База",
                startedAt = millis(prevFirst, 17, 20),
                finishedAt = millis(prevFirst, 18, 10),
                weekVariant = WeekVariant.REGULAR,
                exercises = listOf(
                    DemoExercise.weighted("Жим штанги лёжа", listOf(72.5 to 8, 72.5 to 8, 72.5 to 8), "barbell-bench-press"),
                ),
            )

            // ===== HISTORICAL STREAK & REP-MAX PROGRESSION (strictly inside prevMonth, preserving empty week -2w and empty month -2m) =====
            val prevMonthFirst = prevMonth.atDay(1)
            val prevMonthLast = prevMonth.atEndOfMonth()
            val streakWeekCandidates = (4L..7L)
                .map { currentWeekStart.minusWeeks(it) }
                .sorted()
            val repMaxBenchSteps = listOf(
                listOf(60.0 to 12, 60.0 to 12, 60.0 to 12),
                listOf(65.0 to 10, 65.0 to 10, 65.0 to 10),
                listOf(82.5 to 5, 82.5 to 5, 82.5 to 5),
                listOf(87.5 to 3, 87.5 to 3, 87.5 to 3),
            )
            streakWeekCandidates.forEachIndexed { idx, weekStart ->
                val validDays = (0L..6L)
                    .map { weekStart.plusDays(it) }
                    .filter { day ->
                        !day.isBefore(prevMonthFirst) &&
                            !day.isAfter(prevMonthLast) &&
                            (day.isBefore(emptyWeekStart) || day.isAfter(emptyWeekEnd)) &&
                            day != prevFirst && day != prevLight && day != prevMid && day != prevLastSafe
                    }
                val firstDay = validDays.firstOrNull() ?: return@forEachIndexed
                val benchSets = repMaxBenchSteps.getOrElse(idx) { repMaxBenchSteps.last() }
                insertCompleted(
                    programName = "Верх / Низ 4 дня",
                    dayName = "Силовой цикл · Неделя ${idx + 1}",
                    startedAt = millis(firstDay, 12, 0),
                    finishedAt = millis(firstDay, 12, 52),
                    weekVariant = if (idx % 2 == 0) WeekVariant.HEAVY else WeekVariant.LIGHT,
                    dayId = day1Id,
                    exercises = listOf(
                        DemoExercise.weighted("Жим штанги лёжа", benchSets, "barbell-bench-press"),
                        DemoExercise.weighted("Тяга штанги в наклоне", listOf(60.0 + idx * 2.5 to 8, 60.0 + idx * 2.5 to 8, 60.0 + idx * 2.5 to 8), "barbell-row"),
                    ),
                )
                validDays.drop(1).firstOrNull()?.let { secondDay ->
                    insertCompleted(
                        programName = "Верх / Низ 4 дня",
                        dayName = "Низ тела · Прогрессия",
                        startedAt = millis(secondDay, 12, 10),
                        finishedAt = millis(secondDay, 13, 0),
                        weekVariant = WeekVariant.REGULAR,
                        dayId = day2Id,
                        exercises = listOf(
                            DemoExercise.weighted("Приседания со штангой", listOf(80.0 + idx * 2.5 to 6, 80.0 + idx * 2.5 to 6, 80.0 + idx * 2.5 to 6), "barbell-squat"),
                            DemoExercise.weighted("Румынская тяга со штангой", listOf(70.0 + idx * 2.5 to 8, 70.0 + idx * 2.5 to 8), "romanian-deadlift"),
                        ),
                    )
                }
                validDays.drop(2).firstOrNull()?.let { thirdDay ->
                    insertCompleted(
                        programName = "Свой вес на улице",
                        dayName = "Подтягивания и кор · Серия",
                        startedAt = millis(thirdDay, 11, 30),
                        finishedAt = millis(thirdDay, 12, 5),
                        weekVariant = WeekVariant.LIGHT,
                        programId = bodyweightId,
                        dayId = bwDay1Id,
                        exercises = listOf(
                            DemoExercise.reps("Подтягивания", listOf(7 + idx, 7 + idx, 6 + idx), "pull-up"),
                            DemoExercise.duration("Планка на предплечьях", listOf(50 + idx * 5, 50 + idx * 5), "plank"),
                        ),
                    )
                }
            }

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
                    DemoExercise.reps("Подтягивания", listOf(10, 10, 9, 8), "pull-up"),
                    DemoExercise.reps("Отжимания", listOf(20, 18, 16), "push-up"),
                    DemoExercise.duration("Планка на предплечьях", listOf(75, 65), "plank"),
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
                    DemoExercise.distance("Бег", listOf(5000.0), "running"),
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
                    DemoExercise.weighted("Жим гантелей лёжа", listOf(14.0 to 10, 14.0 to 10, 14.0 to 10), "dumbbell-bench-press"),
                    DemoExercise.weighted("Тяга гантели в наклоне", listOf(14.0 to 10, 14.0 to 10, 14.0 to 10), "dumbbell-row"),
                ),
            )

            // ===== 4. BODY MEASUREMENTS (built-in, paired, custom, archived, presets) =====
            seedBodyMeasurements(
                dao = bodyMeasurements,
                today = today,
                millis = ::millis,
            )
        }
    }

    private suspend fun seedBodyMeasurements(
        dao: BodyMeasurementsDao,
        today: LocalDate,
        millis: (LocalDate, Int, Int, Int) -> Long,
    ) {
        // Ensure built-in metrics exist even on fresh in-memory or freshly opened DBs
        dao.insertMetricsIfMissing(
            BuiltInBodyMetrics.ALL.map { metric ->
                BodyMetricEntity(
                    id = metric.id,
                    name = metric.name,
                    unit = metric.unit,
                    kind = metric.kind,
                    supportsSide = metric.supportsSide,
                    isBuiltIn = metric.isBuiltIn,
                    isPinned = metric.isPinned,
                    pinnedOrder = metric.pinnedOrder,
                    defaultOrder = metric.defaultOrder,
                    isArchived = metric.isArchived,
                    createdAtMillis = metric.createdAtMillis,
                )
            },
        )

        // Pin Waist and Bicep (paired) alongside Body Weight so the pinned section showcases both single and paired metrics
        dao.updateMetricPin(BuiltInBodyMetrics.WAIST_ID, isPinned = true, pinnedOrder = 1)
        dao.updateMetricPin(BuiltInBodyMetrics.BICEP_ID, isPinned = true, pinnedOrder = 2)

        val customGripId = "custom_demo_grip"
        val customRestingHrId = "custom_demo_resting_hr"
        val baseCreatedAt = millis(today.minusDays(110), 8, 0, 0)
        val maxDefaultOrder = dao.getMaxDefaultOrder() ?: BuiltInBodyMetrics.ALL.size
        dao.insertMetricsIfMissing(
            listOf(
                BodyMetricEntity(
                    id = customGripId,
                    name = "Сила хвата",
                    unit = "кг",
                    kind = BodyMetricKind.CUSTOM,
                    supportsSide = true,
                    isBuiltIn = false,
                    isPinned = false,
                    pinnedOrder = null,
                    defaultOrder = maxDefaultOrder + 1,
                    isArchived = false,
                    createdAtMillis = baseCreatedAt,
                ),
                BodyMetricEntity(
                    id = customRestingHrId,
                    name = "Пульс покоя",
                    unit = "уд/мин",
                    kind = BodyMetricKind.CUSTOM,
                    supportsSide = false,
                    isBuiltIn = false,
                    isPinned = false,
                    pinnedOrder = null,
                    defaultOrder = maxDefaultOrder + 2,
                    isArchived = true,
                    createdAtMillis = baseCreatedAt,
                ),
            ),
        )

        suspend fun insertEntry(
            daysAgo: Long,
            hour: Int = 8,
            minute: Int = 30,
            values: List<Triple<String, MeasurementSide, Double>>,
        ) {
            val minuteMillis = normalizeToMinuteMillis(millis(today.minusDays(daysAgo), hour, minute, 0))
            val entryId = dao.insertEntry(BodyMeasurementEntryEntity(recordedAtMinuteMillis = minuteMillis))
            values.forEach { (metricId, side, value) ->
                dao.insertMeasurement(
                    BodyMeasurementEntity(
                        entryId = entryId,
                        metricId = metricId,
                        side = side,
                        value = value,
                    ),
                )
            }
        }

        // 4-month realistic recomposition trend (8 entries: weight ↓, waist ↓, body fat ↓, muscle & circumferences ↑)
        insertEntry(
            daysAgo = 110,
            values = listOf(
                Triple(BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 82.0),
                Triple(BuiltInBodyMetrics.HEIGHT_ID, MeasurementSide.UNSPECIFIED, 180.0),
                Triple(BuiltInBodyMetrics.BODY_FAT_PERCENT_ID, MeasurementSide.UNSPECIFIED, 17.6),
                Triple(BuiltInBodyMetrics.MUSCLE_MASS_ID, MeasurementSide.UNSPECIFIED, 37.1),
                Triple(BuiltInBodyMetrics.CHEST_ID, MeasurementSide.UNSPECIFIED, 102.0),
                Triple(BuiltInBodyMetrics.WAIST_ID, MeasurementSide.UNSPECIFIED, 84.8),
                Triple(BuiltInBodyMetrics.SHOULDERS_ID, MeasurementSide.UNSPECIFIED, 120.5),
                Triple(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.LEFT, 36.6),
                Triple(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.RIGHT, 37.0),
                Triple(BuiltInBodyMetrics.THIGH_ID, MeasurementSide.LEFT, 57.2),
                Triple(BuiltInBodyMetrics.THIGH_ID, MeasurementSide.RIGHT, 57.6),
                Triple(customRestingHrId, MeasurementSide.UNSPECIFIED, 62.0),
            ),
        )
        insertEntry(
            daysAgo = 84,
            values = listOf(
                Triple(BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 81.3),
                Triple(BuiltInBodyMetrics.BODY_FAT_PERCENT_ID, MeasurementSide.UNSPECIFIED, 17.0),
                Triple(BuiltInBodyMetrics.WAIST_ID, MeasurementSide.UNSPECIFIED, 83.8),
                Triple(customGripId, MeasurementSide.LEFT, 51.5),
                Triple(customGripId, MeasurementSide.RIGHT, 53.0),
                Triple(customRestingHrId, MeasurementSide.UNSPECIFIED, 58.0),
            ),
        )
        insertEntry(
            daysAgo = 60,
            values = listOf(
                Triple(BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 80.5),
                Triple(BuiltInBodyMetrics.MUSCLE_MASS_ID, MeasurementSide.UNSPECIFIED, 37.6),
                Triple(BuiltInBodyMetrics.CHEST_ID, MeasurementSide.UNSPECIFIED, 103.0),
                Triple(BuiltInBodyMetrics.WAIST_ID, MeasurementSide.UNSPECIFIED, 82.9),
                Triple(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.LEFT, 37.1),
                Triple(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.RIGHT, 37.4),
            ),
        )
        insertEntry(
            daysAgo = 42,
            values = listOf(
                Triple(BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 80.0),
                Triple(BuiltInBodyMetrics.BODY_FAT_PERCENT_ID, MeasurementSide.UNSPECIFIED, 16.1),
                Triple(BuiltInBodyMetrics.WAIST_ID, MeasurementSide.UNSPECIFIED, 82.1),
                Triple(BuiltInBodyMetrics.THIGH_ID, MeasurementSide.LEFT, 57.9),
                Triple(BuiltInBodyMetrics.THIGH_ID, MeasurementSide.RIGHT, 58.2),
            ),
        )
        insertEntry(
            daysAgo = 26,
            values = listOf(
                Triple(BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 79.6),
                Triple(BuiltInBodyMetrics.MUSCLE_MASS_ID, MeasurementSide.UNSPECIFIED, 38.0),
                Triple(BuiltInBodyMetrics.SHOULDERS_ID, MeasurementSide.UNSPECIFIED, 122.0),
                Triple(BuiltInBodyMetrics.WAIST_ID, MeasurementSide.UNSPECIFIED, 81.6),
                Triple(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.LEFT, 37.5),
                Triple(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.RIGHT, 37.8),
                Triple(customGripId, MeasurementSide.LEFT, 54.0),
                Triple(customGripId, MeasurementSide.RIGHT, 55.5),
            ),
        )
        insertEntry(
            daysAgo = 14,
            values = listOf(
                Triple(BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 79.1),
                Triple(BuiltInBodyMetrics.BODY_FAT_PERCENT_ID, MeasurementSide.UNSPECIFIED, 15.4),
                Triple(BuiltInBodyMetrics.CHEST_ID, MeasurementSide.UNSPECIFIED, 103.8),
                Triple(BuiltInBodyMetrics.WAIST_ID, MeasurementSide.UNSPECIFIED, 81.2),
            ),
        )
        insertEntry(
            daysAgo = 6,
            values = listOf(
                Triple(BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 78.9),
                Triple(BuiltInBodyMetrics.MUSCLE_MASS_ID, MeasurementSide.UNSPECIFIED, 38.3),
                Triple(BuiltInBodyMetrics.WAIST_ID, MeasurementSide.UNSPECIFIED, 80.9),
                Triple(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.LEFT, 37.8),
                Triple(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.RIGHT, 38.1),
            ),
        )
        insertEntry(
            daysAgo = 0,
            hour = 7,
            minute = 45,
            values = listOf(
                Triple(BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 78.6),
                Triple(BuiltInBodyMetrics.BODY_FAT_PERCENT_ID, MeasurementSide.UNSPECIFIED, 14.9),
                Triple(BuiltInBodyMetrics.MUSCLE_MASS_ID, MeasurementSide.UNSPECIFIED, 38.6),
                Triple(BuiltInBodyMetrics.CHEST_ID, MeasurementSide.UNSPECIFIED, 104.2),
                Triple(BuiltInBodyMetrics.SHOULDERS_ID, MeasurementSide.UNSPECIFIED, 122.8),
                Triple(BuiltInBodyMetrics.WAIST_ID, MeasurementSide.UNSPECIFIED, 80.6),
                Triple(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.LEFT, 38.0),
                Triple(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.RIGHT, 38.3),
                Triple(BuiltInBodyMetrics.THIGH_ID, MeasurementSide.LEFT, 58.6),
                Triple(BuiltInBodyMetrics.THIGH_ID, MeasurementSide.RIGHT, 58.8),
                Triple(customGripId, MeasurementSide.LEFT, 55.5),
                Triple(customGripId, MeasurementSide.RIGHT, 57.0),
            ),
        )

        // Presets for quick entry testing
        val morningPresetId = "preset_demo_morning"
        dao.upsertPreset(BodyMetricPresetEntity(id = morningPresetId, name = "Утренний чек-ин", sortOrder = 0))
        dao.insertPresetItems(
            listOf(
                BodyMetricPresetItemEntity(morningPresetId, BuiltInBodyMetrics.BODY_WEIGHT_ID, 0),
                BodyMetricPresetItemEntity(morningPresetId, BuiltInBodyMetrics.WAIST_ID, 1),
                BodyMetricPresetItemEntity(morningPresetId, BuiltInBodyMetrics.BODY_FAT_PERCENT_ID, 2),
            ),
        )

        val upperPresetId = "preset_demo_upper"
        dao.upsertPreset(BodyMetricPresetEntity(id = upperPresetId, name = "Обхваты верха", sortOrder = 1))
        dao.insertPresetItems(
            listOf(
                BodyMetricPresetItemEntity(upperPresetId, BuiltInBodyMetrics.SHOULDERS_ID, 0),
                BodyMetricPresetItemEntity(upperPresetId, BuiltInBodyMetrics.CHEST_ID, 1),
                BodyMetricPresetItemEntity(upperPresetId, BuiltInBodyMetrics.BICEP_ID, 2),
                BodyMetricPresetItemEntity(upperPresetId, BuiltInBodyMetrics.WAIST_ID, 3),
            ),
        )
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
        val catalogId: String? = null,
    ) {
        companion object {
            fun weighted(name: String, sets: List<Pair<Double, Int>>, catalogId: String? = null) = DemoExercise(
                name = name,
                type = ExerciseType.WEIGHT_AND_REPS,
                sets = sets.map { (w, r) -> DemoSet(weightKg = w, reps = r) },
                catalogId = catalogId,
            )

            fun reps(name: String, sets: List<Int>, catalogId: String? = null) = DemoExercise(
                name = name,
                type = ExerciseType.REPS,
                sets = sets.map { DemoSet(reps = it) },
                catalogId = catalogId,
            )

            fun duration(name: String, sets: List<Int>, catalogId: String? = null) = DemoExercise(
                name = name,
                type = ExerciseType.DURATION,
                sets = sets.map { DemoSet(durationSeconds = it) },
                catalogId = catalogId,
            )

            fun distance(name: String, sets: List<Double>, catalogId: String? = null) = DemoExercise(
                name = name,
                type = ExerciseType.DISTANCE,
                sets = sets.map { DemoSet(distanceMeters = it) },
                catalogId = catalogId,
            )
        }
    }
}
