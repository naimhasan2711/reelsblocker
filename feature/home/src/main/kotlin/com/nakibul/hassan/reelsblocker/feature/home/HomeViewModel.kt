package com.nakibul.hassan.reelsblocker.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import com.nakibul.hassan.reelsblocker.core.domain.auth.AuthSession
import com.nakibul.hassan.reelsblocker.core.domain.auth.PinGate
import com.nakibul.hassan.reelsblocker.core.domain.protection.EmergencyUnlockDenied
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionDecision
import com.nakibul.hassan.reelsblocker.core.domain.repository.PreferencesRepository
import com.nakibul.hassan.reelsblocker.core.domain.usecase.EmergencyUnlockUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObserveBlockingStateUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObservePolicyUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObserveProtectionHealthUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetBlockModeUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetPlatformBlockedUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.TurnProtectionOffUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.TurnProtectionOnUseCase
import com.nakibul.hassan.reelsblocker.core.model.Audience
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.BlockingStates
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
    /** The state the hero shows: the [featured] app's (ADR-054). */
    val state: BlockingState = BlockingState.Off,
    /** The app the hero ring is about: a locked app first, then one that is counting. */
    val featured: ShortsPlatform = ShortsPlatform.YouTube,
    /** Each app's own state, shown on its card (ADR-053). */
    val states: BlockingStates = BlockingStates(state, state, state, state),
    val policy: BlockingPolicy = BlockingPolicy(),
    val health: ProtectionHealth = ProtectionHealth(),
    val delayMinutes: Int = 0,
    val showDisclosure: Boolean = false,
    val message: HomeMessage? = null,
    val pinPrompt: PinPromptState = PinPromptState(),
    val showEmergency: Boolean = false,
    /** The one-time Recents tip was acknowledged; true by default so it never flashes while loading. */
    val recentsTipSeen: Boolean = true
) {
    /** Emergency unlock is offered only while a limit lock runs and no commitment forbids it (F23). */
    val emergencyAvailable: Boolean
        get() = state is BlockingState.LockedOut && policy.lock.commitment == null &&
            policy.lock.emergencyUnlocksPerPeriod > 0

    /** A child's phone (ADR-055). */
    val forChild: Boolean get() = policy.lock.audience == Audience.Child

    /** A child's phone without a PIN: the child could change everything, so Home asks for one. */
    val needsParentPin: Boolean get() = forChild && !policy.lock.authRequired

    /** Null when every chosen app blocks everything: the hero then speaks for all of them. */
    val heroApp: ShortsPlatform?
        get() {
            val several = policy.platforms.size > 1
            val allBlocked = policy.platforms.all { states.of(it) == BlockingState.Active.AllShorts }
            return if (several && allBlocked) null else featured
        }

    fun modeKind(platform: ShortsPlatform): ModeKind = policy.modeFor(platform).kind()
}

fun BlockMode.kind(): ModeKind =
    when (this) {
        BlockMode.BlockAllShorts -> ModeKind.AllShorts
        is BlockMode.ShortsLimit -> ModeKind.Limit
        is BlockMode.TimeAllowance -> ModeKind.Allowance
    }

/** The app the hero shows: a locked one first, then one that is counting, else the first one blocked. */
internal fun featuredApp(
    states: BlockingStates,
    policy: BlockingPolicy
): ShortsPlatform {
    val blocked = ShortsPlatform.entries.filter { it in policy.platforms }
    return blocked.firstOrNull { states.of(it) is BlockingState.LockedOut }
        ?: blocked.firstOrNull {
            states.of(it) is BlockingState.Active.Counting || states.of(it) is BlockingState.Active.Allowance
        }
        ?: blocked.firstOrNull()
        ?: ShortsPlatform.YouTube
}

sealed interface HomeEvent {
    data class SetEnabled(val enabled: Boolean) : HomeEvent

    data class SelectDelay(val minutes: Int) : HomeEvent

    data class SelectMode(val kind: ModeKind, val platform: ShortsPlatform) : HomeEvent

    data class ChangeLimit(val delta: Int, val platform: ShortsPlatform) : HomeEvent

    /** YouTube only: lock the whole app or only Shorts at the limit. */
    data class SetLimitAction(val action: LimitAction) : HomeEvent

    /** Turn blocking on or off for one app (ADR-052). */
    data class SetPlatform(val platform: ShortsPlatform, val blocked: Boolean) : HomeEvent

    data class ChangeAllowance(val deltaMinutes: Int, val platform: ShortsPlatform) : HomeEvent

    data object FixProtection : HomeEvent

    /** Open "Lock & PIN", e.g. to set a parent PIN. */
    data object OpenLock : HomeEvent

    data object DisclosureAccepted : HomeEvent

    data object DisclosureDismissed : HomeEvent

    data object Resumed : HomeEvent

    data object MessageShown : HomeEvent

    data class SubmitPin(val pin: String) : HomeEvent

    data object DismissPin : HomeEvent

    data class ShowEmergency(val show: Boolean) : HomeEvent

    /** "Got it" on the Recents tip: it never shows again. */
    data object RecentsTipSeen : HomeEvent

    data object ConfirmEmergency : HomeEvent
}

sealed interface HomeEffect {
    data object OpenAccessibilitySettings : HomeEffect

    data object OpenLock : HomeEffect
}

/** Home screen state holder (UDF: [uiState] + [onEvent] + one-off [effects]). */
@HiltViewModel
class HomeViewModel
@Inject
constructor(
    private val observeState: ObserveBlockingStateUseCase,
    private val observePolicy: ObservePolicyUseCase,
    private val health: ObserveProtectionHealthUseCase,
    private val turnOn: TurnProtectionOnUseCase,
    private val turnOff: TurnProtectionOffUseCase,
    private val setMode: SetBlockModeUseCase,
    private val setPlatform: SetPlatformBlockedUseCase,
    private val emergencyUnlock: EmergencyUnlockUseCase,
    private val session: AuthSession,
    private val gate: PinGate,
    private val preferences: PreferencesRepository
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
        combine(observeState.all(), observePolicy(), health(), local, gate.state) {
                states,
                policy,
                health,
                local,
                prompt
            ->
            val featured = featuredApp(states, policy)
            HomeUiState(
                loading = false,
                state = states.of(featured),
                featured = featured,
                states = states,
                policy = policy,
                health = health,
                delayMinutes = local.delayMinutes,
                showDisclosure = local.showDisclosure,
                message = local.message,
                pinPrompt = prompt,
                showEmergency = local.showEmergency
            )
        }.combine(preferences.preferences) { ui, prefs -> ui.copy(recentsTipSeen = prefs.recentsTipSeen) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeUiState())

    fun onEvent(event: HomeEvent) {
        when (event) {
            is HomeEvent.SetEnabled -> toggle(event.enabled)

            is HomeEvent.SelectDelay -> local.update { it.copy(delayMinutes = event.minutes) }

            is HomeEvent.SelectMode -> changeMode(event.platform) { defaultFor(event.kind, it) }

            is HomeEvent.ChangeLimit -> changeLimit(event.delta, event.platform)

            is HomeEvent.SetLimitAction -> changeMode(ShortsPlatform.YouTube) {
                (it as? BlockMode.ShortsLimit)?.copy(onLimit = event.action)
                    ?: it
            }

            is HomeEvent.ChangeAllowance -> changeAllowance(event.deltaMinutes, event.platform)

            is HomeEvent.SetPlatform ->
                viewModelScope.launch {
                    reportDecision(
                        gate.run { setPlatform(event.platform, event.blocked, session.isAuthenticated()) }
                    )
                }

            HomeEvent.FixProtection -> local.update { it.copy(showDisclosure = true) }

            HomeEvent.OpenLock -> effectChannel.trySend(HomeEffect.OpenLock)

            HomeEvent.DisclosureAccepted -> {
                local.update { it.copy(showDisclosure = false) }
                effectChannel.trySend(HomeEffect.OpenAccessibilitySettings)
            }

            HomeEvent.DisclosureDismissed -> local.update { it.copy(showDisclosure = false) }

            HomeEvent.Resumed -> health.refresh()

            HomeEvent.MessageShown -> local.update { it.copy(message = null) }

            is HomeEvent.SubmitPin -> viewModelScope.launch { reportDecision(gate.submit(event.pin)) }

            HomeEvent.DismissPin -> gate.dismiss()

            // On a child's phone with a PIN, the parent's PIN replaces the typed phrase (ADR-055).
            is HomeEvent.ShowEmergency ->
                if (event.show && uiState.value.policy.lock.unlockNeedsPin) {
                    unlock()
                } else {
                    local.update { it.copy(showEmergency = event.show) }
                }

            HomeEvent.ConfirmEmergency -> unlock()

            HomeEvent.RecentsTipSeen ->
                viewModelScope.launch { preferences.update { it.copy(recentsTipSeen = true) } }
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

    private fun changeLimit(
        delta: Int,
        platform: ShortsPlatform
    ) = changeMode(platform) { mode ->
        (mode as? BlockMode.ShortsLimit)
            ?.let { it.copy(limit = (it.limit + delta).coerceIn(BlockMode.ShortsLimit.LIMIT_RANGE)) }
            ?: mode
    }

    private fun changeAllowance(
        deltaMinutes: Int,
        platform: ShortsPlatform
    ) = changeMode(platform) { mode ->
        (mode as? BlockMode.TimeAllowance)?.let {
            val minutes = steppedMinutes(it.allowance.toMinutes(), deltaMinutes)
            it.copy(allowance = Duration.ofMinutes(minutes))
        } ?: mode
    }

    /**
     * One step up or down, landing on a multiple of the step: 1 → 5 → 10 and 15 → 10 → 5 → 1. Plain
     * adding made 1, 6, 11, 16…, so after going down to 1 the round numbers were gone for good.
     */
    private fun steppedMinutes(
        current: Long,
        delta: Int
    ): Long {
        val step = kotlin.math.abs(delta).toLong().coerceAtLeast(1)
        val offGrid = current % step
        val next =
            when {
                delta > 0 -> current - offGrid + step
                delta < 0 -> if (offGrid == 0L) current - step else current - offGrid
                else -> current
            }
        return next.coerceIn(MIN_ALLOWANCE_MINUTES, MAX_ALLOWANCE_MINUTES)
    }

    private fun changeMode(
        platform: ShortsPlatform,
        transform: (BlockMode) -> BlockMode
    ) {
        viewModelScope.launch {
            val current = observePolicy().first().modeFor(platform)
            val next = transform(current)
            if (next != current) reportDecision(gate.run { setMode(next, session.isAuthenticated(), platform) })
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
            // Through the gate: "needs PIN" shows the PIN prompt and retries after a correct PIN.
            gate.run {
                when (val outcome = emergencyUnlock(session.isAuthenticated())) {
                    is Outcome.Success -> {
                        local.update { it.copy(message = HomeMessage.EmergencyUnlocked) }
                        Outcome.Success(Unit)
                    }

                    is Outcome.Failure -> unlockFailed(outcome.error)
                }
            }
        }
    }

    private fun unlockFailed(error: EmergencyUnlockDenied): Outcome<Unit, ProtectionDecision> {
        val message =
            when (error) {
                EmergencyUnlockDenied.NeedsPin -> return Outcome.Failure(ProtectionDecision.NeedsAuthentication)
                is EmergencyUnlockDenied.CommitmentActive -> HomeMessage.CommitmentActive
                EmergencyUnlockDenied.PeriodLimitReached -> HomeMessage.NoUnlocksLeft
                EmergencyUnlockDenied.NotLocked -> null
            }
        local.update { it.copy(message = message) }
        return Outcome.Success(Unit)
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
