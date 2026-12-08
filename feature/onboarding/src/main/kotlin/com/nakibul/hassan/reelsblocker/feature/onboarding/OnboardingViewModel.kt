package com.nakibul.hassan.reelsblocker.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nakibul.hassan.reelsblocker.core.domain.repository.PreferencesRepository
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObserveProtectionHealthUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetAudienceUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetBlockModeUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.TurnProtectionOnUseCase
import com.nakibul.hassan.reelsblocker.core.model.Audience
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class OnboardingPage { Welcome, Audience, Disclosure, Service, Alerts, Battery, Mode }

enum class StartMode { AllShorts, Limit, Allowance }

data class OnboardingUiState(
    val pages: List<OnboardingPage> = OnboardingPage.entries,
    val page: Int = 0,
    val health: ProtectionHealth = ProtectionHealth(),
    val mode: StartMode = StartMode.AllShorts,
    val finishing: Boolean = false,
    /** Who the phone is for (ADR-055). */
    val audience: Audience = Audience.Self
) {
    val current: OnboardingPage get() = pages[page]
    val isLast: Boolean get() = page == pages.lastIndex
}

sealed interface OnboardingEvent {
    data object Next : OnboardingEvent

    data object Back : OnboardingEvent

    /** "Not now" on the disclosure: the service can't be enabled without agreeing, so skip that step. */
    data object DeclineDisclosure : OnboardingEvent

    data object OpenAccessibilitySettings : OnboardingEvent

    data object RequestNotifications : OnboardingEvent

    data object OpenBatterySettings : OnboardingEvent

    /** The phone maker's own auto-start or battery screen (ADR-056). */
    data object OpenKeepAliveSettings : OnboardingEvent

    data class SelectMode(val mode: StartMode) : OnboardingEvent

    data class SelectAudience(val audience: Audience) : OnboardingEvent

    data object Finish : OnboardingEvent

    data object Resumed : OnboardingEvent
}

sealed interface OnboardingEffect {
    data object OpenAccessibilitySettings : OnboardingEffect

    data object RequestNotifications : OnboardingEffect

    data object OpenBatterySettings : OnboardingEffect

    data object OpenKeepAliveSettings : OnboardingEffect

    data object Finished : OnboardingEffect
}

/**
 * First-run flow (brief §6.3). Pages advance only by user action; the Service page reflects the
 * live accessibility state, re-read on every resume after the user comes back from Settings.
 */
@HiltViewModel
class OnboardingViewModel
@Inject
constructor(
    private val preferences: PreferencesRepository,
    private val health: ObserveProtectionHealthUseCase,
    private val setMode: SetBlockModeUseCase,
    private val setAudience: SetAudienceUseCase,
    private val turnOn: TurnProtectionOnUseCase
) : ViewModel() {
    private data class Local(
        val pages: List<OnboardingPage> = OnboardingPage.entries,
        val page: Int = 0,
        val mode: StartMode = StartMode.AllShorts,
        val finishing: Boolean = false,
        val audience: Audience = Audience.Self
    )

    private val local = MutableStateFlow(Local())
    private val effectChannel = Channel<OnboardingEffect>(Channel.BUFFERED)
    val effects: Flow<OnboardingEffect> = effectChannel.receiveAsFlow()

    val uiState: StateFlow<OnboardingUiState> =
        combine(local, health()) { local, health ->
            OnboardingUiState(local.pages, local.page, health, local.mode, local.finishing, local.audience)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), OnboardingUiState())

    /** Android 12 and lower grant notifications at install, so that page is skipped. */
    fun configure(notificationPermissionNeeded: Boolean) {
        local.update { state ->
            val pages = OnboardingPage.entries.filter { notificationPermissionNeeded || it != OnboardingPage.Alerts }
            state.copy(pages = pages, page = state.page.coerceAtMost(pages.lastIndex))
        }
    }

    fun onEvent(event: OnboardingEvent) {
        when (event) {
            OnboardingEvent.Next -> local.update { it.copy(page = (it.page + 1).coerceAtMost(it.pages.lastIndex)) }

            OnboardingEvent.Back -> local.update { it.copy(page = (it.page - 1).coerceAtLeast(0)) }

            OnboardingEvent.DeclineDisclosure ->
                local.update {
                    it.copy(page = (it.pages.indexOf(OnboardingPage.Service) + 1).coerceAtMost(it.pages.lastIndex))
                }

            OnboardingEvent.OpenAccessibilitySettings -> effectChannel.trySend(
                OnboardingEffect.OpenAccessibilitySettings
            )

            OnboardingEvent.RequestNotifications -> effectChannel.trySend(OnboardingEffect.RequestNotifications)

            OnboardingEvent.OpenBatterySettings -> effectChannel.trySend(OnboardingEffect.OpenBatterySettings)

            OnboardingEvent.OpenKeepAliveSettings -> effectChannel.trySend(OnboardingEffect.OpenKeepAliveSettings)

            is OnboardingEvent.SelectMode -> local.update { it.copy(mode = event.mode) }

            is OnboardingEvent.SelectAudience -> local.update { it.copy(audience = event.audience) }

            OnboardingEvent.Finish -> finish()

            OnboardingEvent.Resumed -> health.refresh()
        }
    }

    private fun finish() {
        if (local.value.finishing) return
        local.update { it.copy(finishing = true) }
        viewModelScope.launch {
            val mode =
                when (local.value.mode) {
                    StartMode.AllShorts -> BlockMode.BlockAllShorts
                    StartMode.Limit -> BlockMode.ShortsLimit()
                    StartMode.Allowance -> BlockMode.TimeAllowance()
                }
            // First run: protection is off and no PIN exists yet, so this is never guarded.
            setMode(mode, authenticated = true, platform = null)
            setAudience(local.value.audience)
            turnOn(Duration.ZERO)
            preferences.update { it.copy(onboardingCompleted = true) }
            effectChannel.trySend(OnboardingEffect.Finished)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
