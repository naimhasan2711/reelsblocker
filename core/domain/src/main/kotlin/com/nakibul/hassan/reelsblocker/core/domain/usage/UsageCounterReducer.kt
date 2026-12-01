package com.nakibul.hassan.reelsblocker.core.domain.usage

import com.nakibul.hassan.reelsblocker.core.domain.time.Periods
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.LimitTrigger
import com.nakibul.hassan.reelsblocker.core.model.LockDuration
import com.nakibul.hassan.reelsblocker.core.model.UsageCounter
import com.nakibul.hassan.reelsblocker.core.model.UsageEffect
import com.nakibul.hassan.reelsblocker.core.model.UsageEvent
import java.time.Duration
import javax.inject.Inject

/** New counter value plus the user-visible effects it caused. */
data class Reduction(val counter: UsageCounter, val effects: List<UsageEffect> = emptyList())

/**
 * Pure state transitions for [UsageCounter] (brief §5.5, F18–F20, F9).
 *
 * Period rollover (ADR-012b): a new period starts when the trusted period deadline has passed, or
 * when the wall-clock period label changed *and* the trusted deadline is within
 * [ROLLOVER_TOLERANCE]. That keeps DST and ordinary travel correct while a manual clock jump can
 * gain at most the tolerance.
 */
class UsageCounterReducer
@Inject
constructor(private val clock: TrustedClock) {
    fun newCounter(policy: BlockingPolicy): UsageCounter =
        UsageCounter(period = currentPeriod(policy), periodEnds = periodDeadline(policy))

    /** Applies lock expiry and period rollover. Idempotent. */
    fun normalize(
        counter: UsageCounter,
        policy: BlockingPolicy
    ): UsageCounter {
        val withPeriod = rollPeriodIfNeeded(counter, policy)
        val lock = withPeriod.lock ?: return withPeriod
        if (!clock.isExpired(lock)) return withPeriod
        // Lock over: the counter resets (F19), emergency-unlock budget stays for the period.
        return withPeriod.copy(lock = null, shortsCount = 0, watchTime = Duration.ZERO)
    }

    fun reduce(
        counter: UsageCounter,
        policy: BlockingPolicy,
        event: UsageEvent
    ): Reduction {
        val current = normalize(counter, policy)
        if (current.lock != null) return Reduction(current)
        return when (val mode = policy.mode) {
            BlockMode.BlockAllShorts -> Reduction(current)
            is BlockMode.ShortsLimit -> reduceLimit(current, mode, event)
            is BlockMode.TimeAllowance -> reduceAllowance(current, mode, event)
        }
    }

    private fun reduceLimit(
        counter: UsageCounter,
        mode: BlockMode.ShortsLimit,
        event: UsageEvent
    ): Reduction =
        when (event) {
            UsageEvent.ShortViewed -> {
                val updated = counter.copy(shortsCount = counter.shortsCount + 1)
                val remaining = mode.limit - updated.shortsCount
                when {
                    mode.trigger == LimitTrigger.AtLimit && remaining <= 0 ->
                        lock(updated, mode.onLimit, mode.lockDuration)

                    remaining in mode.warnAtRemaining ->
                        Reduction(updated, listOf(UsageEffect.Warning(remaining, null)))

                    else -> Reduction(updated)
                }
            }

            UsageEvent.UnseenShortAtLimit ->
                if (counter.shortsCount >= mode.limit) {
                    lock(counter, mode.onLimit, mode.lockDuration)
                } else {
                    Reduction(counter)
                }

            is UsageEvent.WatchTime -> Reduction(counter)
        }

    private fun reduceAllowance(
        counter: UsageCounter,
        mode: BlockMode.TimeAllowance,
        event: UsageEvent
    ): Reduction {
        if (event !is UsageEvent.WatchTime || event.duration.isNegative || event.duration.isZero) {
            return Reduction(counter)
        }
        val before = mode.allowance.minus(counter.watchTime)
        val updated = counter.copy(watchTime = counter.watchTime.plus(event.duration))
        val after = mode.allowance.minus(updated.watchTime)
        return when {
            after.isNegative || after.isZero -> lock(updated, mode.onLimit, LockDuration.UntilDailyReset)

            before > mode.warnAtRemaining && after <= mode.warnAtRemaining ->
                Reduction(updated, listOf(UsageEffect.Warning(null, after)))

            else -> Reduction(updated)
        }
    }

    private fun lock(
        counter: UsageCounter,
        action: LimitAction,
        duration: LockDuration
    ): Reduction {
        val length =
            when (duration) {
                LockDuration.UntilDailyReset -> counter.periodEnds?.let(clock::remaining) ?: Duration.ZERO
                is LockDuration.Cooldown -> duration.duration
            }
        if (length.isZero) return Reduction(counter)
        val locked = counter.copy(lock = clock.deadlineAfter(length))
        return Reduction(locked, listOf(UsageEffect.LimitReached(action, length)))
    }

    private fun rollPeriodIfNeeded(
        counter: UsageCounter,
        policy: BlockingPolicy
    ): UsageCounter {
        val ends = counter.periodEnds ?: return counter.copy(periodEnds = periodDeadline(policy))
        val remaining = clock.remaining(ends)
        val wallPeriod = currentPeriod(policy)
        val rollover = remaining.isZero || (wallPeriod != counter.period && remaining <= ROLLOVER_TOLERANCE)
        if (!rollover) return counter
        return UsageCounter(
            period = wallPeriod,
            periodEnds = periodDeadline(policy),
            // An active lock survives the rollover; it still ends only by its own trusted deadline.
            lock = counter.lock
        )
    }

    private fun currentPeriod(policy: BlockingPolicy) = Periods.periodOf(
        clock.now(),
        clock.zone(),
        policy.dailyResetTime
    )

    private fun periodDeadline(policy: BlockingPolicy) =
        clock.deadlineAfter(
            Duration.between(clock.now(), Periods.nextReset(clock.now(), clock.zone(), policy.dailyResetTime))
        )

    companion object {
        /** Max early rollover accepted when the wall-clock period changes (covers DST and travel). */
        val ROLLOVER_TOLERANCE: Duration = Duration.ofHours(3)
    }
}
