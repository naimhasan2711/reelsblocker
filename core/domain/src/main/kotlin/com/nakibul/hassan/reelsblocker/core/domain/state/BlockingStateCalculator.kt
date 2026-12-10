package com.nakibul.hassan.reelsblocker.core.domain.state

import com.nakibul.hassan.reelsblocker.core.domain.schedule.ScheduleEvaluator
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.domain.usage.UsageCounterReducer
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.LimitTrigger
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import com.nakibul.hassan.reelsblocker.core.model.UsageCounter
import java.time.Duration
import javax.inject.Inject

/** A state plus how long it is guaranteed to stay valid if nothing else changes. */
data class StateEvaluation(
    val state: BlockingState,
    /** Re-evaluate after this long; null means only a data change can alter the state. */
    val recheckIn: Duration?
)

/**
 * The single source of truth for "should we block right now?" (brief §3.2).
 * Pure function of policy + counter + clock. Precedence:
 * Off → Pending → LockedOut → OutsideSchedule → mode. A limit lock overrides schedules: once
 * locked, YouTube stays locked until the lock ends.
 */
class BlockingStateCalculator
@Inject
constructor(
    private val clock: TrustedClock,
    private val reducer: UsageCounterReducer
) {
    /** [platform]'s state: its own mode, count and lock; switch, delay and schedules are shared (ADR-053). */
    fun evaluate(
        policy: BlockingPolicy,
        counter: UsageCounter?,
        platform: ShortsPlatform = ShortsPlatform.YouTube
    ): StateEvaluation {
        if (!policy.enabled) return StateEvaluation(BlockingState.Off, null)

        policy.activation?.let { activation ->
            val remaining = clock.remaining(activation)
            if (!remaining.isZero) return StateEvaluation(BlockingState.Pending(remaining), remaining)
        }

        val usage = reducer.normalize(counter ?: reducer.newCounter(policy), policy).forPlatform(platform)
        val view = policy.forPlatform(platform)
        return lockedOut(view.mode, usage) ?: scheduledOrActive(view, usage)
    }

    private fun scheduledOrActive(
        policy: BlockingPolicy,
        usage: UsageCounter
    ): StateEvaluation {
        // During a commitment lock schedules follow the steady clock, so moving the phone's clock
        // outside a window can't switch blocking off (ADR-067). Otherwise they describe the user's day.
        val commitment = policy.lock.commitment?.takeUnless(clock::isExpired)
        val now = commitment?.let(clock::steadyNow) ?: clock.now()
        val zone = clock.zone()
        val scheduleBoundary = ScheduleEvaluator.nextBoundary(policy.schedules, now, zone)
        val periodBoundary = usage.periodEnds?.let(clock::remaining)
        if (!ScheduleEvaluator.isActive(policy.schedules, now, zone)) {
            return StateEvaluation(BlockingState.OutsideSchedule, scheduleBoundary)
        }
        return when (val mode = policy.mode) {
            BlockMode.BlockAllShorts -> StateEvaluation(BlockingState.Active.AllShorts, scheduleBoundary)

            is BlockMode.ShortsLimit -> StateEvaluation(
                counting(mode, usage),
                earliest(scheduleBoundary, periodBoundary)
            )

            is BlockMode.TimeAllowance -> StateEvaluation(
                allowance(mode, usage),
                earliest(scheduleBoundary, periodBoundary)
            )
        }
    }

    private fun counting(
        mode: BlockMode.ShortsLimit,
        usage: UsageCounter
    ): BlockingState.Active.Counting {
        val remaining = mode.limit - usage.shortsCount
        return BlockingState.Active.Counting(
            count = usage.shortsCount,
            limit = mode.limit,
            minWatch = mode.minWatch,
            onLimit = mode.onLimit,
            lockOnNextShort = mode.trigger == LimitTrigger.OnNextShort && remaining <= 0,
            lockOnNextCount = mode.trigger == LimitTrigger.AtLimit && remaining <= 1,
            warning = remaining <= (mode.warnAtRemaining.maxOrNull() ?: 0)
        )
    }

    private fun allowance(
        mode: BlockMode.TimeAllowance,
        usage: UsageCounter
    ): BlockingState.Active.Allowance {
        val left = mode.allowance.minus(usage.watchTime).let { if (it.isNegative) Duration.ZERO else it }
        return BlockingState.Active.Allowance(
            remaining = left,
            total = mode.allowance,
            warning =
                left <= mode.warnAtRemaining
        )
    }

    private fun lockedOut(
        mode: BlockMode,
        usage: UsageCounter
    ): StateEvaluation? {
        val lock = usage.lock ?: return null
        val action =
            when (mode) {
                BlockMode.BlockAllShorts -> return null
                is BlockMode.ShortsLimit -> mode.onLimit
                is BlockMode.TimeAllowance -> mode.onLimit
            }
        val remaining = clock.remaining(lock)
        if (remaining.isZero) return null
        return StateEvaluation(BlockingState.LockedOut(remaining, action), remaining)
    }

    private fun earliest(vararg durations: Duration?): Duration? = durations.filterNotNull().minOrNull()
}
