package com.nakibul.hassan.reelsblocker.core.domain.usage

import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.LimitTrigger
import com.nakibul.hassan.reelsblocker.core.model.LockDuration
import com.nakibul.hassan.reelsblocker.core.model.UsageCounter
import com.nakibul.hassan.reelsblocker.core.model.UsageEffect
import com.nakibul.hassan.reelsblocker.core.model.UsageEvent
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeSource
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UsageCounterReducerTest {
    // Monday 2026-01-05 08:00 UTC; daily reset at midnight → 16 h left in the period.
    private val time = FakeTimeSource()
    private val clock = TrustedClock(time)
    private val reducer = UsageCounterReducer(clock)

    private val limitPolicy = BlockingPolicy(enabled = true, mode = BlockMode.ShortsLimit(limit = 5))

    private fun UsageCounter.apply(
        policy: BlockingPolicy,
        vararg events: UsageEvent
    ): Pair<UsageCounter, List<UsageEffect>> =
        events.fold(this to emptyList()) { (counter, effects), event ->
            val reduction = reducer.reduce(counter, policy, event)
            reduction.counter to effects + reduction.effects
        }

    private fun repeatViewed(n: Int) = Array<UsageEvent>(n) { UsageEvent.ShortViewed }

    @Test
    fun `new counter starts empty in the current period`() {
        val counter = reducer.newCounter(limitPolicy)
        assertEquals(LocalDate.of(2026, 1, 5), counter.period)
        assertEquals(0, counter.shortsCount)
        assertEquals(Duration.ofHours(16), clock.remaining(checkNotNull(counter.periodEnds)))
    }

    @Test
    fun `viewed Shorts increment the counter with warnings at 3 and 1 left`() {
        val (counter, effects) = reducer.newCounter(limitPolicy).apply(limitPolicy, *repeatViewed(4))
        assertEquals(4, counter.shortsCount)
        assertEquals(listOf(UsageEffect.Warning(3, null), UsageEffect.Warning(1, null)), effects)
        assertNull(counter.lock)
    }

    @Test
    fun `default trigger lets the user watch exactly N, the next unseen Short locks until reset`() {
        val (atLimit, _) = reducer.newCounter(limitPolicy).apply(limitPolicy, *repeatViewed(5))
        assertEquals(5, atLimit.shortsCount)
        assertNull(atLimit.lock)

        val reduction = reducer.reduce(atLimit, limitPolicy, UsageEvent.UnseenShortAtLimit)
        val lock = checkNotNull(reduction.counter.lock)
        assertEquals(Duration.ofHours(16), clock.remaining(lock))
        assertEquals(
            listOf(UsageEffect.LimitReached(LimitAction.LockAllYouTube, Duration.ofHours(16))),
            reduction.effects
        )
    }

    @Test
    fun `unseen Short below the limit does nothing`() {
        val counter = reducer.newCounter(limitPolicy)
        assertEquals(Reduction(counter), reducer.reduce(counter, limitPolicy, UsageEvent.UnseenShortAtLimit))
    }

    @Test
    fun `lock at N locks right after the Nth Short`() {
        val policy = limitPolicy.copy(mode = BlockMode.ShortsLimit(limit = 3, trigger = LimitTrigger.AtLimit))
        val (counter, effects) = reducer.newCounter(policy).apply(policy, *repeatViewed(3))
        assertNotNull(counter.lock)
        assertTrue(effects.last() is UsageEffect.LimitReached)
    }

    @Test
    fun `cooldown lock lasts the cooldown and then resets the counter`() {
        val cooldown = Duration.ofMinutes(30)
        val policy =
            limitPolicy.copy(
                mode = BlockMode.ShortsLimit(
                    limit = 2,
                    lockDuration = LockDuration.Cooldown(cooldown),
                    onLimit = LimitAction.BlockShortsOnly
                )
            )
        val (locked, effects) =
            reducer.newCounter(
                policy
            ).apply(policy, UsageEvent.ShortViewed, UsageEvent.ShortViewed, UsageEvent.UnseenShortAtLimit)
        assertEquals(UsageEffect.LimitReached(LimitAction.BlockShortsOnly, cooldown), effects.last())

        // Counting is ignored while locked.
        assertEquals(2, reducer.reduce(locked, policy, UsageEvent.ShortViewed).counter.shortsCount)

        time.advance(cooldown)
        val after = reducer.normalize(locked, policy)
        assertNull(after.lock)
        assertEquals(0, after.shortsCount)
    }

    @Test
    fun `changing the clock cannot end a lock early`() {
        val (locked, _) =
            reducer.newCounter(limitPolicy).apply(limitPolicy, *repeatViewed(5), UsageEvent.UnseenShortAtLimit)
        time.setWallClock(time.now().plus(Duration.ofDays(2)))
        val after = reducer.normalize(locked, limitPolicy)
        assertNotNull(after.lock)
        assertEquals(5, after.shortsCount)
    }

    @Test
    fun `period rolls over at the reset time`() {
        val (counter, _) = reducer.newCounter(limitPolicy).apply(limitPolicy, *repeatViewed(3))
        time.advance(Duration.ofHours(16))
        val rolled = reducer.normalize(counter, limitPolicy)
        assertEquals(LocalDate.of(2026, 1, 6), rolled.period)
        assertEquals(0, rolled.shortsCount)
    }

    @Test
    fun `a manual clock jump far ahead does not reset the count`() {
        val (counter, _) = reducer.newCounter(limitPolicy).apply(limitPolicy, *repeatViewed(3))
        time.setWallClock(time.now().plus(Duration.ofDays(1)))
        assertEquals(3, reducer.normalize(counter, limitPolicy).shortsCount)
    }

    @Test
    fun `a time zone change near the reset time rolls over within tolerance`() {
        val (counter, _) = reducer.newCounter(limitPolicy).apply(limitPolicy, *repeatViewed(3))
        time.advance(Duration.ofHours(14)) // 22:00 UTC, 2 h before the trusted reset
        time.setZone(ZoneId.of("Asia/Dhaka")) // already 04:00 the next day there
        val rolled = reducer.normalize(counter, limitPolicy)
        assertEquals(0, rolled.shortsCount)
        assertEquals(LocalDate.of(2026, 1, 6), rolled.period)
    }

    @Test
    fun `an active lock survives a period rollover`() {
        val policy = limitPolicy.copy(
            mode = BlockMode.ShortsLimit(limit = 1, lockDuration = LockDuration.Cooldown(Duration.ofHours(20)))
        )
        val (locked, _) = reducer.newCounter(
            policy
        ).apply(policy, UsageEvent.ShortViewed, UsageEvent.UnseenShortAtLimit)
        time.advance(Duration.ofHours(17))
        val rolled = reducer.normalize(locked, policy)
        assertEquals(LocalDate.of(2026, 1, 6), rolled.period)
        assertNotNull(rolled.lock)
    }

    @Test
    fun `lock expiry keeps the emergency unlock budget for the period`() {
        val counter =
            reducer.newCounter(
                limitPolicy
            ).copy(emergencyUnlocks = 1, lock = clock.deadlineAfter(Duration.ofMinutes(1)))
        time.advance(Duration.ofMinutes(1))
        assertEquals(1, reducer.normalize(counter, limitPolicy).emergencyUnlocks)
    }

    @Test
    fun `legacy counter without period deadline gets one`() {
        val legacy = UsageCounter(period = LocalDate.of(2026, 1, 5), shortsCount = 2)
        val normalized = reducer.normalize(legacy, limitPolicy)
        assertNotNull(normalized.periodEnds)
        assertEquals(2, normalized.shortsCount)
    }

    @Test
    fun `allowance accumulates time, warns once, then locks until reset`() {
        val policy =
            limitPolicy.copy(
                mode = BlockMode.TimeAllowance(
                    allowance = Duration.ofMinutes(10),
                    warnAtRemaining = Duration.ofMinutes(2)
                )
            )
        val minutes = { m: Long -> UsageEvent.WatchTime(Duration.ofMinutes(m)) }
        val (partial, warnings) = reducer.newCounter(policy).apply(policy, minutes(5), minutes(3), minutes(1))
        assertEquals(Duration.ofMinutes(9), partial.watchTime)
        assertEquals(listOf(UsageEffect.Warning(null, Duration.ofMinutes(2))), warnings)

        val done = reducer.reduce(partial, policy, minutes(1))
        assertNotNull(done.counter.lock)
        assertEquals(UsageEffect.LimitReached(LimitAction.BlockShortsOnly, Duration.ofHours(16)), done.effects.single())
    }

    @Test
    fun `allowance ignores zero, negative and non-time events`() {
        val policy = limitPolicy.copy(mode = BlockMode.TimeAllowance())
        val counter = reducer.newCounter(policy)
        assertEquals(counter, reducer.reduce(counter, policy, UsageEvent.WatchTime(Duration.ZERO)).counter)
        assertEquals(counter, reducer.reduce(counter, policy, UsageEvent.WatchTime(Duration.ofSeconds(-3))).counter)
        assertEquals(counter, reducer.reduce(counter, policy, UsageEvent.ShortViewed).counter)
    }

    @Test
    fun `block-all mode and watch time in limit mode change nothing`() {
        val allShorts = limitPolicy.copy(mode = BlockMode.BlockAllShorts)
        val counter = reducer.newCounter(allShorts)
        assertEquals(counter, reducer.reduce(counter, allShorts, UsageEvent.ShortViewed).counter)
        val limitCounter = reducer.newCounter(limitPolicy)
        assertEquals(
            limitCounter,
            reducer.reduce(limitCounter, limitPolicy, UsageEvent.WatchTime(Duration.ofMinutes(1))).counter
        )
    }

    @Test
    fun `no lock is created when the period has no time left`() {
        val counter =
            UsageCounter(
                period = LocalDate.of(2026, 1, 5),
                shortsCount = 5,
                periodEnds = clock.deadlineAfter(Duration.ZERO)
            )
        // Normalization rolls the period first, so the count resets instead of locking.
        val reduction = reducer.reduce(counter, limitPolicy, UsageEvent.UnseenShortAtLimit)
        assertNull(reduction.counter.lock)
        assertEquals(0, reduction.counter.shortsCount)
    }
}
