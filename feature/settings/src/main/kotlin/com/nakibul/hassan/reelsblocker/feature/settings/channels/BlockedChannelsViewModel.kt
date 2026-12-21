package com.nakibul.hassan.reelsblocker.feature.settings.channels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nakibul.hassan.reelsblocker.core.domain.auth.PinGate
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionDecision
import com.nakibul.hassan.reelsblocker.core.domain.usecase.AddBlockedChannelUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObservePolicyUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.RemoveBlockedChannelUseCase
import com.nakibul.hassan.reelsblocker.core.model.PinPromptState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BlockedChannelsUiState(
    val channels: List<String> = emptyList(),
    val loading: Boolean = true,
    val pinPrompt: PinPromptState = PinPromptState(),
    /** Shown once as a snackbar, then cleared with [BlockedChannelsEvent.MessageShown]. */
    val message: ChannelsMessage? = null
)

sealed interface ChannelsMessage {
    /** A channel was unblocked; the snackbar offers to block it again. */
    data class Unblocked(val name: String) : ChannelsMessage

    /** A commitment lock refused the change. */
    data object CommitmentActive : ChannelsMessage
}

sealed interface BlockedChannelsEvent {
    data class Add(val name: String) : BlockedChannelsEvent

    data class Remove(val name: String) : BlockedChannelsEvent

    data class SubmitPin(val pin: String) : BlockedChannelsEvent

    data object DismissPin : BlockedChannelsEvent

    data object MessageShown : BlockedChannelsEvent
}

/** The blocked YouTube channels (ADR-073). Adding is free; unblocking goes through the PIN gate. */
@HiltViewModel
class BlockedChannelsViewModel
@Inject
constructor(
    private val observePolicy: ObservePolicyUseCase,
    private val addChannel: AddBlockedChannelUseCase,
    private val removeChannel: RemoveBlockedChannelUseCase,
    private val gate: PinGate
) : ViewModel() {
    private val message = MutableStateFlow<ChannelsMessage?>(null)

    /** The channel being unblocked, until it's gone or the PIN prompt is dismissed. */
    private var removing: String? = null

    val uiState: StateFlow<BlockedChannelsUiState> =
        combine(observePolicy(), gate.state, message) { policy, prompt, message ->
            BlockedChannelsUiState(policy.blockedChannels, loading = false, pinPrompt = prompt, message = message)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), BlockedChannelsUiState())

    fun onEvent(event: BlockedChannelsEvent) {
        when (event) {
            is BlockedChannelsEvent.Add -> viewModelScope.launch { addChannel(event.name) }

            is BlockedChannelsEvent.Remove -> {
                removing = event.name
                viewModelScope.launch { settle(gate.run { removeChannel(event.name) }) }
            }

            is BlockedChannelsEvent.SubmitPin -> viewModelScope.launch { settle(gate.submit(event.pin)) }

            BlockedChannelsEvent.DismissPin -> {
                removing = null
                gate.dismiss()
            }

            BlockedChannelsEvent.MessageShown -> message.value = null
        }
    }

    /** Reports a refusal, or the unblocked channel once the change has gone through. */
    private suspend fun settle(refusal: ProtectionDecision?) {
        if (refusal is ProtectionDecision.DeniedByCommitment) {
            removing = null
            message.value = ChannelsMessage.CommitmentActive
            return
        }
        val name = removing ?: return
        if (name !in observePolicy().first().blockedChannels) {
            removing = null
            message.value = ChannelsMessage.Unblocked(name)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
