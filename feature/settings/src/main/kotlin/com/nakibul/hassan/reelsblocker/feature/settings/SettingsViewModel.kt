package com.nakibul.hassan.reelsblocker.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import com.nakibul.hassan.reelsblocker.core.domain.auth.PinGate
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionDecision
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionGuard
import com.nakibul.hassan.reelsblocker.core.domain.repository.PinRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.PreferencesRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.RulesUpdateRepository
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObservePolicyUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObserveProtectionHealthUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetDailyResetTimeUseCase
import com.nakibul.hassan.reelsblocker.core.model.AppPreferences
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.PinPromptState
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import com.nakibul.hassan.reelsblocker.core.model.RulesCheckResult
import com.nakibul.hassan.reelsblocker.core.model.RulesOrigin
import com.nakibul.hassan.reelsblocker.core.model.RulesStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val policy: BlockingPolicy = BlockingPolicy(),
    val preferences: AppPreferences = AppPreferences(),
    val health: ProtectionHealth = ProtectionHealth(),
    val pinSet: Boolean = false,
    val commitmentRemaining: Duration? = null,
    val showResetPicker: Boolean = false,
    val showLicenses: Boolean = false,
    val pinPrompt: PinPromptState = PinPromptState(),
    val commitmentBlocked: Boolean = false,
    val rules: RulesStatus = RulesStatus(version = 1, origin = RulesOrigin.BUNDLED),
    val rulesChecking: Boolean = false,
    /** Result of the last manual check, shown once as a snackbar. */
    val rulesResult: RulesCheckResult? = null
)

sealed interface SettingsEvent {
    data class SetAlerts(val on: Boolean) : SettingsEvent

    /** Keep-alive notification (ADR-056). */
    data class SetKeepAlive(val on: Boolean) : SettingsEvent

    data class SetDynamicColor(val on: Boolean) : SettingsEvent

    data class SetReduceMotion(val on: Boolean) : SettingsEvent

    data class SetReduceTransparency(val on: Boolean) : SettingsEvent

    data class ShowResetPicker(val show: Boolean) : SettingsEvent

    data class SetResetTime(val time: LocalTime) : SettingsEvent

    data class ShowLicenses(val show: Boolean) : SettingsEvent

    data class SubmitPin(val pin: String) : SettingsEvent

    data object DismissPin : SettingsEvent

    data object MessageShown : SettingsEvent

    data object CheckRules : SettingsEvent

    data object RulesResultShown : SettingsEvent

    data object Resumed : SettingsEvent
}

@HiltViewModel
class SettingsViewModel
@Inject
constructor(
    observePolicy: ObservePolicyUseCase,
    pins: PinRepository,
    private val preferences: PreferencesRepository,
    private val health: ObserveProtectionHealthUseCase,
    private val guard: ProtectionGuard,
    private val setResetTime: SetDailyResetTimeUseCase,
    private val gate: PinGate,
    private val rules: RulesUpdateRepository
) : ViewModel() {
    private data class Local(
        val showResetPicker: Boolean = false,
        val showLicenses: Boolean = false,
        val commitmentBlocked: Boolean = false,
        val rulesChecking: Boolean = false,
        val rulesResult: RulesCheckResult? = null
    )

    private val local = MutableStateFlow(Local())

    val uiState: StateFlow<SettingsUiState> =
        combine(
            combine(observePolicy(), preferences.preferences, pins.isSet, ::Triple),
            health(),
            gate.state,
            local,
            rules.status
        ) { (policy, prefs, pinSet), health, prompt, local, rulesStatus ->
            SettingsUiState(
                policy = policy,
                preferences = prefs,
                health = health,
                pinSet = pinSet,
                commitmentRemaining = guard.commitmentRemaining(policy),
                showResetPicker = local.showResetPicker,
                showLicenses = local.showLicenses,
                pinPrompt = prompt,
                commitmentBlocked = local.commitmentBlocked,
                rules = rulesStatus,
                rulesChecking = local.rulesChecking,
                rulesResult = local.rulesResult
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SettingsUiState())

    fun onEvent(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.SetAlerts -> updatePrefs { it.copy(protectionAlerts = event.on) }

            is SettingsEvent.SetKeepAlive -> updatePrefs { it.copy(keepAliveNotification = event.on) }

            is SettingsEvent.SetDynamicColor -> updatePrefs { it.copy(dynamicColor = event.on) }

            is SettingsEvent.SetReduceMotion -> updatePrefs { it.copy(reduceMotion = event.on) }

            is SettingsEvent.SetReduceTransparency -> updatePrefs { it.copy(reduceTransparency = event.on) }

            is SettingsEvent.ShowResetPicker -> local.update { it.copy(showResetPicker = event.show) }

            is SettingsEvent.SetResetTime -> {
                local.update { it.copy(showResetPicker = false) }
                guarded { setResetTime(event.time) }
            }

            is SettingsEvent.ShowLicenses -> local.update { it.copy(showLicenses = event.show) }

            is SettingsEvent.SubmitPin -> viewModelScope.launch { report(gate.submit(event.pin)) }

            SettingsEvent.DismissPin -> gate.dismiss()

            SettingsEvent.MessageShown -> local.update { it.copy(commitmentBlocked = false) }

            SettingsEvent.Resumed -> health.refresh()

            SettingsEvent.CheckRules -> checkRules()

            SettingsEvent.RulesResultShown -> local.update { it.copy(rulesResult = null) }
        }
    }

    private fun checkRules() {
        if (local.value.rulesChecking) return
        local.update { it.copy(rulesChecking = true) }
        viewModelScope.launch {
            val result = rules.checkForUpdate()
            local.update { it.copy(rulesChecking = false, rulesResult = result) }
        }
    }

    private fun updatePrefs(transform: (AppPreferences) -> AppPreferences) {
        viewModelScope.launch { preferences.update(transform) }
    }

    private fun guarded(action: suspend () -> Outcome<Unit, ProtectionDecision>) {
        viewModelScope.launch { report(gate.run(action)) }
    }

    private fun report(decision: ProtectionDecision?) {
        if (decision is ProtectionDecision.DeniedByCommitment) local.update { it.copy(commitmentBlocked = true) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
