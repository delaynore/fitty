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
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExercisePersonalOverrides
import com.delaynore.fitty.domain.ExerciseVariant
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
import kotlinx.coroutines.flow.collect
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

        val viewModel = ExerciseCardViewModel(custom.id, repo)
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

        val viewModel = ExerciseCardViewModel(custom.id, repo)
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

        val viewModel = ExerciseCardViewModel(builtIn.id, repo)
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
        val viewModel = ExerciseCardViewModel(custom.id, repo)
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

        val viewModel = ExerciseCardViewModel(builtIn.id, repo)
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

        val viewModel = ExerciseCardViewModel(custom.id, repo)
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

        val viewModel = ExerciseCardViewModel(builtIn.id, repo)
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

        val viewModel = ExerciseCardViewModel(builtIn.id, repo)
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

        val viewModel = ExerciseCardViewModel(created.id, repo)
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
}
