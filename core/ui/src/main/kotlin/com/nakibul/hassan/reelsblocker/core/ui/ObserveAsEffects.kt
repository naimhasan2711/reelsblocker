package com.nakibul.hassan.reelsblocker.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Collects one-off `UiEffect`s (navigation, snackbars, haptics) only while the screen is at least
 * STARTED, on the immediate main dispatcher so no effect is lost between emission and collection.
 * ViewModels should expose effects as `Channel(BUFFERED).receiveAsFlow()`.
 */
@Composable
fun <T> ObserveAsEffects(
    effects: Flow<T>,
    vararg keys: Any?,
    onEffect: (T) -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnEffect = rememberUpdatedState(onEffect)
    LaunchedEffect(lifecycleOwner.lifecycle, effects, *keys) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            withContext(Dispatchers.Main.immediate) {
                effects.collect { currentOnEffect.value(it) }
            }
        }
    }
}
