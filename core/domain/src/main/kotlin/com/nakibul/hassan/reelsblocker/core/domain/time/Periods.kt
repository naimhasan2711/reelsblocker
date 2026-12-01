package com.nakibul.hassan.reelsblocker.core.domain.time

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Daily counting periods. A period is labelled by the local date on which it started; it starts at
 * [resetTime] local time. DST gaps resolve forward (a 02:30 reset on a spring-forward day happens at
 * 03:30); DST overlaps use the earlier offset — both via [ZonedDateTime.of].
 */
object Periods {
    fun periodOf(
        now: Instant,
        zone: ZoneId,
        resetTime: LocalTime
    ): LocalDate {
        val local = now.atZone(zone)
        val todayReset = ZonedDateTime.of(local.toLocalDate(), resetTime, zone)
        return if (local.isBefore(todayReset)) local.toLocalDate().minusDays(1) else local.toLocalDate()
    }

    fun nextReset(
        now: Instant,
        zone: ZoneId,
        resetTime: LocalTime
    ): Instant {
        val period = periodOf(now, zone, resetTime)
        return ZonedDateTime.of(period.plusDays(1), resetTime, zone).toInstant()
    }
}
