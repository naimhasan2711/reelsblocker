package com.nakibul.hassan.reelsblocker.core.domain.usecase

import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import com.nakibul.hassan.reelsblocker.core.domain.auth.AuthSession
import com.nakibul.hassan.reelsblocker.core.domain.protection.InvalidCommitmentDuration
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionDecision
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionGuard
import com.nakibul.hassan.reelsblocker.core.domain.repository.PolicyRepository
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.model.Audience
import com.nakibul.hassan.reelsblocker.core.model.BlockedChannels
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.LockSettings
import com.nakibul.hassan.reelsblocker.core.model.Schedule
import java.time.Duration
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * Applies a policy change that may weaken protection. While protection is on, the PIN session and
 * any commitment lock must allow it (F10); while it is off, anything goes.
 */
class GuardedPolicyUpdate
@Inject
constructor(
    private val policies: PolicyRepository,
    private val guard: ProtectionGuard,
    private val session: AuthSession
) {
    suspend operator fun invoke(transform: (BlockingPolicy) -> BlockingPolicy): Outcome<Unit, ProtectionDecision> {
        val policy = policies.policy.first()
        if (policy.enabled) {
            val decision = guard.canRelax(policy, session.isAuthenticated())
            if (decision != ProtectionDecision.Allowed) return Outcome.Failure(decision)
        }
        policies.update(transform)
        return Outcome.Success(Unit)
    }
}

/** Replaces the blocking windows (F8). Any change can relax protection, so it is guarded. */
class SetSchedulesUseCase
@Inject
constructor(private val update: GuardedPolicyUpdate) {
    suspend operator fun invoke(schedules: List<Schedule>) = update { it.copy(schedules = schedules) }
}

/** Moves the daily reset (F19). Guarded: moving it can end a lock early. */
class SetDailyResetTimeUseCase
@Inject
constructor(private val update: GuardedPolicyUpdate) {
    suspend operator fun invoke(time: LocalTime) = update { it.copy(dailyResetTime = time) }
}

/** Emergency unlock budget (F23). Lowering it only tightens protection, so only raising is guarded. */
class SetEmergencyUnlocksUseCase
@Inject
constructor(
    private val policies: PolicyRepository,
    private val update: GuardedPolicyUpdate
) {
    suspend operator fun invoke(perPeriod: Int): Outcome<Unit, ProtectionDecision> {
        val count = perPeriod.coerceIn(0, LockSettings.MAX_EMERGENCY_UNLOCKS)
        val transform = { policy: BlockingPolicy ->
            policy.copy(lock = policy.lock.copy(emergencyUnlocksPerPeriod = count))
        }
        return if (count <= policies.policy.first().lock.emergencyUnlocksPerPeriod) {
            policies.update(transform)
            Outcome.Success(Unit)
        } else {
            update(transform)
        }
    }
}

/**
 * Starts a commitment lock and turns protection on (F10). A running commitment is never shortened:
 * the later of the two deadlines wins.
 */
class StartCommitmentUseCase
@Inject
constructor(
    private val policies: PolicyRepository,
    private val guard: ProtectionGuard,
    private val clock: TrustedClock
) {
    suspend operator fun invoke(duration: Duration): Outcome<Unit, InvalidCommitmentDuration> {
        val deadline =
            when (val outcome = guard.commitmentFor(duration)) {
                is Outcome.Failure -> return outcome
                is Outcome.Success -> outcome.value
            }
        policies.update { policy ->
            val current = policy.lock.commitment?.takeUnless(clock::isExpired)
            val keepCurrent = current != null && clock.remaining(current) >= duration
            policy.copy(
                enabled = true,
                activation = null,
                lock = policy.lock.copy(commitment = if (keepCurrent) current else deadline)
            )
        }
        return Outcome.Success(Unit)
    }
}

/**
 * Who uses the phone (ADR-055). Making it a child's phone only adds protection, so it is always
 * allowed; going back to "myself" relaxes the unlock rules, so it is guarded like any relaxing change.
 */
class SetAudienceUseCase
@Inject
constructor(
    private val policies: PolicyRepository,
    private val update: GuardedPolicyUpdate
) {
    suspend operator fun invoke(audience: Audience): Outcome<Unit, ProtectionDecision> {
        val transform = { policy: BlockingPolicy -> policy.copy(lock = policy.lock.copy(audience = audience)) }
        return if (audience == Audience.Child) {
            policies.update(transform)
            Outcome.Success(Unit)
        } else {
            update(transform)
        }
    }
}

/** Blocks a YouTube channel by name (ADR-073). Only adds protection, so it is never guarded. */
class AddBlockedChannelUseCase
@Inject
constructor(private val policies: PolicyRepository) {
    suspend operator fun invoke(name: String) {
        policies.update { it.copy(blockedChannels = BlockedChannels.add(it.blockedChannels, name)) }
    }
}

/** Unblocks a channel. Relaxes protection, so the PIN and any commitment lock apply (F10). */
class RemoveBlockedChannelUseCase
@Inject
constructor(private val update: GuardedPolicyUpdate) {
    suspend operator fun invoke(name: String) =
        update { policy -> policy.copy(blockedChannels = policy.blockedChannels.filterNot { it == name }) }
}
