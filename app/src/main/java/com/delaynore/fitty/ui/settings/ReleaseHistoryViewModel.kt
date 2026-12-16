package com.delaynore.fitty.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.updates.ReleaseHistoryEntry
import com.delaynore.fitty.data.updates.ReleaseHistoryRepository
import com.delaynore.fitty.data.updates.UpdateChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal enum class ReleaseHistoryStatus { Loading, Ready, Refreshing, RefreshFailed }

internal data class ReleaseHistoryUiState(
    val entries: List<ReleaseHistoryEntry> = emptyList(),
    val status: ReleaseHistoryStatus = ReleaseHistoryStatus.Loading,
)

internal class ReleaseHistoryViewModel(
    private val repository: ReleaseHistoryRepository,
    private val channel: UpdateChannel,
    refreshOnOpen: Boolean,
) : ViewModel() {
    private val state = MutableStateFlow(ReleaseHistoryUiState())
    val uiState = state.asStateFlow()

    init {
        viewModelScope.launch {
            state.value = ReleaseHistoryUiState(repository.load(channel), ReleaseHistoryStatus.Ready)
            if (refreshOnOpen) refresh()
        }
    }

    fun refresh() {
        when (state.value.status) {
            ReleaseHistoryStatus.Loading, ReleaseHistoryStatus.Refreshing -> return
            ReleaseHistoryStatus.Ready, ReleaseHistoryStatus.RefreshFailed -> Unit
        }
        state.value = state.value.copy(status = ReleaseHistoryStatus.Refreshing)
        viewModelScope.launch {
            val result = repository.refresh(channel)
            val status = if (channel in result.failures) ReleaseHistoryStatus.RefreshFailed else ReleaseHistoryStatus.Ready
            state.value = ReleaseHistoryUiState(result.entries, status)
        }
    }
}
