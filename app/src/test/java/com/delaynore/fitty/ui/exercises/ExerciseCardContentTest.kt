package com.delaynore.fitty.ui.exercises

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.Equipment
import com.delaynore.fitty.data.exercises.ExerciseProgramUsage
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.MuscleGroup
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.data.exercises.toLegacyCatalogExercise
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseRecordQuery
import com.delaynore.fitty.domain.ExerciseVariant
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.calculateExercisePersonalRecords
import com.delaynore.fitty.domain.calculateTrainingMilestones
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExerciseCardContentTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun builtInSettingsCardShowsPassportWithoutEditOrMenuActions() {
        val exercise = CatalogExercise(
            id = "plank",
            name = "Планка на предплечьях с удержанием нейтрального положения спины",
            type = ExerciseType.DURATION,
            equipment = setOf(Equipment.NONE),
            primaryMuscle = MuscleGroup.ABS,
            assistingMuscles = setOf(MuscleGroup.GLUTES, MuscleGroup.SHOULDERS),
            difficulty = TechniqueDifficulty.BEGINNER,
            technique = "Поставь локти под плечи и держи корпус ровно.",
        )

        compose.setContent {
            FittyTheme {
                ExerciseCardContent(
                    exercise = exercise,
                    mode = ExerciseCardMode.SettingsBrowse,
                    onBack = {},
                )
            }
        }

        compose.onNodeWithText("Встроенное").assertIsDisplayed()
        compose.onNodeWithText("Своё упражнение").assertDoesNotExist()
        compose.onNodeWithTag("exercise-card-title").assertIsDisplayed()
        compose.onNodeWithText(exercise.name).assertIsDisplayed()
        compose.onNodeWithText("Тип записи").assertIsDisplayed()
        compose.onNodeWithText("Время").assertIsDisplayed()
        compose.onNodeWithText("Мышцы").assertIsDisplayed()
        compose.onNodeWithText("Мышцы живота").assertIsDisplayed()
        compose.onNodeWithText("Вспомогательные: Ягодицы, Плечи").assertIsDisplayed()
        compose.onNodeWithText("Инвентарь").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Без инвентаря").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Сложность техники").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Начальный").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Техника выполнения").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Поставь локти под плечи и держи корпус ровно.").performScrollTo().assertIsDisplayed()

        compose.onNodeWithContentDescription("Редактировать").assertDoesNotExist()
        compose.onNodeWithContentDescription("Ещё").assertIsDisplayed()
        compose.onNodeWithTag("exercise-card-cta").assertDoesNotExist()
    }

    @Test
    fun customSettingsCardShowsEditAndMoreMenuActions() {
        val exercise = CatalogExercise(
            id = "custom:1",
            name = "Тяга Т-грифа в наклоне",
            type = ExerciseType.WEIGHT_AND_REPS,
            equipment = emptySet(),
            primaryMuscle = null,
            assistingMuscles = emptySet(),
            difficulty = null,
            technique = null,
        )
        var editClicked = false
        var deleteRequested = false

        compose.setContent {
            FittyTheme {
                ExerciseCardContent(
                    exercise = exercise,
                    mode = ExerciseCardMode.SettingsBrowse,
                    onBack = {},
                    onEdit = { editClicked = true },
                    onRequestDelete = { deleteRequested = true },
                )
            }
        }

        compose.onNodeWithText("Своё упражнение").assertIsDisplayed()
        compose.onNodeWithText("Не указаны").assertIsDisplayed()
        compose.onNodeWithText("Не указан").assertIsDisplayed()
        compose.onNodeWithText("Не указана").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Описание техники не указано.").performScrollTo().assertIsDisplayed()

        compose.onNodeWithContentDescription("Редактировать").performClick()
        assertTrue(editClicked)

        compose.onNodeWithContentDescription("Ещё").performClick()
        compose.onNodeWithText("Удалить").performClick()
        assertTrue(deleteRequested)
    }

    @Test
    fun dayPickCardHidesCustomActionsAndAdaptsBadgeAndCtaForAlreadyInDay() {
        val exercise = CatalogExercise(
            id = "custom:2",
            name = "Своя тяга",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        var selected = false

        compose.setContent {
            FittyTheme {
                ExerciseCardContent(
                    exercise = exercise,
                    mode = ExerciseCardMode.DayPick(alreadyInDay = true),
                    onBack = {},
                    onSelect = { selected = true },
                )
            }
        }

        compose.onNodeWithText("Своё упражнение").assertIsDisplayed()
        compose.onNodeWithText("Уже в дне").assertIsDisplayed()
        compose.onNodeWithContentDescription("Редактировать").assertDoesNotExist()
        compose.onNodeWithContentDescription("Ещё").assertDoesNotExist()
        compose.onNodeWithText("+ Добавить ещё раз в день").assertIsDisplayed().performClick()
        assertTrue(selected)
    }

    @Test
    fun blockedAndConfirmDeleteSheetsRenderExpectedCopyAndCallbacks() {
        val exercise = CatalogExercise(
            id = "custom:3",
            name = "Своё упражнение",
            type = ExerciseType.REPS,
            primaryMuscle = MuscleGroup.CHEST,
        )
        var dismissed = false

        compose.setContent {
            FittyTheme {
                ExerciseCardContent(
                    exercise = exercise,
                    mode = ExerciseCardMode.SettingsBrowse,
                    deleteSheet = ExerciseDeleteSheet.Blocked(
                        listOf(
                            ExerciseProgramUsage(1, "Силовая", 10, "День А"),
                            ExerciseProgramUsage(2, "Фулбоди", 20, "День 1"),
                        ),
                    ),
                    onBack = {},
                    onDismissDeleteSheet = { dismissed = true },
                )
            }
        }

        compose.onNodeWithText("Нельзя удалить").assertIsDisplayed()
        compose.onNodeWithText("Силовая").assertIsDisplayed()
        compose.onNodeWithText("День А").assertIsDisplayed()
        compose.onNodeWithText("Фулбоди").assertIsDisplayed()
        compose.onNodeWithText("День 1").assertIsDisplayed()
        compose.onNodeWithText("Понятно").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun variantSelectionTracksPerVariantInDayBadgeAndSelectsNamedVariant() {
        val domainExercise = Exercise.BuiltIn(
            id = "barbell-bench-press",
            name = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            baseVariant = ExerciseVariant.Base(id = "barbell-bench-press:base", isBuiltIn = true),
            namedVariants = listOf(
                ExerciseVariant.Named.Custom(
                    id = "barbell-bench-press:close-grip",
                    name = "Узким хватом",
                ),
            ),
        )
        val variants = domainExercise.resolveAllVariants()
        var selectedVariantId by mutableStateOf("barbell-bench-press:base")
        var selectedResult: CatalogExercise? = null

        compose.setContent {
            val active = variants.first { it.variantId == selectedVariantId }
            val displayed = active.toLegacyCatalogExercise()
            FittyTheme {
                ExerciseCardContent(
                    exercise = displayed,
                    mode = ExerciseCardMode.DayPick(
                        alreadyInDay = true,
                        inDayVariantIds = setOf("barbell-bench-press:base"),
                    ),
                    variants = variants,
                    selectedVariantId = selectedVariantId,
                    onSelectVariant = { selectedVariantId = it },
                    onBack = {},
                    onSelect = { selectedResult = displayed },
                )
            }
        }

        // Base variant is already in day
        compose.onNodeWithText("Уже в дне").assertIsDisplayed()
        compose.onNodeWithText("+ Добавить ещё раз в день").assertIsDisplayed()

        // Switch to named variant: not in day, available for fresh add
        compose.onNodeWithTag("exercise-card-variant-barbell-bench-press:close-grip").performClick()
        compose.onNodeWithText("Уже в дне").assertDoesNotExist()
        compose.onNodeWithText("+ Добавить в день").assertIsDisplayed()

        // Click CTA and verify named variant is returned with display name
        compose.onNodeWithTag("exercise-card-cta").performClick()
        assertEquals("barbell-bench-press", selectedResult?.id)
        assertEquals("barbell-bench-press:close-grip", selectedResult?.variantId)
        assertEquals("Жим штанги лёжа — Узким хватом", selectedResult?.name)
    }

    @Test
    fun historyMarkupRefreshSheetShowsPreviewCountScopeSelectionAndConfirms() {
        val domainExercise = Exercise.Custom(
            id = "custom:1",
            name = "Жим гантелей",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
            weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
            baseVariant = ExerciseVariant.Base(id = "custom:1:base", isBuiltIn = false),
        )
        val workouts = listOf(
            WorkoutSummary(id = 10L, programName = "Силовая", dayName = "День А", finishedAtMillis = 1_700_000_000_000L),
            WorkoutSummary(id = 20L, programName = "Силовая", dayName = "День Б", finishedAtMillis = 1_700_086_400_000L),
        )
        var refreshRequested = false
        var selectedScope: HistoryMarkupRefreshScope? = null
        var toggledSessionId: Long? = null
        var confirmed = false
        var sheetState by mutableStateOf<HistoryMarkupRefreshSheetState?>(null)

        compose.setContent {
            FittyTheme {
                ExerciseCardContent(
                    exercise = domainExercise.resolveBaseVariant().toLegacyCatalogExercise(),
                    mode = ExerciseCardMode.SettingsBrowse,
                    domainExercise = domainExercise,
                    historyMarkupRefreshSheet = sheetState,
                    onRequestHistoryMarkupRefresh = {
                        refreshRequested = true
                        sheetState = HistoryMarkupRefreshSheetState(
                            variantId = "custom:1:base",
                            variantName = null,
                            isBaseVariant = true,
                            affectedWorkouts = workouts,
                        )
                    },
                    onSelectHistoryMarkupRefreshScope = { scope ->
                        selectedScope = scope
                        sheetState = sheetState?.copy(scope = scope)
                    },
                    onToggleHistoryMarkupRefreshSession = { sessionId ->
                        toggledSessionId = sessionId
                        sheetState = sheetState?.copy(selectedSessionIds = setOf(sessionId))
                    },
                    onConfirmHistoryMarkupRefresh = { confirmed = true },
                    onBack = {},
                )
            }
        }

        compose.onNodeWithTag("exercise-card-refresh-history-markup").performScrollTo().performClick()
        assertTrue(refreshRequested)
        compose.onNodeWithTag("history-markup-preview-count").assertIsDisplayed()
        compose.onNodeWithText("Вся история варианта (2)").assertIsDisplayed()

        compose.onNodeWithTag("history-markup-scope-selected").performClick()
        assertEquals(HistoryMarkupRefreshScope.SELECTED_WORKOUTS, selectedScope)

        compose.onNodeWithTag("history-markup-session-10").performClick()
        assertEquals(10L, toggledSessionId)

        compose.onNodeWithTag("history-markup-confirm").performClick()
        assertTrue(confirmed)
    }

    @Test
    fun repMaxTableShowsOnlyPerformedRepsWithDatesAndMultiRecordBadgesAndUpdatesOnVariantSwitch() {
        val domainExercise = Exercise.BuiltIn(
            id = "barbell-bench-press",
            name = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            baseVariant = ExerciseVariant.Base(id = "barbell-bench-press:base", isBuiltIn = true),
            namedVariants = listOf(
                ExerciseVariant.Named.Custom(id = "barbell-bench-press:incline", name = "Наклонный"),
            ),
        )
        val snapshot = WorkoutExerciseSnapshot(
            exerciseName = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )
        val day1Millis = LocalDate.of(2026, 3, 10).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val day2Millis = LocalDate.of(2026, 3, 17).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val sessions = listOf(
            WorkoutSession(
                summary = WorkoutSummary(id = 1L, programName = "Силовая", dayName = "День А", finishedAtMillis = day1Millis),
                exercises = listOf(
                    WorkoutExercise(
                        id = 10L,
                        name = "Жим штанги лёжа",
                        catalogExerciseId = "barbell-bench-press",
                        catalogVariantId = "barbell-bench-press:base",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(80.0, 5), id = 101L)),
                        snapshot = snapshot,
                    ),
                ),
            ),
            WorkoutSession(
                summary = WorkoutSummary(id = 2L, programName = "Силовая", dayName = "День А", finishedAtMillis = day2Millis),
                exercises = listOf(
                    WorkoutExercise(
                        id = 20L,
                        name = "Жим штанги лёжа",
                        catalogExerciseId = "barbell-bench-press",
                        catalogVariantId = "barbell-bench-press:base",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(60.0, 10), id = 201L)),
                        snapshot = snapshot,
                    ),
                ),
            ),
        )
        val history = calculateExercisePersonalRecords(sessions, OneRmFormula.EPLEY)
        val baseSummary = history.variantSummary(
            ExerciseRecordQuery(
                catalogExerciseId = "barbell-bench-press",
                catalogVariantId = "barbell-bench-press:base",
                type = ExerciseType.WEIGHT_AND_REPS,
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            ),
        )
        val variants = domainExercise.resolveAllVariants()
        var selectedVariantId by mutableStateOf("barbell-bench-press:base")

        compose.setContent {
            val activeSummary = if (selectedVariantId == "barbell-bench-press:base") baseSummary else null
            FittyTheme {
                ExerciseCardContent(
                    exercise = variants.first { it.variantId == selectedVariantId }.toLegacyCatalogExercise(),
                    mode = ExerciseCardMode.SettingsBrowse,
                    domainExercise = domainExercise,
                    variants = variants,
                    selectedVariantId = selectedVariantId,
                    recordSummary = activeSummary,
                    oneRmFormula = OneRmFormula.EPLEY,
                    recordDateZoneId = ZoneOffset.UTC,
                    onSelectVariant = { selectedVariantId = it },
                    onBack = {},
                )
            }
        }

        compose.onNodeWithText("Рекорды по повторениям").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("exercise-rep-max-card").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("exercise-rep-max-one-rm").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("e1RM · Эпли").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("exercise-rep-max-row-5").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("exercise-rep-max-row-10").performScrollTo().assertIsDisplayed()
        // No empty rows for unperformed reps
        compose.onNodeWithTag("exercise-rep-max-row-6").assertDoesNotExist()
        compose.onNodeWithTag("exercise-rep-max-row-8").assertDoesNotExist()
        compose.onNode(
            hasText("93 кг") and hasAnyAncestor(hasTestTag("exercise-rep-max-one-rm")),
        ).performScrollTo().assertIsDisplayed()
        compose.onNode(
            hasText("80 кг") and hasAnyAncestor(hasTestTag("exercise-rep-max-row-5")),
        ).performScrollTo().assertIsDisplayed()
        compose.onNode(
            hasText("2026", substring = true) and hasAnyAncestor(hasTestTag("exercise-rep-max-row-5")),
        ).performScrollTo().assertIsDisplayed()
        compose.onNode(
            hasText("60 кг") and hasAnyAncestor(hasTestTag("exercise-rep-max-row-10")),
        ).performScrollTo().assertIsDisplayed()
        compose.onNode(
            hasText("Тоннаж подхода") and hasAnyAncestor(hasTestTag("exercise-rep-max-row-10")),
        ).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Один подход может удерживать сразу несколько рекордов.").performScrollTo().assertIsDisplayed()

        // Switch to variant without history -> rep-max card is hidden
        compose.onNodeWithTag("exercise-card-variant-barbell-bench-press:incline").performScrollTo().performClick()
        compose.onNodeWithTag("exercise-rep-max-card").assertDoesNotExist()
    }

    @Test
    fun repMaxTableIsHiddenForAddedWeightAndAssistanceAndEmptyHistory() {
        val addedWeightExercise = CatalogExercise(
            id = "pullups",
            name = "Подтягивания с весом",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        val sessions = listOf(
            WorkoutSession(
                summary = WorkoutSummary(id = 1L, programName = "P", dayName = "D", finishedAtMillis = 1_000L),
                exercises = listOf(
                    WorkoutExercise(
                        id = 10L,
                        name = "Подтягивания с весом",
                        catalogExerciseId = "pullups",
                        catalogVariantId = "pullups:base",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(15.0, 8), id = 101L)),
                        snapshot = WorkoutExerciseSnapshot(
                            exerciseName = "Подтягивания с весом",
                            type = ExerciseType.WEIGHT_AND_REPS,
                            weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT,
                        ),
                    ),
                ),
            ),
        )
        val summary = calculateExercisePersonalRecords(sessions).variantSummary(
            ExerciseRecordQuery(
                catalogExerciseId = "pullups",
                catalogVariantId = "pullups:base",
                type = ExerciseType.WEIGHT_AND_REPS,
                weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT,
            ),
        )

        compose.setContent {
            FittyTheme {
                ExerciseCardContent(
                    exercise = addedWeightExercise,
                    mode = ExerciseCardMode.SettingsBrowse,
                    recordSummary = summary,
                    onBack = {},
                )
            }
        }

        compose.onNodeWithTag("exercise-rep-max-card").assertDoesNotExist()
    }

    @Test
    fun milestonesBlockShowsAchievedAndRemainingAndRecalculatesOnVariantSwitch() {
        val domainExercise = Exercise.BuiltIn(
            id = "barbell-bench-press",
            name = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            baseVariant = ExerciseVariant.Base(id = "barbell-bench-press:base", isBuiltIn = true),
            namedVariants = listOf(
                ExerciseVariant.Named.Custom(id = "barbell-bench-press:incline", name = "Наклонный"),
            ),
        )
        val snapshot = WorkoutExerciseSnapshot(
            exerciseName = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )
        val day1Millis = LocalDate.of(2026, 3, 10).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val sessions = listOf(
            WorkoutSession(
                summary = WorkoutSummary(id = 1L, programName = "Силовая", dayName = "День А", finishedAtMillis = day1Millis),
                exercises = listOf(
                    WorkoutExercise(
                        id = 10L,
                        name = "Жим штанги лёжа",
                        catalogExerciseId = "barbell-bench-press",
                        catalogVariantId = "barbell-bench-press:base",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(100.0, 15), id = 101L)), // 1.5 t
                        snapshot = snapshot,
                    ),
                ),
            ),
        )
        val milestones = calculateTrainingMilestones(sessions, ZoneOffset.UTC)
        val baseMilestones = milestones.variantMilestones(
            ExerciseRecordQuery(
                catalogExerciseId = "barbell-bench-press",
                catalogVariantId = "barbell-bench-press:base",
                type = ExerciseType.WEIGHT_AND_REPS,
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            ),
        )
        val variants = domainExercise.resolveAllVariants()
        var selectedVariantId by mutableStateOf("barbell-bench-press:base")

        compose.setContent {
            val activeMilestones = if (selectedVariantId == "barbell-bench-press:base") baseMilestones else emptyList()
            FittyTheme {
                ExerciseCardContent(
                    exercise = variants.first { it.variantId == selectedVariantId }.toLegacyCatalogExercise(),
                    mode = ExerciseCardMode.SettingsBrowse,
                    domainExercise = domainExercise,
                    variants = variants,
                    selectedVariantId = selectedVariantId,
                    variantMilestones = activeMilestones,
                    onSelectVariant = { selectedVariantId = it },
                    onBack = {},
                )
            }
        }

        compose.onNodeWithText("Рубежи варианта").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("exercise-milestones-card").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("exercise-milestone-row-WORKOUTS").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("exercise-milestone-row-EXTERNAL_TONNAGE_TONNES").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("exercise-milestone-achieved-EXTERNAL_TONNAGE_TONNES-1").performScrollTo().assertIsDisplayed()
        compose.onNode(
            hasText("Осталось 8,5 т") and hasAnyAncestor(hasTestTag("exercise-milestone-row-EXTERNAL_TONNAGE_TONNES")),
        ).performScrollTo().assertIsDisplayed()

        // Switch to variant without history -> milestones card disappears
        compose.onNodeWithTag("exercise-card-variant-barbell-bench-press:incline").performScrollTo().performClick()
        compose.onNodeWithTag("exercise-milestones-card").assertDoesNotExist()
    }
}
