package com.delaynore.fitty.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withStarted
import kotlinx.coroutines.flow.first

@Composable
internal fun <Event : Any> UiEventEffect(
    event: Event?,
    onConsume: (Event) -> Unit,
    canHandle: () -> Boolean = { true },
    onEvent: (Event) -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestOnConsume by rememberUpdatedState(onConsume)
    val latestCanHandle by rememberUpdatedState(canHandle)
    val latestOnEvent by rememberUpdatedState(onEvent)
    LaunchedEffect(event, lifecycle) {
        event ?: return@LaunchedEffect
        do {
            snapshotFlow { latestCanHandle() }.first { it }
            val handled = lifecycle.withStarted {
                if (!latestCanHandle()) return@withStarted false
                latestOnConsume(event)
                latestOnEvent(event)
                true
            }
        } while (!handled)
    }
}
