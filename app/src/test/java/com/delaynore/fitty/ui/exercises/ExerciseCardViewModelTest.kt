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
import com.delaynore.fitty.domain.ExercisePrMetric
import com.delaynore.fitty.domain.ExerciseVariant
import com.delaynore.fitty.domain.MilestoneMetric
import com.delaynore.fitty.domain.Movement
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleMarkup
import com.delaynore.fitty.domain.OneRmFormula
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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

        val viewModel = ExerciseCardViewModel(custom.id, repo, FakeWorkoutsRepository())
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

        val viewModel = ExerciseCardViewModel(custom.id, repo, FakeWorkoutsRepository())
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

        val viewModel = ExerciseCardViewModel(builtIn.id, repo, FakeWorkoutsRepository())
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
        val viewModel = ExerciseCardViewModel(custom.id, repo, FakeWorkoutsRepository())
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

        val viewModel = ExerciseCardViewModel(builtIn.id, repo, FakeWorkoutsRepository())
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

        val viewModel = ExerciseCardViewModel(custom.id, repo, FakeWorkoutsRepository())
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

        val viewModel = ExerciseCardViewModel(builtIn.id, repo, FakeWorkoutsRepository())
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

        val viewModel = ExerciseCardViewModel(builtIn.id, repo, FakeWorkoutsRepository())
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

        val viewModel = ExerciseCardViewModel(created.id, repo, FakeWorkoutsRepository())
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

        val viewModel = ExerciseCardViewModel(created.id, repo, workouts)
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
    fun prSummaryByVariantIdRecomputesDynamicallyPerVariantAndOnFormulaChange() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val created = repo.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Жим лёжа",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            ),
        )
        val baseVariantId = created.baseVariant.id
        val namedVariant = repo.createCustomVariant(
            exerciseId = created.id,
            draft = CreateCustomVariantDraft(name = "Узким хватом"),
        )
        val namedVariantId = (namedVariant as com.delaynore.fitty.data.exercises.SaveCustomVariantResult.Saved).variant.id

        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to WorkoutSession(
                    summary = WorkoutSummary(id = 1L, programName = "Силовая", dayName = "День А", finishedAtMillis = null),
                    exercises = listOf(
                        WorkoutExercise(
                            id = 10L,
                            name = created.name,
                            sets = emptyList(),
                            catalogExerciseId = created.id,
                            catalogVariantId = baseVariantId,
                            type = ExerciseType.WEIGHT_AND_REPS,
                            snapshot = WorkoutExerciseSnapshot(
                                exerciseName = created.name,
                                type = ExerciseType.WEIGHT_AND_REPS,
                                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                            ),
                        ),
                        WorkoutExercise(
                            id = 11L,
                            name = "${created.name} — Узким хватом",
                            sets = emptyList(),
                            catalogExerciseId = created.id,
                            catalogVariantId = namedVariantId,
                            type = ExerciseType.WEIGHT_AND_REPS,
                            snapshot = WorkoutExerciseSnapshot(
                                exerciseName = created.name,
                                variantName = "Узким хватом",
                                type = ExerciseType.WEIGHT_AND_REPS,
                                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                            ),
                        ),
                    ),
                ),
            ),
        )
        val s1 = requireNotNull(workouts.startWorkout(1L))
        val exs1 = requireNotNull(workouts.observeWorkout(s1).first()).exercises
        workouts.logSet(s1, exs1[0], LoggedSet(1, SetResult.WeightAndReps(100.0, 5)))
        workouts.logSet(s1, exs1[1], LoggedSet(1, SetResult.WeightAndReps(70.0, 8)))
        workouts.finishWorkout(s1)

        val formulaFlow = MutableStateFlow(OneRmFormula.EPLEY)
        val viewModel = ExerciseCardViewModel(created.id, repo, workouts, formulaFlow)
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val baseSummary = requireNotNull(viewModel.uiState.value.prSummaryByVariantId[baseVariantId])
        val namedSummary = requireNotNull(viewModel.uiState.value.prSummaryByVariantId[namedVariantId])

        assertEquals(listOf(5), baseSummary.repMaxTable.map { it.reps })
        assertEquals(100.0, baseSummary.repMaxTable.single().weightKg, 1e-9)
        assertEquals(117.0, baseSummary.currentRecords[ExercisePrMetric.ESTIMATED_ONE_RM]?.value!!, 1e-9)

        assertEquals(listOf(8), namedSummary.repMaxTable.map { it.reps })
        assertEquals(70.0, namedSummary.repMaxTable.single().weightKg, 1e-9)

        // Switching e1RM formula updates summary dynamically
        formulaFlow.value = OneRmFormula.BRZYCKI
        advanceUntilIdle()
        val updatedBase = requireNotNull(viewModel.uiState.value.prSummaryByVariantId[baseVariantId])
        assertEquals(113.0, updatedBase.currentRecords[ExercisePrMetric.ESTIMATED_ONE_RM]?.value!!, 1e-9)

        collector.cancel()
    }

    @Test
    fun milestonesByVariantIdRecomputePerVariantAndOnWorkoutDeletion() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val created = repo.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Жим лёжа",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            ),
        )
        val baseVariantId = created.baseVariant.id
        val namedVariant = repo.createCustomVariant(
            exerciseId = created.id,
            draft = CreateCustomVariantDraft(name = "Узким хватом"),
        )
        val namedVariantId = (namedVariant as com.delaynore.fitty.data.exercises.SaveCustomVariantResult.Saved).variant.id

        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to WorkoutSession(
                    summary = WorkoutSummary(id = 1L, programName = "Силовая", dayName = "День А", finishedAtMillis = null),
                    exercises = listOf(
                        WorkoutExercise(
                            id = 10L,
                            name = created.name,
                            sets = emptyList(),
                            catalogExerciseId = created.id,
                            catalogVariantId = baseVariantId,
                            type = ExerciseType.WEIGHT_AND_REPS,
                            snapshot = WorkoutExerciseSnapshot(
                                exerciseName = created.name,
                                type = ExerciseType.WEIGHT_AND_REPS,
                                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                            ),
                        ),
                        WorkoutExercise(
                            id = 11L,
                            name = "${created.name} — Узким хватом",
                            sets = emptyList(),
                            catalogExerciseId = created.id,
                            catalogVariantId = namedVariantId,
                            type = ExerciseType.WEIGHT_AND_REPS,
                            snapshot = WorkoutExerciseSnapshot(
                                exerciseName = created.name,
                                variantName = "Узким хватом",
                                type = ExerciseType.WEIGHT_AND_REPS,
                                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                            ),
                        ),
                    ),
                ),
            ),
        )
        val s1 = requireNotNull(workouts.startWorkout(1L))
        val exs1 = requireNotNull(workouts.observeWorkout(s1).first()).exercises
        // 100 kg * 12 reps = 1200 kg = 1.2 t -> crosses 1 t milestone for base variant
        workouts.logSet(s1, exs1[0], LoggedSet(1, SetResult.WeightAndReps(100.0, 12)))
        workouts.logSet(s1, exs1[1], LoggedSet(1, SetResult.WeightAndReps(50.0, 10)))
        workouts.finishWorkout(s1)

        val viewModel = ExerciseCardViewModel(created.id, repo, workouts)
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val baseMilestones = requireNotNull(viewModel.uiState.value.milestonesByVariantId[baseVariantId])
        val namedMilestones = requireNotNull(viewModel.uiState.value.milestonesByVariantId[namedVariantId])

        assertEquals(listOf(1L), baseMilestones.progressFor(MilestoneMetric.EXTERNAL_TONNAGE_TONS).achieved.map { it.threshold })
        assertEquals(1.2, baseMilestones.progressFor(MilestoneMetric.EXTERNAL_TONNAGE_TONS).currentValue, 1e-9)
        assertTrue(namedMilestones.progressFor(MilestoneMetric.EXTERNAL_TONNAGE_TONS).achieved.isEmpty())
        assertEquals(0.5, namedMilestones.progressFor(MilestoneMetric.EXTERNAL_TONNAGE_TONS).currentValue, 1e-9)

        // Delete workout -> achieved milestone disappears dynamically
        workouts.deleteCompletedWorkout(s1)
        advanceUntilIdle()

        val afterDelete = requireNotNull(viewModel.uiState.value.milestonesByVariantId[baseVariantId])
        assertTrue(afterDelete.progressFor(MilestoneMetric.EXTERNAL_TONNAGE_TONS).achieved.isEmpty())
        assertEquals(0.0, afterDelete.progressFor(MilestoneMetric.EXTERNAL_TONNAGE_TONS).currentValue, 1e-9)
        collector.cancel()
    }

    @Test
    fun derivesPlatesOnlyResistanceModeFromHistoryWithoutMixingFullWeight() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val created = repo.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Жим ногами",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.MACHINE),
                weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
            ),
        )
        val baseVariantId = created.baseVariant.id
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to WorkoutSession(
                    summary = WorkoutSummary(id = 1L, programName = "Силовая", dayName = "Ноги", finishedAtMillis = null),
                    exercises = listOf(
                        WorkoutExercise(
                            id = 10L,
                            name = created.name,
                            sets = emptyList(),
                            catalogExerciseId = created.id,
                            catalogVariantId = baseVariantId,
                            type = ExerciseType.WEIGHT_AND_REPS,
                            snapshot = WorkoutExerciseSnapshot(
                                exerciseName = created.name,
                                type = ExerciseType.WEIGHT_AND_REPS,
                                weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
                                machineStartingResistanceMode = com.delaynore.fitty.domain.MachineStartingResistanceMode.PLATES_ONLY,
                            ),
                        ),
                    ),
                ),
            ),
        )
        val s1 = requireNotNull(workouts.startWorkout(1L))
        val ex1 = requireNotNull(workouts.observeWorkout(s1).first()).exercises.single()
        workouts.logSet(s1, ex1, LoggedSet(1, SetResult.WeightAndReps(120.0, 10)))
        workouts.finishWorkout(s1)

        val viewModel = ExerciseCardViewModel(created.id, repo, workouts)
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val prSummary = requireNotNull(viewModel.uiState.value.prSummaryByVariantId[baseVariantId])
        val milestones = requireNotNull(viewModel.uiState.value.milestonesByVariantId[baseVariantId])

        assertTrue(prSummary.hasComparableHistory)
        assertEquals(
            com.delaynore.fitty.domain.MachineStartingResistanceMode.PLATES_ONLY,
            prSummary.machineStartingResistanceMode,
        )
        assertEquals(120.0, prSummary.repMaxTable.single().weightKg, 1e-9)
        assertEquals(1L, milestones.progressFor(MilestoneMetric.EXTERNAL_TONNAGE_TONS).achieved.single().threshold)
        collector.cancel()
    }
}
