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
 *   checkpoint. If automatic network time is off, the credited wall time is capped at
 *   "uptime since boot + [MAX_UNTRUSTED_DOWNTIME]", so reboot + manual clock jump can't end a lock.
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
        if (!time.autoTimeEnabled()) {
            val plausible = time.elapsedRealtime().plus(MAX_UNTRUSTED_DOWNTIME)
            if (credited > plausible) credited = plausible
        }
        return deadline.remainingAtCheckpoint.minus(credited).coerceAtLeastZero()
    }

    fun isExpired(deadline: TrustedDeadline): Boolean = remaining(deadline).isZero

    /** Re-anchors [deadline] to the current boot and wall clock without changing what's left. */
    fun checkpoint(deadline: TrustedDeadline): TrustedDeadline = deadlineAfter(remaining(deadline))

    companion object {
        /** Max downtime credited across a reboot when the wall clock isn't network-synced. */
        val MAX_UNTRUSTED_DOWNTIME: Duration = Duration.ofMinutes(30)
    }
}

internal fun Duration.coerceAtLeastZero(): Duration = if (isNegative) Duration.ZERO else this
