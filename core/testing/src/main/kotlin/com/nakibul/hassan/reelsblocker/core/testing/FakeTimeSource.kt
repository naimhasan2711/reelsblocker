package com.nakibul.hassan.reelsblocker.core.testing

import com.nakibul.hassan.reelsblocker.core.common.time.TimeSource
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Controllable clock for tests. [advance] moves wall and elapsed time together (normal passage of
 * time); [setWallClock] simulates a manual clock change; [reboot] resets elapsed time.
 */
class FakeTimeSource(
    private var wall: Instant = Instant.parse("2026-01-05T08:00:00Z"),
    private var elapsed: Duration = Duration.ofHours(1),
    private var zoneId: ZoneId = ZoneId.of("UTC"),
    private var boot: Int = 1,
    var autoTime: Boolean = true
) : TimeSource {
    override fun now(): Instant = wall

    override fun elapsedRealtime(): Duration = elapsed

    override fun zone(): ZoneId = zoneId

    override fun bootCount(): Int = boot

    override fun autoTimeEnabled(): Boolean = autoTime

    fun advance(by: Duration) {
        wall = wall.plus(by)
        elapsed = elapsed.plus(by)
    }

    fun setWallClock(instant: Instant) {
        wall = instant
    }

    fun setZone(zone: ZoneId) {
        zoneId = zone
    }

    /** Simulates a reboot: the device was off for [downtime], then elapsed time restarts at zero. */
    fun reboot(downtime: Duration = Duration.ZERO) {
        wall = wall.plus(downtime)
        elapsed = Duration.ZERO
        boot += 1
    }
}
