package com.nakibul.hassan.reelsblocker.core.domain.time

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PeriodsTest {
    private val utc = ZoneId.of("UTC")
    private val newYork = ZoneId.of("America/New_York")
    private val midnight = LocalTime.MIDNIGHT

    @Test
    fun `period is the local date when after the reset time`() {
        val now = Instant.parse("2026-03-10T15:00:00Z")
        assertEquals(LocalDate.of(2026, 3, 10), Periods.periodOf(now, utc, midnight))
        assertEquals(Instant.parse("2026-03-11T00:00:00Z"), Periods.nextReset(now, utc, midnight))
    }

    @Test
    fun `before a non-midnight reset time the period is still yesterday`() {
        val now = Instant.parse("2026-03-10T03:00:00Z")
        val reset = LocalTime.of(4, 0)
        assertEquals(LocalDate.of(2026, 3, 9), Periods.periodOf(now, utc, reset))
        assertEquals(Instant.parse("2026-03-10T04:00:00Z"), Periods.nextReset(now, utc, reset))
    }

    @Test
    fun `exactly at reset time a new period starts`() {
        val now = Instant.parse("2026-03-10T00:00:00Z")
        assertEquals(LocalDate.of(2026, 3, 10), Periods.periodOf(now, utc, midnight))
    }

    @Test
    fun `spring-forward day is 23 hours long`() {
        val start = ZonedDateTime.of(2026, 3, 8, 0, 0, 0, 0, newYork).toInstant()
        val next = Periods.nextReset(start, newYork, midnight)
        assertEquals(Duration.ofHours(23), Duration.between(start, next))
    }

    @Test
    fun `fall-back day is 25 hours long`() {
        val start = ZonedDateTime.of(2026, 11, 1, 0, 0, 0, 0, newYork).toInstant()
        val next = Periods.nextReset(start, newYork, midnight)
        assertEquals(Duration.ofHours(25), Duration.between(start, next))
    }

    @Test
    fun `reset time inside the DST gap resolves forward`() {
        val reset = LocalTime.of(2, 30)
        val before = ZonedDateTime.of(2026, 3, 8, 1, 0, 0, 0, newYork).toInstant()
        val next = Periods.nextReset(before, newYork, reset)
        assertEquals(ZonedDateTime.of(2026, 3, 8, 3, 30, 0, 0, newYork).toInstant(), next)
    }

    @Test
    fun `time zone decides the period label`() {
        val now = Instant.parse("2026-03-10T23:30:00Z")
        assertEquals(LocalDate.of(2026, 3, 11), Periods.periodOf(now, ZoneId.of("Asia/Dhaka"), midnight))
        assertEquals(LocalDate.of(2026, 3, 10), Periods.periodOf(now, newYork, midnight))
    }
}
