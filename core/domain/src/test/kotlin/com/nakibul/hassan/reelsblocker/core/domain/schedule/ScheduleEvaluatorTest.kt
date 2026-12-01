package com.nakibul.hassan.reelsblocker.core.domain.schedule

import com.nakibul.hassan.reelsblocker.core.model.Schedule
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ScheduleEvaluatorTest {
    private val utc = ZoneId.of("UTC")
    private val weekdays =
        setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
    private val workHours = Schedule(weekdays, LocalTime.of(9, 0), LocalTime.of(18, 0))

    // 2026-01-05 is a Monday.
    private fun at(iso: String) = Instant.parse(iso)

    @Test
    fun `no schedules means always active with no boundary`() {
        assertTrue(ScheduleEvaluator.isActive(emptyList(), at("2026-01-05T03:00:00Z"), utc))
        assertNull(ScheduleEvaluator.nextBoundary(emptyList(), at("2026-01-05T03:00:00Z"), utc))
    }

    @Test
    fun `weekday window is active inside and inactive outside`() {
        val schedules = listOf(workHours)
        assertTrue(ScheduleEvaluator.isActive(schedules, at("2026-01-05T09:00:00Z"), utc))
        assertTrue(ScheduleEvaluator.isActive(schedules, at("2026-01-05T17:59:00Z"), utc))
        assertFalse(ScheduleEvaluator.isActive(schedules, at("2026-01-05T18:00:00Z"), utc))
        assertFalse(ScheduleEvaluator.isActive(schedules, at("2026-01-10T12:00:00Z"), utc)) // Saturday
    }

    @Test
    fun `next boundary is the end of the current window or the start of the next`() {
        val schedules = listOf(workHours)
        assertEquals(Duration.ofHours(8), ScheduleEvaluator.nextBoundary(schedules, at("2026-01-05T10:00:00Z"), utc))
        assertEquals(Duration.ofHours(15), ScheduleEvaluator.nextBoundary(schedules, at("2026-01-05T18:00:00Z"), utc))
        // Friday evening → Monday 09:00.
        assertEquals(Duration.ofHours(63), ScheduleEvaluator.nextBoundary(schedules, at("2026-01-09T18:00:00Z"), utc))
    }

    @Test
    fun `overnight window spans midnight and belongs to its start day`() {
        val night = Schedule(setOf(DayOfWeek.FRIDAY), LocalTime.of(22, 0), LocalTime.of(2, 0))
        val schedules = listOf(night)
        assertTrue(night.isOvernight)
        assertTrue(ScheduleEvaluator.isActive(schedules, at("2026-01-09T23:00:00Z"), utc))
        assertTrue(ScheduleEvaluator.isActive(schedules, at("2026-01-10T01:00:00Z"), utc))
        assertFalse(ScheduleEvaluator.isActive(schedules, at("2026-01-10T02:00:00Z"), utc))
        assertFalse(ScheduleEvaluator.isActive(schedules, at("2026-01-08T23:00:00Z"), utc))
    }

    @Test
    fun `equal start and end means the whole day`() {
        val allDay = Schedule(setOf(DayOfWeek.SUNDAY), LocalTime.of(6, 0), LocalTime.of(6, 0))
        assertTrue(allDay.isAllDay)
        assertTrue(ScheduleEvaluator.isActive(listOf(allDay), at("2026-01-11T23:00:00Z"), utc))
        assertTrue(ScheduleEvaluator.isActive(listOf(allDay), at("2026-01-12T05:00:00Z"), utc))
        assertFalse(ScheduleEvaluator.isActive(listOf(allDay), at("2026-01-12T06:00:00Z"), utc))
    }

    @Test
    fun `back-to-back windows don't create a fake boundary`() {
        val morning = Schedule(setOf(DayOfWeek.MONDAY), LocalTime.of(8, 0), LocalTime.of(12, 0))
        val afternoon = Schedule(setOf(DayOfWeek.MONDAY), LocalTime.of(12, 0), LocalTime.of(16, 0))
        val boundary = ScheduleEvaluator.nextBoundary(listOf(morning, afternoon), at("2026-01-05T09:00:00Z"), utc)
        assertEquals(Duration.ofHours(7), boundary)
    }

    @Test
    fun `every day all day never changes`() {
        val always = Schedule(DayOfWeek.entries.toSet(), LocalTime.MIDNIGHT, LocalTime.MIDNIGHT)
        assertNull(ScheduleEvaluator.nextBoundary(listOf(always), at("2026-01-05T09:00:00Z"), utc))
    }

    @Test
    fun `a schedule needs days`() {
        assertThrows(IllegalArgumentException::class.java) { Schedule(emptySet(), LocalTime.NOON, LocalTime.MIDNIGHT) }
    }
}
