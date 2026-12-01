package com.nakibul.hassan.reelsblocker.core.domain.schedule

import com.nakibul.hassan.reelsblocker.core.model.Schedule
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Evaluates weekly schedule windows (F8) in local wall-clock time. An empty list means "always on".
 * Schedules intentionally use the wall clock: they describe the user's day, not a lock. Locks use
 * `TrustedClock` and override schedules.
 */
object ScheduleEvaluator {
    private const val LOOKAHEAD_DAYS = 8L

    fun isActive(
        schedules: List<Schedule>,
        now: Instant,
        zone: ZoneId
    ): Boolean = schedules.isEmpty() || windows(schedules, now, zone).any { (start, end) -> now >= start && now < end }

    /** Time until the active/inactive status next changes, or null when it never changes. */
    fun nextBoundary(
        schedules: List<Schedule>,
        now: Instant,
        zone: ZoneId
    ): Duration? {
        if (schedules.isEmpty()) return null
        val active = isActive(schedules, now, zone)
        // Step through window edges in time order and return the first one that flips the status.
        val edges =
            windows(schedules, now, zone)
                .flatMap { listOf(it.first, it.second) }
                .filter { it > now }
                .distinct()
                .sorted()
        val flip = edges.firstOrNull { isActive(schedules, it, zone) != active } ?: return null
        return Duration.between(now, flip)
    }

    /** Concrete [start, end) windows overlapping the period from yesterday to [LOOKAHEAD_DAYS] ahead. */
    private fun windows(
        schedules: List<Schedule>,
        now: Instant,
        zone: ZoneId
    ): List<Pair<Instant, Instant>> {
        val today = now.atZone(zone).toLocalDate()
        return (-1L..LOOKAHEAD_DAYS).flatMap { offset ->
            val day = today.plusDays(offset)
            schedules.filter { day.dayOfWeek in it.days }.map { window(it, day, zone) }
        }
    }

    private fun window(
        schedule: Schedule,
        day: LocalDate,
        zone: ZoneId
    ): Pair<Instant, Instant> {
        val start = ZonedDateTime.of(day, schedule.start, zone).toInstant()
        val endDay = if (schedule.isOvernight || schedule.isAllDay) day.plusDays(1) else day
        val end = ZonedDateTime.of(endDay, schedule.end, zone).toInstant()
        return start to end
    }
}
