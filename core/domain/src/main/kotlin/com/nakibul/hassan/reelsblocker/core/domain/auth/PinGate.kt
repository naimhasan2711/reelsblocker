package com.nakibul.hassan.reelsblocker.core.domain.auth

import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionDecision
import com.nakibul.hassan.reelsblocker.core.domain.usecase.PinCheck
import com.nakibul.hassan.reelsblocker.core.domain.usecase.VerifyPinUseCase
import com.nakibul.hassan.reelsblocker.core.model.PinPromptError
import com.nakibul.hassan.reelsblocker.core.model.PinPromptState
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Runs a guarded change; when it needs the PIN, shows a prompt and retries the same change after a
 * correct PIN. One instance per screen (not a singleton), so prompts never leak between screens.
 * Failures other than "needs PIN" (a commitment lock) are returned for the screen to explain.
 */
class PinGate
@Inject
constructor(private val verify: VerifyPinUseCase) {
    private val prompt = MutableStateFlow(PinPromptState())
    val state: StateFlow<PinPromptState> = prompt.asStateFlow()

    private var pending: (suspend () -> Outcome<Unit, ProtectionDecision>)? = null

    suspend fun run(action: suspend () -> Outcome<Unit, ProtectionDecision>): ProtectionDecision? {
        val error = (action() as? Outcome.Failure)?.error ?: return null
        if (error != ProtectionDecision.NeedsAuthentication) return error
        pending = action
        prompt.value = PinPromptState(visible = true)
        return null
    }

    suspend fun submit(pin: String): ProtectionDecision? =
        when (val check = verify(pin)) {
            PinCheck.Accepted -> {
                prompt.value = PinPromptState()
                val action = pending
                pending = null
                action?.let { (it() as? Outcome.Failure)?.error }
            }

            is PinCheck.Wrong -> {
                prompt.value = PinPromptState(visible = true, error = PinPromptError.Wrong(check.attemptsBeforeLockout))
                null
            }

            is PinCheck.LockedOut -> {
                prompt.value = PinPromptState(visible = true, error = PinPromptError.LockedOut(check.remaining))
                null
            }
        }

    fun dismiss() {
        pending = null
        prompt.value = PinPromptState()
    }
}
