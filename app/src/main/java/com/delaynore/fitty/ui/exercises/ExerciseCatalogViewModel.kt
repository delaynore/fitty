package com.delaynore.fitty.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.exercises.ExerciseCatalogRepository
import com.delaynore.fitty.domain.CATALOG_SEARCH_MAX_GRAPHEMES
import com.delaynore.fitty.domain.CatalogFilterMatch
import com.delaynore.fitty.domain.CatalogFilters
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.StorageException
import com.delaynore.fitty.domain.capGraphemes
import com.delaynore.fitty.domain.normalizeSingleLineInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class ExerciseCatalogUiState(
    val exercises: List<Exercise>? = null,
    val archivedExercises: List<Exercise> = emptyList(),
    val query: String = "",
    val queryVersion: Long = 0L,
    val filters: CatalogFilters = CatalogFilters(),
) {
    val filteredMatches: List<CatalogFilterMatch>?
        get() = exercises?.let { filters.applyTo(it, query) }

    val hasAnyCustomExercises: Boolean
        get() = exercises?.any { it.isCustom || it.namedVariants.any { variant -> variant.isCustom } } == true

    val archivedCount: Int
        get() = archivedExercises.sumOf { exercise ->
            if (exercise.isArchived) 1 else exercise.archivedNamedVariants.size
        }
}

internal class ExerciseCatalogViewModel(
    private val catalog: ExerciseCatalogRepository,
) : ViewModel() {
    private val sessionState = MutableStateFlow(SessionState())

    val uiState: StateFlow<ExerciseCatalogUiState> = combine(
        catalog.exercises,
        catalog.archivedExercises,
        sessionState,
    ) { exercises, archivedExercises, session ->
        ExerciseCatalogUiState(
            exercises = exercises,
            archivedExercises = archivedExercises,
            query = session.query,
            queryVersion = session.queryVersion,
            filters = session.filters,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        initialValue = ExerciseCatalogUiState(),
    )

    fun onQueryChange(rawQuery: String) {
        val capped = rawQuery.normalizeSingleLineInput().capGraphemes(CATALOG_SEARCH_MAX_GRAPHEMES)
        sessionState.update { it.copy(query = capped) }
    }

    fun clearQuery() {
        sessionState.update {
            if (it.query.isEmpty()) it else it.copy(query = "", queryVersion = it.queryVersion + 1)
        }
    }

    fun toggleCustomOnly() {
        sessionState.update { it.copy(filters = it.filters.copy(customOnly = !it.filters.customOnly)) }
    }

    fun applyFilters(filters: CatalogFilters) {
        sessionState.update { it.copy(filters = filters) }
    }

    fun resetDifficultyFilter() {
        sessionState.update { it.copy(filters = it.filters.resetDifficulty()) }
    }

    fun clearMuscleFilter() {
        sessionState.update { it.copy(filters = it.filters.clearMuscles()) }
    }

    fun removeMuscleFilter(muscle: MuscleId) {
        sessionState.update { it.copy(filters = it.filters.toggleMuscle(muscle)) }
    }

    fun clearMovementFilter() {
        sessionState.update { it.copy(filters = it.filters.clearMovements()) }
    }

    fun removeMovementFilter(selection: MovementSelection) {
        sessionState.update { it.copy(filters = it.filters.toggleMovement(selection)) }
    }

    fun toggleEquipmentFilter(equipment: EquipmentKind) {
        sessionState.update { it.copy(filters = it.filters.toggleEquipment(equipment)) }
    }

    fun toggleEquipmentFreeFilter() {
        sessionState.update { it.copy(filters = it.filters.toggleEquipmentFree()) }
    }

    fun clearAllFilters() {
        sessionState.update { it.copy(filters = CatalogFilters()) }
    }

    fun restoreExercise(exerciseId: String) {
        viewModelScope.launch {
            try {
                catalog.restoreExercise(exerciseId)
            } catch (_: StorageException) {
                // Keep archive sheet open for retry.
            }
        }
    }

    fun restoreVariant(exerciseId: String, variantId: String) {
        viewModelScope.launch {
            try {
                catalog.restoreVariant(exerciseId, variantId)
            } catch (_: StorageException) {
                // Keep archive sheet open for retry.
            }
        }
    }

    private data class SessionState(
        val query: String = "",
        val queryVersion: Long = 0L,
        val filters: CatalogFilters = CatalogFilters(),
    )
}
