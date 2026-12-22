package com.delaynore.fitty.ui.exercises

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.ExerciseUsage
import com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseOverridableProperties
import com.delaynore.fitty.domain.ExerciseVariant
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.WeightRecordingMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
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
class ExerciseMergeWizardTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun customExercise(
        id: String,
        name: String,
        primaryEquipment: PrimaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
        namedVariants: List<ExerciseVariant.Named.Custom> = emptyList(),
    ): Exercise.Custom = Exercise.Custom(
        id = id,
        name = name,
        type = ExerciseType.WEIGHT_AND_REPS,
        primaryEquipment = primaryEquipment,
        weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        primaryMovement = null,
        properties = ExerciseOverridableProperties.EMPTY,
        baseVariant = ExerciseVariant.Base(id = "$id:base", isBuiltIn = false, isPerSideSet = false),
        namedVariants = namedVariants,
    )

    @Test
    fun `exercise merge wizard requires explicit equipment confirmation for unspecified paired with specific`() = runTest {
        val source = customExercise("custom:1", "Мой жим", primaryEquipment = PrimaryEquipment.Unspecified)
        val target = customExercise("custom:2", "Жим штанги", primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL))
        val catalog = FakeExerciseCatalogRepository().apply {
            customDomainExercises.value = listOf(source, target)
        }
        val viewModel = ExerciseCardViewModel(source.id, catalog, com.delaynore.fitty.data.workouts.FakeWorkoutsRepository(), InMemoryWorkoutPreferencesStore())
        val collectJob = backgroundScope.launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.requestMergeExercise()
        advanceUntilIdle()

        val selectStep = viewModel.uiState.value.mergeSheet as ExerciseMergeSheetState.ExerciseWizard
        assertEquals(ExerciseMergeStep.SELECT_TARGET, selectStep.step)
        assertEquals(listOf(target.id), selectStep.compatibleTargets.map { it.id })

        viewModel.selectMergeTargetExercise(target.id)
        advanceUntilIdle()
        val mapStep = viewModel.uiState.value.mergeSheet as ExerciseMergeSheetState.ExerciseWizard
        assertEquals(ExerciseMergeStep.MAP_VARIANTS, mapStep.step)
        assertTrue(mapStep.requiresEquipmentConfirmation)
        assertFalse(mapStep.equipmentConfirmed)

        viewModel.proceedToMergeConfirm()
        advanceUntilIdle()
        val confirmStep = viewModel.uiState.value.mergeSheet as ExerciseMergeSheetState.ExerciseWizard
        assertEquals(ExerciseMergeStep.CONFIRM, confirmStep.step)

        // Cannot confirm until equipment confirmation checkbox is checked
        viewModel.confirmMergeExercise()
        advanceUntilIdle()
        assertTrue(catalog.mergeExerciseCalls.isEmpty())

        viewModel.toggleMergeEquipmentConfirmed(true)
        advanceUntilIdle()
        viewModel.confirmMergeExercise()
        advanceUntilIdle()

        assertEquals(1, catalog.mergeExerciseCalls.size)
        assertEquals(PrimaryEquipment.Specific(EquipmentKind.BARBELL), catalog.mergeExerciseCalls.single().confirmedTargetPrimaryEquipment)
        assertEquals(ExerciseCardEvent.Deleted, viewModel.uiState.value.pendingEvent)
        assertNull(viewModel.uiState.value.mergeSheet)
        collectJob.cancel()
    }

    @Test
    fun `exercise merge wizard blocks when source is in active workout`() = runTest {
        val source = customExercise("custom:1", "Мой жим")
        val target = customExercise("custom:2", "Жим штанги")
        val catalog = FakeExerciseCatalogRepository().apply {
            customDomainExercises.value = listOf(source, target)
            usageByExerciseId[source.id] = ExerciseUsage(usedInActiveWorkout = true)
        }
        val viewModel = ExerciseCardViewModel(source.id, catalog, com.delaynore.fitty.data.workouts.FakeWorkoutsRepository(), InMemoryWorkoutPreferencesStore())
        val collectJob = backgroundScope.launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.requestMergeExercise()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.mergeSheet is ExerciseMergeSheetState.BlockedByActiveWorkout)
        collectJob.cancel()
    }

    @Test
    fun `variant merge wizard merges custom named variant into base variant`() = runTest {
        val named = ExerciseVariant.Named.Custom(id = "custom:1:v1", name = "Узким хватом", isPerSideSet = false)
        val exercise = customExercise("custom:1", "Жим", namedVariants = listOf(named))
        val catalog = FakeExerciseCatalogRepository().apply {
            customDomainExercises.value = listOf(exercise)
        }
        val viewModel = ExerciseCardViewModel(exercise.id, catalog, com.delaynore.fitty.data.workouts.FakeWorkoutsRepository(), InMemoryWorkoutPreferencesStore())
        val collectJob = backgroundScope.launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.requestMergeVariant(named.id)
        advanceUntilIdle()

        val wizard = viewModel.uiState.value.mergeSheet as ExerciseMergeSheetState.VariantWizard
        assertEquals(listOf(exercise.baseVariant.id), wizard.compatibleTargets.map { it.id })

        viewModel.selectMergeTargetVariant(exercise.baseVariant.id)
        advanceUntilIdle()
        viewModel.confirmMergeVariant()
        advanceUntilIdle()

        assertEquals(1, catalog.mergeVariantCalls.size)
        assertEquals(exercise.baseVariant.id, catalog.mergeVariantCalls.single().targetVariantId)
        assertEquals(ExerciseCardEvent.VariantSaved(exercise.baseVariant.id), viewModel.uiState.value.pendingEvent)
        assertNull(viewModel.uiState.value.mergeSheet)
        collectJob.cancel()
    }
}
