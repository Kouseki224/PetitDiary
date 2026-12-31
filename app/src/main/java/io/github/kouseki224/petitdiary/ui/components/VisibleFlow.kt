package io.github.kouseki224.petitdiary.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.StateFlow

@Composable
fun <T> rememberVisibleFlow(flow: StateFlow<T>, visible: Boolean, initial: T): State<T> {
    val state = remember(flow) { mutableStateOf(initial) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(flow, visible, owner) {
        if (!visible) return@LaunchedEffect
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            flow.collect { state.value = it }
        }
    }
    return state
}
