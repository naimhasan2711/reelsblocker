package com.nakibul.hassan.reelsblocker.feature.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import com.nakibul.hassan.reelsblocker.core.domain.auth.AuthSession
import com.nakibul.hassan.reelsblocker.core.domain.auth.PinGate
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionDecision
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionGuard
import com.nakibul.hassan.reelsblocker.core.domain.repository.PinRepository
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObservePolicyUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.PinChangeError
import com.nakibul.hassan.reelsblocker.core.domain.usecase.RemovePinUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetAudienceUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetEmergencyUnlocksUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetPinUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.StartCommitmentUseCase
import com.nakibul.hassan.reelsblocker.core.model.Audience
import com.nakibul.hassan.reelsblocker.core.model.LockSettings
import com.nakibul.hassan.reelsblocker.core.model.PinPromptState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Two-step PIN entry: type it, then type it again. */
data class PinSetup(val first: String? = null, val mismatch: Boolean = false) {
    val confirming: Boolean get() = first != null
}

enum class LockMessage { PinSaved, PinRemoved, CommitmentStarted, CommitmentActive }

data class LockUiState(
    val pinSet: Boolean = false,
    /** Who uses the phone (ADR-055). */
    val audience: Audience = Audience.Self,
    val commitmentRemaining: Duration? = null,
    val emergencyUnlocks: Int = LockSettings.DEFAULT_EMERGENCY_UNLOCKS,
    val commitmentChoice: Duration = COMMITMENT_CHOICES[2],
    val confirmCommitment: Boolean = false,
    val setup: PinSetup? = null,
    val pinPrompt: PinPromptState = PinPromptState(),
    val message: LockMessage? = null
)

/** 1 hour to 30 days; the domain caps commitments at 30 days so nobody is trapped. */
val COMMITMENT_CHOICES: List<Duration> =
    listOf(
        Duration.ofHours(1),
        Duration.ofHours(4),
        Duration.ofDays(1),
        Duration.ofDays(3),
        Duration.ofDays(7),
        Duration.ofDays(30)
    )

sealed interface LockEvent {
    data object StartPinSetup : LockEvent

    data class SetAudience(val audience: Audience) : LockEvent

    data class PinEntered(val pin: String) : LockEvent

    data object CancelSetup : LockEvent

    data object RemovePin : LockEvent

    data class ChooseCommitment(val duration: Duration) : LockEvent

    data class ConfirmCommitment(val show: Boolean) : LockEvent

    data object StartCommitment : LockEvent

    data class ChangeEmergencyUnlocks(val delta: Int) : LockEvent

    data class SubmitPin(val pin: String) : LockEvent

    data object DismissPin : LockEvent

    data object MessageShown : LockEvent
}

/** Self-control settings (F10, F23): PIN, commitment lock and the emergency unlock budget. */
@HiltViewModel
class LockViewModel
@Inject
constructor(
    observePolicy: ObservePolicyUseCase,
    pins: PinRepository,
    private val guard: ProtectionGuard,
    private val session: AuthSession,
    private val setPin: SetPinUseCase,
    private val removePin: RemovePinUseCase,
    private val startCommitment: StartCommitmentUseCase,
    private val setEmergencyUnlocks: SetEmergencyUnlocksUseCase,
    private val setAudience: SetAudienceUseCase,
    private val gate: PinGate
) : ViewModel() {
    private data class Local(
        val choice: Duration = COMMITMENT_CHOICES[2],
        val confirm: Boolean = false,
        val setup: PinSetup? = null,
        val message: LockMessage? = null
    )

    private val local = MutableStateFlow(Local())

    /** Re-reads the commitment every 30 s so the remaining time stays current on screen. */
    private val ticker = flow {
        while (true) {
            emit(Unit)
            delay(TICK_MS)
        }
    }

    val uiState: StateFlow<LockUiState> =
        combine(observePolicy(), pins.isSet, local, gate.state, ticker) { policy, pinSet, local, prompt, _ ->
            LockUiState(
                pinSet = pinSet,
                audience = policy.lock.audience,
                commitmentRemaining = guard.commitmentRemaining(policy),
                emergencyUnlocks = policy.lock.emergencyUnlocksPerPeriod,
                commitmentChoice = local.choice,
                confirmCommitment = local.confirm,
                setup = local.setup,
                pinPrompt = prompt,
                message = local.message
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), LockUiState())

    fun onEvent(event: LockEvent) {
        when (event) {
            LockEvent.StartPinSetup -> startSetup()

            is LockEvent.SetAudience -> guarded { setAudience(event.audience) }

            is LockEvent.PinEntered -> pinEntered(event.pin)

            LockEvent.CancelSetup -> local.update { it.copy(setup = null) }

            LockEvent.RemovePin -> guarded { removePinAsDecision() }

            is LockEvent.ChooseCommitment -> local.update { it.copy(choice = event.duration) }

            is LockEvent.ConfirmCommitment -> local.update { it.copy(confirm = event.show) }

            LockEvent.StartCommitment -> commit()

            is LockEvent.ChangeEmergencyUnlocks ->
                guarded {
                    setEmergencyUnlocks(
                        (uiState.value.emergencyUnlocks + event.delta).coerceIn(0, LockSettings.MAX_EMERGENCY_UNLOCKS)
                    )
                }

            is LockEvent.SubmitPin -> viewModelScope.launch { report(gate.submit(event.pin)) }

            LockEvent.DismissPin -> gate.dismiss()

            LockEvent.MessageShown -> local.update { it.copy(message = null) }
        }
    }

    /** Changing an existing PIN first proves the old one (through the gate, so it is retried after). */
    private fun startSetup() =
        guarded {
            if (session.isAuthenticated()) {
                local.update { it.copy(setup = PinSetup()) }
                Outcome.Success(Unit)
            } else {
                Outcome.Failure(ProtectionDecision.NeedsAuthentication)
            }
        }

    private fun pinEntered(pin: String) {
        val setup = local.value.setup ?: return
        val first = setup.first
        when {
            first == null -> local.update { it.copy(setup = PinSetup(first = pin)) }

            first != pin -> local.update { it.copy(setup = PinSetup(mismatch = true)) }

            else ->
                viewModelScope.launch {
                    val saved = setPin(pin) is Outcome.Success
                    local.update { it.copy(setup = null, message = if (saved) LockMessage.PinSaved else null) }
                }
        }
    }

    private suspend fun removePinAsDecision(): Outcome<Unit, ProtectionDecision> =
        when (val outcome = removePin()) {
            is Outcome.Success -> {
                local.update { it.copy(message = LockMessage.PinRemoved) }
                outcome
            }

            is Outcome.Failure ->
                when (val error = outcome.error) {
                    is PinChangeError.Denied -> Outcome.Failure(error.decision)
                    PinChangeError.Invalid -> Outcome.Success(Unit)
                }
        }

    private fun commit() {
        local.update { it.copy(confirm = false) }
        viewModelScope.launch {
            if (startCommitment(local.value.choice) is Outcome.Success) {
                local.update {
                    it.copy(message = LockMessage.CommitmentStarted)
                }
            }
        }
    }

    private fun guarded(action: suspend () -> Outcome<Unit, ProtectionDecision>) {
        viewModelScope.launch { report(gate.run(action)) }
    }

    private fun report(decision: ProtectionDecision?) {
        if (decision is ProtectionDecision.DeniedByCommitment) {
            local.update {
                it.copy(message = LockMessage.CommitmentActive)
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val TICK_MS = 30_000L
    }
}
