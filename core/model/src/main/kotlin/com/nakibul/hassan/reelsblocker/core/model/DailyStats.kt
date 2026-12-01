package com.nakibul.hassan.reelsblocker.core.model

import java.time.Duration
import java.time.LocalDate

/**
 * Numbers for one counting period (labelled by the period's start date). Only counts and
 * durations — never titles, ids or URLs (brief §4.3).
 */
data class DailyStats(
    val date: LocalDate,
    val shortsWatched: Int = 0,
    val watchTime: Duration = Duration.ZERO,
    val shortsBlocked: Int = 0,
    val locks: Int = 0
)

/** An increment to the current period's [DailyStats]. */
data class StatsDelta(
    val shortsWatched: Int = 0,
    val watchTime: Duration = Duration.ZERO,
    val shortsBlocked: Int = 0,
    val locks: Int = 0
)

/** Aggregated view for the Stats screen. [days] is oldest first and has no gaps. */
data class StatsSummary(
    val days: List<DailyStats>,
    val totalWatched: Int,
    val totalWatchTime: Duration,
    val totalBlocked: Int,
    val totalLocks: Int,
    /** Consecutive days up to today that stayed within the current goal (see ObserveStatsUseCase). */
    val streakDays: Int
)

/** Wrong-PIN bookkeeping, kept next to the PIN hash and never backed up. */
data class PinAttempts(val failed: Int = 0, val lockedUntil: TrustedDeadline? = null)

/** What a PIN prompt shows (shared by every screen that guards a change). */
data class PinPromptState(val visible: Boolean = false, val error: PinPromptError? = null)

sealed interface PinPromptError {
    data class Wrong(val attemptsBeforeLockout: Int) : PinPromptError

    data class LockedOut(val remaining: java.time.Duration) : PinPromptError
}
