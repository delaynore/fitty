package com.delaynore.fitty.ui.exercises

import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.CreateCustomExerciseDraft
import com.delaynore.fitty.data.exercises.CreateCustomVariantDraft
import com.delaynore.fitty.data.exercises.ExerciseProgramUsage
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.ExerciseUsage
import com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.data.exercises.VariantUsage
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.ChestAccent
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExercisePersonalOverrides
import com.delaynore.fitty.domain.ExerciseVariant
import com.delaynore.fitty.domain.Movement
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleMarkup
import com.delaynore.fitty.domain.OverridableProperty
import com.delaynore.fitty.domain.PersonalPropertyOverride
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.PropertyOrigin
import com.delaynore.fitty.domain.VariantOverrides
import com.delaynore.fitty.domain.VariantPersonalOverrides
import com.delaynore.fitty.domain.VariantPropertyOverride
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.hasAnyPersonalOverrides
import com.delaynore.fitty.domain.propertyOrigin
import kotlinx.coroutines.Dispatchers
import com.delaynore.fitty.domain.ExerciseRemovalAction
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.MilestoneMetric
import com.delaynore.fitty.domain.OneRmFormula
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseCardViewModelTest {
    private val mainDispatcher = StandardTestDispatcher()

    @Before
    fun setMain() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun resetMain() {
        Dispatchers.resetMain()
    }

    @Test
    fun requestDeleteShowsBlockedSheetWhenUsedInPrograms() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val custom = repo.create("Своя тяга", ExerciseType.WEIGHT_AND_REPS)
        val usages = listOf(ExerciseProgramUsage(1, "Силовая", 10, "Спина"))
        repo.usageByExerciseId[custom.id] = ExerciseUsage(programDays = usages)

        val viewModel = ExerciseCardViewModel(custom.id, repo, FakeWorkoutsRepository(), InMemoryWorkoutPreferencesStore())
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.requestDelete()
        advanceUntilIdle()

        assertEquals(ExerciseDeleteSheet.Blocked(usages), viewModel.uiState.value.deleteSheet)
        assertNull(viewModel.uiState.value.pendingEvent)

        viewModel.dismissDeleteSheet()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.deleteSheet)
        collector.cancel()
    }

    @Test
    fun requestDeleteAndConfirmDeletesUnusedExerciseAndEmitsDeletedEvent() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val custom = repo.create("Своя тяга", ExerciseType.WEIGHT_AND_REPS)
        repo.usageByExerciseId[custom.id] = ExerciseUsage(
            programDays = emptyList(),
            usedInActiveWorkout = true,
            usedInHistory = false,
        )

        val viewModel = ExerciseCardViewModel(custom.id, repo, FakeWorkoutsRepository(), InMemoryWorkoutPreferencesStore())
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.requestDelete()
        advanceUntilIdle()
        assertEquals(ExerciseDeleteSheet.Confirm(), viewModel.uiState.value.deleteSheet)

        viewModel.confirmDelete()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.deleteSheet)
        assertEquals(ExerciseCardEvent.Deleted, viewModel.uiState.value.pendingEvent)
        assertFalse(repo.allExercises.value.any { it.id == custom.id })

        viewModel.consumeEvent(ExerciseCardEvent.Deleted)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.pendingEvent)
        collector.cancel()
    }

    @Test
    fun builtInExerciseOffersArchiveInsteadOfPermanentDelete() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val builtIn = Exercise.BuiltIn(
            id = "bench-press",
            name = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            baseVariant = ExerciseVariant.Base(id = "bench-press:base", isBuiltIn = true),
        )
        repo.builtInDomainExercises.value = listOf(builtIn)

        val viewModel = ExerciseCardViewModel(builtIn.id, repo, FakeWorkoutsRepository(), InMemoryWorkoutPreferencesStore())
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.requestDelete()
        advanceUntilIdle()

        assertEquals(
            ExerciseDeleteSheet.Confirm(action = ExerciseRemovalAction.ARCHIVE),
            viewModel.uiState.value.deleteSheet,
        )
        assertTrue(repo.builtInDomainExercises.value.any { it.id == builtIn.id })
        collector.cancel()
    }

    @Test
    fun confirmDeleteSwitchesToBlockedIfExerciseWasAddedToProgramConcurrently() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val custom = repo.create("Своя тяга", ExerciseType.WEIGHT_AND_REPS)
        val viewModel = ExerciseCardViewModel(custom.id, repo, FakeWorkoutsRepository(), InMemoryWorkoutPreferencesStore())
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.requestDelete()
        advanceUntilIdle()
        assertEquals(ExerciseDeleteSheet.Confirm(), viewModel.uiState.value.deleteSheet)

        val usages = listOf(ExerciseProgramUsage(2, "Новая", 20, "День 1"))
        repo.usageByExerciseId[custom.id] = ExerciseUsage(programDays = usages)

        viewModel.confirmDelete()
        advanceUntilIdle()

        assertEquals(ExerciseDeleteSheet.Blocked(usages), viewModel.uiState.value.deleteSheet)
        assertNull(viewModel.uiState.value.pendingEvent)
        collector.cancel()
    }

    @Test
    fun createVariantBlocksDuplicateNameIgnoringCaseSpacesAndYo() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val builtIn = Exercise.BuiltIn(
            id = "bench-press",
            name = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            baseVariant = ExerciseVariant.Base(id = "bench-press:base", isBuiltIn = true),
            namedVariants = listOf(
                ExerciseVariant.Named.BuiltIn(id = "bench-press:var:incline", name = "Подъём 30°"),
            ),
        )
        repo.builtInDomainExercises.value = listOf(builtIn)

        val viewModel = ExerciseCardViewModel(builtIn.id, repo, FakeWorkoutsRepository(), InMemoryWorkoutPreferencesStore())
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.openCreateVariant()
        viewModel.changeVariantName("  подъем 30°  ")
        viewModel.saveVariant()
        advanceUntilIdle()

        assertEquals("Вариант с таким названием уже существует", viewModel.uiState.value.variantEditor?.error)
        assertNull(viewModel.uiState.value.pendingEvent)

        viewModel.changeVariantName("Узким хватом")
        viewModel.toggleVariantPerSide(true)
        viewModel.saveVariant()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.variantEditor)
        val savedEvent = viewModel.uiState.value.pendingEvent as? ExerciseCardEvent.VariantSaved
        assertTrue(savedEvent != null)
        collector.cancel()
    }

    @Test
    fun editVariantLocksPerSideWhenUsedInProgramOrHistory() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val custom = repo.create("Тяга гантели", ExerciseType.WEIGHT_AND_REPS)
        val saved = repo.createCustomVariant(
            custom.id,
            CreateCustomVariantDraft(name = "Одной рукой", isPerSideSet = true),
        ) as com.delaynore.fitty.data.exercises.SaveCustomVariantResult.Saved
        repo.usageByVariantId[saved.variant.id] = VariantUsage(usedInPrograms = true)

        val viewModel = ExerciseCardViewModel(custom.id, repo, FakeWorkoutsRepository(), InMemoryWorkoutPreferencesStore())
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.openEditVariant(saved.variant.id)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.variantEditor?.perSideLocked == true)
        viewModel.toggleVariantPerSide(false)
        assertTrue(viewModel.uiState.value.variantEditor?.isPerSideSet == true)
        collector.cancel()
    }

    @Test
    fun builtInPersonalOverridesCanBeResetIndividuallyOrAllAtOnce() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val variantId = "bench-press:var:wide"
        val builtIn = Exercise.BuiltIn(
            id = "bench-press",
            name = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            baseVariant = ExerciseVariant.Base(id = "bench-press:base", isBuiltIn = true),
            personalOverrides = ExercisePersonalOverrides(
                difficulty = PersonalPropertyOverride.Overridden(TechniqueDifficulty.ADVANCED),
                technique = PersonalPropertyOverride.Overridden("Своя техника"),
            ),
            namedVariants = listOf(
                ExerciseVariant.Named.BuiltIn(
                    id = variantId,
                    name = "Широким хватом",
                    personalOverrides = VariantPersonalOverrides(
                        technique = VariantPropertyOverride.Overridden("Шире плеч"),
                    ),
                ),
            ),
        )
        repo.builtInDomainExercises.value = listOf(builtIn)

        val viewModel = ExerciseCardViewModel(builtIn.id, repo, FakeWorkoutsRepository(), InMemoryWorkoutPreferencesStore())
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val initial = viewModel.uiState.value.domainExercise as Exercise.BuiltIn
        assertEquals(PropertyOrigin.PERSONAL, initial.propertyOrigin(builtIn.baseVariant.id, OverridableProperty.DIFFICULTY))
        assertEquals(PropertyOrigin.PERSONAL, initial.propertyOrigin(builtIn.baseVariant.id, OverridableProperty.TECHNIQUE))
        assertEquals(PropertyOrigin.INHERITED, initial.propertyOrigin(variantId, OverridableProperty.DIFFICULTY))
        assertEquals(PropertyOrigin.PERSONAL, initial.propertyOrigin(variantId, OverridableProperty.TECHNIQUE))

        // Reset single property
        viewModel.resetBuiltInProperty(builtIn.baseVariant.id, OverridableProperty.DIFFICULTY)
        advanceUntilIdle()

        val afterSingle = viewModel.uiState.value.domainExercise as Exercise.BuiltIn
        assertEquals(PropertyOrigin.DEFAULT, afterSingle.propertyOrigin(builtIn.baseVariant.id, OverridableProperty.DIFFICULTY))
        assertEquals(PropertyOrigin.PERSONAL, afterSingle.propertyOrigin(builtIn.baseVariant.id, OverridableProperty.TECHNIQUE))
        assertTrue(afterSingle.hasAnyPersonalOverrides())

        // Reset all overrides
        viewModel.resetAllBuiltInOverrides()
        advanceUntilIdle()

        val afterAll = viewModel.uiState.value.domainExercise as Exercise.BuiltIn
        assertFalse(afterAll.hasAnyPersonalOverrides())
        collector.cancel()
    }

    @Test
    fun resetBuiltInPropertyResetsCustomNamedVariantOverrideToInherited() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val customVariantId = "builtin-bench:custom-v1"
        val builtIn = Exercise.BuiltIn(
            id = "builtin-bench",
            name = "Жим лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            baseVariant = ExerciseVariant.Base(id = "builtin-bench:base", isBuiltIn = true),
            namedVariants = listOf(
                ExerciseVariant.Named.Custom(
                    id = customVariantId,
                    name = "С паузой",
                    overrides = VariantOverrides(
                        technique = VariantPropertyOverride.Overridden("Пауза 2 секунды"),
                    ),
                ),
            ),
        )
        repo.builtInDomainExercises.value = listOf(builtIn)

        val viewModel = ExerciseCardViewModel(builtIn.id, repo, FakeWorkoutsRepository(), InMemoryWorkoutPreferencesStore())
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val before = viewModel.uiState.value.domainExercise as Exercise.BuiltIn
        assertEquals(PropertyOrigin.PERSONAL, before.propertyOrigin(customVariantId, OverridableProperty.TECHNIQUE))

        viewModel.resetBuiltInProperty(customVariantId, OverridableProperty.TECHNIQUE)
        advanceUntilIdle()

        val after = viewModel.uiState.value.domainExercise as Exercise.BuiltIn
        assertEquals(PropertyOrigin.INHERITED, after.propertyOrigin(customVariantId, OverridableProperty.TECHNIQUE))
        collector.cancel()
    }

    @Test
    fun distanceExerciseDisablesPerSideInVariantEditor() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val created = repo.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Бег",
                type = ExerciseType.DISTANCE,
                primaryEquipment = PrimaryEquipment.Unspecified,
                weightRecordingMethod = null,
            ),
        )

        val viewModel = ExerciseCardViewModel(created.id, repo, FakeWorkoutsRepository(), InMemoryWorkoutPreferencesStore())
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.openCreateVariant()
        advanceUntilIdle()
        val draft = requireNotNull(viewModel.uiState.value.variantEditor)
        assertFalse(draft.perSideSupported)
        assertFalse(draft.isPerSideSet)

        viewModel.toggleVariantPerSide(true)
        advanceUntilIdle()
        assertFalse(requireNotNull(viewModel.uiState.value.variantEditor).isPerSideSet)
        collector.cancel()
    }

    @Test
    fun historyMarkupRefreshPreviewAndSelectedScopeUpdatesOnlySelectedWorkout() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val created = repo.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Жим гантелей",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.Unspecified,
                weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                primaryMovement = MovementSelection.Specific(Movement.ELBOW_EXTENSION),
            ),
        )
        val baseVariantId = created.baseVariant.id
        val initialSnapshot = WorkoutExerciseSnapshot(
            exerciseName = created.name,
            primaryEquipment = PrimaryEquipment.Unspecified,
            weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
            primaryMovement = null,
            muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
        )
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to WorkoutSession(
                    summary = WorkoutSummary(id = 0, programName = "Силовая", dayName = "День 1", finishedAtMillis = null),
                    exercises = listOf(
                        WorkoutExercise(
                            id = 1,
                            name = created.name,
                            sets = emptyList(),
                            catalogExerciseId = created.id,
                            catalogVariantId = baseVariantId,
                            snapshot = initialSnapshot,
                        ),
                    ),
                ),
            ),
        )
        val session1 = requireNotNull(workouts.startWorkout(1L))
        workouts.logSet(session1, requireNotNull(workouts.observeWorkout(session1).first()).exercises.single(), LoggedSet(1, SetResult.WeightAndReps(20.0, 10)))
        workouts.finishWorkout(session1)
        val session2 = requireNotNull(workouts.startWorkout(1L))
        workouts.logSet(session2, requireNotNull(workouts.observeWorkout(session2).first()).exercises.single(), LoggedSet(1, SetResult.WeightAndReps(22.0, 10)))
        workouts.finishWorkout(session2)

        val viewModel = ExerciseCardViewModel(created.id, repo, workouts, InMemoryWorkoutPreferencesStore())
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.requestHistoryMarkupRefresh(baseVariantId)
        advanceUntilIdle()
        val sheet = requireNotNull(viewModel.uiState.value.historyMarkupRefreshSheet)
        assertEquals(2, sheet.affectedWorkouts.size)
        assertEquals(HistoryMarkupRefreshScope.ALL_HISTORY, sheet.scope)
        assertEquals(2, sheet.selectedCount)

        viewModel.selectHistoryMarkupRefreshScope(HistoryMarkupRefreshScope.SELECTED_WORKOUTS)
        advanceUntilIdle()
        assertFalse(requireNotNull(viewModel.uiState.value.historyMarkupRefreshSheet).canConfirm)

        viewModel.toggleHistoryMarkupRefreshSession(session1)
        advanceUntilIdle()
        assertEquals(1, requireNotNull(viewModel.uiState.value.historyMarkupRefreshSheet).selectedCount)
        assertTrue(requireNotNull(viewModel.uiState.value.historyMarkupRefreshSheet).canConfirm)

        viewModel.confirmHistoryMarkupRefresh()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.historyMarkupRefreshSheet)
        assertNull(viewModel.uiState.value.historyMarkupRefreshSheet)

        val updated1 = requireNotNull(workouts.observeWorkout(session1).first()?.exercises?.single()?.snapshot)
        val untouched2 = requireNotNull(workouts.observeWorkout(session2).first()?.exercises?.single()?.snapshot)
        assertEquals(MovementSelection.Specific(Movement.ELBOW_EXTENSION), updated1.primaryMovement)
        assertNull(untouched2.primaryMovement)
        collector.cancel()
    }

    @Test
    fun variantRecordSummariesReactToFormulaChangesSetEditsAndDeletesAndIsolateVariants() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val bench = Exercise.BuiltIn(
            id = "bench",
            name = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            baseVariant = ExerciseVariant.Base(id = "bench:base", isBuiltIn = true),
            namedVariants = listOf(
                ExerciseVariant.Named.Custom(id = "bench:incline", name = "Наклонный"),
                ExerciseVariant.Named.Custom(id = "bench:per-side", name = "По сторонам", isPerSideSet = true),
            ),
        )
        repo.builtInDomainExercises.value = listOf(bench)
        val baseSnapshot = WorkoutExerciseSnapshot(
            exerciseName = bench.name,
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to WorkoutSession(
                    summary = WorkoutSummary(id = 0, programName = "Силовая", dayName = "День 1", finishedAtMillis = null),
                    exercises = listOf(
                        WorkoutExercise(
                            id = 1,
                            name = bench.name,
                            sets = emptyList(),
                            catalogExerciseId = bench.id,
                            catalogVariantId = "bench:base",
                            snapshot = baseSnapshot,
                        ),
                        WorkoutExercise(
                            id = 2,
                            name = "${bench.name} — Наклонный",
                            sets = emptyList(),
                            catalogExerciseId = bench.id,
                            catalogVariantId = "bench:incline",
                            snapshot = baseSnapshot,
                        ),
                    ),
                ),
            ),
        )
        val sessionId = requireNotNull(workouts.startWorkout(1L))
        val exercises = requireNotNull(workouts.observeWorkout(sessionId).first()).exercises
        workouts.logSet(sessionId, exercises[0], LoggedSet(1, SetResult.WeightAndReps(60.0, 8)))
        workouts.logSet(sessionId, exercises[1], LoggedSet(1, SetResult.WeightAndReps(50.0, 10)))
        workouts.finishWorkout(sessionId)

        val prefs = InMemoryWorkoutPreferencesStore()
        val viewModel = ExerciseCardViewModel(bench.id, repo, workouts, prefs)
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val baseSummary = requireNotNull(viewModel.uiState.value.variantRecordSummaries["bench:base"])
        val inclineSummary = requireNotNull(viewModel.uiState.value.variantRecordSummaries["bench:incline"])
        assertEquals(76, baseSummary.estimatedOneRmKg) // Epley: 60 * (1 + 8/30) = 76
        assertEquals(listOf(8), baseSummary.repMaxTable.map { it.repetitions })
        assertEquals(listOf(10), inclineSummary.repMaxTable.map { it.repetitions })
        assertNull(viewModel.uiState.value.variantRecordSummaries["bench:per-side"])

        // Change e1RM formula -> dynamic recalculation
        prefs.update { it.copy(oneRmFormula = OneRmFormula.OCONNER) }
        advanceUntilIdle()
        assertEquals(OneRmFormula.OCONNER, viewModel.uiState.value.oneRmFormula)
        assertEquals(72, requireNotNull(viewModel.uiState.value.variantRecordSummaries["bench:base"]).estimatedOneRmKg)

        // Edit completed set -> rep-max table updates dynamically
        val baseSetId = requireNotNull(workouts.observeWorkout(sessionId).first()).exercises[0].sets.single().id
        assertTrue(workouts.updateCompletedSet(sessionId, baseSetId, SetResult.WeightAndReps(70.0, 5)))
        advanceUntilIdle()
        val editedBase = requireNotNull(viewModel.uiState.value.variantRecordSummaries["bench:base"])
        assertEquals(listOf(5), editedBase.repMaxTable.map { it.repetitions })
        assertEquals(70.0, editedBase.repMaxTable.single().weightKg, 1e-9)

        // Delete completed set -> summary disappears cleanly
        assertTrue(workouts.deleteCompletedSet(sessionId, baseSetId))
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.variantRecordSummaries["bench:base"])
        collector.cancel()
    }

    @Test
    fun variantMilestonesRecalculateOnSetEditDeleteAndVariantIsolation() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val bench = Exercise.BuiltIn(
            id = "bench",
            name = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            baseVariant = ExerciseVariant.Base(id = "bench:base", isBuiltIn = true),
            namedVariants = listOf(
                ExerciseVariant.Named.Custom(id = "bench:incline", name = "Наклонный"),
            ),
        )
        repo.builtInDomainExercises.value = listOf(bench)
        val snapshot = WorkoutExerciseSnapshot(
            exerciseName = bench.name,
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to WorkoutSession(
                    summary = WorkoutSummary(id = 0, programName = "Силовая", dayName = "День 1", finishedAtMillis = null),
                    exercises = listOf(
                        WorkoutExercise(
                            id = 1,
                            name = bench.name,
                            sets = emptyList(),
                            catalogExerciseId = bench.id,
                            catalogVariantId = "bench:base",
                            snapshot = snapshot,
                        ),
                    ),
                ),
            ),
        )
        val sessionId = requireNotNull(workouts.startWorkout(1L))
        val ex = requireNotNull(workouts.observeWorkout(sessionId).first()).exercises.single()
        workouts.logSet(sessionId, ex, LoggedSet(1, SetResult.WeightAndReps(100.0, 12))) // 1.2 t -> hits 1 t milestone!
        workouts.finishWorkout(sessionId)

        val viewModel = ExerciseCardViewModel(bench.id, repo, workouts, InMemoryWorkoutPreferencesStore())
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val initialBase = requireNotNull(viewModel.uiState.value.variantMilestones["bench:base"])
            .associateBy { it.metric }
        assertEquals(listOf(1L), initialBase.getValue(MilestoneMetric.EXTERNAL_TONNAGE_TONNES).achieved.map { it.threshold })
        assertEquals(10L, initialBase.getValue(MilestoneMetric.EXTERNAL_TONNAGE_TONNES).nextTarget)
        assertNull(viewModel.uiState.value.variantMilestones["bench:incline"])

        // Edit set down to 500 kg -> 1 t milestone disappears dynamically!
        val setId = requireNotNull(workouts.observeWorkout(sessionId).first()).exercises.single().sets.single().id
        assertTrue(workouts.updateCompletedSet(sessionId, setId, SetResult.WeightAndReps(100.0, 5)))
        advanceUntilIdle()
        val editedBase = requireNotNull(viewModel.uiState.value.variantMilestones["bench:base"])
            .associateBy { it.metric }
        assertTrue(editedBase.getValue(MilestoneMetric.EXTERNAL_TONNAGE_TONNES).achieved.isEmpty())
        assertEquals(1L, editedBase.getValue(MilestoneMetric.EXTERNAL_TONNAGE_TONNES).nextTarget)
        assertEquals(0.5, editedBase.getValue(MilestoneMetric.EXTERNAL_TONNAGE_TONNES).remaining, 1e-9)

        // Delete completed workout -> milestones block disappears cleanly
        assertTrue(workouts.deleteCompletedWorkout(sessionId))
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.variantMilestones["bench:base"])
        collector.cancel()
    }

    @Test
    fun platesOnlyVariantDisplaysRepMaxTableAndMilestonesOnExerciseCard() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val legPress = Exercise.BuiltIn(
            id = "leg-press",
            name = "Жим ногами",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.MACHINE),
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            baseVariant = ExerciseVariant.Base(id = "leg-press:base", isBuiltIn = true),
        )
        repo.builtInDomainExercises.value = listOf(legPress)
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to WorkoutSession(
                    summary = WorkoutSummary(0L, "Силовая", "Ноги", null),
                    exercises = listOf(
                        WorkoutExercise(
                            id = 1L,
                            name = "Жим ногами",
                            sets = emptyList(),
                            type = ExerciseType.WEIGHT_AND_REPS,
                            catalogExerciseId = legPress.id,
                            catalogVariantId = "leg-press:base",
                            snapshot = WorkoutExerciseSnapshot(
                                exerciseName = "Жим ногами",
                                type = ExerciseType.WEIGHT_AND_REPS,
                                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                                machineStartingResistanceMode = com.delaynore.fitty.domain.MachineStartingResistanceMode.PLATES_ONLY,
                            ),
                        ),
                    ),
                ),
            ),
        )
        val sessionId = requireNotNull(workouts.startWorkout(1L))
        val ex = requireNotNull(workouts.observeWorkout(sessionId).first()).exercises.single()
        workouts.logSet(sessionId, ex, LoggedSet(1, SetResult.WeightAndReps(120.0, 10)))
        workouts.finishWorkout(sessionId)

        val viewModel = ExerciseCardViewModel(legPress.id, repo, workouts, InMemoryWorkoutPreferencesStore())
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val summary = requireNotNull(viewModel.uiState.value.variantRecordSummaries["leg-press:base"])
        assertEquals(120.0, summary.maxWeightKg!!, 1e-9)
        assertTrue(summary.repMaxTable.any { it.repetitions == 10 && it.weightKg == 120.0 })
        val milestones = requireNotNull(viewModel.uiState.value.variantMilestones["leg-press:base"])
            .associateBy { it.metric }
        assertEquals(listOf(1L), milestones.getValue(MilestoneMetric.EXTERNAL_TONNAGE_TONNES).achieved.map { it.threshold })
        collector.cancel()
    }
}
