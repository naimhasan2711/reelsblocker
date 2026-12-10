package com.nakibul.hassan.reelsblocker.core.domain.usecase

import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import com.nakibul.hassan.reelsblocker.core.domain.auth.AuthSession
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionDecision
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionGuard
import com.nakibul.hassan.reelsblocker.core.domain.repository.PinRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.PolicyRepository
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.model.PinAttempts
import java.time.Duration
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface PinCheck {
    data object Accepted : PinCheck

    data class Wrong(val attemptsBeforeLockout: Int) : PinCheck

    data class LockedOut(val remaining: Duration) : PinCheck
}

sealed interface PinChangeError {
    data object Invalid : PinChangeError

    data class Denied(val decision: ProtectionDecision) : PinChangeError
}

object PinRules {
    const val MIN_LENGTH = 4
    const val MAX_LENGTH = 8
    const val ATTEMPTS_PER_ROUND = 5
    val FIRST_LOCKOUT: Duration = Duration.ofSeconds(30)
    val MAX_LOCKOUT: Duration = Duration.ofHours(1)
    private const val MAX_DOUBLINGS = 10

    fun isValid(pin: String): Boolean = pin.length in MIN_LENGTH..MAX_LENGTH && pin.all { it in '0'..'9' }

    /** 30 s after the first 5 failures, doubling every further round of 5, capped at 1 hour. */
    fun lockoutAfter(failed: Int): Duration? {
        if (failed == 0 || failed % ATTEMPTS_PER_ROUND != 0) return null
        val round = (failed / ATTEMPTS_PER_ROUND - 1).coerceAtMost(MAX_DOUBLINGS)
        return Duration.ofSeconds(FIRST_LOCKOUT.seconds shl round).coerceAtMost(MAX_LOCKOUT)
    }
}

/**
 * Checks a PIN with escalating lockouts; a correct PIN opens an [AuthSession]. Checks run one at a
 * time, process-wide (ADR-062): the hash check is slow, and parallel guesses (fast taps, an
 * auto-clicker) used to read the same attempt count and be recorded as a single failure.
 */
class VerifyPinUseCase
@Inject
constructor(
    private val pins: PinRepository,
    private val clock: TrustedClock,
    private val session: AuthSession
) {
    suspend operator fun invoke(pin: String): PinCheck = checking.withLock { check(pin) }

    private suspend fun check(pin: String): PinCheck {
        val attempts = pins.attempts.first()
        val lockedFor = attempts.lockedUntil?.let(clock::remaining)?.takeUnless { it.isZero }
        if (lockedFor != null) return PinCheck.LockedOut(lockedFor)
        if (pins.matches(pin)) {
            pins.updateAttempts { PinAttempts() }
            session.grant()
            return PinCheck.Accepted
        }
        val failed = attempts.failed + 1
        val lockout = PinRules.lockoutAfter(failed)
        pins.updateAttempts { PinAttempts(failed = failed, lockedUntil = lockout?.let(clock::deadlineAfter)) }
        return lockout?.let { PinCheck.LockedOut(it) }
            ?: PinCheck.Wrong(PinRules.ATTEMPTS_PER_ROUND - failed % PinRules.ATTEMPTS_PER_ROUND)
    }

    private companion object {
        /** Shared by every instance, since each screen's ViewModel gets its own use case. */
        val checking = Mutex()
    }
}

/** Sets or changes the PIN. Changing an existing PIN needs a fresh PIN check. */
class SetPinUseCase
@Inject
constructor(
    private val pins: PinRepository,
    private val policies: PolicyRepository,
    private val session: AuthSession
) {
    suspend operator fun invoke(pin: String): Outcome<Unit, PinChangeError> {
        if (!PinRules.isValid(pin)) return Outcome.Failure(PinChangeError.Invalid)
        if (!session.isAuthenticated()) {
            return Outcome.Failure(PinChangeError.Denied(ProtectionDecision.NeedsAuthentication))
        }
        pins.store(pin)
        pins.updateAttempts { PinAttempts() }
        policies.update { it.copy(lock = it.lock.copy(authRequired = true)) }
        session.grant()
        return Outcome.Success(Unit)
    }
}

/** Removes the PIN. This relaxes protection, so the PIN check and any commitment lock apply. */
class RemovePinUseCase
@Inject
constructor(
    private val pins: PinRepository,
    private val policies: PolicyRepository,
    private val guard: ProtectionGuard,
    private val session: AuthSession
) {
    suspend operator fun invoke(): Outcome<Unit, PinChangeError> {
        val decision = guard.canRelax(policies.policy.first(), session.isAuthenticated())
        if (decision != ProtectionDecision.Allowed) return Outcome.Failure(PinChangeError.Denied(decision))
        pins.clear()
        policies.update { it.copy(lock = it.lock.copy(authRequired = false)) }
        session.revoke()
        return Outcome.Success(Unit)
    }
}
