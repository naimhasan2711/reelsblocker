package com.nakibul.hassan.reelsblocker.core.testing

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FakeTimeSourceTest {
    @Test
    fun `advance moves wall and elapsed together`() {
        val clock = FakeTimeSource()
        val wall = clock.now()
        val elapsed = clock.elapsedRealtime()
        clock.advance(Duration.ofMinutes(5))
        assertEquals(wall.plusSeconds(300), clock.now())
        assertEquals(elapsed.plusMinutes(5), clock.elapsedRealtime())
    }

    @Test
    fun `manual clock change only moves wall clock`() {
        val clock = FakeTimeSource()
        val elapsed = clock.elapsedRealtime()
        clock.setWallClock(Instant.parse("2030-01-01T00:00:00Z"))
        assertEquals(Instant.parse("2030-01-01T00:00:00Z"), clock.now())
        assertEquals(elapsed, clock.elapsedRealtime())
    }

    @Test
    fun `reboot resets elapsed and increments boot count`() {
        val clock = FakeTimeSource()
        clock.reboot(Duration.ofMinutes(2))
        assertEquals(Duration.ZERO, clock.elapsedRealtime())
        assertEquals(2, clock.bootCount())
        clock.setZone(ZoneId.of("Asia/Dhaka"))
        assertEquals(ZoneId.of("Asia/Dhaka"), clock.zone())
    }
}
