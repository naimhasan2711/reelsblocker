package com.nakibul.hassan.reelsblocker.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import com.nakibul.hassan.reelsblocker.core.domain.auth.AuthSession
import com.nakibul.hassan.reelsblocker.core.domain.auth.PinGate
import com.nakibul.hassan.reelsblocker.core.domain.protection.EmergencyUnlockDenied
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionDecision
import com.nakibul.hassan.reelsblocker.core.domain.usecase.EmergencyUnlockUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObserveBlockingStateUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObservePolicyUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObserveProtectionHealthUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetBlockModeUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetPlatformBlockedUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.TurnProtectionOffUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.TurnProtectionOnUseCase
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.PinPromptState
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ModeKind { AllShorts, Limit, Allowance }

enum class HomeMessage { CommitmentActive, EmergencyUnlocked, NoUnlocksLeft }

data class HomeUiState(
    val loading: Boolean = true,
    val state: BlockingState = BlockingState.Off,
    val policy: BlockingPolicy = BlockingPolicy(),
    val health: ProtectionHealth = ProtectionHealth(),
    val delayMinutes: Int = 0,
    val showDisclosure: Boolean = false,
    val message: HomeMessage? = null,
    val pinPrompt: PinPromptState = PinPromptState(),
    val showEmergency: Boolean = false
) {
    /** Emergency unlock is offered only while a limit lock runs and no commitment forbids it (F23). */
    val emergencyAvailable: Boolean
        get() = state is BlockingState.LockedOut && policy.lock.commitment == null &&
            policy.lock.emergencyUnlocksPerPeriod > 0

    val modeKind: ModeKind
        get() =
            when (policy.mode) {
                BlockMode.BlockAllShorts -> ModeKind.AllShorts
                is BlockMode.ShortsLimit -> ModeKind.Limit
                is BlockMode.TimeAllowance -> ModeKind.Allowance
            }
}

sealed interface HomeEvent {
    data class SetEnabled(val enabled: Boolean) : HomeEvent

    data class SelectDelay(val minutes: Int) : HomeEvent

    data class SelectMode(val kind: ModeKind) : HomeEvent

    data class ChangeLimit(val delta: Int) : HomeEvent

    data class SetLimitAction(val action: LimitAction) : HomeEvent

    /** Turn blocking on or off for one app (ADR-052). */
    data class SetPlatform(val platform: ShortsPlatform, val blocked: Boolean) : HomeEvent

    data class ChangeAllowance(val deltaMinutes: Int) : HomeEvent

    data object FixProtection : HomeEvent

    data object DisclosureAccepted : HomeEvent

    data object DisclosureDismissed : HomeEvent

    data object Resumed : HomeEvent

    data object MessageShown : HomeEvent

    data class SubmitPin(val pin: String) : HomeEvent

    data object DismissPin : HomeEvent

    data class ShowEmergency(val show: Boolean) : HomeEvent

    data object ConfirmEmergency : HomeEvent
}

sealed interface HomeEffect {
    data object OpenAccessibilitySettings : HomeEffect
}

/** Home screen state holder (UDF: [uiState] + [onEvent] + one-off [effects]). */
@HiltViewModel
class HomeViewModel
@Inject
constructor(
    observeState: ObserveBlockingStateUseCase,
    private val observePolicy: ObservePolicyUseCase,
    private val health: ObserveProtectionHealthUseCase,
    private val turnOn: TurnProtectionOnUseCase,
    private val turnOff: TurnProtectionOffUseCase,
    private val setMode: SetBlockModeUseCase,
    private val setPlatform: SetPlatformBlockedUseCase,
    private val emergencyUnlock: EmergencyUnlockUseCase,
    private val session: AuthSession,
    private val gate: PinGate
) : ViewModel() {
    private data class Local(
        val delayMinutes: Int = 0,
        val showDisclosure: Boolean = false,
        val message: HomeMessage? = null,
        val showEmergency: Boolean = false
    )

    private val local = MutableStateFlow(Local())
    private val effectChannel = Channel<HomeEffect>(Channel.BUFFERED)
    val effects: Flow<HomeEffect> = effectChannel.receiveAsFlow()

    val uiState: StateFlow<HomeUiState> =
        combine(observeState(), observePolicy(), health(), local, gate.state) { state, policy, health, local, prompt ->
            HomeUiState(
                loading = false,
                state = state,
                policy = policy,
                health = health,
                delayMinutes = local.delayMinutes,
                showDisclosure = local.showDisclosure,
                message = local.message,
                pinPrompt = prompt,
                showEmergency = local.showEmergency
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeUiState())

    fun onEvent(event: HomeEvent) {
        when (event) {
            is HomeEvent.SetEnabled -> toggle(event.enabled)

            is HomeEvent.SelectDelay -> local.update { it.copy(delayMinutes = event.minutes) }

            is HomeEvent.SelectMode -> changeMode { defaultFor(event.kind, it) }

            is HomeEvent.ChangeLimit -> changeLimit(event.delta)

            is HomeEvent.SetLimitAction -> changeMode {
                (it as? BlockMode.ShortsLimit)?.copy(onLimit = event.action)
                    ?: it
            }

            is HomeEvent.ChangeAllowance -> changeAllowance(event.deltaMinutes)

            is HomeEvent.SetPlatform ->
                viewModelScope.launch {
                    reportDecision(
                        gate.run { setPlatform(event.platform, event.blocked, session.isAuthenticated()) }
                    )
                }

            HomeEvent.FixProtection -> local.update { it.copy(showDisclosure = true) }

            HomeEvent.DisclosureAccepted -> {
                local.update { it.copy(showDisclosure = false) }
                effectChannel.trySend(HomeEffect.OpenAccessibilitySettings)
            }

            HomeEvent.DisclosureDismissed -> local.update { it.copy(showDisclosure = false) }

            HomeEvent.Resumed -> health.refresh()

            HomeEvent.MessageShown -> local.update { it.copy(message = null) }

            is HomeEvent.SubmitPin -> viewModelScope.launch { reportDecision(gate.submit(event.pin)) }

            HomeEvent.DismissPin -> gate.dismiss()

            is HomeEvent.ShowEmergency -> local.update { it.copy(showEmergency = event.show) }

            HomeEvent.ConfirmEmergency -> unlock()
        }
    }

    private fun toggle(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                turnOn(Duration.ofMinutes(local.value.delayMinutes.toLong()))
            } else {
                reportDecision(gate.run { turnOff(session.isAuthenticated()) })
            }
        }
    }

    private fun changeLimit(delta: Int) =
        changeMode { mode ->
            (mode as? BlockMode.ShortsLimit)
                ?.let { it.copy(limit = (it.limit + delta).coerceIn(BlockMode.ShortsLimit.LIMIT_RANGE)) }
                ?: mode
        }

    private fun changeAllowance(deltaMinutes: Int) =
        changeMode { mode ->
            (mode as? BlockMode.TimeAllowance)?.let {
                val minutes = (it.allowance.toMinutes() + deltaMinutes).coerceIn(
                    MIN_ALLOWANCE_MINUTES,
                    MAX_ALLOWANCE_MINUTES
                )
                it.copy(allowance = Duration.ofMinutes(minutes))
            } ?: mode
        }

    private fun changeMode(transform: (BlockMode) -> BlockMode) {
        viewModelScope.launch {
            val current = observePolicy().first().mode
            val next = transform(current)
            if (next != current) reportDecision(gate.run { setMode(next, session.isAuthenticated()) })
        }
    }

    /** "Needs PIN" is handled by the gate's prompt; only a commitment lock needs a message. */
    private fun reportDecision(decision: ProtectionDecision?) {
        if (decision is ProtectionDecision.DeniedByCommitment) {
            local.update {
                it.copy(message = HomeMessage.CommitmentActive)
            }
        }
    }

    private fun unlock() {
        local.update { it.copy(showEmergency = false) }
        viewModelScope.launch {
            val message =
                when (val outcome = emergencyUnlock()) {
                    is Outcome.Success -> HomeMessage.EmergencyUnlocked

                    is Outcome.Failure ->
                        when (outcome.error) {
                            is EmergencyUnlockDenied.CommitmentActive -> HomeMessage.CommitmentActive
                            EmergencyUnlockDenied.PeriodLimitReached -> HomeMessage.NoUnlocksLeft
                            EmergencyUnlockDenied.NotLocked -> null
                        }
                }
            local.update { it.copy(message = message) }
        }
    }

    private fun defaultFor(
        kind: ModeKind,
        current: BlockMode
    ): BlockMode =
        when (kind) {
            ModeKind.AllShorts -> BlockMode.BlockAllShorts
            ModeKind.Limit -> current as? BlockMode.ShortsLimit ?: BlockMode.ShortsLimit()
            ModeKind.Allowance -> current as? BlockMode.TimeAllowance ?: BlockMode.TimeAllowance()
        }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val MIN_ALLOWANCE_MINUTES = 1L
        const val MAX_ALLOWANCE_MINUTES = 240L
    }
}
