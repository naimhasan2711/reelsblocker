package com.nakibul.hassan.reelsblocker.core.domain.state

import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.domain.usage.UsageCounterReducer
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.LimitTrigger
import com.nakibul.hassan.reelsblocker.core.model.Schedule
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeSource
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BlockingStateCalculatorTest {
    // Monday 2026-01-05 08:00 UTC.
    private val time = FakeTimeSource()
    private val clock = TrustedClock(time)
    private val reducer = UsageCounterReducer(clock)
    private val calculator = BlockingStateCalculator(clock, reducer)
    private val on = BlockingPolicy(enabled = true)

    @Test
    fun `switch off means Off with nothing to recheck`() {
        assertEquals(StateEvaluation(BlockingState.Off, null), calculator.evaluate(BlockingPolicy(), null))
    }

    @Test
    fun `activation delay is Pending until it elapses`() {
        val policy = on.copy(activation = clock.deadlineAfter(Duration.ofMinutes(15)))
        assertEquals(
            StateEvaluation(BlockingState.Pending(Duration.ofMinutes(15)), Duration.ofMinutes(15)),
            calculator.evaluate(policy, null)
        )
        time.advance(Duration.ofMinutes(15))
        assertEquals(BlockingState.Active.AllShorts, calculator.evaluate(policy, null).state)
    }

    @Test
    fun `activation survives a reboot and process death (acceptance criterion 2)`() {
        val policy = on.copy(activation = clock.deadlineAfter(Duration.ofMinutes(15)))
        time.advance(Duration.ofMinutes(5))
        time.reboot(downtime = Duration.ofMinutes(2))
        assertEquals(BlockingState.Pending(Duration.ofMinutes(8)), calculator.evaluate(policy, null).state)
        time.advance(Duration.ofMinutes(8))
        assertEquals(BlockingState.Active.AllShorts, calculator.evaluate(policy, null).state)
    }

    @Test
    fun `during a commitment, moving the clock outside a schedule window keeps blocking`() {
        // Monday 08:00 UTC, inside a 06:00-12:00 window.
        val morning = Schedule(setOf(DayOfWeek.MONDAY), LocalTime.of(6, 0), LocalTime.of(12, 0))
        val committed =
            on.copy(
                schedules = listOf(morning),
                lock = on.lock.copy(commitment = clock.deadlineAfter(Duration.ofDays(1)))
            )
        time.setWallClock(time.now().plus(Duration.ofHours(6)))
        assertEquals(BlockingState.Active.AllShorts, calculator.evaluate(committed, null).state)
        // Without a commitment the schedule follows the phone's clock.
        assertEquals(BlockingState.OutsideSchedule, calculator.evaluate(committed.copy(lock = on.lock), null).state)
    }

    @Test
    fun `outside every schedule window blocking is paused until the next window`() {
        val evening = Schedule(setOf(DayOfWeek.MONDAY), LocalTime.of(18, 0), LocalTime.of(23, 0))
        val evaluation = calculator.evaluate(on.copy(schedules = listOf(evening)), null)
        assertEquals(BlockingState.OutsideSchedule, evaluation.state)
        assertEquals(Duration.ofHours(10), evaluation.recheckIn)
        time.advance(Duration.ofHours(10))
        assertEquals(
            BlockingState.Active.AllShorts,
            calculator.evaluate(on.copy(schedules = listOf(evening)), null).state
        )
    }

    @Test
    fun `limit mode reports progress, warning and the next-Short lock flag`() {
        val policy = on.copy(mode = BlockMode.ShortsLimit(limit = 10))
        val start = reducer.newCounter(policy)

        val fresh = calculator.evaluate(policy, start).state as BlockingState.Active.Counting
        assertEquals(10, fresh.remaining)
        assertFalse(fresh.warning)
        assertFalse(fresh.lockOnNextShort)

        val seven = calculator.evaluate(policy, start.copy(shortsCount = 7)).state as BlockingState.Active.Counting
        assertTrue(seven.warning)

        val ten = calculator.evaluate(policy, start.copy(shortsCount = 10)).state as BlockingState.Active.Counting
        assertTrue(ten.lockOnNextShort)
        assertFalse(ten.lockOnNextCount)
        assertEquals(0, ten.remaining)
        assertEquals(Duration.ofHours(16), calculator.evaluate(policy, start).recheckIn)
    }

    @Test
    fun `lock-at-N flags the last countable Short`() {
        val policy = on.copy(mode = BlockMode.ShortsLimit(limit = 3, trigger = LimitTrigger.AtLimit))
        val state = calculator.evaluate(
            policy,
            reducer.newCounter(policy).copy(shortsCount = 2)
        ).state as BlockingState.Active.Counting
        assertTrue(state.lockOnNextCount)
        assertFalse(state.lockOnNextShort)
    }

    @Test
    fun `an active lock wins over schedules and reports its action`() {
        val evening = Schedule(setOf(DayOfWeek.MONDAY), LocalTime.of(18, 0), LocalTime.of(23, 0))
        val policy = on.copy(
            mode = BlockMode.ShortsLimit(onLimit = LimitAction.BlockShortsOnly),
            schedules = listOf(evening)
        )
        val locked = reducer.newCounter(policy).copy(lock = clock.deadlineAfter(Duration.ofMinutes(30)))
        assertEquals(
            StateEvaluation(
                BlockingState.LockedOut(Duration.ofMinutes(30), LimitAction.BlockShortsOnly),
                Duration.ofMinutes(30)
            ),
            calculator.evaluate(policy, locked)
        )
    }

    @Test
    fun `an expired lock falls back to counting from zero`() {
        val policy = on.copy(mode = BlockMode.ShortsLimit())
        val locked = reducer.newCounter(
            policy
        ).copy(shortsCount = 10, lock = clock.deadlineAfter(Duration.ofMinutes(1)))
        time.advance(Duration.ofMinutes(1))
        val state = calculator.evaluate(policy, locked).state as BlockingState.Active.Counting
        assertEquals(0, state.count)
    }

    @Test
    fun `block-all mode ignores a leftover lock`() {
        val locked = reducer.newCounter(on).copy(lock = clock.deadlineAfter(Duration.ofHours(1)))
        assertEquals(BlockingState.Active.AllShorts, calculator.evaluate(on, locked).state)
        assertNull(calculator.evaluate(on, locked).recheckIn)
    }

    @Test
    fun `allowance mode reports time left and warns near the end`() {
        val policy = on.copy(mode = BlockMode.TimeAllowance(allowance = Duration.ofMinutes(10)))
        val counter = reducer.newCounter(policy).copy(watchTime = Duration.ofMinutes(9))
        assertEquals(
            BlockingState.Active.Allowance(
                remaining = Duration.ofMinutes(1),
                total = Duration.ofMinutes(10),
                warning = true
            ),
            calculator.evaluate(policy, counter).state
        )
        val over = calculator.evaluate(
            policy,
            counter.copy(watchTime = Duration.ofMinutes(12))
        ).state as BlockingState.Active.Allowance
        assertEquals(Duration.ZERO, over.remaining)
    }

    @Test
    fun `allowance lock uses the allowance action`() {
        val policy = on.copy(mode = BlockMode.TimeAllowance(onLimit = LimitAction.LockAllYouTube))
        val locked = reducer.newCounter(policy).copy(lock = clock.deadlineAfter(Duration.ofHours(2)))
        assertEquals(
            BlockingState.LockedOut(Duration.ofHours(2), LimitAction.LockAllYouTube),
            calculator.evaluate(policy, locked).state
        )
    }
}
