package com.nakibul.hassan.reelsblocker.core.domain.time

import com.nakibul.hassan.reelsblocker.core.common.time.TimeSource
import com.nakibul.hassan.reelsblocker.core.model.TrustedDeadline
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

/**
 * Tamper-resistant deadline arithmetic (ADR-012, ADR-012a).
 *
 * - Same boot: remaining time comes only from the monotonic elapsed-realtime clock, so moving the
 *   wall clock forward *or* backward changes nothing.
 * - After a reboot: remaining = remaining at the last checkpoint minus wall-clock time since that
 *   checkpoint, capped at "uptime since boot + a limit", so reboot + clock jump can't end a lock.
 *   The limit is [MAX_UNTRUSTED_DOWNTIME] when automatic network time is off and
 *   [MAX_TRUSTED_DOWNTIME] when it is on (ADR-062): automatic time can be switched on again after a
 *   manual jump while offline, and the phone keeps the wrong time until it reaches the network. A
 *   phone that was really off for longer keeps its lock that much longer: the safe side.
 *
 * Callers must [checkpoint] deadlines regularly (≤ 15 min while the service runs, and on boot) and
 * persist the result.
 */
class TrustedClock
@Inject
constructor(private val time: TimeSource) {
    fun now(): Instant = time.now()

    fun zone(): ZoneId = time.zone()

    /** Creates a deadline [duration] from now. */
    fun deadlineAfter(duration: Duration): TrustedDeadline {
        val safe = duration.coerceAtLeastZero()
        val now = time.now()
        return TrustedDeadline(
            wallDeadline = now.plus(safe),
            bootCount = time.bootCount(),
            elapsedDeadline = time.elapsedRealtime().plus(safe),
            checkpointWall = now,
            remainingAtCheckpoint = safe
        )
    }

    /** Time left until [deadline]; never negative. */
    fun remaining(deadline: TrustedDeadline): Duration {
        if (deadline.bootCount == time.bootCount()) {
            return deadline.elapsedDeadline.minus(time.elapsedRealtime()).coerceAtLeastZero()
        }
        var credited = Duration.between(deadline.checkpointWall, time.now()).coerceAtLeastZero()
        val downtime = if (time.autoTimeEnabled()) MAX_TRUSTED_DOWNTIME else MAX_UNTRUSTED_DOWNTIME
        val plausible = time.elapsedRealtime().plus(downtime)
        if (credited > plausible) credited = plausible
        return deadline.remainingAtCheckpoint.minus(credited).coerceAtLeastZero()
    }

    fun isExpired(deadline: TrustedDeadline): Boolean = remaining(deadline).isZero

    /**
     * The wall-clock time as of [deadline]'s checkpoint, carried forward by the monotonic clock: moving
     * the phone's clock changes nothing until the next reboot. Used for schedules during a commitment
     * lock, so setting the clock outside a schedule window can't end it (ADR-067). After a reboot
     * there is no anchor, so it falls back to the wall clock.
     */
    fun steadyNow(deadline: TrustedDeadline): Instant {
        if (deadline.bootCount != time.bootCount()) return time.now()
        val elapsedAtCheckpoint = deadline.elapsedDeadline.minus(deadline.remainingAtCheckpoint)
        return deadline.checkpointWall.plus(time.elapsedRealtime().minus(elapsedAtCheckpoint))
    }

    /**
     * Re-anchors [deadline] to the current boot without changing what's left. Within the same boot the
     * checkpoint's wall time is carried forward ([steadyNow]) rather than read again, so a manual
     * clock change never becomes the new anchor.
     */
    fun checkpoint(deadline: TrustedDeadline): TrustedDeadline {
        val fresh = deadlineAfter(remaining(deadline))
        if (deadline.bootCount != time.bootCount()) return fresh
        val wall = steadyNow(deadline)
        return fresh.copy(checkpointWall = wall, wallDeadline = wall.plus(fresh.remainingAtCheckpoint))
    }

    companion object {
        /** Max downtime credited across a reboot when the wall clock isn't network-synced. */
        val MAX_UNTRUSTED_DOWNTIME: Duration = Duration.ofMinutes(30)

        /** Max downtime credited across a reboot when automatic network time is on. */
        val MAX_TRUSTED_DOWNTIME: Duration = Duration.ofHours(12)
    }
}

internal fun Duration.coerceAtLeastZero(): Duration = if (isNegative) Duration.ZERO else this
