package com.delaynore.fitty.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.updates.ReleaseHistoryEntry
import com.delaynore.fitty.data.updates.ReleaseHistoryRepository
import com.delaynore.fitty.data.updates.UpdateChannel
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.platform.updates.PostUpdateNotesStore
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FittySheetContent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal class PostUpdateNotesViewModel(
    private val store: PostUpdateNotesStore,
    history: ReleaseHistoryRepository,
    channel: UpdateChannel,
) : ViewModel() {
    private val notes = MutableStateFlow<List<ReleaseHistoryEntry>?>(null)
    val entries = notes.asStateFlow()

    init {
        viewModelScope.launch {
            val pending = store.pending() ?: return@launch
            val installed = ReleaseHistoryEntry(
                channel = channel,
                versionCode = store.versionCode,
                versionName = store.versionName,
                publishedAt = null,
                notes = emptyList(),
            )
            notes.value = selectPostUpdateNotes(history.load(channel), installed, pending.previousVersionCode)
        }
    }

    fun markShown() = store.markShown()

    fun dismiss() {
        notes.value = null
    }
}

internal fun selectPostUpdateNotes(
    history: List<ReleaseHistoryEntry>,
    installed: ReleaseHistoryEntry,
    previousVersionCode: Long?,
): List<ReleaseHistoryEntry> {
    val lowerBound = if (installed.channel == UpdateChannel.Stable) previousVersionCode else null
    val entries = history.filter { entry ->
        entry.channel == installed.channel && entry.versionCode <= installed.versionCode &&
            (entry.versionCode == installed.versionCode || lowerBound != null && entry.versionCode > lowerBound)
    }
    val current = entries.firstOrNull { it.versionCode == installed.versionCode } ?: installed
    return listOf(current) + entries.filter { it.versionCode < installed.versionCode }.sortedByDescending { it.versionCode }
}

@Composable
internal fun PostUpdateNotesEffect(
    viewModel: PostUpdateNotesViewModel,
    workouts: WorkoutsRepository,
    homeVisible: Boolean,
    onOpenHistory: () -> Unit,
) {
    val notes by viewModel.entries.collectAsStateWithLifecycle()
    val entries = notes ?: return
    val workoutIdle = remember(workouts) {
        workouts.inProgressWorkout.map { it == null }.distinctUntilChanged()
    }
    val canShow by workoutIdle.collectAsStateWithLifecycle(initialValue = false)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    if (!homeVisible || !canShow || lifecycleState != Lifecycle.State.RESUMED) return

    FittyModalSheet(onDismissRequest = viewModel::dismiss) {
        LaunchedEffect(viewModel) { viewModel.markShown() }
        FittySheetContent(title = "Что нового") {
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(entries, key = { it.versionCode }) { entry -> ReleaseHistoryCard(entry) }
            }
            TextButton(
                onClick = {
                    viewModel.dismiss()
                    onOpenHistory()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("История версий")
            }
            Button(onClick = viewModel::dismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Готово")
            }
        }
    }
}
