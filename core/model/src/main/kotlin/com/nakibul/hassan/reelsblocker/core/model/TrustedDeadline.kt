package com.nakibul.hassan.reelsblocker.core.model

import java.time.Duration
import java.time.Instant

/**
 * A point in time that a user can't reach early by changing the device clock (ADR-012).
 *
 * Within one boot the deadline is measured on the monotonic elapsed-realtime clock
 * ([elapsedDeadline]). Across reboots, elapsed time restarts, so the deadline falls back to
 * [remainingAtCheckpoint] minus the wall-clock time credited since [checkpointWall]. Deadlines are
 * re-checkpointed periodically and after every boot, so the untrusted window stays small.
 *
 * [wallDeadline] is informational (UI, notifications); it is never used to shorten a lock.
 */
data class TrustedDeadline(
    val wallDeadline: Instant,
    val bootCount: Int,
    val elapsedDeadline: Duration,
    val checkpointWall: Instant,
    val remainingAtCheckpoint: Duration
)
