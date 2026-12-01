package com.delaynore.fitty.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal class InMemoryWorkoutPreferencesStore(
    initial: WorkoutPreferences = WorkoutPreferences(),
) : WorkoutPreferencesStore {
    private val state = MutableStateFlow(initial.normalized())
    override val preferences: StateFlow<WorkoutPreferences> = state.asStateFlow()

    override fun update(transform: (WorkoutPreferences) -> WorkoutPreferences) {
        state.update { transform(it).normalized() }
    }
}
