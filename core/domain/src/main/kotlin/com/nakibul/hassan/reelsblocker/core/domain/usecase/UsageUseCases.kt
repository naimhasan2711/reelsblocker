package com.nakibul.hassan.reelsblocker.core.domain.usecase

import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import com.nakibul.hassan.reelsblocker.core.domain.protection.EmergencyUnlockDenied
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionGuard
import com.nakibul.hassan.reelsblocker.core.domain.repository.PolicyRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.UsageCounterRepository
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.domain.usage.UsageCounterReducer
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import com.nakibul.hassan.reelsblocker.core.model.UsageEffect
import com.nakibul.hassan.reelsblocker.core.model.UsageEvent
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** Persists a usage event from the engine and returns the effects to surface (F18–F20). */
class RecordUsageEventUseCase
@Inject
constructor(
    private val policies: PolicyRepository,
    private val counters: UsageCounterRepository,
    private val reducer: UsageCounterReducer
) {
    /** [platform] decides which app's mode and count the event applies to (ADR-053). */
    suspend operator fun invoke(
        event: UsageEvent,
        platform: ShortsPlatform = ShortsPlatform.YouTube
    ): List<UsageEffect> {
        val policy = policies.policy.first()
        var effects: List<UsageEffect> = emptyList()
        counters.update { stored ->
            val reduction = reducer.reduce(stored ?: reducer.newCounter(policy), policy, event, platform)
            effects = reduction.effects
            reduction.counter
        }
        return effects
    }
}

/** Emergency unlock (F23). The caller performs the friction step or PIN check first. */
class EmergencyUnlockUseCase
@Inject
constructor(
    private val policies: PolicyRepository,
    private val counters: UsageCounterRepository,
    private val reducer: UsageCounterReducer,
    private val guard: ProtectionGuard
) {
    suspend operator fun invoke(authenticated: Boolean = true): Outcome<Unit, EmergencyUnlockDenied> {
        val policy = policies.policy.first()
        var result: Outcome<Unit, EmergencyUnlockDenied> = Outcome.Failure(EmergencyUnlockDenied.NotLocked)
        counters.update { stored ->
            val current = reducer.normalize(stored ?: reducer.newCounter(policy), policy)
            when (val outcome = guard.emergencyUnlock(policy, current, authenticated)) {
                is Outcome.Success -> {
                    result = Outcome.Success(Unit)
                    outcome.value
                }

                is Outcome.Failure -> {
                    result = outcome
                    current
                }
            }
        }
        return result
    }
}

/**
 * Re-anchors every stored deadline to the current boot (ADR-012). Run on boot, on clock changes
 * and at most every 15 minutes while the service is alive, so the post-reboot window stays small.
 */
class CheckpointDeadlinesUseCase
@Inject
constructor(
    private val policies: PolicyRepository,
    private val counters: UsageCounterRepository,
    private val clock: TrustedClock
) {
    suspend operator fun invoke() {
        policies.update { policy ->
            policy.copy(
                activation = policy.activation?.let(clock::checkpoint),
                lock = policy.lock.copy(commitment = policy.lock.commitment?.let(clock::checkpoint))
            )
        }
        if (counters.counter.first() == null) return
        counters.update { stored ->
            val counter = checkNotNull(stored)
            counter.copy(
                lock = counter.lock?.let(clock::checkpoint),
                instagram = counter.instagram.copy(lock = counter.instagram.lock?.let(clock::checkpoint)),
                facebook = counter.facebook.copy(lock = counter.facebook.lock?.let(clock::checkpoint)),
                tiktok = counter.tiktok.copy(lock = counter.tiktok.lock?.let(clock::checkpoint)),
                periodEnds = counter.periodEnds?.let(clock::checkpoint)
            )
        }
    }
}
