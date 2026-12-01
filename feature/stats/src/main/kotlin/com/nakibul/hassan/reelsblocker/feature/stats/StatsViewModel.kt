package com.nakibul.hassan.reelsblocker.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObserveStatsUseCase
import com.nakibul.hassan.reelsblocker.core.model.StatsSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class StatsRange(val days: Int) { Week(7), Month(30) }

data class StatsUiState(
    val loading: Boolean = true,
    val range: StatsRange = StatsRange.Week,
    val summary: StatsSummary? = null,
    val selected: Int? = null
) {
    val isEmpty: Boolean get() = summary?.days?.all {
        it.shortsWatched == 0 && it.shortsBlocked == 0 &&
            it.watchTime.isZero
    }
        ?: true
}

sealed interface StatsEvent {
    data class SelectRange(val range: StatsRange) : StatsEvent

    data class SelectDay(val index: Int) : StatsEvent
}

/** Progress over time (F12). Only counts and durations exist to show; nothing about content. */
@HiltViewModel
class StatsViewModel
@Inject
constructor(observeStats: ObserveStatsUseCase) : ViewModel() {
    private val range = MutableStateFlow(StatsRange.Week)
    private val selected = MutableStateFlow<Int?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<StatsUiState> =
        combine(range, range.flatMapLatest { observeStats(it.days) }, selected) { range, summary, selected ->
            StatsUiState(
                loading = false,
                range = range,
                summary = summary,
                selected = selected?.takeIf {
                    it in
                        summary.days.indices
                }
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), StatsUiState())

    fun onEvent(event: StatsEvent) {
        when (event) {
            is StatsEvent.SelectRange -> {
                range.value = event.range
                selected.value = null
            }

            is StatsEvent.SelectDay -> selected.update { if (it == event.index) null else event.index }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
