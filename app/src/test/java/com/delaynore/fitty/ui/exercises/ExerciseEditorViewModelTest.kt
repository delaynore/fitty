package com.delaynore.fitty.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.Equipment
import com.delaynore.fitty.data.exercises.ExerciseProgramUsage
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.ExerciseUsage
import com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository
import com.delaynore.fitty.data.exercises.MuscleGroup
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseVariant
import com.delaynore.fitty.data.exercises.toLegacyCatalogExercise
import com.delaynore.fitty.domain.MovementFamily
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.WeightRecordingMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseEditorViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun prefillCarriesFullQueryWithoutTruncationOrMarkingDirty() = runTest(dispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val longQuery = "Очень длинное название пользовательского упражнения для проверки переноса"
        assertTrue(longQuery.length > 60)

        withViewModel(repo) { vm ->
            vm.open(longQuery)
            val draft = requireNotNull(vm.uiState.value.draft)
            assertEquals(longQuery, draft.name)
            assertNull(draft.type)
            assertFalse(draft.isDirty)

            vm.changeName("Короткое имя")
            assertTrue(requireNotNull(vm.uiState.value.draft).isDirty)

            vm.changeName(longQuery)
            assertFalse(requireNotNull(vm.uiState.value.draft).isDirty)
        }
    }

    @Test
    fun duplicateNormalizedNameShowsNonBlockingWarningAndIgnoresSelfOnEdit() = runTest(dispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val existing = CatalogExercise("built-in-1", "Жим гантелей лёжа", ExerciseType.WEIGHT_AND_REPS)
        val custom = CatalogExercise("custom:1", "Своя тяга", ExerciseType.WEIGHT_AND_REPS)
        repo.allExercises.value = listOf(existing, custom)

        withViewModel(repo) { vm ->
            runCurrent()
            vm.open("")
            vm.changeName("  ЖИМ ГАНТЕЛЕЙ ЛЕЖА  ")
            val draft = requireNotNull(vm.uiState.value.draft)
            assertEquals("Жим гантелей лёжа", draft.duplicateName)

            // Non-blocking: save still succeeds
            vm.selectType(ExerciseType.WEIGHT_AND_REPS)
            vm.save()
            runCurrent()
            assertTrue(vm.uiState.value.pendingEvent is ExerciseEditorEvent.Saved)

            // Editing own name does not self-flag
            vm.open(custom)
            runCurrent()
            assertNull(requireNotNull(vm.uiState.value.draft).duplicateName)

            vm.changeName("жим гантелей лежа")
            assertEquals("Жим гантелей лёжа", requireNotNull(vm.uiState.value.draft).duplicateName)
        }
    }

    @Test
    fun primaryMuscleIsExcludedFromAssistingAndNoneEquipmentIsMutuallyExclusive() = runTest(dispatcher) {
        val repo = FakeExerciseCatalogRepository()
        withViewModel(repo) { vm ->
            vm.open("Тяга")
            vm.toggleAssistingMuscle(MuscleGroup.BACK)
            vm.toggleAssistingMuscle(MuscleGroup.BICEPS)
            assertEquals(setOf(MuscleGroup.BACK, MuscleGroup.BICEPS), requireNotNull(vm.uiState.value.draft).assistingMuscles)

            // Selecting BACK as primary automatically removes it from assisting
            vm.selectPrimaryMuscle(MuscleGroup.BACK)
            assertEquals(MuscleGroup.BACK, requireNotNull(vm.uiState.value.draft).primaryMuscle)
            assertEquals(setOf(MuscleGroup.BICEPS), requireNotNull(vm.uiState.value.draft).assistingMuscles)

            // Trying to re-add primary to assisting is ignored
            vm.toggleAssistingMuscle(MuscleGroup.BACK)
            assertEquals(setOf(MuscleGroup.BICEPS), requireNotNull(vm.uiState.value.draft).assistingMuscles)

            // Equipment mutual exclusion with NONE
            vm.toggleEquipment(Equipment.BARBELL)
            vm.toggleEquipment(Equipment.BENCH)
            assertEquals(setOf(Equipment.BARBELL, Equipment.BENCH), requireNotNull(vm.uiState.value.draft).equipment)

            vm.toggleEquipment(Equipment.NONE)
            assertEquals(setOf(Equipment.NONE), requireNotNull(vm.uiState.value.draft).equipment)

            vm.toggleEquipment(Equipment.DUMBBELLS)
            assertEquals(setOf(Equipment.DUMBBELLS), requireNotNull(vm.uiState.value.draft).equipment)
        }
    }

    @Test
    fun validationBlocksInvalidSaveAndIncrementsValidationAttempt() = runTest(dispatcher) {
        val repo = FakeExerciseCatalogRepository()
        withViewModel(repo) { vm ->
            vm.open("")
            vm.save()
            val afterFirst = requireNotNull(vm.uiState.value.draft)
            assertTrue(afterFirst.showValidation)
            assertEquals(1, afterFirst.validationAttempt)
            assertTrue(repo.allExercises.value.isEmpty())

            // Name too long
            vm.changeName("а".repeat(61))
            vm.selectType(ExerciseType.REPS)
            vm.save()
            assertEquals(2, requireNotNull(vm.uiState.value.draft).validationAttempt)
            assertTrue(repo.allExercises.value.isEmpty())

            // Technique too long
            vm.changeName("Отжимания")
            vm.changeTechnique("б".repeat(501))
            vm.save()
            assertEquals(3, requireNotNull(vm.uiState.value.draft).validationAttempt)
            assertTrue(repo.allExercises.value.isEmpty())
        }
    }

    @Test
    fun createPersistsAllFilledFields() = runTest(dispatcher) {
        val repo = FakeExerciseCatalogRepository()
        withViewModel(repo) { vm ->
            vm.open("Тяга Т-грифа")
            vm.selectType(ExerciseType.WEIGHT_AND_REPS)
            vm.selectPrimaryMuscle(MuscleGroup.BACK)
            vm.setAssistingMuscles(setOf(MuscleGroup.BACK, MuscleGroup.BICEPS))
            vm.toggleEquipment(Equipment.BARBELL)
            vm.selectDifficulty(TechniqueDifficulty.INTERMEDIATE)
            vm.changeTechnique("  Локти вдоль корпуса  ")
            vm.save()
            runCurrent()

            val saved = repo.allExercises.value.single()
            assertEquals("Тяга Т-грифа", saved.name)
            assertEquals(ExerciseType.WEIGHT_AND_REPS, saved.type)
            assertEquals(MuscleGroup.BACK, saved.primaryMuscle)
            assertEquals(setOf(MuscleGroup.BICEPS), saved.assistingMuscles)
            assertEquals(setOf(Equipment.BARBELL), saved.equipment)
            assertEquals(TechniqueDifficulty.INTERMEDIATE, saved.difficulty)
            assertEquals("Локти вдоль корпуса", saved.technique)
            assertEquals(ExerciseEditorEvent.Saved(saved), vm.uiState.value.pendingEvent)
        }
    }

    @Test
    fun editAllowsTypeChangeWhenUnusedAndLocksWhenUsed() = runTest(dispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val custom = repo.create("Своё", ExerciseType.WEIGHT_AND_REPS)

        withViewModel(repo) { vm ->
            vm.open(custom)
            runCurrent()
            assertFalse(requireNotNull(vm.uiState.value.draft).typeLocked)

            vm.selectType(ExerciseType.REPS)
            vm.changeName("Своё обновлённое")
            vm.save()
            runCurrent()

            val updated = repo.allExercises.value.single { it.id == custom.id }
            assertEquals("Своё обновлённое", updated.name)
            assertEquals(ExerciseType.REPS, updated.type)
        }

        // Now mark as used in a program
        repo.usageByExerciseId[custom.id] = ExerciseUsage(
            programDays = listOf(ExerciseProgramUsage(1, "Силовая", 10, "День А")),
        )
        withViewModel(repo) { vm ->
            val stored = repo.allExercises.value.single { it.id == custom.id }
            vm.open(stored)
            runCurrent()
            val draft = requireNotNull(vm.uiState.value.draft)
            assertTrue(draft.typeLocked)

            vm.selectType(ExerciseType.DURATION)
            assertEquals(ExerciseType.REPS, requireNotNull(vm.uiState.value.draft).type)
            assertFalse(requireNotNull(vm.uiState.value.draft).isDirty)
        }
    }

    @Test
    fun changingAnUnusedPerSideExerciseToDistanceClearsPerSideVariants() = runTest(dispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val exercise = Exercise.Custom(
            id = "custom:side",
            name = "Ходьба",
            type = ExerciseType.REPS,
            primaryEquipment = PrimaryEquipment.Unspecified,
            baseVariant = ExerciseVariant.Base("custom:side:base", isBuiltIn = false, isPerSideSet = true),
            namedVariants = listOf(
                ExerciseVariant.Named.Custom("custom:side:named", "Вариант", isPerSideSet = true),
            ),
        )
        repo.customDomainExercises.value = listOf(exercise)
        withViewModel(repo) { vm ->
            vm.open(exercise.resolveBaseVariant().toLegacyCatalogExercise())
            runCurrent()
            vm.selectType(ExerciseType.DISTANCE)
            vm.save()
            runCurrent()
            val saved = repo.customDomainExercises.value.single()
            assertEquals(ExerciseType.DISTANCE, saved.type)
            assertFalse(saved.baseVariant.isPerSideSet)
            assertFalse(saved.namedVariants.single().isPerSideSet)
        }
    }

    @Test
    fun editHandlesRepositoryTypeLockedResultGracefully() = runTest(dispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val custom = repo.create("Своё", ExerciseType.WEIGHT_AND_REPS)

        withViewModel(repo) { vm ->
            vm.open(custom)
            runCurrent()
            // User changes type before usage happened concurrently
            vm.selectType(ExerciseType.DURATION)
            repo.usageByExerciseId[custom.id] = ExerciseUsage(usedInHistory = true)

            vm.save()
            runCurrent()

            val draft = requireNotNull(vm.uiState.value.draft)
            assertTrue(draft.typeLocked)
            assertEquals(ExerciseType.WEIGHT_AND_REPS, draft.type)
            assertNotNull(draft.error)
            assertNull(vm.uiState.value.pendingEvent)
        }
    }

    private suspend fun withViewModel(
        repo: FakeExerciseCatalogRepository,
        block: suspend (ExerciseEditorViewModel) -> Unit,
    ) {
        val store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ExerciseEditorViewModel(repo) as T
        }
        val vm = ViewModelProvider(store, factory)[ExerciseEditorViewModel::class.java]
        try {
            block(vm)
        } finally {
            store.clear()
        }
    }

    @Test
    fun changingCorePropertiesOnExistingExerciseOffersCreateBasedOn() = runTest(dispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val existing = repo.create(
            name = "Жим гантелей",
            type = ExerciseType.WEIGHT_AND_REPS,
            primaryMuscle = MuscleGroup.CHEST,
            difficulty = TechniqueDifficulty.INTERMEDIATE,
            technique = "Лопатки сведены",
        )
        repo.usageByExerciseId[existing.id] = ExerciseUsage(usedInHistory = true)

        withViewModel(repo) { vm ->
            vm.open(existing)
            runCurrent()

            // Locked type change offers create-based-on
            vm.selectType(ExerciseType.REPS)
            assertEquals(CreateBasedOnChange.Type(ExerciseType.REPS), vm.uiState.value.draft?.createBasedOnPrompt)
            assertEquals(ExerciseType.WEIGHT_AND_REPS, vm.uiState.value.draft?.type)
            vm.dismissCreateBasedOn()
            assertNull(vm.uiState.value.draft?.createBasedOnPrompt)

            // Primary equipment change offers create-based-on
            val barbell = PrimaryEquipment.Specific(EquipmentKind.BARBELL)
            vm.selectPrimaryEquipment(barbell)
            assertEquals(
                CreateBasedOnChange.PrimaryEquipmentChange(barbell),
                vm.uiState.value.draft?.createBasedOnPrompt,
            )
            vm.dismissCreateBasedOn()

            // Weight recording method change offers create-based-on
            vm.selectWeightRecordingMethod(WeightRecordingMethod.WEIGHT_PER_IMPLEMENT)
            assertEquals(
                CreateBasedOnChange.WeightRecordingMethodChange(WeightRecordingMethod.WEIGHT_PER_IMPLEMENT),
                vm.uiState.value.draft?.createBasedOnPrompt,
            )
            vm.dismissCreateBasedOn()

            // Primary movement change offers create-based-on & confirming switches to new exercise draft
            val movement = MovementSelection.FamilyOnly(MovementFamily.entries.first())
            vm.selectPrimaryMovement(movement)
            assertEquals(
                CreateBasedOnChange.PrimaryMovementChange(movement),
                vm.uiState.value.draft?.createBasedOnPrompt,
            )
            vm.confirmCreateBasedOn()

            val draft = requireNotNull(vm.uiState.value.draft)
            assertFalse(draft.isEditing)
            assertFalse(draft.typeLocked)
            assertNull(draft.createBasedOnPrompt)
            assertEquals("Жим гантелей", draft.name)
            assertEquals(MuscleGroup.CHEST, draft.primaryMuscle)
            assertEquals(TechniqueDifficulty.INTERMEDIATE, draft.difficulty)
            assertEquals("Лопатки сведены", draft.technique)
            assertEquals(movement, draft.primaryMovement)
        }
    }
}
