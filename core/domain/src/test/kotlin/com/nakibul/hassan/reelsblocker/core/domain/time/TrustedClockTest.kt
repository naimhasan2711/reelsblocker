package com.nakibul.hassan.reelsblocker.core.domain.time

import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeSource
import java.time.Duration
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TrustedClockTest {
    private val time = FakeTimeSource()
    private val clock = TrustedClock(time)
    private val hour = Duration.ofHours(1)

    @Test
    fun `remaining counts down with real time`() {
        val deadline = clock.deadlineAfter(hour)
        time.advance(Duration.ofMinutes(20))
        assertEquals(Duration.ofMinutes(40), clock.remaining(deadline))
        time.advance(Duration.ofHours(2))
        assertEquals(Duration.ZERO, clock.remaining(deadline))
        assertTrue(clock.isExpired(deadline))
    }

    @Test
    fun `moving the wall clock forward does not shorten a deadline`() {
        val deadline = clock.deadlineAfter(hour)
        time.setWallClock(time.now().plus(Duration.ofDays(3)))
        assertEquals(hour, clock.remaining(deadline))
        assertFalse(clock.isExpired(deadline))
    }

    @Test
    fun `moving the wall clock backward does not lengthen a deadline`() {
        val deadline = clock.deadlineAfter(hour)
        time.setWallClock(Instant.parse("2020-01-01T00:00:00Z"))
        time.advance(Duration.ofMinutes(10))
        assertEquals(Duration.ofMinutes(50), clock.remaining(deadline))
    }

    @Test
    fun `after reboot with network time, downtime is credited`() {
        val deadline = clock.deadlineAfter(hour)
        time.advance(Duration.ofMinutes(10))
        time.reboot(downtime = Duration.ofMinutes(20))
        assertEquals(Duration.ofMinutes(30), clock.remaining(deadline))
    }

    @Test
    fun `after reboot without network time, a manual clock jump is capped`() {
        time.autoTime = false
        val deadline = clock.deadlineAfter(Duration.ofHours(5))
        time.reboot()
        time.setWallClock(time.now().plus(Duration.ofDays(1)))
        // Only uptime (0) + 30 min of untrusted downtime is credited.
        assertEquals(Duration.ofHours(5).minus(TrustedClock.MAX_UNTRUSTED_DOWNTIME), clock.remaining(deadline))
    }

    @Test
    fun `after reboot with network time, a clock jump is still capped`() {
        // Offline: clock moved 30 days ahead, then automatic time switched back on.
        val deadline = clock.deadlineAfter(Duration.ofDays(2))
        time.reboot()
        time.setWallClock(time.now().plus(Duration.ofDays(30)))
        assertEquals(Duration.ofDays(2).minus(TrustedClock.MAX_TRUSTED_DOWNTIME), clock.remaining(deadline))
    }

    @Test
    fun `after reboot, a clock moved backward never increases remaining time`() {
        val deadline = clock.deadlineAfter(hour)
        time.reboot()
        time.setWallClock(time.now().minus(Duration.ofDays(1)))
        assertEquals(hour, clock.remaining(deadline))
    }

    @Test
    fun `checkpoint re-anchors to the current boot without changing remaining`() {
        val deadline = clock.deadlineAfter(hour)
        time.advance(Duration.ofMinutes(15))
        time.reboot(Duration.ofMinutes(5))
        val anchored = clock.checkpoint(deadline)
        assertEquals(Duration.ofMinutes(40), clock.remaining(anchored))
        assertEquals(time.bootCount(), anchored.bootCount)
        // Now within the same boot, wall-clock changes are ignored again.
        time.setWallClock(time.now().plus(Duration.ofDays(1)))
        assertEquals(Duration.ofMinutes(40), clock.remaining(anchored))
    }

    @Test
    fun `steady time ignores a manual clock change, and checkpoints keep it`() {
        val start = time.now()
        val deadline = clock.deadlineAfter(Duration.ofDays(1))
        time.advance(hour)
        time.setWallClock(time.now().plus(Duration.ofDays(2)))
        assertEquals(start.plus(hour), clock.steadyNow(deadline))
        val anchored = clock.checkpoint(deadline)
        assertEquals(start.plus(hour), anchored.checkpointWall)
        time.advance(hour)
        assertEquals(start.plus(hour).plus(hour), clock.steadyNow(anchored))
    }

    @Test
    fun `after a reboot steady time is the wall clock`() {
        val deadline = clock.deadlineAfter(Duration.ofDays(1))
        time.reboot(hour)
        assertEquals(time.now(), clock.steadyNow(deadline))
    }

    @Test
    fun `negative durations become immediate deadlines`() {
        val deadline = clock.deadlineAfter(Duration.ofMinutes(-5))
        assertTrue(clock.isExpired(deadline))
        assertEquals(time.now(), deadline.wallDeadline)
    }

    @Test
    fun `exposes wall clock and zone`() {
        assertEquals(time.now(), clock.now())
        assertEquals(time.zone(), clock.zone())
    }
}
