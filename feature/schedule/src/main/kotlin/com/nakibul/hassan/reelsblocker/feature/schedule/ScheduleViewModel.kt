package com.nakibul.hassan.reelsblocker.feature.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nakibul.hassan.reelsblocker.core.domain.auth.PinGate
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionDecision
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObservePolicyUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetSchedulesUseCase
import com.nakibul.hassan.reelsblocker.core.model.PinPromptState
import com.nakibul.hassan.reelsblocker.core.model.Schedule
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The window being added or edited. [index] is null for a new window. */
data class ScheduleDraft(
    val index: Int? = null,
    val days: Set<DayOfWeek> = WEEKDAYS,
    val start: LocalTime = DEFAULT_START,
    val end: LocalTime = DEFAULT_END,
    val allDay: Boolean = false
) {
    val isValid: Boolean get() = days.isNotEmpty()

    fun toSchedule(): Schedule = if (allDay) {
        Schedule(
            days,
            LocalTime.MIDNIGHT,
            LocalTime.MIDNIGHT
        )
    } else {
        Schedule(days, start, end)
    }

    companion object {
        /** A typical work day: the most common reason to add a window. */
        val DEFAULT_START: LocalTime = LocalTime.NOON.minusHours(3)
        val DEFAULT_END: LocalTime = LocalTime.NOON.plusHours(5)
        val WEEKDAYS: Set<DayOfWeek> = DayOfWeek.entries.filter { it < DayOfWeek.SATURDAY }.toSet()

        fun of(
            index: Int,
            schedule: Schedule
        ) = ScheduleDraft(index, schedule.days, schedule.start, schedule.end, schedule.isAllDay)
    }
}

enum class TimeField { Start, End }

data class ScheduleUiState(
    val loading: Boolean = true,
    val schedules: List<Schedule> = emptyList(),
    val draft: ScheduleDraft? = null,
    val picking: TimeField? = null,
    val pinPrompt: PinPromptState = PinPromptState(),
    val commitmentBlocked: Boolean = false
)

sealed interface ScheduleEvent {
    data object Add : ScheduleEvent

    data class Edit(val index: Int) : ScheduleEvent

    data class Delete(val index: Int) : ScheduleEvent

    data class ToggleDay(val day: DayOfWeek) : ScheduleEvent

    data class SetAllDay(val allDay: Boolean) : ScheduleEvent

    data class Pick(val field: TimeField?) : ScheduleEvent

    data class SetTime(val time: LocalTime) : ScheduleEvent

    data object Save : ScheduleEvent

    data object CancelDraft : ScheduleEvent

    data class SubmitPin(val pin: String) : ScheduleEvent

    data object DismissPin : ScheduleEvent

    data object MessageShown : ScheduleEvent
}

/** Blocking windows (F8). Every save goes through the PIN gate because any change can relax blocking. */
@HiltViewModel
class ScheduleViewModel
@Inject
constructor(
    private val observePolicy: ObservePolicyUseCase,
    private val setSchedules: SetSchedulesUseCase,
    private val gate: PinGate
) : ViewModel() {
    private data class Local(
        val draft: ScheduleDraft? = null,
        val picking: TimeField? = null,
        val commitmentBlocked: Boolean = false
    )

    private val local = MutableStateFlow(Local())

    val uiState: StateFlow<ScheduleUiState> =
        combine(observePolicy().map { it.schedules }, local, gate.state) { schedules, local, prompt ->
            ScheduleUiState(false, schedules, local.draft, local.picking, prompt, local.commitmentBlocked)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ScheduleUiState())

    fun onEvent(event: ScheduleEvent) {
        when (event) {
            ScheduleEvent.Add -> local.update { it.copy(draft = ScheduleDraft()) }

            is ScheduleEvent.Edit -> edit(event.index)

            is ScheduleEvent.Delete -> commit { it.filterIndexed { index, _ -> index != event.index } }

            is ScheduleEvent.ToggleDay -> updateDraft {
                it.copy(
                    days = if (event.day in
                        it.days
                    ) {
                        it.days - event.day
                    } else {
                        it.days + event.day
                    }
                )
            }

            is ScheduleEvent.SetAllDay -> updateDraft { it.copy(allDay = event.allDay) }

            is ScheduleEvent.Pick -> local.update { it.copy(picking = event.field) }

            is ScheduleEvent.SetTime -> setTime(event.time)

            ScheduleEvent.Save -> save()

            ScheduleEvent.CancelDraft -> local.update { it.copy(draft = null, picking = null) }

            is ScheduleEvent.SubmitPin -> viewModelScope.launch { report(gate.submit(event.pin)) }

            ScheduleEvent.DismissPin -> gate.dismiss()

            ScheduleEvent.MessageShown -> local.update { it.copy(commitmentBlocked = false) }
        }
    }

    private fun edit(index: Int) {
        val schedule = uiState.value.schedules.getOrNull(index) ?: return
        local.update { it.copy(draft = ScheduleDraft.of(index, schedule)) }
    }

    private fun setTime(time: LocalTime) {
        val field = local.value.picking ?: return
        updateDraft { if (field == TimeField.Start) it.copy(start = time) else it.copy(end = time) }
        local.update { it.copy(picking = null) }
    }

    private fun save() {
        val draft = local.value.draft?.takeIf { it.isValid } ?: return
        local.update { it.copy(draft = null, picking = null) }
        commit { current ->
            val schedule = draft.toSchedule()
            val index = draft.index
            if (index == null ||
                index !in current.indices
            ) {
                current + schedule
            } else {
                current.toMutableList().also { it[index] = schedule }
            }
        }
    }

    private fun commit(transform: (List<Schedule>) -> List<Schedule>) {
        viewModelScope.launch {
            val next = transform(observePolicy().first().schedules)
            report(gate.run { setSchedules(next) })
        }
    }

    private fun updateDraft(transform: (ScheduleDraft) -> ScheduleDraft) = local.update { state ->
        state.copy(draft = state.draft?.let(transform))
    }

    private fun report(decision: ProtectionDecision?) {
        if (decision is ProtectionDecision.DeniedByCommitment) local.update { it.copy(commitmentBlocked = true) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
